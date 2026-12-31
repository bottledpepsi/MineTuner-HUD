package bottled.minetuner.sample.sources;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.config.MineTunerConfig.Stat;
import bottled.minetuner.core.TimeText;
import bottled.minetuner.sample.Cadence;
import bottled.minetuner.sample.SamplingContext;
import bottled.minetuner.sample.StatSource;

import java.time.LocalTime;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import static bottled.minetuner.MineTunerDataHolder.put;

/** The real clock, the world's clock and day, and how long this visit has lasted. */
public final class TimeSource implements StatSource {

    private static final Set<Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            Stat.CLOCK, Stat.GAME_TIME, Stat.DAY, Stat.SESSION));

    // The texts last built, so a tick builds one only when what it shows has changed.
    private long minute = -1, gameMinute = -1, session = -1;
    private boolean clockTwelve, gameTwelve;
    private String clockText, gameText, sessionText;

    /** When the current world or server was joined, from System.nanoTime; 0 outside one. */
    private static long joinedAt;

    public static void joined() {
        joinedAt = System.nanoTime();
    }

    public static void left() {
        joinedAt = 0;
    }

    @Override
    public String id() {
        return "time";
    }

    @Override
    public Set<Stat> feeds() {
        return FEEDS;
    }

    @Override
    public Cadence cadence() {
        return Cadence.PER_TICK;
    }

    @Override
    public void sample(SamplingContext ctx) {
        boolean twelve = MineTunerConfig.getInstance().twelveHourClock;
        LocalTime now = LocalTime.now();
        long nowMinute = now.getHour() * 60L + now.getMinute();
        if (nowMinute != minute || twelve != clockTwelve) {
            minute = nowMinute;
            clockTwelve = twelve;
            clockText = TimeText.clock(now.getHour(), now.getMinute(), twelve);
        }
        put(Stat.CLOCK, clockText);

        long seconds = joinedAt == 0 ? -1 : (System.nanoTime() - joinedAt) / 1_000_000_000L;
        if (seconds != session) {
            session = seconds;
            sessionText = seconds < 0 ? null : TimeText.duration(seconds);
        }
        put(Stat.SESSION, sessionText);

        var level = ctx.level();
        if (level == null) {
            put(Stat.GAME_TIME, null);
            put(Stat.DAY, null);
            return;
        }
        long ticks = level.getOverworldClockTime();
        // A world minute is under 17 ticks: most ticks change the clock, but not every one.
        long worldMinute = TimeText.gameMinute(ticks);
        if (worldMinute != gameMinute || twelve != gameTwelve) {
            gameMinute = worldMinute;
            gameTwelve = twelve;
            gameText = TimeText.gameClock(ticks, twelve);
        }
        put(Stat.GAME_TIME, gameText);
        put(Stat.DAY, TimeText.day(ticks));
    }
}
