package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * Your block XYZ position, floor-rounded to integers.
 */
public final class CoordsStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.COORDS;
    }

    @Override
    public String token() {
        return "coords";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedCoords();
    }
}
