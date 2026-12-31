package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AlertLatchTest {

    @Test
    void aBriefSpikeDoesNotAlert() {
        AlertLatch latch = new AlertLatch(10_000, 5);
        assertFalse(latch.update(95, 90, 0));
        assertFalse(latch.update(50, 90, 5_000));
        assertFalse(latch.update(95, 90, 6_000));
        assertFalse(latch.update(95, 90, 15_999));
        assertTrue(latch.update(95, 90, 16_000));
    }

    @Test
    void noRepeatUntilWellClear() {
        AlertLatch latch = new AlertLatch(0, 5);
        assertTrue(latch.update(95, 90, 0));
        assertFalse(latch.update(95, 90, 100_000));
        assertFalse(latch.update(88, 90, 101_000)); // under, but not by the margin
        assertFalse(latch.update(88, 90, 200_000));
        assertFalse(latch.update(95, 90, 201_000));
        assertFalse(latch.update(80, 90, 202_000));
        assertFalse(latch.update(80, 90, 202_000 + AlertLatch.CLEAR_MS));
        assertTrue(latch.update(95, 90, 300_000));
    }

    @Test
    void aMissingReadingNeitherAlertsNorClears() {
        AlertLatch latch = new AlertLatch(1_000, 5);
        assertFalse(latch.update(95, 90, 0));
        assertFalse(latch.update(Double.NaN, 90, 2_000));
        assertFalse(latch.update(95, 90, 3_000));
        assertTrue(latch.update(95, 90, 4_000));
        assertFalse(latch.update(Double.NaN, 90, 60_000));
        assertFalse(latch.update(95, 90, 70_000));
    }
}
