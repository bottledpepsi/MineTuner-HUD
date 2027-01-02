package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * Experience level.
 */
public final class XpLevelStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.XP_LEVEL;
    }

    @Override
    public String token() {
        return "xplevel";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedXpLevel();
    }
}
