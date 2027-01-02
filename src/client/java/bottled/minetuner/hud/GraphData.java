package bottled.minetuner.hud;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.config.MineTunerConfig;


/**
 * One graph's columns and scale for this frame, shared by both styles. A single reused
 * instance: read it before loading the next graph (render thread only).
 */
final class GraphData {

    /** Longest frame MineTuner records; a frame covers the time before its sample. */
    private static final long FRAME_GAP_NANOS = 10_000_000_000L;
    /** Longer than any sampling interval; a real hole in the data stays empty. */
    private static final long SAMPLE_GAP_NANOS = 1_500_000_000L;

    private static final GraphData INSTANCE = new GraphData();

    /** Min and max per column, {@code NaN} where there is no data. */
    float[] min = new float[0];
    float[] max = new float[0];
    /** Columns holding the lowest and highest visible value, or -1 with no data. */
    int peakMin;
    int peakMax;
    float scaleMin;
    float scaleMax;
    private float inverseRange;
    private float[] unsmoothed = new float[0];

    private GraphData() {
    }

    /** Smooths a row in place, through a copy that is kept from one frame to the next. */
    private void smooth(float[] row, int columns, int window) {
        if (columns < 2) return;
        if (unsmoothed.length < columns) unsmoothed = new float[columns];
        System.arraycopy(row, 0, unsmoothed, 0, columns);
        LineBuilder.smooth(unsmoothed, columns, window, row);
    }

    static GraphData load(LineCache.GraphEntry entry, int columns) {
        GraphData data = INSTANCE;
        data.fill(entry, columns);
        return data;
    }

    private void fill(LineCache.GraphEntry entry, int columns) {
        if (min.length < columns) {
            min = new float[columns];
            max = new float[columns];
        }
        MineTunerConfig.GraphStyle style = entry.style();
        boolean perFrame = entry.stat() == Stat.FRAMETIME;
        // Frames end the frametime graph at the newest frame, so its right edge never
        // blinks empty while the current frame is still unsampled.
        long now = perFrame ? entry.series().latestNanos() : System.nanoTime();
        entry.series().columns(now, style.window.nanos(), columns,
                perFrame ? FRAME_GAP_NANOS : SAMPLE_GAP_NANOS, perFrame, min, max);
        if (style.smoothing > 1) {
            smooth(min, columns, style.smoothing);
            smooth(max, columns, style.smoothing);
        }

        // The peaks are needed for markers, the range labels and auto-scaling. Otherwise any
        // column with data will do: peakMax >= 0 still says there is something to draw.
        boolean wanted = style.autoScale || style.showPeakMarkers
                || style.valueDisplay == MineTunerConfig.GraphValueDisplay.MIN_CURRENT_MAX;
        peakMin = -1;
        peakMax = -1;
        for (int i = 0; i < columns && (wanted || peakMax < 0); i++) {
            if (Float.isNaN(max[i])) continue;
            if (peakMin < 0 || min[i] < min[peakMin]) peakMin = i;
            if (peakMax < 0 || max[i] > max[peakMax]) peakMax = i;
        }

        scaleMin = style.fixedMin;
        scaleMax = style.fixedMax;
        if (style.autoScale && peakMax >= 0) {
            // 10% headroom so the line doesn't touch the plot edges.
            float low = min[peakMin], high = max[peakMax];
            float pad = high - low > 1e-4f ? (high - low) * 0.10f : 1f;
            scaleMin = low - pad;
            scaleMax = high + pad;
        }
        if (scaleMax - scaleMin < 1e-4f) scaleMax = scaleMin + 1f;
        inverseRange = 1f / (scaleMax - scaleMin);
    }

    /** 0 at the bottom of the scale, 1 at the top, clamped. */
    float normalize(float value) {
        return Math.max(0f, Math.min(1f, (value - scaleMin) * inverseRange));
    }
}
