package bottled.minetuner.core;

/**
 * A short pulse when a value moves into a different threshold band. Ordinary changes within
 * a band do nothing, and a value flapping on a cutoff pulses at most once per cooldown.
 */
public final class CrossingPulse {

    public static final long PULSE_NANOS = 400_000_000L;
    public static final long COOLDOWN_NANOS = 2_000_000_000L;

    private boolean initialized;
    private boolean pulsed;
    private int band;
    private long startedAt;

    /** Returns the pulse strength, 1 at the crossing and easing to 0. */
    public float update(int newBand, long now) {
        if (!initialized) {
            initialized = true;
            band = newBand;
            return 0f;
        }
        if (newBand != band) {
            band = newBand;
            if (!pulsed || now - startedAt >= COOLDOWN_NANOS) {
                pulsed = true;
                startedAt = now;
            }
        }
        if (!pulsed) return 0f;
        float left = 1f - Math.min(1f, (now - startedAt) / (float) PULSE_NANOS);
        return left * left;
    }
}
