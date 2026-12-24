package bottled.minetuner.hud;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.hud.LineCache.GraphEntry;
import bottled.minetuner.stat.StatRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Arrays;


final class GraphRenderer {

    /**
     * 4-stop gradient blue→green→yellow→red. Hoisted to a constant — it used to be
     * reallocated once per pixel column per frame in GRADIENT color mode, the
     * single worst allocation site in the HUD render path.
     */
    private static final int[][] GRADIENT_STOPS = {
            {0x40, 0x80, 0xFF}, {0x55, 0xFF, 0x55}, {0xFF, 0xFF, 0x55}, {0xFF, 0x55, 0x55}};
    /**
     * Horizontal gridline positions (fractions of the plot height).
     */
    private static final float[] GRIDLINES = {0.25f, 0.5f, 0.75f};
    /** Longest frame MineTuner records; a frame covers the time before its sample. */
    private static final long FRAME_GAP_NANOS = 10_000_000_000L;
    /** Longer than any sampling interval; a real hole in the data stays empty. */
    private static final long SAMPLE_GAP_NANOS = 1_500_000_000L;

    // Scratch columns, grown as needed and reused across graphs (render thread only).
    private static float[] colMin = new float[0];
    private static float[] colMax = new float[0];
    private static int[] yTop = new int[0];
    private static int[] yBottom = new int[0];
    private static int[] colColor = new int[0];

    private GraphRenderer() {
    }

    static void drawGraph(GuiGraphicsExtractor graphics, net.minecraft.client.gui.Font font,
                          GraphEntry entry, int x, int y, int w, int h) {
        MineTunerConfig.GraphStyle style = entry.style();

        // Separate from the list's own showBackground, so the graph still
        // reads as its own widget even when the list background is off.
        if (style.showPanelBackground) {
            graphics.fill(x, y, x + w, y + h, 0x30FFFFFF);
            graphics.outline(x, y, w, h, 0x60FFFFFF);
        } else {
            // Still frame the plot area, or the gridlines/plot would float with no border.
            graphics.outline(x, y, w, h, 0x40FFFFFF);
        }

        int plotW = w - 2;   // inset 1px on each side to stay inside the border.
        int plotH = h - 2;
        int plotX = x + 1;
        int plotY = y + 1;
        if (plotW <= 0 || plotH <= 0) return;

        if (style.showGridlines && plotH >= 12) {
            for (float frac : GRIDLINES) {
                int gy = plotY + Math.round(plotH * (1f - frac));
                for (int dx = 0; dx < plotW; dx += 3) {
                    graphics.fill(plotX + dx, gy, plotX + Math.min(dx + 1, plotW), gy + 1, 0x25FFFFFF);
                }
            }
        }

        loadColumns(entry, plotW);
        int peakMin = -1, peakMax = -1;
        for (int i = 0; i < plotW; i++) {
            if (Float.isNaN(colMax[i])) continue;
            if (peakMin < 0 || colMin[i] < colMin[peakMin]) peakMin = i;
            if (peakMax < 0 || colMax[i] > colMax[peakMax]) peakMax = i;
        }

        if (peakMax >= 0) {
            float low = colMin[peakMin], high = colMax[peakMax];
            float scaleMin = style.fixedMin, scaleMax = style.fixedMax;
            if (style.autoScale) {
                // 10% headroom so the line doesn't touch the plot edges.
                float pad = high - low > 1e-4f ? (high - low) * 0.10f : 1f;
                scaleMin = low - pad;
                scaleMax = high + pad;
            }
            if (scaleMax - scaleMin < 1e-4f) scaleMax = scaleMin + 1f;
            drawPlot(graphics, entry, plotX, plotY, plotW, plotH, scaleMin, scaleMax);

            if (style.showPeakMarkers && plotW >= 10) {
                drawPeakMarker(graphics, plotX + peakMax, yTop[peakMax], plotX, plotY, plotW, plotH, 0xFFFFFFFF);
                drawPeakMarker(graphics, plotX + peakMin, yBottom[peakMin], plotX, plotY, plotW, plotH, 0xFFAAAAAA);
            }
        }

        String label = entry.label();
        if (style.valueDisplay != MineTunerConfig.GraphValueDisplay.NONE && !label.isEmpty()) {
            int labelW = font.width(label);
            graphics.fill(x + 1, y + 1, x + 1 + labelW + 2, y + 1 + font.lineHeight, 0x80000000);
            graphics.text(font, label, x + 2, y + 1, entry.color(), false);
        }
        if (style.valueDisplay == MineTunerConfig.GraphValueDisplay.MIN_CURRENT_MAX && peakMax >= 0) {
            var def = StatRegistry.get(entry.stat());
            String minLabel = def.formatAxisValue(colMin[peakMin]);
            String maxLabel = def.formatAxisValue(colMax[peakMax]);
            int axisY = y + h - font.lineHeight;
            graphics.text(font, minLabel, x + 2, axisY, 0xB0CCCCCC, false);
            graphics.text(font, maxLabel, x + w - font.width(maxLabel) - 2, axisY, 0xB0CCCCCC, false);
        }
    }

