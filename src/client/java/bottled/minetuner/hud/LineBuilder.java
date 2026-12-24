package bottled.minetuner.hud;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.TimedSeries;
import bottled.minetuner.hud.LineCache.GraphEntry;
import bottled.minetuner.hud.LineCache.RowKind;
import bottled.minetuner.stat.StatDefinition;
import bottled.minetuner.stat.StatRegistry;

import java.util.List;


final class LineBuilder {

    private LineBuilder() {
    }

    public static void buildLines(MineTunerConfig.StatListConfig cfg,
                                  List<String> lines, List<Integer> colors, List<List<TemplateEngine.ColoredRun>> runs,
                                  List<GraphEntry> graphEntries, List<RowKind> rowKinds) {
        // Template mode is a separate path, opt-in per list; the classic-mode loop
        // below is untouched either way.
        if (cfg.useTemplate) {
            buildTemplateLines(cfg, lines, colors, runs, graphEntries, rowKinds);
            return;
        }
        buildClassicLines(cfg, lines, colors, runs, graphEntries, rowKinds);
    }

    /**
     * Template mode.
     */
    private static void buildTemplateLines(MineTunerConfig.StatListConfig cfg,
                                           List<String> lines, List<Integer> colors, List<List<TemplateEngine.ColoredRun>> runs,
                                           List<GraphEntry> graphEntries, List<RowKind> rowKinds) {
        int color = cfg.useCustomColor ? cfg.overrideColor : 0xFFFFFFFF;
        List<List<TemplateEngine.Token>> parsedLines = TemplateEngine.getParsedLines(cfg);
        for (List<TemplateEngine.Token> tokens : parsedLines) {
            // A graph row requires the line to be exactly one graph-flagged stat token.
            if (tokens.size() == 1 && tokens.get(0) instanceof TemplateEngine.StatToken st && st.asGraph()) {
                GraphEntry entry = buildGraphEntry(cfg, st.stat());
                if (entry == null) continue; // no history yet, same as classic mode skipping unavailable stats.
                graphEntries.add(entry);
                rowKinds.add(RowKind.GRAPH);
                continue;
            }
            List<TemplateEngine.ColoredRun> lineRuns = TemplateEngine.renderRuns(tokens, color, cfg::getThreshold);
            lines.add(joinRunText(lineRuns)); // same values as drawn, formatted once.
            colors.add(color);
            runs.add(lineRuns);
            rowKinds.add(RowKind.TEXT);
        }
    }

    /**
     * The plain text of a line, derived from the runs that will actually be drawn so box
     * width and drawn text can never disagree.
     */
    static String joinRunText(List<TemplateEngine.ColoredRun> runs) {
        StringBuilder sb = new StringBuilder();
        for (TemplateEngine.ColoredRun run : runs) sb.append(run.text());
        return sb.toString();
    }

    /**
     * Classic mode.
     */
    private static void buildClassicLines(MineTunerConfig.StatListConfig cfg,
                                          List<String> lines, List<Integer> colors, List<List<TemplateEngine.ColoredRun>> runs,
                                          List<GraphEntry> graphEntries, List<RowKind> rowKinds) {
        for (MineTunerConfig.Stat stat : cfg.getVisibleStats()) {
            // Every stat's behavior comes from its StatDefinition now — no
            // per-stat switch here, so a new stat needs no changes in this file.
            StatDefinition def = StatRegistry.get(stat);

            // getStatSettings() lazily creates settings for any stat, so this
            // is safe even for stats with no settings entry written to disk.
            boolean asGraph = def.supportsGraph() && cfg.getStatSettings(stat).renderAsGraph;

            if (asGraph) {
                GraphEntry entry = buildGraphEntry(cfg, stat);
                // Nothing to draw yet (unsupported CPU, remote-server MSPT, etc.).
                if (entry == null) continue;
                graphEntries.add(entry);
                rowKinds.add(RowKind.GRAPH);
                continue;
            }

            // Classic text row: formatting and coloring both come from the stat's
            // own definition, so this block never needs a new case.
            int decimals = cfg.getStatSettings(stat).decimals;
            String text = def.format(decimals);
            int color = def.color(cfg.getThreshold(stat));
            if (text == null || text.isEmpty()) continue;
            // Before any colour override, so crossings are still detected.
            int band = def.supportsThreshold() ? color : 0;
            // Strip the "Label: " prefix when the user has turned it off — via the
            // stat's declared label when it has one (translation-order independent),
            // falling back to the legacy ": " match otherwise.
            if (!cfg.getStatSettings(stat).showPrefix) {
                text = stripLabelPrefix(def, text);
            }
            // Per-list color override replaces threshold coloring.
            if (cfg.useCustomColor) color = cfg.overrideColor;
            lines.add(text);
            colors.add(color);
            // Keep labels quiet and reserve the saturated color for the value.
            // It improves scanability while retaining the exact plain-text line
            // used for measurement and template/editor compatibility.
            int separator = text.indexOf(": ");
            if (separator >= 0 && cfg.getStatSettings(stat).showPrefix) {
                String label = text.substring(0, separator + 2);
                String value = text.substring(separator + 2);
                runs.add(List.of(
                        new TemplateEngine.ColoredRun(label, ColorMath.withAlpha(color, 0xB8)),
                        new TemplateEngine.ColoredRun(value, color, true, band)));
            } else {
                runs.add(List.of(new TemplateEngine.ColoredRun(text, color, true, band)));
            }
            rowKinds.add(RowKind.TEXT);
        }
    }

