package bottled.minetuner.core;

/** How visible something is while it fades in or out, from 0 to 1. */
public final class Fade {

    /** A full fade, from hidden to shown or back. */
    public static final long DURATION_MS = 180;

    private float value;
    private long updatedAt;
    private boolean started;

    /**
     * Moves towards shown or hidden. The first call starts there, so nothing fades in just
     * because it was never seen before. {@code instant} skips the motion.
     */
    public float step(boolean shown, long nowMs, boolean instant) {
        float target = shown ? 1f : 0f;
        if (!started || instant) {
            value = target;
        } else {
            float moved = Math.max(0, nowMs - updatedAt) / (float) DURATION_MS;
            value = shown ? Math.min(target, value + moved) : Math.max(target, value - moved);
        }
        started = true;
        updatedAt = nowMs;
        return value;
    }

    /** The ARGB color with its alpha multiplied by {@code alpha}. */
    public static int apply(int argb, float alpha) {
        if (alpha >= 1f) return argb;
        int a = Math.round((argb >>> 24) * Math.max(0f, alpha));
        return (argb & 0x00FFFFFF) | a << 24;
    }
}
