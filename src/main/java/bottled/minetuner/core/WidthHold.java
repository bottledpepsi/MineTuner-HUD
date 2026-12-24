package bottled.minetuner.core;

/**
 * Keeps a value's slot as wide as its widest recent text, so panels don't resize as digits
 * change. Grows at once; shrinks only after the text has stayed narrower for a while.
 */
public final class WidthHold {

    public static final long HOLD_NANOS = 30_000_000_000L;

    private int held;
    private int recent;
    private long since;

    public int apply(int width, long now) {
        if (width >= held) {
            held = width;
            since = now;
            recent = 0;
        } else {
            recent = Math.max(recent, width);
            if (now - since > HOLD_NANOS) {
                held = recent;
                since = now;
                recent = 0;
            }
        }
        return held;
    }
}
