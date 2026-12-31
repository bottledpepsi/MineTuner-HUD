package bottled.minetuner.core;

/**
 * "FPS is low", without flicker: the frame rate has to stay under the limit for a moment to
 * count, and has to stay at or above it for a few seconds to stop counting.
 */
public final class FpsLatch {

    /** The game only recounts FPS once a second, so this is at least two bad readings. */
    public static final long DROP_MS = 1500;
    public static final long RECOVER_MS = 4000;

    private boolean low;
    private int limit;
    /** When the frame rate first disagreed with {@link #low}, or -1 while it agrees. */
    private long since = -1;

    public boolean update(int fps, int below, long nowMs) {
        if (below != limit) {
            limit = below;
            since = -1;
        }
        // No reading yet is not a slow one.
        if (fps <= 0 || (fps < below) == low) {
            since = -1;
        } else {
            if (since < 0) since = nowMs;
            if (nowMs - since >= (low ? RECOVER_MS : DROP_MS)) {
                low = !low;
                since = -1;
            }
        }
        return low;
    }
}
