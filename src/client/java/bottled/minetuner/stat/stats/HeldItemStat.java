package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * Display name of the item currently held in the main hand, or "-" when
 * the hand is empty.
 */
public final class HeldItemStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.HELD_ITEM;
    }

    @Override
    public String token() {
        return "helditem";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedHeldItem();
    }
}