    /**
     * Builds a graph row's full {@link GraphEntry} for one stat.
     */
    private static GraphEntry buildGraphEntry(MineTunerConfig.StatListConfig cfg, MineTunerConfig.Stat stat) {
        StatDefinition def = StatRegistry.get(stat);

        MineTunerConfig.StatSettings statSettings = cfg.getStatSettings(stat);
        int decimals = statSettings.decimals;
        MineTunerConfig.GraphStyle style = statSettings.graphStyle;

        TimedSeries series = MineTunerDataHolder.series(stat);
        if (series == null || series.size() == 0) return null;

        // Current-value color, also used for CURRENT_THRESHOLD mode and the label color.
        // Stats with no threshold of their own (MSPT/Speed) ignore the custom argument
        // or resolve it to a related stat's threshold — see their StatDefinition for
        // specifics.
        int currentColor = def.color(cfg.getThreshold(stat));
        // Per-list color override beats everything.
        if (cfg.useCustomColor) currentColor = cfg.overrideColor;

        // Same formatted string text mode would show, so switching a stat between
        // text and graph doesn't change how the number reads.
        String label = def.format(decimals);
        if (!statSettings.showPrefix) {
            label = stripLabelPrefix(def, label);
        }
        // MSPT can go unavailable mid-session (e.g. leaving a singleplayer world), while
        // its history still has old samples. Falling back to the last sample's formatted
        // value (via formatAxisValue, the same helper used for minValueLabel/maxValueLabel
        // below) avoids showing a blank label instead of printing the raw float, so the
        // fallback still respects the stat's normal decimal formatting.
        if (label.isEmpty()) label = def.formatAxisValue(series.latest());

        // Same threshold as currentColor above, carried onto the entry so
        // PER_SEGMENT_THRESHOLD coloring uses the same cutoffs for every sample.
        MineTunerConfig.ThresholdSettings entryThreshold = def.supportsThreshold()
                ? cfg.getThreshold(stat) : null;

        return new GraphEntry(stat, series, currentColor, label, style, entryThreshold);
    }

    /**
     * Strips the "Label: " prefix from a formatted stat line: prefers the stat's
     * declared {@link StatDefinition#label() label} (works for translations whose
     * format string doesn't order its value after a literal ": "), and falls back
     * to the legacy ": " match when no label is declared or the declared label
     * doesn't match (e.g. a third-party stat without a label key).
     */
    static String stripLabelPrefix(StatDefinition def, String text) {
        String label = def.label();
        if (label != null && !label.isEmpty()) {
            String prefix = label + ": ";
            if (text.startsWith(prefix)) return text.substring(prefix.length());
        }
        int sep = text.indexOf(": ");
        return sep >= 0 ? text.substring(sep + 2) : text;
    }

    /**
     * Moving average over the last {@code window} values, into a new array (input is
     * never mutated). {@code NaN} entries (empty graph columns) stay empty and are not
     * averaged in. {@code window <= 1} returns {@code raw} itself.
     * Package-private for LineBuilderSmoothingTest.
     */
    static float[] applySmoothing(float[] raw, int window) {
        if (window <= 1 || raw.length < 2) return raw;
        float[] out = new float[raw.length];
        for (int i = 0; i < raw.length; i++) {
            float sum = 0f;
            int count = 0;
            for (int j = Math.max(0, i - window + 1); j <= i; j++) {
                if (Float.isNaN(raw[j])) continue;
                sum += raw[j];
                count++;
            }
            out[i] = Float.isNaN(raw[i]) ? Float.NaN : sum / count;
        }
        return out;
    }
}
