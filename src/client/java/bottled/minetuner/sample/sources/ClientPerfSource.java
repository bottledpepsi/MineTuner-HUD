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
 * Client-reported frames per second.
 */
public final class ClientPerfSource implements StatSource {

    private static final Set<Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            Stat.FPS));
    @Override
    public String id() {
        return "client_perf";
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
        MineTunerDataHolder.fps = ctx.mc().getFps();
    }
}
