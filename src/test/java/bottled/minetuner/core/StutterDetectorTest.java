package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StutterDetectorTest {

    private static StutterDetector warmedUp(float frameMs) {
        StutterDetector d = new StutterDetector();
        for (int i = 0; i < StutterDetector.WARMUP_FRAMES; i++) assertFalse(d.isHitch(frameMs));
        return d;
    }

    @Test
    void flagsASpikeButNotJitter() {
        StutterDetector d = warmedUp(8f);
        assertFalse(d.isHitch(30f), "under the floor");
        assertTrue(d.isHitch(90f));
        assertFalse(d.isHitch(8f));
    }

    @Test
    void needsToBeSlowComparedToTheMachine() {
        assertFalse(warmedUp(40f).isHitch(60f));
    }

    @Test
    void aLastingSlowdownStopsBeingAStutter() {
        StutterDetector d = warmedUp(16f);
        for (int i = 0; i < 300; i++) d.isHitch(66f);
        assertFalse(d.isHitch(66f));
    }

    @Test
    void loadingFramesBeforeWarmupAreIgnored() {
        assertFalse(new StutterDetector().isHitch(900f));
    }

    @Test
    void graphColumnOfATime() {
        long window = 10_000L, now = 100_005L;
        assertEquals(9, TimedSeries.columnOf(now, now, window, 10));
        assertEquals(0, TimedSeries.columnOf(91_000L, now, window, 10));
        assertEquals(-1, TimedSeries.columnOf(90_999L, now, window, 10));
    }
}
