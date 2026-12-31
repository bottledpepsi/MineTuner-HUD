package bottled.minetuner.core;

/** The time limit of a timed benchmark. */
public final class BenchmarkTimer {

    /** The longest run there can be; the recorder stops itself here anyway. */
    public static final int MAX_SECONDS = 30 * 60;
    public static final int INVALID = -1, TOO_LONG = -2;

    private static final long SECOND = 1_000_000_000L;

    private BenchmarkTimer() {
    }

    /** Seconds from what was typed: 0 if blank, meaning no limit, else INVALID or TOO_LONG. */
    public static int parse(String typed) {
        String text = typed == null ? "" : typed.strip();
        if (text.isEmpty()) return 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) < '0' || text.charAt(i) > '9') return INVALID;
        }
        if (text.length() > 9) return TOO_LONG;
        int seconds = Integer.parseInt(text);
        if (seconds == 0) return INVALID;
        return seconds > MAX_SECONDS ? TOO_LONG : seconds;
    }

    public static boolean isUp(long elapsedNanos, int limitSeconds) {
        return limitSeconds > 0 && elapsedNanos >= limitSeconds * SECOND;
    }

    /** How much of a timed run has passed, from 0 to 1. */
    public static float progress(long elapsedNanos, int limitSeconds) {
        if (limitSeconds <= 0) return 0f;
        return (float) Math.max(0.0, Math.min(1.0, elapsedNanos / (double) (limitSeconds * SECOND)));
    }

    /** Whole seconds left, rounded up so the count reaches zero only at the end. */
    public static long remaining(long elapsedNanos, int limitSeconds) {
        return Math.max(0, (limitSeconds * SECOND - elapsedNanos + SECOND - 1) / SECOND);
    }
}