    /** Fills the scratch arrays with one min and max per pixel column of the graph window. */
    private static void loadColumns(GraphEntry entry, int plotW) {
        if (colMin.length < plotW) {
            colMin = new float[plotW];
            colMax = new float[plotW];
            yTop = new int[plotW];
            yBottom = new int[plotW];
            colColor = new int[plotW];
        }
        boolean perFrame = entry.stat() == MineTunerConfig.Stat.FRAMETIME;
        // Frames end the frametime graph at the newest frame, so its right edge never blinks
        // empty while the current frame is still unsampled.
        long now = perFrame ? entry.series().latestNanos() : System.nanoTime();
        entry.series().columns(now, entry.style().window.nanos(), plotW,
                perFrame ? FRAME_GAP_NANOS : SAMPLE_GAP_NANOS, perFrame, colMin, colMax);
        int smoothing = entry.style().smoothing;
        if (smoothing > 1) {
            float[] min = LineBuilder.applySmoothing(Arrays.copyOf(colMin, plotW), smoothing);
            float[] max = LineBuilder.applySmoothing(Arrays.copyOf(colMax, plotW), smoothing);
            System.arraycopy(min, 0, colMin, 0, plotW);
            System.arraycopy(max, 0, colMax, 0, plotW);
        }
    }

    private static void drawPlot(GuiGraphicsExtractor graphics, GraphEntry entry,
                                 int plotX, int plotY, int plotW, int plotH,
                                 float scaleMin, float scaleMax) {
        MineTunerConfig.GraphStyle style = entry.style();
        // Per-segment and gradient colouring follow each column's worst value.
        // (MSPT has no threshold of its own and keeps the default direction, so check both.)
        var def = StatRegistry.get(entry.stat());
        boolean higherIsBetter = def.supportsThreshold() && def.higherIsBetter();
        float range = scaleMax - scaleMin;
        int baseY = plotY + plotH; // exclusive bottom, shared by every column.

        for (int col = 0; col < plotW; col++) {
            if (Float.isNaN(colMax[col])) {
                yTop[col] = -1;
                continue;
            }
            yTop[col] = toY(colMax[col], scaleMin, range, baseY, plotH);
            yBottom[col] = toY(colMin[col], scaleMin, range, baseY, plotH);
            colColor[col] = colorFor(entry, style, higherIsBetter ? colMin[col] : colMax[col],
                    scaleMin, scaleMax);
        }

        // Adjacent columns with the same top and colour share one fill() call.
        for (int start = 0; start < plotW; ) {
            int end = start + 1;
            if (yTop[start] >= 0) {
                while (end < plotW && yTop[end] == yTop[start] && colColor[end] == colColor[start]) end++;
                int topY = yTop[start];
                int split = topY + Math.max(1, (baseY - topY) / 2);
                graphics.fill(plotX + start, topY, plotX + end, Math.min(split, baseY),
                        ColorMath.withAlpha(colColor[start], 0xC8));
                if (split < baseY) {
                    graphics.fill(plotX + start, split, plotX + end, baseY,
                            ColorMath.withAlpha(colColor[start], 0x60));
                }
            }
            start = end;
        }

        // The line: each column spans its min..max, stretched to meet the previous column.
        // Identical neighbouring spans share one fill() call.
        int runStart = 0, runFrom = 0, runTo = 0, runColor = 0;
        boolean open = false;
        for (int col = 0; col <= plotW; col++) {
            boolean has = col < plotW && yTop[col] >= 0;
            int from = 0, to = 0, color = 0;
            if (has) {
                from = yTop[col];
                to = yBottom[col] + 1;
                if (col > 0 && yTop[col - 1] >= 0) {
                    if (from > yBottom[col - 1] + 1) from = yBottom[col - 1] + 1;
                    if (to < yTop[col - 1]) to = yTop[col - 1];
                }
                color = ColorMath.withAlpha(ColorMath.brighten(colColor[col]), 0xFF);
                if (open && from == runFrom && to == runTo && color == runColor) continue;
            }
            if (open) graphics.fill(plotX + runStart, runFrom, plotX + col, runTo, runColor);
            open = has;
            runStart = col;
            runFrom = from;
            runTo = to;
            runColor = color;
        }
    }

    private static int toY(float value, float scaleMin, float range, int baseY, int plotH) {
        float norm = Math.max(0f, Math.min(1f, (value - scaleMin) / range));
        return baseY - Math.max(1, Math.round(norm * (plotH - 1)));
    }

    /** A 3x3 dot centred on the line, kept inside the plot. */
    private static void drawPeakMarker(GuiGraphicsExtractor graphics, int cx, int cy,
                                       int plotX, int plotY, int plotW, int plotH, int color) {
        graphics.fill(Math.max(plotX, cx - 1), Math.max(plotY, cy - 1),
                Math.min(plotX + plotW, cx + 2), Math.min(plotY + plotH, cy + 2), color);
    }

    private static int colorFor(GraphEntry entry, MineTunerConfig.GraphStyle style, float value,
                                float scaleMin, float scaleMax) {
        return switch (style.colorMode) {
            case CURRENT_THRESHOLD -> entry.color();
            case FIXED_ACCENT -> style.accentColor;
            case PER_SEGMENT_THRESHOLD -> StatRegistry.get(entry.stat()).colorFor(value, entry.threshold());
            case GRADIENT -> gradientColorForValue(value, scaleMin, scaleMax);
        };
    }

    private static int gradientColorForValue(float value, float scaleMin, float scaleMax) {
        float range = scaleMax - scaleMin;
        float t = range > 1e-4f ? (value - scaleMin) / range : 0.5f;
        t = Math.max(0f, Math.min(1f, t));
        int[][] stops = GRADIENT_STOPS;
        float scaled = t * (stops.length - 1);
        int idx = Math.min(stops.length - 2, (int) scaled);
        float localT = scaled - idx;
        int r = Math.round(stops[idx][0] + (stops[idx + 1][0] - stops[idx][0]) * localT);
        int g = Math.round(stops[idx][1] + (stops[idx + 1][1] - stops[idx][1]) * localT);
        int b = Math.round(stops[idx][2] + (stops[idx + 1][2] - stops[idx][2]) * localT);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
