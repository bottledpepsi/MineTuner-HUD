package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShareCodeTest {

    @Test
    void roundTripsEvenWhenWrapped() {
        String json = "{\"name\":\"Ünïcode – list\"}";
        String code = ShareCode.encode(json);
        assertTrue(code.startsWith("MT1:"));
        assertEquals(json, ShareCode.decode(code.substring(0, 10) + "\n " + code.substring(10)));
    }

    @Test
    void rejectsAnythingElse() {
        for (String bad : new String[]{null, "", "hello", "MT1:!!!", "MT1:aGVsbG8"}) {
            assertThrows(IllegalArgumentException.class, () -> ShareCode.decode(bad), String.valueOf(bad));
        }
        String bomb = ShareCode.encode("a".repeat(1_000_000));
        assertThrows(IllegalArgumentException.class, () -> ShareCode.decode(bomb));
    }
}
