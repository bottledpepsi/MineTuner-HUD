package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

import static org.junit.jupiter.api.Assertions.*;

class SmartRulesTest {

    private static final SmartRules.World HOME = new SmartRules.World("overworld", false, false, false);
    private static final SmartRules.World NETHER_SERVER = new SmartRules.World("the_nether", true, false, false);

    @Test
    void readsTheOldConstantNamesAndKeepsModdedIds() {
        SmartRules rules = new SmartRules();
        rules.dimension = "OVERWORLD";
        rules.normalize();
        assertEquals(SmartRules.OVERWORLD, rules.dimension);
        rules.dimension = "aether";
        rules.normalize();
        assertEquals("aether", rules.dimension);
    }

    @Test
    void noConditionsAlwaysShows() {
        SmartRules rules = new SmartRules();
        assertTrue(rules.shows(HOME));
        rules.matchAny = true;
        assertTrue(rules.shows(HOME));
    }

    @Test
    void allNeedsEveryConditionAndAnyNeedsOne() {
        SmartRules rules = new SmartRules();
        rules.inDimension = true;
        rules.holdingTool = true;
        assertFalse(rules.shows(NETHER_SERVER));
        rules.matchAny = true;
        assertTrue(rules.shows(NETHER_SERVER));
        assertFalse(rules.shows(HOME));
    }

    @Test
    void eachConditionReadsItsOwnFact() {
        SmartRules rules = new SmartRules();
        rules.inDimension = true;
        rules.dimension = SmartRules.END;
        assertTrue(rules.shows(new SmartRules.World("the_end", false, false, false)));
        assertFalse(rules.shows(HOME));
        rules.inDimension = false;
        rules.multiplayer = true;
        assertTrue(rules.shows(NETHER_SERVER));
        assertFalse(rules.shows(HOME));
        rules.multiplayer = false;
        rules.lowFps = true;
        assertTrue(rules.shows(new SmartRules.World("overworld", false, false, true)));
        assertFalse(rules.shows(HOME));
    }

    @Test
    void normalizeRepairsBadValues() {
        SmartRules rules = new SmartRules();
        rules.dimension = null;
        rules.fpsBelow = -4;
        rules.normalize();
        assertEquals(SmartRules.NETHER, rules.dimension);
        assertEquals(SmartRules.MIN_FPS, rules.fpsBelow);
    }

    @Test
    void aShortDropDoesNotCountAndRecoveryIsSlow() {
        FpsLatch latch = new FpsLatch();
        assertFalse(latch.update(30, 60, 0));
        assertFalse(latch.update(90, 60, 1000));
        assertFalse(latch.update(30, 60, 2000));
        assertFalse(latch.update(30, 60, 2000 + FpsLatch.DROP_MS - 1));
        assertTrue(latch.update(30, 60, 2000 + FpsLatch.DROP_MS));

        assertTrue(latch.update(90, 60, 10_000));
        assertTrue(latch.update(30, 60, 11_000));
        assertTrue(latch.update(90, 60, 12_000));
        assertTrue(latch.update(90, 60, 12_000 + FpsLatch.RECOVER_MS - 1));
        assertFalse(latch.update(90, 60, 12_000 + FpsLatch.RECOVER_MS));
    }

    @Test
    void noReadingIsNotLow() {
        FpsLatch latch = new FpsLatch();
        latch.update(0, 60, 0);
        assertFalse(latch.update(0, 60, 60_000));
    }

    @Test
    void saysWhichConditionIsKeepingItHidden() {
        SmartRules rules = new SmartRules();
        SmartRules.World nothing = new SmartRules.World("overworld", false, false, false);
        assertEquals("", rules.unmet(nothing));
        rules.holdingTool = true;
        rules.lowFps = true;
        assertEquals("tool", rules.unmet(nothing));
        assertEquals("fps", rules.unmet(new SmartRules.World("overworld", false, true, false)));
        rules.matchAny = true;
        assertEquals("any", rules.unmet(nothing));
        assertEquals("", rules.unmet(new SmartRules.World("overworld", false, true, false)));
    }
}
