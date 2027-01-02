package bottled.minetuner.stat.stats;

import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.FastFormat;
import bottled.minetuner.stat.StatDefinition;
import net.minecraft.client.resources.language.I18n;

import java.util.Arrays;

/**
 * A stat whose source stores a ready value in {@link MineTunerDataHolder#values}: a String, or a
 * Number to be rounded here. No value means unavailable.
 *
 * @param decimals default decimal places, or -1 for text and whole numbers
 * @param good     with {@code warn}, the higher-is-better cutoffs, or NaN for no threshold
 */
public record ValueStat(MineTunerConfig.Stat key, int decimals, float good, float warn) implements StatDefinition {

    private static final String[] TOKENS = Arrays.stream(MineTunerConfig.Stat.values())
            .map(stat -> stat.name().toLowerCase(java.util.Locale.ROOT)).toArray(String[]::new);
    private static final String[] FORMAT_KEYS = Arrays.stream(TOKENS)
            .map(token -> "minetuner.stat." + token).toArray(String[]::new);

    public ValueStat(MineTunerConfig.Stat key) {
        this(key, -1, Float.NaN, Float.NaN);
    }

    @Override
    public String token() {
        return TOKENS[key.ordinal()];
    }

    @Override
    public String format(int places) {
        Object value = MineTunerDataHolder.values.get(key);
        return value == null ? "" : I18n.get(FORMAT_KEYS[key.ordinal()], render(value, places));
    }

    @Override
    public String rawValue(int places) {
        Object value = MineTunerDataHolder.values.get(key);
        return value == null ? "N/A" : render(value, places);
    }

    private String render(Object value, int places) {
        if (!(value instanceof Number number)) return value.toString();
        StringBuilder out = new StringBuilder(16);
        FastFormat.appendFixed(out, number.doubleValue(), decimals < 0 ? 0 : Math.max(0, Math.min(6, places)));
        return out.toString();
    }

    @Override
    public int defaultDecimals() {
        return Math.max(0, decimals);
    }

    @Override
    public boolean supportsDecimals() {
        return decimals >= 0;
    }

    @Override
    public boolean supportsThreshold() {
        return !Float.isNaN(good);
    }

    @Override
    public float defaultGoodMin() {
        return supportsThreshold() ? good : 0f;
    }

    @Override
    public float defaultWarnMin() {
        return supportsThreshold() ? warn : 0f;
    }

    @Override
    public int color(MineTunerConfig.ThresholdSettings custom) {
        return MineTunerDataHolder.values.get(key) instanceof Number n ? colorFor(n.floatValue(), custom) : 0xFFFFFFFF;
    }

    @Override
    public int colorFor(float value, MineTunerConfig.ThresholdSettings custom) {
        if (!supportsThreshold()) return 0xFFFFFFFF;
        if (custom != null && custom.enabled) return MineTunerDataHolder.customColor(value, custom, true);
        return value >= good ? ModernPalette.BAND_GOOD : value >= warn ? ModernPalette.BAND_WARN : ModernPalette.BAND_BAD;
    }
}
