package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FadeTest {

    @Test
    void startsWhereItShouldBeRatherThanFadingThere() {
        assertEquals(1f, new Fade().step(true, 5000, false));
        assertEquals(0f, new Fade().step(false, 5000, false));
    }

    @Test
    void movesOverItsDurationAndStopsAtTheEnds() {
        Fade fade = new Fade();
        fade.step(true, 0, false);
        assertEquals(0.5f, fade.step(false, Fade.DURATION_MS / 2, false), 0.001f);
        assertEquals(0f, fade.step(false, 10_000, false));
        assertEquals(0.5f, fade.step(true, 10_000 + Fade.DURATION_MS / 2, false), 0.001f);
    }

    @Test
    void jumpsWhenMotionIsReduced() {
        Fade fade = new Fade();
        fade.step(true, 0, true);
        assertEquals(0f, fade.step(false, 1, true));
    }

    @Test
    void scalesOnlyTheAlphaOfAColor() {
        assertEquals(0xFF123456, Fade.apply(0xFF123456, 1f));
        assertEquals(0x40123456, Fade.apply(0x80123456, 0.5f));
        assertEquals(0x00123456, Fade.apply(0xFF123456, 0f));
    }
}
