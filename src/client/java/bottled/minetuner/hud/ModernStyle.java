package bottled.minetuner.hud;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.ModernLayout;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.ShapeMesh;
import bottled.minetuner.core.TimedSeries;
import bottled.minetuner.sample.StutterMonitor;
import bottled.minetuner.stat.StatDefinition;
import bottled.minetuner.stat.StatRegistry;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Rounded dark card with Inter text, laid out in real screen pixels: GUI scale does not
 * change its size, only the HUD size setting does. The legacy theme's colors and padding
 * don't apply.
 */
final class ModernStyle implements HudStyle {

    static final ModernStyle INSTANCE = new ModernStyle();

    /** The layout and, so that draw() needn't cut them out again, each row's text. */
    private record Measured(ModernLayout layout, ModernLayout.Card card,
                            List<String[]> shown, List<Header> headers) {
    }

    /** What size() worked out, for the draw() that follows it in the same frame. */
    private LineCache measuredCache;
    private Measured lastMeasured;

    private static boolean vanilla() {
        return MineTunerConfig.getInstance().vanillaFont;
    }

    private static Component value(ModernLayout layout, String content) {
        return vanilla() ? Component.literal(content) : HudFonts.text(true, layout.valuePx, content);
    }

    private static Component label(ModernLayout layout, String content) {
        return vanilla() ? Component.literal(content) : HudFonts.text(false, layout.labelPx, content);
    }

    /** Extra scale on the text: Inter has a font per size, Minecraft's font is enlarged. */
    private static int zoom(ModernLayout layout, boolean value) {
        return vanilla() ? layout.vanillaScale(value) : 1;
    }

    /** Scratch for drawGraph; render thread only. */
    private static int[] lineColors = new int[0];

    private static final int SHADOW = 0xC0000000;
    /**
     * Draws with the baseline at {@code baseline}; Minecraft's text origin is 7 px above it.
     * {@code shadow} is its offset in screen pixels, 0 for none. Minecraft's own shadow is one
     * pixel of a darkened text color, which can't be seen on the dark card.
     */
    private static void put(GuiGraphicsExtractor graphics, Font font, Component content, int x, int baseline,
                            int zoom, int color, int shadow, int shadowColor) {
        var pose = graphics.pose();
        for (int offset = shadow; offset >= 0; offset -= Math.max(1, shadow)) {
            pose.pushMatrix();
            pose.translate(x + offset, baseline - 7 * zoom + offset);
            pose.scale(zoom, zoom);
            graphics.text(font, content, 0, 0, ListFade.color(offset > 0 ? shadowColor : color), false);
            pose.popMatrix();
        }
    }

    /** Real pixels per GUI pixel. */
    /** A classic label run is "Name: "; Modern separates it from the value by space instead. */
    private static String display(TemplateEngine.ColoredRun run, boolean columns) {
        String s = run.text();
        return columns && !run.value() && s.endsWith(": ") ? s.substring(0, s.length() - 2) : s;
    }

    /** Classic rows are label then value; template lines flow left to right. */
    private static boolean isColumns(List<TemplateEngine.ColoredRun> runs, MineTunerConfig.StatListConfig cfg) {
        return !cfg.useTemplate && runs.size() == 2;
    }

