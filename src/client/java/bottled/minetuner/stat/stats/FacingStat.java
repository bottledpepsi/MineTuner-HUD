package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * Cardinal + intercardinal facing direction (full 8-way).
 */
public final class FacingStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.FACING;
    }

    @Override
    public String token() {
        return "facing";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedFacing();
    }
}
