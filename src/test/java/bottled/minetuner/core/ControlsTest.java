package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ControlsTest {

    @Test
    void springRisesFromZeroToOneWithoutOvershoot() {
        float last = -1f;
        for (long t = 0; t <= Controls.SPRING_NANOS; t += 10_000_000L) {
            float v = Controls.spring(t);
            assertTrue(v >= last && v <= 1.000001f);
            last = v;
        }
        assertEquals(0f, Controls.spring(0), 1e-6f);
        assertEquals(1f, Controls.spring(Long.MAX_VALUE), 1e-6f);
    }

    @Test
    void sliderSnapsToStepsAndClamps() {
        assertEquals(0.75f, Controls.sliderValue(-50, 0, 100, 0.75f, 2f, 0.25f), 1e-6f);
        assertEquals(2f, Controls.sliderValue(500, 0, 100, 0.75f, 2f, 0.25f), 1e-6f);
        assertEquals(1.5f, Controls.sliderValue(60, 0, 100, 0.75f, 2f, 0.25f), 1e-6f);
    }

    @Test
    void clipAreasNeverLeaveTheScreen() {
        // The crash: a 176 px panel sliding in from the left started at x = -16.
        assertArrayEquals(new int[]{0, 160}, Controls.onScreen(-16, 176, 672));
        assertArrayEquals(new int[]{504, 168}, Controls.onScreen(504, 176, 672));
        assertArrayEquals(new int[]{8, 176}, Controls.onScreen(8, 176, 672));
        assertArrayEquals(new int[]{0, 0}, Controls.onScreen(-200, 176, 672));
    }

    @Test
    void segmentsCoverTheControl() {
        assertEquals(0, Controls.segmentAt(10, 10, 90, 3));
        assertEquals(1, Controls.segmentAt(40, 10, 90, 3));
        assertEquals(2, Controls.segmentAt(100, 10, 90, 3));
    }
}