    private static Measured measure(Font font, LineCache cache, MineTunerConfig.StatListConfig cfg) {
        // HUD size only: a list's saved text size belongs to Legacy and has no control here.
        ModernLayout layout = ModernLayout.of(MineTunerConfig.getInstance().hudScale,
                cfg.modernTheme == MineTunerConfig.ModernTheme.MINIMAL);
        long now = System.nanoTime();
        List<ModernLayout.Row> rows = new ArrayList<>(cache.rowKinds().size());
        int textIndex = 0;
        int graphIndex = 0;
        List<String[]> texts = new ArrayList<>();
        List<Header> headers = new ArrayList<>();
        if (cache.rowKinds().isEmpty()) {
            int width = font.width(label(layout, emptyText(cfg))) * zoom(layout, false);
            rows.add(ModernLayout.Row.text(new int[]{width}, false));
        }
        for (LineCache.RowKind kind : cache.rowKinds()) {
            if (kind == LineCache.RowKind.GRAPH) {
                MineTunerConfig.GraphStyle style = cache.graphEntries().get(graphIndex++).style();
                int graph = graphIndex - 1;
                int width = layout.px(style.width * 2f);
                Header header = Header.of(cache.graphEntries().get(graph).label());
                headers.add(header);
                if (headerHeight(layout, style) > 0) {
                    // The text above the plot must fit inside the card too.
                    int valueWidth = HudMotion.reservedWidth(cache.listId(), -1, graph,
                            font.width(value(layout, header.value())) * zoom(layout, true), now);
                    int nameWidth = header.name().isEmpty() ? 0
                            : font.width(label(layout, header.name())) * zoom(layout, false) + layout.px(16);
                    width = Math.max(width, nameWidth + valueWidth);
                }
                rows.add(ModernLayout.Row.graph(width,
                        layout.px(style.height * 2f) + headerHeight(layout, style)));
                continue;
            }
            List<TemplateEngine.ColoredRun> runs = cache.runs().get(textIndex);
            boolean columns = isColumns(runs, cfg);
            int[] widths = new int[runs.size()];
            String[] rowTexts = new String[runs.size()];
            texts.add(rowTexts);
            for (int i = 0; i < widths.length; i++) {
                TemplateEngine.ColoredRun run = runs.get(i);
                String shown = display(run, columns);
                rowTexts[i] = shown;
                widths[i] = font.width(run.value() ? value(layout, shown) : label(layout, shown))
                        * zoom(layout, run.value());
                if (run.value()) {
                    widths[i] = HudMotion.reservedWidth(cache.listId(), textIndex, i, widths[i], now);
                }
            }
            rows.add(ModernLayout.Row.text(widths, columns));
            textIndex++;
        }
        return new Measured(layout, layout.place(rows), texts, headers);
    }

