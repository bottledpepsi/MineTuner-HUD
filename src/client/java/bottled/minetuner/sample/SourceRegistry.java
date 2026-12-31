package bottled.minetuner.sample;

import bottled.minetuner.sample.sources.*;

import java.util.List;

/**
 * Central registry of every {@link StatSource} that {@link SamplingDriver} drives (per client tick, for needed stats only).
 * To add a new client-side value, implement {@link StatSource} and list an instance below.
 */
public final class SourceRegistry {
    private static final List<StatSource> ALL = List.of(
            new SingleplayerMsptSource(),
            new ClientPerfSource(),         // fps.
            new PingSource(),
            new WorldCountsSource(),         // entities, chunks, dimension.
            new PlayerPositionSource(),      // x/y/z, facing, speed.
            new PlayerEnvironmentSource(),   // light level, biome.
            new TargetingSource(),           // crosshair target block/entity, moving state.
            new PlayerVitalsSource(),        // health, hunger, saturation, armor, air, xp, game mode, held item.
            new WorldStateSource(),          // weather, difficulty, chunk pos, distance from spawn, etc.
            new RenderedSectionsSource(),
            new SlowMetricsSource(),         // THROTTLED.
            new PercentileLowSource(),       // THROTTLED — 1%/0.1% low FPS.
            new FastMetricsSource(),         // memory + history push.
            new EnvironmentInfoSource(),     // THROTTLED. settings, versions, mods.
            new PlayerStateSource(),         // movement, mount, XP, effects.
            new ItemSource(),               // inventory.
            new TimeSource()                // clocks, day, session length.
            // Server tick rate is EVENT_PUSHED by ClientPacketListenerMixin#minetuner$onTickingState,
            // not driven from here — not registered as an instance, since its sample() would
            // never be called under an EVENT_PUSHED cadence. Listed here only for discoverability.
            //
            // GPU temp/clock/usage and VRAM are likewise pushed, by GpuSensors from its own
            // pollers, so they are not registered here either.
    );

    private SourceRegistry() {
    }

    public static List<StatSource> all() {
        return ALL;
    }
}
