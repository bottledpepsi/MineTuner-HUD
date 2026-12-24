package bottled.minetuner.hud;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.TimedSeries;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FrametimeGraphTest {

    @Test
    void aSingleHitchReachesTheGraphUnaveraged() {
        MineTunerDataHolder.resetPercentileLowFps();
        long now = 1_000_000_000_000L;
        for (int i = 0; i < 200; i++) {
            now += (i == 100 ? 300 : 7) * 1_000_000L;
            MineTunerDataHolder.recordFrametime(now);
        }
        TimedSeries series = MineTunerDataHolder.series(MineTunerConfig.Stat.FRAMETIME);
        float[] min = new float[78];
        float[] max = new float[78];
        series.columns(now, 10_000_000_000L, 78, 10_000_000_000L, true, min, max);
        float peak = 0f;
        for (float v : max) if (!Float.isNaN(v)) peak = Math.max(peak, v);
        assertEquals(300f, peak, 0.01f);
        MineTunerDataHolder.resetPercentileLowFps();
    }
}
