package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ZoomWindowTest {

    @Test
    void zoomKeepsTheAnchorAndStaysInside() {
        assertEquals(new ZoomWindow(0.25, 0.5), ZoomWindow.ALL.zoom(0.5, 0.5));
        assertEquals(new ZoomWindow(0.5, 0.5), ZoomWindow.ALL.zoom(0.5, 0.5).pan(9));
        assertEquals(ZoomWindow.ALL, ZoomWindow.ALL.zoom(1, 0.5).zoom(0, 9));
    }

    @Test
    void columnsCanStartPartWayThroughARun() {
        float[] frames = {10, 20, 30, 40};
        assertArrayEquals(new float[]{30, 40}, BenchmarkRuns.columns(frames, 30, 60, 2), 1e-6f);
    }
}
