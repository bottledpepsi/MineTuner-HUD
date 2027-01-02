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
 * Heap memory (used/max) plus the once-per-frame ring-buffer history pushes for
 * every graphable stat (see MineTunerDataHolder#updateFastMetrics).
 */
public final class FastMetricsSource implements StatSource {

    private static final Set<Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            Stat.TPS, Stat.MSPT, Stat.FPS,
            Stat.CPU, Stat.PING, Stat.MEMORY,
            Stat.SPEED, Stat.HEALTH, Stat.HUNGER,
            Stat.ARMOR, Stat.GPU_TEMP, Stat.GPU_CLOCK,
            Stat.GPU_USAGE, Stat.VRAM_USED));
    @Override
    public String id() {
        return "fast_metrics";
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
        MineTunerDataHolder.updateFastMetrics();
    }
}
