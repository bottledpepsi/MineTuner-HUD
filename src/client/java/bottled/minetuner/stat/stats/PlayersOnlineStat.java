package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * Number of players currently in the player list (tab list).
 */
public final class PlayersOnlineStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.PLAYERS_ONLINE;
    }

    @Override
    public String token() {
        return "players";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedPlayersOnline();
    }
}
