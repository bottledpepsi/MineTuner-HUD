package bottled.minetuner.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ThresholdStepTest {

    @Test
    void cutoffsNeverCross() {
        var fps = new MineTunerConfig.ThresholdSettings(true, 60f, 30f);
        fps.step(true, -40f, true);
        assertEquals(20f, fps.goodMin);
        assertEquals(20f, fps.warnMin);

        var ping = new MineTunerConfig.ThresholdSettings(true, 80f, 150f);
        ping.step(false, -100f, false);
        assertEquals(50f, ping.goodMin);
        assertEquals(50f, ping.warnMin);
    }
}
