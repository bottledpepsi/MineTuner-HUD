package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FrameWindowTest {

    @Test
    void keepsOnlyFramesInsideTheSpanAcrossGrowth() {
        FrameWindow window = new FrameWindow(1000);
        for (int i = 0; i < 5000; i++) window.add(i, 2f);
        assertEquals(1001, window.size());
        assertEquals(2002f, window.sum(), 0.01f);
        window.clear();
        assertEquals(0, window.size());
        assertEquals(0f, window.sum());
    }
}
