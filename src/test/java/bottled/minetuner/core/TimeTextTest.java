package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TimeTextTest {

    @Test
    void bothClockStyles() {
        assertEquals("00:05", TimeText.clock(0, 5, false));
        assertEquals("12:05 AM", TimeText.clock(0, 5, true));
        assertEquals("12:00 PM", TimeText.clock(12, 0, true));
        assertEquals("11:59 PM", TimeText.clock(23, 59, true));
    }

    @Test
    void gameTicksStartAtSix() {
        assertEquals("06:00", TimeText.gameClock(0, false));
        assertEquals("12:00", TimeText.gameClock(6_000, false));
        assertEquals("00:00", TimeText.gameClock(18_000, false));
        assertEquals("07:30", TimeText.gameClock(24_000 * 3 + 1_500, false));
        assertEquals(3, TimeText.day(24_000 * 3 + 1_500));
    }

    @Test
    void durationsGrowAnHourFieldWhenNeeded() {
        assertEquals("0:00", TimeText.duration(0));
        assertEquals("12:05", TimeText.duration(725));
        assertEquals("1:02:05", TimeText.duration(3725));
        assertEquals("0:00", TimeText.duration(-3));
    }

    @Test
    void countsWorldMinutesFromMidnight() {
        org.junit.jupiter.api.Assertions.assertEquals(6 * 60, TimeText.gameMinute(0));
        org.junit.jupiter.api.Assertions.assertEquals(0, TimeText.gameMinute(18_000));
        org.junit.jupiter.api.Assertions.assertEquals(6 * 60 + 30, TimeText.gameMinute(24_500));
    }
}
