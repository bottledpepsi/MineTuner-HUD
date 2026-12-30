package bottled.minetuner.core;

import java.util.Arrays;
import java.util.List;

/**
 * Estimates a run's frametimes under a {@link Scenario}. In each second a frame is as long as its busier side,
 * so scaling both sides by their factors moves the bottleneck when one overtakes the other.
 *
 * <p>The coefficients are guesses until checked against real before and after recordings.
 */
public final class Projector {

    /** GPU time grows as (pixels ratio) to this power; the range runs from 2/3 to 4/3 of it. */
    static final double PIXEL_EXPONENT = 0.75;
    /** Every factor is raised to these powers: the middle estimate and the two ends of the range. */
    private static final double[] SPREAD = {1, 4.0 / 3, 2.0 / 3};

    public enum Quality {GOOD, FAIR, ROUGH, NONE}

    /** What held a frame back. {@code OTHER} is neither side being busy enough to be it. */
    public enum Side {CPU, GPU, BOTH, LIMIT, CHUNKS, OTHER, UNKNOWN}

    /** The most common {@link Side} of a run, and the percentage of its time it covers. */
    public record Bottleneck(Side side, int percent) {
    }

    /** The median, 95th and 99th percentile and longest frametime, in ms. {@code NaN} with no frames. */
    public static float[] percentiles(float[] frames) {
        float[] sorted = frames.clone();
        Arrays.sort(sorted);
        float[] out = new float[4];
        double[] at = {0.5, 0.95, 0.99, 1};
        for (int i = 0; i < out.length; i++) {
            // Nearest rank.
            out[i] = sorted.length == 0 ? Float.NaN : sorted[(int) Math.ceil(at[i] * sorted.length) - 1];
        }
        return out;
    }

    public record Stats(float avgFps, float low1, float low01, int stutters) {
        public static Stats of(float[] frames) {
            var lows = PercentileLowFps.computeLows(frames, 200, 2000);
            StutterDetector detector = new StutterDetector();
            int stutters = 0;
            for (float ms : frames) if (detector.isHitch(ms)) stutters++;
            return new Stats(FpsMath.averageFps(frames), lows.low1Pct(), lows.low01Pct(), stutters);
        }
    }

    /**
     * {@code reason} names the weakest input, or is empty. {@code slow} and {@code fast} bound the range.
     * {@code load} and {@code estimatedLoad} are the render thread's busy share (0 to 1) in each frame,
     * recorded and estimated. {@code NaN} where unknown.
     */
    public record Result(float[] frames, Stats mid, Stats slow, Stats fast, Quality quality, String reason,
                         float[] load, float[] estimatedLoad, Bottleneck now, Bottleneck then) {
    }

    private Projector() {
    }

