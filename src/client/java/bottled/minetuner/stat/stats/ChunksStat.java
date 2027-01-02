package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * Loaded chunk count.
 */
public final class ChunksStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.CHUNKS;
    }

    @Override
    public String token() {
        return "chunks";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedChunks();
    }
}
