package bottled.minetuner.sample.sources;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.sample.Cadence;
import bottled.minetuner.sample.SamplingContext;
import bottled.minetuner.sample.StatSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.storage.LevelData;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * World/session-level readings that aren't tied to the player's exact block.
 */
public final class WorldStateSource implements StatSource {

    private static final Set<MineTunerConfig.Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            MineTunerConfig.Stat.WEATHER, MineTunerConfig.Stat.DIFFICULTY, MineTunerConfig.Stat.SKY_LIGHT,
            MineTunerConfig.Stat.BLOCK_LIGHT, MineTunerConfig.Stat.CAN_SEE_SKY,
            MineTunerConfig.Stat.PLAYERS_ONLINE, MineTunerConfig.Stat.DISTANCE_FROM_SPAWN,
            MineTunerConfig.Stat.CHUNK_POS));
    /** Lower-cased once, not every tick. */
    private static final String[] DIFFICULTY_NAMES = Arrays.stream(Difficulty.values())
            .map(value -> value.name().toLowerCase(java.util.Locale.ROOT)).toArray(String[]::new);

    private static String difficultyName(Difficulty difficulty) {
        return DIFFICULTY_NAMES[difficulty.ordinal()];
    }

    @Override
    public String id() {
        return "world_state";
    }

    @Override
    public Set<MineTunerConfig.Stat> feeds() {
        return FEEDS;
    }

    @Override
    public Cadence cadence() {
        return Cadence.PER_TICK;
    }

    @Override
    public boolean isAvailable(SamplingContext ctx) {
        return ctx.hasLevel();
    }

    @Override
    public void sample(SamplingContext ctx) {
        var level = ctx.level();

        MineTunerDataHolder.isRaining = level.isRaining();
        MineTunerDataHolder.isThundering = level.isThundering();
        MineTunerDataHolder.difficultyName = difficultyName(level.getDifficulty());

        MineTunerDataHolder.playersOnline = ctx.conn() != null ? ctx.conn().getOnlinePlayers().size() : 0;

        if (ctx.hasPlayer()) {
            BlockPos pos = ctx.player().blockPosition();
            MineTunerDataHolder.chunkX = pos.getX() >> 4;
            MineTunerDataHolder.chunkZ = pos.getZ() >> 4;

            MineTunerDataHolder.skyLight = level.getBrightness(LightLayer.SKY, pos);
            MineTunerDataHolder.blockLight = level.getBrightness(LightLayer.BLOCK, pos);
            MineTunerDataHolder.canSeeSky = level.canSeeSky(pos);

            // Spawn is a RespawnData record ({@link LevelData}), not a bare BlockPos
            // accessor — respawn.pos() below extracts the position component. The
            // dimension is checked first: from the Nether/End, the straight-line
            // distance to an overworld spawn point is inter-dimensional nonsense,
            // so the reading reports the mod's shared -1 "unavailable" sentinel
            // instead of a huge meaningless number.
            LevelData.RespawnData respawn = level.getRespawnData();
            if (respawn.dimension() != null && respawn.dimension() != level.dimension()) {
                MineTunerDataHolder.distanceFromSpawn = -1;
            } else {
                BlockPos spawn = respawn.pos();
                double dx = ctx.player().getX() - spawn.getX();
                double dz = ctx.player().getZ() - spawn.getZ();
                MineTunerDataHolder.distanceFromSpawn = Math.sqrt(dx * dx + dz * dz);
            }
        }
    }
}