    public static Result project(float[] frames, RunContext context, Scenario s) {
        RunContext.Meta meta = context.meta();
        List<RunContext.Second> seconds = context.seconds();
        double originalPeriod = meta != null && meta.fpsCap() > 0 ? 1000.0 / meta.fpsCap() : 0;
        double newPeriod = s.fpsCap() == 0 ? originalPeriod : s.fpsCap() < 0 ? 0 : 1000.0 / s.fpsCap();
        Tweaks t = s.tweaks();
        // VSync with no limit set holds frames at the display's rate, which the typical frame shows.
        if (t.vsync() == -1 && meta != null && meta.vsync() && originalPeriod == 0) originalPeriod = median(frames);
        if (t.vsync() > 0) newPeriod = Math.max(newPeriod, 1000.0 / t.vsync());
        boolean limitChanged = s.fpsCap() != 0 || t.vsync() != 0;
        double drawn = t.renderScale() > 0 ? Math.pow(t.renderScale() / 100.0, 2) : 1;

        double cpu = s.cpuSpeed() > 0 ? 1 / s.cpuSpeed() : 1;
        double gpu = s.gpuSpeed() > 0 ? 1 / s.gpuSpeed() : 1;
        boolean otherGpu = false;
        for (Scenario.Measured m : s.measured()) {
            if (meta == null || !m.gpuName().equals(meta.gpu())) {
                otherGpu = true;
                continue;
            }
            cpu *= m.cpu();
            gpu *= m.gpu();
        }

        float[][] out = new float[SPREAD.length][frames.length];
        float[] load = new float[frames.length], estimatedLoad = new float[frames.length];
        double total = 0, missing = 0, capped = 0, time = 0;
        double[] now = new double[Side.values().length], then = new double[Side.values().length];
        float typical = median(frames);
        int j = 0;
        for (int i = 0; i < frames.length; i++) {
            float ms = frames[i];
            total += ms;
            time += ms;
            while (j < seconds.size() - 1 && time > seconds.get(j).atMs() + 0.5) j++;
            RunContext.Second second = seconds.isEmpty() ? null : seconds.get(j);
            double pixels = second != null && s.width() > 0 && second.width() > 0 && second.height() > 0
                    ? (double) s.width() * s.height() / ((double) second.width() * second.height()) : 1;
            double[] tweak = second == null ? new double[]{1, 1} : t.factors(second);
            double kc = cpu * tweak[0];
            double kg = gpu * tweak[1] * Math.pow(pixels * drawn, PIXEL_EXPONENT);
            boolean loading = second != null && second.extra().chunksLoaded() >= 32;
            // Spikes while chunks arrive are taken to grow with the area of the view.
            double area = loading && ms > 2 * typical && t.renderDist() > 0 && second.renderDist() > 0
                    ? Math.pow((double) t.renderDist() / second.renderDist(), 2) : 1;
            boolean scaled = Math.abs(kc - 1) > 1e-6 || Math.abs(kg - 1) > 1e-6
                    || (s.width() > 0 || t.assumed()) && (second == null || second.width() <= 0);
            boolean held = originalPeriod > 0 && ms <= originalPeriod * 1.05;
            if (held) capped += ms;
            boolean uncapped = held && limitChanged;
            float c = second == null ? Float.NaN : second.thread();
            float g = second == null ? Float.NaN : second.gpu();
            boolean known = Math.max(c, g) > 0; // false if either is NaN
            if ((scaled || uncapped) && !known) missing += ms;

            for (int v = 0; v < SPREAD.length; v++) {
                double value = ms;
                if ((scaled || uncapped) && known) {
                    double work = Math.max(c * Math.pow(kc, SPREAD[v]), g * Math.pow(kg, SPREAD[v]));
                    // A frame held at the limit had slack, so its work is measured against the whole frame.
                    value = held ? ms * work : ms * work / Math.max(c, g);
                }
                if (area != 1) value *= (typical + (ms - typical) * Math.pow(area, SPREAD[v])) / ms;
                if (newPeriod > 0 && (limitChanged || value != ms)) value = Math.max(value, newPeriod);
                out[v][i] = (float) value;
            }
            load[i] = c;
            // The same work, scaled, over the new frame length.
            estimatedLoad[i] = (float) Math.min(1, c * kc * ms / out[0][i]);
            // A second in which many chunks arrived is named for that, whichever side did the work.
            now[(loading && !held ? Side.CHUNKS : side(c, g, held)).ordinal()] += ms;
            boolean limited = newPeriod > 0 && out[0][i] <= newPeriod * 1.05;
            then[(loading && !limited ? Side.CHUNKS
                    : side(estimatedLoad[i], g * kg * ms / out[0][i], limited)).ordinal()] += out[0][i];
        }

        boolean moreHeap = meta != null && s.heapMb() > meta.heapMaxMb();
        // More system memory only helps a machine that was short of it.
        boolean moreRam = meta != null && t.systemRamGb() > 0 && meta.systemRamMb() > 0
                && meta.systemRamMb() < 15_000 && t.systemRamGb() * 1024 > meta.systemRamMb();
        if (moreHeap || moreRam) for (float[] series : out) removePauses(series, frames, seconds);

        float[] slow = new float[frames.length], fast = new float[frames.length];
        for (int i = 0; i < frames.length; i++) {
            slow[i] = Math.max(out[0][i], Math.max(out[1][i], out[2][i]));
            fast[i] = Math.min(out[0][i], Math.min(out[1][i], out[2][i]));
        }

        boolean hardware = s.gpuSpeed() > 0 || s.cpuSpeed() > 0;
        boolean loadChange = hardware || s.width() > 0 || t.renderScale() > 0 || t.assumed() || !s.measured().isEmpty();
        Quality quality = Quality.GOOD;
        String reason = "";
        if (otherGpu) {
            quality = Quality.NONE;
            reason = "other_gpu";
        } else if (s.heapMb() > 0 && (meta == null || s.heapMb() < meta.heapMaxMb())) {
            quality = Quality.NONE;
            reason = "heap";
        } else if (total > 0 && missing > total / 2) {
            quality = Quality.NONE;
            reason = "no_signals";
        } else if (t.assumed()) {
            quality = Quality.ROUGH;
            reason = "assumed";
        } else if (t.systemRamGb() > 0 && !moreRam) {
            quality = Quality.ROUGH;
            reason = "ram_enough";
        } else if (hardware) {
            quality = Quality.ROUGH;
            reason = "manual";
        } else if (loadChange && (meta != null && meta.vsync() || capped > total / 2)) {
            quality = Quality.ROUGH;
            reason = "capped";
        } else if (!s.equals(Scenario.NONE) && frames.length < 2000) {
            quality = Quality.ROUGH;
            reason = "short";
        } else if (s.width() > 0 || t.renderScale() > 0 || moreHeap || moreRam || missing > 0) {
            quality = Quality.FAIR;
            reason = s.width() > 0 || t.renderScale() > 0 ? "resolution" : moreHeap || moreRam ? "pauses" : "partial";
        } else if (!s.equals(Scenario.NONE) && total < 60_000) {
            quality = Quality.FAIR;
            reason = "short";
        }
        return new Result(out[0], Stats.of(out[0]), Stats.of(slow), Stats.of(fast), quality, reason,
                load, estimatedLoad, most(now), most(then));
    }

