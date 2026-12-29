package bottled.minetuner.core;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShareCodeTest {

    private static final String JSON = "[{\"textScale\":1.25,\"paddingX\":-3,\"cardColor\":-15720400,"
            + "\"overrideColor\":2130706432,\"templateLines\":[\"&a{fps} Ünïcode 😀\",\"\"],"
            + "\"statEnabled\":{\"PING\":true,\"FPS\":false},\"statSettings\":{\"FPS\":{\"renderAsGraph\":true},"
            + "\"CPU\":{\"decimals\":2,\"graphStyle\":{\"window\":\"SECONDS_60\",\"fixedMax\":144.5}}},"
            + "\"moves\":[[\"PING\",0],[\"CPU\",40]]},{}]";

    @Test
    void roundTripsEvenWhenWrapped() {
        String code = ShareCode.encode(JSON);
        String back = ShareCode.decode(code.substring(0, 10) + "\n " + code.substring(10));
        assertEquals(JsonParser.parseString(JSON), JsonParser.parseString(back));
    }

    @Test
    void versionFourCodesStillImport() {
        String expected = "[{\"statEnabled\":{\"PING\":true,\"VRAM_USED\":true},"
                + "\"moves\":[[\"VRAM_USED\",0]],\"statOrder\":[\"VRAM_USED\",\"TPS\"]}]";
        assertEquals(JsonParser.parseString(expected), JsonParser.parseString(ShareCode.decode("BU27GOnnw")));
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
        String huge = ShareCode.encode("[{\"templateLines\":[\"" + "abcdefgh".repeat(5_000) + "\"]}]");
        assertThrows(IllegalArgumentException.class, () -> ShareCode.decode(huge));
    }

    @Test
    void rejectsShortCodesThatExpandTooFar() {
        String longLine = ShareCode.encode("[{\"templateLines\":[\"" + "a".repeat(10_000) + "\"]}]");
        assertThrows(IllegalArgumentException.class, () -> ShareCode.decode(longLine));
        String manyLines = ShareCode.encode("[{\"templateLines\":[" + "\"a\",".repeat(ShareCode.MAX_LINES) + "\"a\"]}]");
        assertThrows(IllegalArgumentException.class, () -> ShareCode.decode(manyLines));
    }

    @Test
    void randomTextNeverEscapesAsAnotherError() {
        var random = new java.util.Random(1);
        for (int i = 0; i < 20_000; i++) {
            var text = new StringBuilder();
            for (int n = 1 + random.nextInt(40); n > 0; n--) text.append((char) ('a' + random.nextInt(26)));
            try {
                ShareCode.decode(text.toString());
            } catch (IllegalArgumentException expected) {
                // the only allowed failure
            }
        }
    }
}
