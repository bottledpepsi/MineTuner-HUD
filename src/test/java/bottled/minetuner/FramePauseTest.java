package bottled.minetuner;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FramePauseTest {

    @BeforeEach
    @AfterEach
    void reset() {
        MineTunerDataHolder.resetPercentileLowFps();
        MineTunerDataHolder.resetSessionFpsStats();
    }

    @Test
    void aPauseDoesNotEnterTheFpsStatistics() {
        long now = 1_000_000_000L;
        for (int i = 0; i < 200; i++) MineTunerDataHolder.recordFrametime(now += 10_000_000L);
        MineTunerDataHolder.recordFrametime(now += 3_000_000_000L);
        MineTunerDataHolder.recordFrametime(now + 10_000_000L);

        float[] frames = new float[MineTunerDataHolder.HISTORY_SIZE];
        int count = MineTunerDataHolder.copyRawFrametimes(frames);
        for (int i = 0; i < count; i++) assertEquals(10f, frames[i], 0.01f);
        assertEquals(100f, MineTunerDataHolder.getSessionMinFps(), 0.1f);
        assertEquals(100f, MineTunerDataHolder.getSessionAvgFps(), 0.1f);
    }
}
