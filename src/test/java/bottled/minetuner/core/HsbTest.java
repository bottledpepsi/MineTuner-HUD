package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class HsbTest {

    @Test
    void colorsSurviveTheRoundTrip() {
        for (int color : new int[]{0x00000000, 0xFFFFFFFF, 0xB8141820, 0x5E9BA9BE, 0xFFFF00FF, 0x80123456}) {
            float[] hsb = Hsb.of(color);
            assertEquals(color, Hsb.argb(hsb[0], hsb[1], hsb[2], color >>> 24));
        }
    }

    @Test
    void hexKeepsTheOpacityUnlessGiven() {
        assertEquals(0x80FF0000, Hsb.parse("#ff0000", 0x80000000));
        assertEquals(0x11223344, Hsb.parse("11223344", 0));
        assertNull(Hsb.parse("red", 0));
    }
}
