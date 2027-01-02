package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * World difficulty (peaceful/easy/normal/hard).
 */
public final class DifficultyStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.DIFFICULTY;
    }

    @Override
    public String token() {
        return "difficulty";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedDifficulty();
    }
}
