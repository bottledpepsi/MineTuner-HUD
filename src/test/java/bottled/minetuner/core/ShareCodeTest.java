package bottled.minetuner.core;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShareCodeTest {

    private static final String JSON = "[{\"name\":\"Ünïcode – 😀\",\"textScale\":1.25,\"n\":[0,55,56,-1,null,false],"
            + "\"statEnabled\":{\"PING\":true,\"FPS\":false},\"statSettings\":{\"FPS\":{\"renderAsGraph\":true},"
            + "\"CPU\":{\"decimals\":2}},\"moves\":[[\"PING\",0],[\"CPU\",3]]},{}]";

    @Test
    void roundTripsEvenWhenWrapped() {
        String code = ShareCode.encode(JSON);
        String back = ShareCode.decode(code.substring(0, 10) + "\n " + code.substring(10));
        assertEquals(JsonParser.parseString(JSON), JsonParser.parseString(back));
    }

    @Test
    void aCutOffCodeIsRejected() {
        String code = ShareCode.encode(JSON);
        for (int end = 1; end < code.length(); end++) {
            String cut = code.substring(0, end);
            assertThrows(IllegalArgumentException.class, () -> ShareCode.decode(cut), cut);
        }
    }

    @Test
    void rejectsAnythingElse() {
        for (String bad : new String[]{null, "", "hello", "c", "c!!!", "caGVsbG8", "MT2:aGVsbG8"}) {
            assertThrows(IllegalArgumentException.class, () -> ShareCode.decode(bad), String.valueOf(bad));
        }
        String bomb = ShareCode.encode("[{\"name\":\"" + "a".repeat(1_000_000) + "\"}]");
        assertThrows(IllegalArgumentException.class, () -> ShareCode.decode(bomb));
    }
}
