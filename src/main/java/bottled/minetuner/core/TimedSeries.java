package bottled.minetuner.core;

/**
 * Time-stamped history for one graphed stat. Samples that fall in the same 10 ms slot are
 * merged into that slot's min and max, so memory is bounded whatever the frame rate is and
 * no spike is lost. Holds a little over 60 s. Not thread-safe (render/tick thread only).
 */
public final class TimedSeries {

    public static final long SLOT_NANOS = 10_000_000L;
    public TimedSeries() {
        this(DEFAULT_CAPACITY);
    }

    public TimedSeries(int capacity) {
        if (capacity <= 0) throw new IllegalArgumentException("capacity must be > 0");
        this.capacity = capacity;
        slot = new long[capacity];
        lo = new float[capacity];
        hi = new float[capacity];
    }

    /** Enough slots for the longest window when a value arrives every frame. */
    private static final int DEFAULT_CAPACITY = 6_200;

    private final int capacity;
    private final long[] slot;
    private final float[] lo;
    private final float[] hi;
    private int count;
    private int head; // next write index
    private long version;
    private float latest;

    public void push(float value) {
        push(value, System.nanoTime());
    }

    public void push(float value, long nanos) {
        long s = Math.floorDiv(nanos, SLOT_NANOS);
        int last = index(count - 1);
        if (count > 0 && slot[last] == s) {
            lo[last] = Math.min(lo[last], value);
            hi[last] = Math.max(hi[last], value);
        } else {
            slot[head] = s;
            lo[head] = value;
            hi[head] = value;
            head = (head + 1) % capacity;
            if (count < capacity) count++;
        }
        latest = value;
        version++;
    }

    /** Ring index of the i-th entry, 0 being the oldest. */
    private int index(int i) {
        return Math.floorMod(head - count + i, capacity);
    }

    public void clear() {
        count = 0;
        head = 0;
        version++;
    }

    public int size() {
        return count;
    }

    public long version() {
        return version;
    }

    public float latest() {
        return count == 0 ? 0f : latest;
    }

    /** Time of the newest sample, to slot precision; 0 when empty. */
    public long latestNanos() {
        return count == 0 ? 0L : slot[index(count - 1)] * SLOT_NANOS;
    }

    /** Per-slot maxima, oldest to newest. */
    public float[] snapshot() {
        float[] out = new float[count];
        for (int i = 0; i < count; i++) out[i] = hi[index(i)];
        return out;
    }

    /**
     * The column {@link #columns} would put {@code time} in, or -1 if it has scrolled off.
     */
    public static int columnOf(long time, long now, long windowNanos, int n) {
        long colNanos = Math.max(1L, windowNanos / Math.max(1, n));
        long col = Math.floorDiv(time, colNanos) - (Math.floorDiv(now, colNanos) - n + 1);
        return col < 0 ? -1 : (int) Math.min(n - 1L, col);
    }

    /**
     * Splits the window ending at {@code now} into {@code n} columns and writes each
     * column's min and max ({@code NaN} where there is no data). Column edges are fixed in
     * absolute time, so a sample never moves between columns as the graph scrolls.
     *
     * @param maxGapNanos  empty columns between two samples are filled only if the samples
     *                     are at most this far apart
     * @param fillBackward true when a sample describes the time <i>before</i> it (a frame's
     *                     duration), false when it holds until the next sample (a gauge)
     */
    public void columns(long now, long windowNanos, int n, long maxGapNanos, boolean fillBackward,
                        float[] outMin, float[] outMax) {
        java.util.Arrays.fill(outMin, 0, n, Float.NaN);
        java.util.Arrays.fill(outMax, 0, n, Float.NaN);
        if (n <= 0 || count == 0) return;

        long colNanos = Math.max(1L, windowNanos / n);
        long firstCol = Math.floorDiv(now, colNanos) - n + 1;

        // Newest to oldest, stopping at the first sample left of the window.
        long nextTime = 0L;
        int nextCol = 0;
        float nextMin = 0f, nextMax = 0f;
        // Divide only when a sample leaves the current column, not once per sample.
        long colStart = Long.MAX_VALUE;
        int col = n - 1;
        int k = index(count - 1);
        for (int i = count - 1; i >= 0; i--, k = k == 0 ? capacity - 1 : k - 1) {
            long time = slot[k] * SLOT_NANOS;
            if (time < colStart) {
                long absolute = Math.floorDiv(time, colNanos);
                colStart = absolute * colNanos;
                col = (int) Math.max(-1L, Math.min(n - 1L, absolute - firstCol));
            }

            if (i == count - 1) {
                // A gauge holds its last reading up to "now".
                if (!fillBackward && col >= 0 && now - time <= maxGapNanos) {
                    fill(outMin, outMax, col + 1, n, lo[k], hi[k]);
                }
            } else if (nextTime - time <= maxGapNanos) {
                fill(outMin, outMax, col + 1, nextCol,
                        fillBackward ? nextMin : lo[k], fillBackward ? nextMax : hi[k]);
            }
            if (col < 0) break;

            outMin[col] = Float.isNaN(outMin[col]) ? lo[k] : Math.min(outMin[col], lo[k]);
            outMax[col] = Float.isNaN(outMax[col]) ? hi[k] : Math.max(outMax[col], hi[k]);
            nextTime = time;
            nextCol = col;
            nextMin = lo[k];
            nextMax = hi[k];
        }
    }

    private static void fill(float[] outMin, float[] outMax, int from, int to, float min, float max) {
        for (int c = Math.max(0, from); c < to; c++) {
            outMin[c] = min;
            outMax[c] = max;
        }
    }
}
