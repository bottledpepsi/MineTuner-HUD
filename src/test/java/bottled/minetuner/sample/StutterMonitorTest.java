package bottled.minetuner.sample;

import bottled.minetuner.core.StutterDetector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** No game and no config here: the monitor must work from what it is handed. */
class StutterMonitorTest {

    @BeforeEach
    @AfterEach
    void clear() {
        StutterMonitor.reset();
        StutterMonitor.frameContext(true, false);
    }

    private static void warmUp() {
        for (int i = 0; i < StutterDetector.WARMUP_FRAMES; i++) StutterMonitor.onFrame(7f, i);
    }

    @Test
    void recordsAHitchDuringPlay() {
        warmUp();
        StutterMonitor.onFrame(300f, 1_000L);
        assertEquals(300f, StutterMonitor.recent().iterator().next().frameMs());
    }

    @Test
    void ignoresHitchesInMenusOrWhenOff() {
        warmUp();
        StutterMonitor.frameContext(true, true);
        StutterMonitor.onFrame(300f, 1_000L);
        StutterMonitor.frameContext(false, false);
        StutterMonitor.onFrame(300f, 2_000L);
        assertFalse(StutterMonitor.recent().iterator().hasNext());
    }
    @Test
    void theFirstFrameAfterTurningBackOnIsNotListed() {
        warmUp();
        StutterMonitor.frameContext(false, false);
        StutterMonitor.onFrame(7f, 1L);
        StutterMonitor.frameContext(true, false);
        StutterMonitor.onFrame(300f, 2L);
        assertFalse(StutterMonitor.recent().iterator().hasNext());
    }
}
