package bottled.minetuner.sample.sources;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.sample.Cadence;
import bottled.minetuner.sample.SamplingContext;
import bottled.minetuner.sample.StatSource;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Loaded-level counters.
 */
public final class WorldCountsSource implements StatSource {

    private static final Set<Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            Stat.ENTITIES, Stat.CHUNKS, Stat.DIMENSION));
    @Override
    public String id() {
        return "world_counts";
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
    public boolean isAvailable(SamplingContext ctx) {
        return ctx.hasLevel();
    }

    @Override
    public void sample(SamplingContext ctx) {
        MineTunerDataHolder.entityCount = ctx.level().getEntityCount();
        MineTunerDataHolder.loadedChunks = ctx.level().getChunkSource().getLoadedChunksCount();
        MineTunerDataHolder.dimensionName = ctx.level().dimension().identifier().getPath();
    }
}
