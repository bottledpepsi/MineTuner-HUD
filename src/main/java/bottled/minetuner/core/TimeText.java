package bottled.minetuner.core;

/** How the time stats read. */
public final class TimeText {

    private static final long DAY_TICKS = 24_000;

    private TimeText() {
    }

    /** "14:05", or "2:05 PM" on the 12-hour clock. */
    public static String clock(int hour, int minute, boolean twelveHour) {
        StringBuilder out = new StringBuilder(8);
        if (twelveHour) out.append(hour % 12 == 0 ? 12 : hour % 12);
        else two(out, hour);
        two(out.append(':'), minute);
        if (twelveHour) out.append(hour < 12 ? " AM" : " PM");
        return out.toString();
    }

    /** The time on the world's clock, where tick 0 is six in the morning. */
    public static String gameClock(long ticks, boolean twelveHour) {
        int minute = gameMinute(ticks);
        return clock(minute / 60, minute % 60, twelveHour);
    }

    /** Minutes past midnight on the world's clock. */
    public static int gameMinute(long ticks) {
        long t = Math.floorMod(ticks + 6_000, DAY_TICKS);
        return (int) (t / 1_000 * 60 + t % 1_000 * 60 / 1_000);
    }

    /** Whole days gone by, counted as the debug screen counts them: the first day is 0. */
    public static long day(long ticks) {
        return Math.floorDiv(ticks, DAY_TICKS);
    }

    /** "12:05", or "1:02:05" from an hour on. */
    public static String duration(long seconds) {
        long s = Math.max(0, seconds);
        StringBuilder out = new StringBuilder(10);
        if (s >= 3600) two(out.append(s / 3600).append(':'), s / 60 % 60);
        else out.append(s / 60);
        two(out.append(':'), s % 60);
        return out.toString();
    }

    private static void two(StringBuilder out, long value) {
        if (value < 10) out.append('0');
        out.append(value);
    }
}
