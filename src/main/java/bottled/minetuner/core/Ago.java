package bottled.minetuner.core;

/** How long ago, in the steps people say it: seconds by tens, then minutes, then hours. */
public record Ago(String unit, long count) {

    public static Ago of(long seconds) {
        if (seconds < 10) return new Ago("now", 0);
        if (seconds < 60) return new Ago("sec", seconds / 10 * 10);
        if (seconds < 3600) return new Ago("min", seconds / 60);
        return new Ago("hr", seconds / 3600);
    }
}
