package bottled.minetuner.stat.stats;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.stat.StatDefinition;

/**
 * Current weather state.
 */
public final class WeatherStat implements StatDefinition {

    @Override
    public Stat key() {
        return Stat.WEATHER;
    }

    @Override
    public String token() {
        return "weather";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedWeather();
    }
}
