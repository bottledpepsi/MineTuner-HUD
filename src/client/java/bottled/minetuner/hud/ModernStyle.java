package bottled.minetuner.hud;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.ModernLayout;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.ShapeMesh;
import bottled.minetuner.stat.StatRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rounded dark card with Inter text, laid out in real screen pixels: GUI scale does not
 * change its size, only the HUD size setting does. The legacy theme's colors and padding
 * don't apply.
 */
final class ModernStyle implements HudStyle {

    static final ModernStyle INSTANCE = new ModernStyle();

    private static final Map<String, Style> FONTS = new HashMap<>();

    private record Measured(ModernLayout layout, ModernLayout.Card card) {
    }

    private static Component text(String name, int size, String content) {
        Style style = FONTS.computeIfAbsent(name + "_" + size, key -> Style.EMPTY.withFont(
                new FontDescription.Resource(Identifier.fromNamespaceAndPath("minetuner", key))));
        return Component.literal(content).withStyle(style);
    }

    private static Component value(ModernLayout layout, String content) {
        return text("inter_semibold", layout.valuePx, content);
    }

    private static Component label(ModernLayout layout, String content) {
        return text("inter_regular", layout.labelPx, content);
    }

    /** Real pixels per GUI pixel. */
    private static int guiScale() {
        var window = Minecraft.getInstance().getWindow();
        return Math.max(1, Math.round(window.getWidth() / (float) Math.max(1, window.getGuiScaledWidth())));
    }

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
        float textScale = cfg.textScale <= 0f ? 1f : cfg.textScale;
        ModernLayout layout = ModernLayout.of(MineTunerConfig.getInstance().hudScale * textScale);
        long now = System.nanoTime();
        List<ModernLayout.Row> rows = new ArrayList<>(cache.rowKinds().size());
        int textIndex = 0;
        int graphIndex = 0;
        for (LineCache.RowKind kind : cache.rowKinds()) {
            if (kind == LineCache.RowKind.GRAPH) {
                MineTunerConfig.GraphStyle style = cache.graphEntries().get(graphIndex++).style();
                rows.add(ModernLayout.Row.graph(layout.px(style.width * 2f),
                        layout.px(style.height * 2f) + headerHeight(layout, style)));
                continue;
            }
            List<TemplateEngine.ColoredRun> runs = cache.runs().get(textIndex);
            boolean columns = isColumns(runs, cfg);
            int[] widths = new int[runs.size()];
            for (int i = 0; i < widths.length; i++) {
                TemplateEngine.ColoredRun run = runs.get(i);
                String shown = display(run, columns);
                widths[i] = font.width(run.value() ? value(layout, shown) : label(layout, shown));
                if (run.value()) {
                    widths[i] = HudMotion.reservedWidth(cache.listId(), textIndex, i, widths[i], now);
                }
            }
            rows.add(ModernLayout.Row.text(widths, columns));
            textIndex++;
        }
        return new Measured(layout, layout.place(rows));
    }

    @Override
    public int[] size(Font font, LineCache cache, MineTunerConfig.StatListConfig cfg) {
        ModernLayout.Card card = measure(font, cache, cfg).card();
        int scale = guiScale();
        return new int[]{(card.width() + scale - 1) / scale, (card.height() + scale - 1) / scale};
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, Font font, LineCache cache,
                     MineTunerConfig.StatListConfig cfg, int x, int y, boolean animate) {
        Measured measured = measure(font, cache, cfg);
        ModernLayout layout = measured.layout();
        ModernLayout.Card card = measured.card();
        // Without a card, a shadow keeps white text readable over snow and sky.
        boolean shadow = !cfg.showBackground || cfg.textShadow;

        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        float unit = 1f / guiScale(); // from here on, one unit is one screen pixel
        pose.scale(unit, unit);

        if (cfg.showBackground) {
            ShapeMesh panel = new ShapeMesh();
            panel.roundedRect(0, 0, card.width(), card.height(), layout.radius, ModernPalette.CARD_EDGE);
            panel.roundedRect(1, 1, card.width() - 2, card.height() - 2, layout.radius - 1, ModernPalette.CARD);
            ShapeElement.submit(graphics, panel);
        }

        long now = System.nanoTime();
        int textIndex = 0;
        int graphIndex = 0;
        for (int row = 0; row < cache.rowKinds().size(); row++) {
            int top = card.rowTop()[row];
            if (cache.rowKinds().get(row) == LineCache.RowKind.GRAPH) {
                drawGraph(graphics, font, layout, cache.graphEntries().get(graphIndex++),
                        layout.padding, top, card.contentWidth(), card.rowHeight()[row], shadow);
                continue;
            }
            List<TemplateEngine.ColoredRun> runs = cache.runs().get(textIndex);
            boolean columns = isColumns(runs, cfg);
            // Minecraft's text origin is 7 px above the baseline.
            int textY = layout.baseline(top, card.rowHeight()[row]) - 7;
            for (int i = 0; i < runs.size(); i++) {
                TemplateEngine.ColoredRun run = runs.get(i);
                Component shown = run.value()
                        ? value(layout, display(run, columns))
                        : label(layout, display(run, columns));
                int color = run.value() ? valueColor(cfg, cache, run, textIndex, i, animate, now)
                        : ModernPalette.LABEL;
                graphics.text(font, shown, card.runX()[row][i], textY, color, shadow);
            }
            textIndex++;
        }
        pose.popMatrix();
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

    private static int lineColor(LineCache.GraphEntry entry, GraphData data, int column, boolean worstIsMin) {
        MineTunerConfig.GraphStyle style = entry.style();
        return switch (style.colorMode) {
            case FIXED_ACCENT -> style.accentColor;
            case CURRENT_THRESHOLD -> ModernPalette.graph(entry.color());
            case PER_SEGMENT_THRESHOLD -> ModernPalette.graph(StatRegistry.get(entry.stat())
                    .colorFor(worstIsMin ? data.min[column] : data.max[column], entry.threshold()));
            case GRADIENT -> GraphRenderer.gradientColorForValue(
                    worstIsMin ? data.min[column] : data.max[column], data.scaleMin, data.scaleMax);
        };
    }

    /** Room above the plot for the current value and range, so text never covers the line. */
    private static int headerHeight(ModernLayout layout, MineTunerConfig.GraphStyle style) {
        return style.valueDisplay == MineTunerConfig.GraphValueDisplay.NONE ? 0 : layout.px(24);
    }

    private static void drawGraph(GuiGraphicsExtractor graphics, Font font, ModernLayout layout,
                                  LineCache.GraphEntry entry, int x, int y, int w, int h,
                                  boolean shadow) {
        MineTunerConfig.GraphStyle style = entry.style();
        ShapeMesh mesh = new ShapeMesh();
        int header = headerHeight(layout, style);
        int headerY = y;
        y += header;
        h -= header;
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
            boolean joined = false;
            for (int i = 0; i < columns; i++) {
                if (Float.isNaN(data.max[i])) {
                    joined = false;
                    continue;
                }
                float cx = plotX + (i + 0.5f) * step;
                float high = base - data.normalize(data.max[i]) * plotH;
                float low = base - data.normalize(data.min[i]) * plotH;
                int color = lineColor(entry, data, i, worstIsMin) | 0xFF000000;
                mesh.solid(plotX + i * step, high, plotX + (i + 1) * step, base,
                        ColorMath.withAlpha(color, 0x40), ColorMath.withAlpha(color, 0x05));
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
            if (style.showPeakMarkers) {
                float dot = width * 3f;
                marker(mesh, plotX + (data.peakMax + 0.5f) * step,
                        base - data.normalize(data.max[data.peakMax]) * plotH, dot, ModernPalette.VALUE);
                marker(mesh, plotX + (data.peakMin + 0.5f) * step,
                        base - data.normalize(data.min[data.peakMin]) * plotH, dot, ModernPalette.LABEL);
            }
        }
        ShapeElement.submit(graphics, mesh);

        if (header == 0) return;
        // Both texts share the current value's baseline.
        int textY = headerY + Math.round(layout.valuePx * 0.727f) - 7;
        int currentWidth = 0;
        if (!entry.label().isEmpty()) {
            Component current = value(layout, entry.label());
            currentWidth = font.width(current);
            graphics.text(font, current, x, textY, ModernPalette.VALUE, shadow);
        }
        if (style.valueDisplay == MineTunerConfig.GraphValueDisplay.MIN_CURRENT_MAX && data.peakMax >= 0) {
            var def = StatRegistry.get(entry.stat());
            Component range = label(layout, def.formatAxisValue(data.min[data.peakMin])
                    + " \u2013 " + def.formatAxisValue(data.max[data.peakMax]));
            int rangeWidth = font.width(range);
            if (currentWidth + layout.px(8) + rangeWidth <= w) {
                graphics.text(font, range, x + w - rangeWidth, textY, ModernPalette.LABEL, shadow);
            }
        }
    }

    private static void marker(ShapeMesh mesh, float cx, float cy, float size, int color) {
        mesh.roundedRect(cx - size / 2f, cy - size / 2f, size, size, size / 2f, color);
    }
}