    @Override
    public int[] size(Font font, LineCache cache, MineTunerConfig.StatListConfig cfg) {
        Measured measured = measure(font, cache, cfg);
        measuredCache = cache;
        lastMeasured = measured;
        ModernLayout.Card card = measured.card();
        int scale = HudText.guiScale();
        return new int[]{(card.width() + scale - 1) / scale, (card.height() + scale - 1) / scale};
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, Font font, LineCache cache,
                     MineTunerConfig.StatListConfig cfg, int x, int y, boolean animate) {
        // Used once: a later frame or a changed setting is measured afresh.
        Measured measured = cache == measuredCache ? lastMeasured : measure(font, cache, cfg);
        measuredCache = null;
        lastMeasured = null;
        ModernLayout layout = measured.layout();
        ModernLayout.Card card = measured.card();
        int shadow = cfg.textShadow ? Math.max(1, layout.px(2)) : 0;

        int shadowColor = cfg.shadowColor != null ? cfg.shadowColor : SHADOW;

        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        float unit = 1f / HudText.guiScale(); // from here on, one unit is one screen pixel
        pose.scale(unit, unit);

        if (cfg.showBackground) {
            ShapeMesh panel = new ShapeMesh();
            int edge = 1;
            int edgeColor = ModernPalette.CARD_EDGE;
            int cardColor = ModernPalette.CARD;
            if (highContrast(cfg)) {
                edge = Math.max(2, layout.px(3));
                edgeColor = 0xFFFFFFFF;
                cardColor = 0xFF000000;
            } else if (cfg.modernTheme == MineTunerConfig.ModernTheme.MINIMAL) {
                edge = 0;
            }
            if (cfg.cardColor != null) cardColor = cfg.cardColor;
            if (cfg.edgeColor != null) {
                edge = Math.max(1, edge);
                edgeColor = cfg.edgeColor;
            }
            if (edge > 0) panel.roundedRect(0, 0, card.width(), card.height(), layout.radius, edgeColor);
            panel.roundedRect(edge, edge, card.width() - edge * 2, card.height() - edge * 2,
                    layout.radius - edge, cardColor);
            ShapeElement.submit(graphics, panel);
        }

        long now = System.nanoTime();
        int textIndex = 0;
        int graphIndex = 0;
        if (cache.rowKinds().isEmpty()) {
            int baseline = vanilla()
                    ? card.rowTop()[0] + (card.rowHeight()[0] + 7 * zoom(layout, false)) / 2
                    : layout.baseline(card.rowTop()[0], card.rowHeight()[0]);
            put(graphics, font, label(layout, emptyText(cfg)), layout.padding, baseline,
                    zoom(layout, false), labelColor(cfg), shadow, shadowColor);
        }
        for (int row = 0; row < cache.rowKinds().size(); row++) {
            int top = card.rowTop()[row];
            if (cache.rowKinds().get(row) == LineCache.RowKind.GRAPH) {
                Header header = measured.headers().get(graphIndex);
                drawGraph(graphics, font, layout, cache.graphEntries().get(graphIndex++), header,
                        layout.padding, top, card.contentWidth(), card.rowHeight()[row], shadow, shadowColor, labelColor(cfg));
                continue;
            }
            List<TemplateEngine.ColoredRun> runs = cache.runs().get(textIndex);
            boolean columns = isColumns(runs, cfg);
            int baseline = vanilla()
                    ? top + (card.rowHeight()[row] + 7 * zoom(layout, true)) / 2
                    : layout.baseline(top, card.rowHeight()[row]);
            for (int i = 0; i < runs.size(); i++) {
                TemplateEngine.ColoredRun run = runs.get(i);
                String text = measured.shown().get(textIndex)[i];
                Component shown = run.value() ? value(layout, text) : label(layout, text);
                int color = run.value() ? valueColor(cfg, cache, run, textIndex, i, animate, now)
                        : labelColor(cfg);
                int zoom = zoom(layout, run.value());
                // A value's slot can be wider than its text (held widths): keep it on the right edge.
                int textX = columns && i == runs.size() - 1
                        ? layout.padding + card.contentWidth() - font.width(shown) * zoom
                        : card.runX()[row][i];
                put(graphics, font, shown, textX, baseline, zoom, color, shadow, shadowColor);
            }
            textIndex++;
        }
        pose.popMatrix();
    }

    private static String emptyText(MineTunerConfig.StatListConfig cfg) {
        return I18n.get(cfg.useTemplate ? "gui.minetuner.empty.template" : "gui.minetuner.empty.stats");
    }

    private static boolean highContrast(MineTunerConfig.StatListConfig cfg) {
        return cfg.modernTheme == MineTunerConfig.ModernTheme.HIGH_CONTRAST;
    }

    private static int labelColor(MineTunerConfig.StatListConfig cfg) {
        return highContrast(cfg) ? ModernPalette.VALUE : ModernPalette.LABEL;
    }

    private static int valueColor(MineTunerConfig.StatListConfig cfg, LineCache cache,
                                  TemplateEngine.ColoredRun run, int row, int index,
                                  boolean animate, long now) {
        int color = cfg.useCustomColor ? cfg.overrideColor : ModernPalette.value(run.color(), run.band());
        if (animate && run.band() != 0) {
            float pulse = HudMotion.pulse(cache.listId(), row, index, run.band(), now);
            if (pulse > 0f) {
                int target = color == ModernPalette.VALUE ? ModernPalette.ACCENT : ModernPalette.VALUE;
                color = ColorMath.blend(color, target, pulse * 0.6f);
            }
        }
        return color;
    }

    private static int lineColor(StatDefinition def, LineCache.GraphEntry entry, GraphData data, int column, boolean worstIsMin) {
        MineTunerConfig.GraphStyle style = entry.style();
        return switch (style.colorMode) {
            case FIXED_ACCENT -> style.accentColor;
            case CURRENT_THRESHOLD -> ModernPalette.graph(entry.color());
            case PER_SEGMENT_THRESHOLD -> ModernPalette.graph(def
                    .colorFor(worstIsMin ? data.min[column] : data.max[column], entry.threshold()));
            case GRADIENT -> GraphRenderer.gradientColorForValue(
                    worstIsMin ? data.min[column] : data.max[column], data.scaleMin, data.scaleMax);
        };
    }

