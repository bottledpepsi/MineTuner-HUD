package bottled.minetuner.core;

/**
 * Flags frames far slower than what has been typical lately. Typical is a running average
 * that adapts, so a lasting drop in frame rate stops counting as stutter after a moment.
 */
public final class StutterDetector {

    public static final float FLOOR_MS = 50f;
    public static final float FACTOR = 2.5f;
    public static final int WARMUP_FRAMES = 120;

    private float typical;
    private int frames;

    public boolean isHitch(float frameMs) {
        boolean hitch = frames >= WARMUP_FRAMES && frameMs >= FLOOR_MS && frameMs >= typical * FACTOR;
        // Outliers are clipped so one long frame barely moves the average.
        typical = frames == 0 ? frameMs : typical + (Math.min(frameMs, typical * FACTOR) - typical) * 0.02f;
        frames++;
        return hitch;
    }

    public void reset() {
        frames = 0;
        typical = 0f;
    }
}
