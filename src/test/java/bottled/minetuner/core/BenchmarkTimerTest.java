package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BenchmarkTimerTest {

    @Test
    void blankMeansUntimedAndNonsenseIsRefused() {
        assertEquals(0, BenchmarkTimer.parse("  "));
        assertEquals(45, BenchmarkTimer.parse(" 45 "));
        assertEquals(BenchmarkTimer.INVALID, BenchmarkTimer.parse("0"));
        assertEquals(BenchmarkTimer.INVALID, BenchmarkTimer.parse("-5"));
        assertEquals(BenchmarkTimer.INVALID, BenchmarkTimer.parse("1.5"));
    }

    @Test
    void theRecorderLimitIsTheMostThatCanBeAsked() {
        assertEquals(1800, BenchmarkTimer.parse("1800"));
        assertEquals(BenchmarkTimer.TOO_LONG, BenchmarkTimer.parse("1801"));
        assertEquals(BenchmarkTimer.TOO_LONG, BenchmarkTimer.parse("99999999999999"));
    }

    @Test
    void countsDownToZeroAtTheEnd() {
        assertEquals(10, BenchmarkTimer.remaining(0, 10));
        assertEquals(1, BenchmarkTimer.remaining(9_999_999_999L, 10));
        assertEquals(0, BenchmarkTimer.remaining(10_000_000_000L, 10));
        assertFalse(BenchmarkTimer.isUp(9_999_999_999L, 10));
        assertTrue(BenchmarkTimer.isUp(10_000_000_000L, 10));
        assertFalse(BenchmarkTimer.isUp(Long.MAX_VALUE, 0));
    }

    @Test
    void reportsProgressWithinZeroAndOne() {
        org.junit.jupiter.api.Assertions.assertEquals(0.5f, BenchmarkTimer.progress(5_000_000_000L, 10));
        org.junit.jupiter.api.Assertions.assertEquals(1f, BenchmarkTimer.progress(11_000_000_000L, 10));
        org.junit.jupiter.api.Assertions.assertEquals(0f, BenchmarkTimer.progress(5_000_000_000L, 0));
    }
}