    /** Room above the plot for the current value and range, so text never covers the line. */
    /** A faint vertical line where the stutter detector recorded a hitch. */
    private static void markStutters(ShapeMesh mesh, LineCache.GraphEntry entry, int columns,
                                     int plotX, int plotY, int plotH, float step, float width) {
        long now = entry.series().latestNanos();
        for (StutterMonitor.Stutter stutter : StutterMonitor.recent()) {
            int column = TimedSeries.columnOf(stutter.nanos(), now, entry.style().window.nanos(), columns);
            if (column < 0) continue;
            float x = plotX + (column + 0.5f) * step;
            mesh.line(x, plotY, x, plotY + plotH, width, 0x90FFFFFF);
        }
    }

    private static int headerHeight(ModernLayout layout, MineTunerConfig.GraphStyle style) {
        if (style.valueDisplay == MineTunerConfig.GraphValueDisplay.NONE) return 0;
        return layout.px(vanilla() ? 28 : 24);
    }

    /** A graph's "Name: value" text, split so it reads like the other rows. */
    private record Header(String name, String value) {
        static Header of(String text) {
            int split = text.indexOf(": ");
            return split < 0 ? new Header("", text)
                    : new Header(text.substring(0, split), text.substring(split + 2));
        }
    }

    private static void drawGraph(GuiGraphicsExtractor graphics, Font font, ModernLayout layout,
                                  LineCache.GraphEntry entry, Header header, int x, int y, int w, int h,
                                  int shadow, int shadowColor, int labelColor) {
        MineTunerConfig.GraphStyle style = entry.style();
        ShapeMesh mesh = new ShapeMesh();
        int headerSpace = headerHeight(layout, style);
        int headerY = y;
        y += headerSpace;
        h -= headerSpace;
        if (style.showPanelBackground) {
            mesh.roundedRect(x, y, w, h, layout.innerRadius, 0x14FFFFFF);
        }
        int inset = layout.px(4);
        int plotX = x + inset, plotY = y + inset;
        int plotW = w - inset * 2, plotH = h - inset * 2;
        if (plotW <= 1 || plotH <= 1) return;

        if (style.showGridlines) {
            for (int i = 1; i < 4; i++) {
                int gy = plotY + plotH * i / 4;
                mesh.solid(plotX, gy, plotX + plotW, gy + 1, 0x14FFFFFF, 0x14FFFFFF);
            }
        }

        // One column per 2 px: finer adds vertices without adding visible detail.
        int columns = plotW / 2;
        GraphData data = GraphData.load(entry, columns);
        if (data.peakMax >= 0) {
            var def = StatRegistry.get(entry.stat());
            boolean worstIsMin = def.supportsThreshold() && def.higherIsBetter();
            float step = plotW / (float) columns;
            float base = plotY + plotH;
            float width = Math.max(1.5f, 2f * layout.scale);
            float lastX = 0, lastY = 0;
            // The fill goes under the whole line, and grows while neighbouring columns match.
            if (lineColors.length < columns) lineColors = new int[columns];
            int[] colors = lineColors;
            float fillFrom = 0, fillTo = 0, fillHigh = 0;
            int fillColor = 0;
            boolean filling = false;
            for (int i = 0; i < columns; i++) {
                if (Float.isNaN(data.max[i])) continue;
                float high = base - data.normalize(data.max[i]) * plotH;
                int color = lineColor(def, entry, data, i, worstIsMin) | 0xFF000000;
                colors[i] = color;
                if (filling && i > 0 && !Float.isNaN(data.max[i - 1]) && high == fillHigh && color == fillColor) {
                    fillTo = plotX + (i + 1) * step;
                    continue;
                }
                if (filling) fill(mesh, fillFrom, fillHigh, fillTo, base, fillColor);
                fillFrom = plotX + i * step;
                fillTo = plotX + (i + 1) * step;
                fillHigh = high;
                fillColor = color;
                filling = true;
            }
            if (filling) fill(mesh, fillFrom, fillHigh, fillTo, base, fillColor);
            boolean joined = false;
            for (int i = 0; i < columns; i++) {
                if (Float.isNaN(data.max[i])) {
                    joined = false;
                    continue;
                }
                float cx = plotX + (i + 0.5f) * step;
                float high = base - data.normalize(data.max[i]) * plotH;
                float low = base - data.normalize(data.min[i]) * plotH;
                int color = colors[i];
                // Meet the previous column at whichever end is nearer.
                boolean topFirst = !joined || Math.abs(lastY - high) <= Math.abs(lastY - low);
                float first = topFirst ? high : low;
                float second = topFirst ? low : high;
                if (joined) mesh.line(lastX, lastY, cx, first, width, color);
                if (!joined || second - first > 0.5f || first - second > 0.5f) {
                    mesh.line(cx, first, cx, second, width, color);
                }
                lastX = cx;
                lastY = second;
                joined = true;
            }
            if (entry.stat() == MineTunerConfig.Stat.FRAMETIME) {
                markStutters(mesh, entry, columns, plotX, plotY, plotH, step, width);
            }
            if (style.showPeakMarkers) {
                float dot = width * 3f;
                marker(mesh, plotX + (data.peakMax + 0.5f) * step,
                        base - data.normalize(data.max[data.peakMax]) * plotH, dot, ModernPalette.VALUE);
                marker(mesh, plotX + (data.peakMin + 0.5f) * step,
                        base - data.normalize(data.min[data.peakMin]) * plotH, dot, ModernPalette.LABEL);
            }
        }
        ShapeElement.submit(graphics, mesh);

        if (headerSpace == 0) return;
        drawHeader(graphics, font, layout, entry, header, data, x, headerY, w, shadow, shadowColor, labelColor);
    }

