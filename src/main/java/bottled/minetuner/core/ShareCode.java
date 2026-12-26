package bottled.minetuner.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** Text that can be pasted into a chat: a prefix, then deflated JSON in URL-safe Base64. */
public final class ShareCode {

    private static final String PREFIX = "MT2:";
    /** Codes come from other people, so neither side of the unpacking is bounded by their say-so. */
    private static final int MAX_CODE = 64 * 1024;
    private static final int MAX_JSON = 256 * 1024;

    /**
     * Words both ends already know, so they cost almost nothing inside a code. Changing one
     * character breaks every code made before: add a new prefix instead.
     */
    private static final byte[] WORDS = ("\"templateLines\":[\"useTemplate\":true\"paddingX\":\"paddingY\":"
            + "\"overrideFillColor\":\"overrideOutlineColor\":\"overrideColor\":-\"useCustomColor\":true"
            + "\"snapX\":\"CENTER_ON_CENTER\",\"snapY\":\"LEFT_ON_CENTER\"RIGHT_ON_CENTER\"TOP_ON_CENTER\""
            + "BOTTOM_ON_CENTER\"\"showBackground\":false\"textShadow\":true\"textScale\":1."
            + "\"statThresholds\":{\"enabled\":true,\"goodMin\":\"warnMin\":\"decimals\":0\"showPrefix\":false"
            + "\"graphStyle\":{\"window\":\"SECONDS_60\"SECONDS_10\"SPEED\"BIOME\"LIGHT_LEVEL\"DIMENSION\""
            + "FACING\"COORDS\"X\"Y\"Z\"YAW\"PITCH\"ENTITIES\"CHUNKS\"HEALTH\"HUNGER\"ARMOR\"FPS_AVG\""
            + "FPS_MIN\"FPS_MAX\"FPS_01PCT_LOW\"GC_TIME\"CPU\"MEMORY\"PING\"FPS_1PCT_LOW\"FRAMETIME\""
            + "FPS\"MSPT\"TPS\"moves\":[[\"\"style\":\"LEGACY\",\"anchorCorner\":\"BOTTOM_LEFT\"TOP_RIGHT\""
            + "BOTTOM_RIGHT\",\"anchorFracX\":0.0,\"anchorFracY\":0.0\"statSettings\":{\"renderAsGraph\":true}"
            + "\"statEnabled\":{\"TPS\":false,\"MSPT\":false,\"FPS\":true,[{\"name\":\"List ")
            .getBytes(StandardCharsets.UTF_8);

    private ShareCode() {
    }

    public static String encode(String json) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
        try {
            deflater.setDictionary(WORDS);
            deflater.setInput(json.getBytes(StandardCharsets.UTF_8));
            deflater.finish();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] chunk = new byte[1024];
            while (!deflater.finished()) bytes.write(chunk, 0, deflater.deflate(chunk));
            return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
        } finally {
            deflater.end();
        }
    }

    /** The JSON inside a code. Throws IllegalArgumentException if it isn't a usable code. */
    public static String decode(String code) {
        // Chat apps wrap long lines.
        String text = code == null ? "" : code.replaceAll("\\s", "");
        if (!text.startsWith(PREFIX) || text.length() > MAX_CODE) {
            throw new IllegalArgumentException("not a MineTuner share code");
        }
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(Base64.getUrlDecoder().decode(text.substring(PREFIX.length())));
            ByteArrayOutputStream json = new ByteArrayOutputStream();
            byte[] chunk = new byte[1024];
            while (!inflater.finished()) {
                int n = inflater.inflate(chunk);
                if (n == 0 && inflater.needsDictionary()) {
                    inflater.setDictionary(WORDS);
                } else if (n == 0 && !inflater.finished()) {
                    throw new IllegalArgumentException("damaged share code");
                }
                json.write(chunk, 0, n);
                if (json.size() > MAX_JSON) throw new IllegalArgumentException("share code too large");
            }
            return json.toString(StandardCharsets.UTF_8);
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("damaged share code", e);
        } finally {
            inflater.end();
        }
    }
}
