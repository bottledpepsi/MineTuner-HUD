package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * Biome at your current position.
 */
public final class BiomeStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.BIOME;
    }

    @Override
    public String token() {
        return "biome";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedBiome();
    }
}
