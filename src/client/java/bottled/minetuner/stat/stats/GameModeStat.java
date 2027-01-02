package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * Current game mode (survival/creative/adventure/spectator).
 */
public final class GameModeStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.GAME_MODE;
    }

    @Override
    public String token() {
        return "gamemode";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedGameMode();
    }
}
