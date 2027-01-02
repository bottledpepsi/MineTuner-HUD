package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * Loaded entity count in your dimension.
 */
public final class EntitiesStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.ENTITIES;
    }

    @Override
    public String token() {
        return "entities";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedEntities();
    }
}
