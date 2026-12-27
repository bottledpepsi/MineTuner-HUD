package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AgoTest {

    @Test
    void steps() {
        assertEquals(new Ago("now", 0), Ago.of(9));
        assertEquals(new Ago("sec", 30), Ago.of(39));
        assertEquals(new Ago("min", 1), Ago.of(119));
        assertEquals(new Ago("hr", 1), Ago.of(3600));
    }
}
