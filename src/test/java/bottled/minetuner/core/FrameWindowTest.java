package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FrameWindowTest {

    @Test
    void lowsOverPartOfABufferIgnoreTheRest() {
        float[] buffer = {10f, 20f, 999f};
        RingBuffer ring = new RingBuffer(2);
        ring.push(10f);
        ring.push(20f);
        assertEquals(2, ring.copyInto(buffer));
        assertEquals(50f, PercentileLowFps.computeLowsInPlace(buffer, 2, 1, 1).low1Pct(), 0.01f);
    }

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
