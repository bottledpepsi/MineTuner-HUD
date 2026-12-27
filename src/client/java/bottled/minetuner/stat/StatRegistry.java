package bottled.minetuner.stat;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.stat.stats.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Central lookup from {@link MineTunerConfig.Stat} to its {@link StatDefinition}.
 */
public final class StatRegistry {

    private static final Map<MineTunerConfig.Stat, StatDefinition> BY_KEY = new LinkedHashMap<>();
    private static final Map<String, StatDefinition> BY_TOKEN = new LinkedHashMap<>();

    static {
        register(new TpsStat());
        register(new MsptStat());
        register(new FpsStat());
        register(new FrametimeStat());
        register(new FpsAvgStat());
        register(new FpsMinStat());
        register(new FpsMaxStat());
        register(new Fps1LowStat());
        register(new Fps01LowStat());
        register(new PingStat());
        register(new MemoryStat());
        register(new CpuStat());
        register(new EntitiesStat());
        register(new ChunksStat());
        register(new RenderedSectionsStat());
        register(new CoordsStat());
        register(new XStat());
        register(new YStat());
        register(new ZStat());
        register(new FacingStat());
        register(new YawStat());
        register(new PitchStat());
        register(new SpeedStat());
        register(new GcTimeStat());
        register(new BiomeStat());
        register(new LightLevelStat());
        register(new DimensionStat());

        // --- Player vitals ---
        register(new HealthStat());
        register(new HungerStat());
        register(new SaturationStat());
        register(new ArmorStat());
        register(new AirStat());
        register(new XpLevelStat());
        register(new XpProgressStat());
        register(new GameModeStat());
        register(new SelectedSlotStat());
        register(new HeldItemStat());
        register(new VerticalSpeedStat());

        // --- World state ---
        register(new WeatherStat());
        register(new DifficultyStat());
        register(new SkyLightStat());
        register(new BlockLightStat());
        register(new CanSeeSkyStat());

        // --- Misc world/player ---
        register(new PlayersOnlineStat());
        register(new ChunkPosStat());
        register(new DistanceFromSpawnStat());

        // --- Targeting ---
        register(new LookingAtStat());
        register(new MovingStat());

        // --- GPU sensors ---
        // Off by default and don't render unless a GPU source is on; see GpuSensors.
        register(new GpuTempStat());
        register(new GpuClockStat());
        register(new GpuUsageStat());
        register(new VramUsedStat());

        // --- Source-provided values ---
        register(new ValueStat(MineTunerConfig.Stat.RENDER_DIST));
        register(new ValueStat(MineTunerConfig.Stat.SIM_DIST));
        register(new ValueStat(MineTunerConfig.Stat.SERVER_VIEW));
        register(new ValueStat(MineTunerConfig.Stat.RESOLUTION));
        register(new ValueStat(MineTunerConfig.Stat.SHADERS));
        register(new ValueStat(MineTunerConfig.Stat.MODS));
        register(new ValueStat(MineTunerConfig.Stat.MC_VERSION));
        register(new ValueStat(MineTunerConfig.Stat.LOADER));
        register(new ValueStat(MineTunerConfig.Stat.JAVA));
        register(new ValueStat(MineTunerConfig.Stat.OS));
        register(new ValueStat(MineTunerConfig.Stat.SPRINTING));
        register(new ValueStat(MineTunerConfig.Stat.SNEAKING));
        register(new ValueStat(MineTunerConfig.Stat.MOVE_STATE));
        register(new ValueStat(MineTunerConfig.Stat.VEHICLE));
        register(new ValueStat(MineTunerConfig.Stat.MOUNT_HP));
        register(new ValueStat(MineTunerConfig.Stat.ATTACK_CD, 0, Float.NaN, Float.NaN));
        register(new ValueStat(MineTunerConfig.Stat.BREAK_PROGRESS));
        register(new ValueStat(MineTunerConfig.Stat.ABSORPTION, 1, Float.NaN, Float.NaN));
        register(new ValueStat(MineTunerConfig.Stat.XP_NEXT));
        register(new ValueStat(MineTunerConfig.Stat.XP_TOTAL));
        register(new ValueStat(MineTunerConfig.Stat.EFFECTS));
        register(new ValueStat(MineTunerConfig.Stat.DEATHS_SESSION));
        register(new ValueStat(MineTunerConfig.Stat.DURABILITY, 0, 50f, 20f));
        register(new ValueStat(MineTunerConfig.Stat.ARMOR_DUR, 0, 50f, 20f));
        register(new ValueStat(MineTunerConfig.Stat.OFFHAND));
        register(new ValueStat(MineTunerConfig.Stat.STACK_SIZE));
        register(new ValueStat(MineTunerConfig.Stat.EMPTY_SLOTS));
        register(new ValueStat(MineTunerConfig.Stat.COOLDOWNS));
    }

    private StatRegistry() {
    }

    /**
     * Registers a definition. Package-private so StatThresholdConsistencyTest can
     * verify the duplicate guard. A duplicate key or token throws rather than
     * silently overwriting — a copy-pasted stat class must fail loudly here, not
     * shadow the original definition everywhere it's looked up.
     */
    static void register(StatDefinition def) {
        StatDefinition existingByKey = BY_KEY.get(def.key());
        if (existingByKey != null) throw new IllegalStateException(
                "Duplicate StatDefinition for " + def.key() + ": "
                        + existingByKey.getClass().getName() + " already registered");
        StatDefinition existingByToken = BY_TOKEN.get(def.token());
        if (existingByToken != null) throw new IllegalStateException(
                "Duplicate template token \"" + def.token() + "\": "
                        + existingByToken.getClass().getName() + " already registered");
        BY_KEY.put(def.key(), def);
        BY_TOKEN.put(def.token(), def);
    }

    /**
     * Looks up a stat's definition.
     */
    public static StatDefinition get(MineTunerConfig.Stat stat) {
        StatDefinition def = BY_KEY.get(stat);
        if (def == null) throw new IllegalStateException(
                "No StatDefinition registered for " + stat + " — add one in StatRegistry's static block.");
        return def;
    }

    /**
     * Looks up a stat by its Template Mode token name (case already normalized by
     * the caller — see {@link bottled.minetuner.hud.TemplateEngine#tryParseTokenBody}).
     */
    public static StatDefinition byToken(String token) {
        return BY_TOKEN.get(token);
    }

    /**
     * All registered definitions, in registration order — which mirrors the {@link
     * MineTunerConfig.Stat} enum's grouping by category but isn't guaranteed identical to
     * the enum's exact declaration order stat-for-stat (e.g. VERTICAL_SPEED is
     * registered alongside the other player-vitals stats here, but declared later,
     * grouped with PLAYERS_ONLINE/CHUNK_POS/etc., in the enum itself). Order only
     * matters here insofar as {@link ReorderPanel}'s category grouping cares about
     * it; {@link #get}/{@link #byToken} are order-independent map lookups.
     */
    public static List<StatDefinition> all() {
        return List.copyOf(BY_KEY.values());
    }
}
