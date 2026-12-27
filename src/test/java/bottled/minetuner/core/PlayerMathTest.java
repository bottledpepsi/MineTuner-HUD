package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlayerMathTest {

    @Test
    void totalXpFollowsVanillasThreeCurves() {
        assertEquals(0, PlayerMath.totalXp(0, 0f, 7));
        assertEquals(352, PlayerMath.totalXp(16, 0f, 42));
        assertEquals(394, PlayerMath.totalXp(17, 0f, 47));
        assertEquals(1507, PlayerMath.totalXp(31, 0f, 121));
        assertEquals(1628, PlayerMath.totalXp(32, 0f, 130));
        assertEquals(373, PlayerMath.totalXp(16, 0.5f, 42));
    }

    @Test
    void durabilityAndTimers() {
        assertEquals(75.0, PlayerMath.durabilityPercent(25, 100));
        assertEquals(0.0, PlayerMath.durabilityPercent(120, 100));
        assertEquals("1:05", PlayerMath.minutesSeconds(1300));
        assertEquals("0:00", PlayerMath.minutesSeconds(-1));
    }
}
