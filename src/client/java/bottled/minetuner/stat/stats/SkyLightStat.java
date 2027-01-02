package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * Raw sky light level (0-15) at your current block, separate from the combined.
 */
public final class SkyLightStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.SKY_LIGHT;
    }

    @Override
    public String token() {
        return "skylight";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedSkyLight();
    }
}
