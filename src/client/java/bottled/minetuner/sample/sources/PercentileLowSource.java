package bottled.minetuner.sample.sources;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.PercentileLowFps;
import bottled.minetuner.sample.Cadence;
import bottled.minetuner.sample.SamplingContext;
import bottled.minetuner.sample.StatSource;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public final class PercentileLowSource implements StatSource {

    private final float[] rawFrametimes = new float[MineTunerDataHolder.HISTORY_SIZE];

    private static final Set<MineTunerConfig.Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            MineTunerConfig.Stat.FPS_1PCT_LOW, MineTunerConfig.Stat.FPS_01PCT_LOW));

    @Override
    public String id() {
        return "percentile_low_fps";
    }

    @Override
    public Set<MineTunerConfig.Stat> feeds() {
        return FEEDS;
    }

    @Override
    public Cadence cadence() {
        return Cadence.THROTTLED;
    }

    @Override
    public void sample(SamplingContext ctx) {

        int frames = MineTunerDataHolder.copyRawFrametimes(rawFrametimes);

        // In-place variant: this snapshot is a private copy nobody else reads, so
        // the defensive clone inside the generic computeLows was pure waste.
        PercentileLowFps.Lows lows = PercentileLowFps.computeLowsInPlace(rawFrametimes, frames,
                MineTunerDataHolder.FPS_1LOW_MIN_SAMPLES, MineTunerDataHolder.FPS_01LOW_MIN_SAMPLES);

        MineTunerDataHolder.updatePercentileLowFps(lows.low1Pct(), lows.low01Pct());
    }
}
