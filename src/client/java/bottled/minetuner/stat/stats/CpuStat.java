package bottled.minetuner.stat.stats;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.stat.StatDefinition;

/**
 * JVM process CPU load %, polled every 500ms.
 */
public final class CpuStat implements StatDefinition {

    @Override
    public MineTunerConfig.Stat key() {
        return MineTunerConfig.Stat.CPU;
    }

    @Override
    public String token() {
        return "cpu";
    }

    @Override
    public String format(int decimals) {
        return MineTunerDataHolder.getFormattedCpu(decimals);
    }

    @Override
    public String rawValue(int decimals) {
        return MineTunerDataHolder.getRawCpu(decimals);
    }

    @Override
    public boolean supportsDecimals() {
        return true;
    }

    @Override
    public boolean supportsGraph() {
        return true;
    }

    @Override
    public float[] history() {
        return MineTunerDataHolder.getCpuHistory();
    }

    @Override
    public boolean supportsThreshold() {
        return true;
    }

    @Override
    public boolean higherIsBetter() {
        return false;
    }

    @Override
    public float defaultGoodMin() {
        return 50f;
    }

    @Override
    public float defaultWarnMin() {
        return 80f;
    }

    @Override
    public int color(MineTunerConfig.ThresholdSettings custom) {
        return MineTunerDataHolder.getCpuColor(custom);
    }

    @Override
    public int colorFor(float value, MineTunerConfig.ThresholdSettings custom) {
        return MineTunerDataHolder.cpuColorFor(value, custom);
    }

    @Override
    public String formatAxisValue(float value) {
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }
}
