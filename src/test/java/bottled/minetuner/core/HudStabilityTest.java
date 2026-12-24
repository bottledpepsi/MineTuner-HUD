package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HudStabilityTest {

    private static final long SEC = 1_000_000_000L;

    @Test
    void widthGrowsAtOnceAndShrinksOnlyAfterTheHold() {
        WidthHold w = new WidthHold();
        assertEquals(18, w.apply(18, 0));
        assertEquals(18, w.apply(12, SEC));
        assertEquals(24, w.apply(24, 2 * SEC));
        assertEquals(24, w.apply(18, 31 * SEC));
        assertEquals(18, w.apply(12, 33 * SEC));
    }

    @Test
    void pulsesOnlyOnABandChange() {
        CrossingPulse p = new CrossingPulse();
        assertEquals(0f, p.update(1, 0));
        assertEquals(0f, p.update(1, SEC));
        assertEquals(1f, p.update(2, 2 * SEC));
        assertEquals(0f, p.update(2, 3 * SEC));
    }

    @Test
    void flappingIsRateLimited() {
        CrossingPulse p = new CrossingPulse();
        p.update(1, 0);
        p.update(2, SEC);
        assertEquals(0f, p.update(1, 2 * SEC));
        assertEquals(1f, p.update(2, 4 * SEC));
    }
}
