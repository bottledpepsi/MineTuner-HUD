package bottled.minetuner.core;

/**
 * Decides when a reading is worth a warning: it has to stay at or above the limit for a
 * while, and after a warning it has to stay well below it before there can be another.
 */
public final class AlertLatch {

    public static final long CLEAR_MS = 5_000;

    private final long persistMs;
    private final double margin;
    private boolean fired;
    /** Since when the reading has pointed towards changing state, or -1. */
    private long since = -1;

    /** {@code margin} is how far under the limit counts as cleared. */
    public AlertLatch(long persistMs, double margin) {
        this.persistMs = persistMs;
        this.margin = margin;
    }

    /** True at the moment a warning is due. A NaN reading means there is none. */
    public boolean update(double value, double limit, long nowMs) {
        boolean towards = fired ? value < limit - margin : value >= limit;
        if (!towards) { // NaN lands here: no reading proves nothing either way
            since = -1;
            return false;
        }
        if (since < 0) since = nowMs;
        if (nowMs - since < (fired ? CLEAR_MS : persistMs)) return false;
        fired = !fired;
        since = -1;
        return fired;
    }

    public void reset() {
        fired = false;
        since = -1;
    }
}
