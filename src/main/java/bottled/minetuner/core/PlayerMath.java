package bottled.minetuner.core;

/** Arithmetic behind the player and item stats, kept free of Minecraft types so it can be tested. */
public final class PlayerMath {

    private PlayerMath() {
    }

    /** Points earned to reach {@code level}, plus the progress into it. Vanilla's level curve. */
    public static long totalXp(int level, float progress, int neededForNext) {
        double base = level <= 16 ? (double) level * level + 6 * level
                : level <= 31 ? 2.5 * level * level - 40.5 * level + 360
                : 4.5 * level * level - 162.5 * level + 2220;
        return (long) base + Math.round(progress * neededForNext);
    }

    public static double durabilityPercent(int damage, int maxDamage) {
        return 100.0 * Math.max(0, maxDamage - damage) / maxDamage;
    }

    /** Ticks as m:ss, rounded down like vanilla's effect timer. */
    public static String minutesSeconds(int ticks) {
        int seconds = Math.max(0, ticks) / 20;
        return seconds / 60 + (seconds % 60 < 10 ? ":0" : ":") + seconds % 60;
    }
}