    private static float median(float[] frames) {
        if (frames.length == 0) return 0;
        float[] sorted = frames.clone();
        Arrays.sort(sorted);
        return sorted[sorted.length / 2];
    }

    private static Side side(double cpu, double gpu, boolean limited) {
        if (limited) return Side.LIMIT;
        if (Double.isNaN(cpu) || Double.isNaN(gpu)) return Side.UNKNOWN;
        if (Math.max(cpu, gpu) < 0.6) return Side.OTHER;
        // The same margin as the colored band under the What-If graph.
        return gpu - cpu >= 0.15 ? Side.GPU : cpu - gpu >= 0.15 ? Side.CPU : Side.BOTH;
    }

    private static Bottleneck most(double[] time) {
        int best = Side.UNKNOWN.ordinal();
        for (int i = 0; i < time.length; i++) if (time[i] > time[best]) best = i;
        double total = Arrays.stream(time).sum();
        return new Bottleneck(Side.values()[best], total > 0 ? (int) Math.round(100 * time[best] / total) : 0);
    }

    /**
     * Takes the collection pause off the worst stutter of each second that had one. An upper bound: a pause in
     * the same second does not prove it caused the stutter.
     */
    private static void removePauses(float[] series, float[] original, List<RunContext.Second> seconds) {
        if (series.length == 0) return;
        float[] sorted = original.clone();
        Arrays.sort(sorted);
        float typical = sorted[sorted.length / 2];
        StutterDetector detector = new StutterDetector();
        double time = 0;
        int j = 0, worst = -1;
        for (int i = 0; i <= original.length; i++) {
            boolean end = i == original.length;
            if (!end) time += original[i];
            while (j < seconds.size() && (end || time > seconds.get(j).atMs() + 0.5)) {
                if (worst >= 0 && seconds.get(j).gcPauseMs() > 0) {
                    series[worst] = Math.min(series[worst],
                            Math.max(typical, series[worst] - seconds.get(j).gcPauseMs()));
                }
                worst = -1;
                j++;
            }
            if (!end && detector.isHitch(original[i]) && (worst < 0 || original[i] > original[worst])) worst = i;
        }
    }
}
