package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * Food saturation.
 */
public final class SaturationStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.SATURATION;
    }

    @Override
    public String token() {
        return "saturation";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedSaturation(decimals);
    }

    @Override
    public String rawValue(int decimals) {
        return MineTunerDataHolder.getRawSaturation(decimals);
    }

    @Override
    public boolean supportsDecimals() {
        return true;
    }
}