    /** Name on the left, current value on the right, and the range between them if asked for. */
    private static void drawHeader(GuiGraphicsExtractor graphics, Font font, ModernLayout layout,
                                   LineCache.GraphEntry entry, Header header, GraphData data, int x, int y, int w,
                                   int shadow, int shadowColor, int labelColor) {
        int valueZoom = zoom(layout, true);
        int labelZoom = zoom(layout, false);
        int baseline = y + (vanilla() ? 7 * valueZoom : Math.round(layout.valuePx * 0.727f));
        Component current = value(layout, header.value());
        int currentWidth = font.width(current) * valueZoom;
        // Without a name the value leads, and the range goes on the right.
        boolean named = !header.name().isEmpty();
        put(graphics, font, current, named ? x + w - currentWidth : x, baseline, valueZoom,
                ModernPalette.VALUE, shadow, shadowColor);
        int nameWidth = 0;
        if (named) {
            Component name = label(layout, header.name());
            nameWidth = font.width(name) * labelZoom;
            put(graphics, font, name, x, baseline, labelZoom, labelColor, shadow, shadowColor);
        }
        if (entry.style().valueDisplay != MineTunerConfig.GraphValueDisplay.MIN_CURRENT_MAX
                || data.peakMax < 0) return;
        var def = StatRegistry.get(entry.stat());
        Component range = label(layout, def.formatAxisValue(data.min[data.peakMin])
                + " \u2013 " + def.formatAxisValue(data.max[data.peakMax]));
        int rangeWidth = font.width(range) * labelZoom;
        int gap = layout.px(8);
        if (currentWidth + nameWidth + rangeWidth + gap * 2 > w) return;
        put(graphics, font, range, named ? x + nameWidth + gap : x + w - rangeWidth, baseline, labelZoom,
                labelColor, shadow, shadowColor);
    }

    private static void fill(ShapeMesh mesh, float x0, float y0, float x1, float y1, int color) {
        mesh.solid(x0, y0, x1, y1, ColorMath.withAlpha(color, 0x40), ColorMath.withAlpha(color, 0x05));
    }

    private static void marker(ShapeMesh mesh, float cx, float cy, float size, int color) {
        mesh.roundedRect(cx - size / 2f, cy - size / 2f, size, size, size / 2f, color);
    }
}
