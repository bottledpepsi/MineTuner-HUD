package bottled.minetuner.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Text that can be pasted into a chat: a prefix, then gzipped JSON in URL-safe Base64. */
public final class ShareCode {

    private static final String PREFIX = "MT1:";
    /** Codes come from other people, so neither side of the unpacking is unbounded. */
    private static final int MAX_CODE = 64 * 1024;
    private static final int MAX_JSON = 256 * 1024;

    private ShareCode() {
    }

    public static String encode(String json) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (OutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(json.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e); // writing to memory
        }
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }

    /** The JSON inside a code. Throws IllegalArgumentException if it isn't a usable code. */
    public static String decode(String code) {
        // Chat apps wrap long lines.
        String text = code == null ? "" : code.replaceAll("\\s", "");
        if (!text.startsWith(PREFIX) || text.length() > MAX_CODE) {
            throw new IllegalArgumentException("not a MineTuner share code");
        }
        byte[] packed = Base64.getUrlDecoder().decode(text.substring(PREFIX.length()));
        try (InputStream gzip = new GZIPInputStream(new ByteArrayInputStream(packed))) {
            byte[] json = gzip.readNBytes(MAX_JSON + 1);
            if (json.length > MAX_JSON) throw new IllegalArgumentException("share code too large");
            return new String(json, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalArgumentException("damaged share code", e);
        }
    }
}
