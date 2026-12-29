package bottled.minetuner.core;

/** The frametimes of the last stretch of time and their sum, held in primitive ring buffers. */
public final class FrameWindow {

    private final long spanNanos;
    private long[] times = new long[256];
    private float[] frames = new float[256];
    private int oldest;
    private int size;
    private float sum;
    private int removals;

    public FrameWindow(long spanNanos) {
        this.spanNanos = spanNanos;
    }

    public void add(long nanos, float frameMs) {
        if (size == times.length) grow();
        int next = (oldest + size) & (times.length - 1);
        times[next] = nanos;
        frames[next] = frameMs;
        size++;
        sum += frameMs;
        while (size > 0 && times[oldest] < nanos - spanNanos) {
            sum -= frames[oldest];
            oldest = (oldest + 1) & (times.length - 1);
            size--;
            removals++;
        }
        // Adding and subtracting floats drifts, so the sum is remade once in a while.
        if (removals >= times.length) {
            sum = 0f;
            for (int i = 0; i < size; i++) sum += frames[(oldest + i) & (times.length - 1)];
            removals = 0;
        }
    }

    private void grow() {
        long[] moreTimes = new long[times.length * 2];
        float[] moreFrames = new float[times.length * 2];
        for (int i = 0; i < size; i++) {
            int from = (oldest + i) & (times.length - 1);
            moreTimes[i] = times[from];
            moreFrames[i] = frames[from];
        }
        times = moreTimes;
        frames = moreFrames;
        oldest = 0;
    }

    public int size() {
        return size;
    }

    public float sum() {
        return sum;
    }

    public void clear() {
        oldest = 0;
        size = 0;
        sum = 0f;
        removals = 0;
    }
}
