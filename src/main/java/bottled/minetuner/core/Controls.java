package bottled.minetuner.core;

/** The math behind the menu controls. */
public final class Controls {

    public static final long SPRING_NANOS = 200_000_000L;

    private Controls() {
    }

    /** Critically damped spring: 0 at the start, settling on 1 after {@link #SPRING_NANOS}. */
    public static float spring(long elapsedNanos) {
        double t = Math.max(0.0, Math.min(1.0, elapsedNanos / (double) SPRING_NANOS));
        double k = 8.0;
        double end = 1 - (1 + k) * Math.exp(-k);
        return (float) ((1 - (1 + k * t) * Math.exp(-k * t)) / end);
    }

    /**
     * The part of {@code start .. start + length} inside {@code 0 .. limit}, as
     * {start, length}. The renderer crashes on a scissor that leaves the screen.
     */
    public static int[] onScreen(int start, int length, int limit) {
        int from = Math.max(0, Math.min(start, limit));
        int to = Math.max(from, Math.min(start + length, limit));
        return new int[]{from, to - from};
    }

    /** The slider value under {@code mouseX}, on a step from {@code min}. */
    public static float sliderValue(int mouseX, int x, int w, float min, float max, float step) {
        float fraction = Math.max(0f, Math.min(1f, (mouseX - x) / (float) Math.max(1, w)));
        float value = min + Math.round(fraction * (max - min) / step) * step;
        return Math.max(min, Math.min(max, value));
    }

    /** Which of {@code count} equal segments is under {@code mouseX}. */
    public static int segmentAt(int mouseX, int x, int w, int count) {
        return Math.max(0, Math.min(count - 1, (mouseX - x) * count / Math.max(1, w)));
    }
}
