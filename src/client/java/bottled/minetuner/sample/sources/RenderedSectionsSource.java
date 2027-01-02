package bottled.minetuner.sample.sources;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.sample.Cadence;
import bottled.minetuner.sample.SamplingContext;
import bottled.minetuner.sample.StatSource;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Number of level-renderer sections currently rendered.
 */
public final class RenderedSectionsSource implements StatSource {

    private static final Set<MineTunerConfig.Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            MineTunerConfig.Stat.RENDERED_SECTIONS));
    @Override
    public String id() {
        return "rendered_sections";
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
        // sample() counts sections through levelExtractor.
        return ctx.mc().levelExtractor != null;
    }

    @Override
    public void sample(SamplingContext ctx) {
        MineTunerDataHolder.renderedSections = ctx.mc().levelExtractor.countRenderedSections();
    }
}
