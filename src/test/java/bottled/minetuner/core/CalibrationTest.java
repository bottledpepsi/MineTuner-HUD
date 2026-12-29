package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CalibrationTest {

    @Test
    void comparesTheWorkPerFrame() {
        var before = ProjectorTest.context(12, 20, .8f, .4f, 0, 0);
        var after = ProjectorTest.context(12, 10, .8f, .4f, 0, 0);
        var measured = Calibration.measure(ProjectorTest.frames(600, 20), before,
                ProjectorTest.frames(1200, 10), after);
        assertEquals(.5f, measured.cpu(), 1e-4);
        assertEquals(.5f, measured.gpu(), 1e-4);
        assertEquals("card", measured.gpuName());
    }

    @Test
    void refusesShortRuns() {
        var context = ProjectorTest.context(3, 10, .8f, .4f, 0, 0);
        float[] frames = ProjectorTest.frames(300, 10);
        assertThrows(IllegalArgumentException.class, () -> Calibration.measure(frames, context, frames, context));
    }
}
