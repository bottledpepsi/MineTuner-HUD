package bottled.minetuner.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Text that can be pasted into a chat: the lists packed into bits, then a check byte, in
 * URL-safe Base64. The format version is not written out; the check byte is computed over
 * it, so {@link #version} can tell which one a string was made with.
 */
public final class ShareCode {

    private static final int VERSION = 3;
    /** Codes come from other people, so neither side of the unpacking is bounded by their say-so. */
    private static final int MAX_CODE = 64 * 1024;
    private static final int MAX_PACKED = 64 * 1024;
    private static final int MAX_DEPTH = 16;

    // A tag byte. Below WORD and from SMALL_INT up, it is the integer (tag - SMALL_INT).
    private static final int END = 0, TRUE = 1, FALSE = 2, STRING = 3, NUMBER = 4, OBJECT = 5, ARRAY = 6,
            NULL = 7, SMALL_INT = 8, WORD = 64;
    /** Ends a string or number: never occurs in UTF-8. */
    private static final int STOP = 0xFF;

    /** Names that cost one byte. Append only: reordering breaks every code made before. */
    private static final List<String> WORDS = List.of(("name statEnabled statOrder statSettings statThresholds moves anchorCorner anchorFracX "
            + "anchorFracY style showBackground textShadow modernTheme cardColor edgeColor shadowColor "
            + "shadowFollowsToggle useCustomColor overrideColor overrideFillColor overrideOutlineColor "
            + "textScale paddingX paddingY snapX snapY useTemplate templateLines showPrefix decimals "
            + "renderAsGraph graphStyle showPanelBackground showGridlines showPeakMarkers valueDisplay "
            + "smoothing autoScale fixedMin fixedMax width height window colorMode accentColor enabled "
            + "goodMin warnMin TOP_LEFT TOP_RIGHT BOTTOM_LEFT BOTTOM_RIGHT NONE LEFT_ON_CENTER "
            + "CENTER_ON_CENTER RIGHT_ON_CENTER TOP_ON_CENTER BOTTOM_ON_CENTER LEGACY MODERN CLASSIC "
            + "MINIMAL HIGH_CONTRAST SECONDS_15 SECONDS_30 SECONDS_60 CURRENT MIN_CURRENT_MAX "
            + "CURRENT_THRESHOLD PER_SEGMENT_THRESHOLD FIXED_ACCENT GRADIENT TPS MSPT FPS FRAMETIME "
            + "FPS_AVG FPS_MIN FPS_MAX FPS_1PCT_LOW FPS_01PCT_LOW PING MEMORY CPU ENTITIES CHUNKS "
            + "RENDERED_SECTIONS COORDS X Y Z FACING YAW PITCH SPEED GC_TIME BIOME LIGHT_LEVEL DIMENSION "
            + "HEALTH HUNGER SATURATION ARMOR AIR XP_LEVEL XP_PROGRESS GAME_MODE SELECTED_SLOT HELD_ITEM "
            + "WEATHER DIFFICULTY SKY_LIGHT BLOCK_LIGHT CAN_SEE_SKY PLAYERS_ONLINE DISTANCE_FROM_SPAWN "
            + "CHUNK_POS VERTICAL_SPEED LOOKING_AT MOVING GPU_TEMP GPU_CLOCK GPU_USAGE VRAM_USED ").split(" "));

    private ShareCode() {
    }

    public static String encode(String json) {
        Bits out = new Bits();
        for (JsonElement list : JsonParser.parseString(json).getAsJsonArray()) {
            if (!list.isJsonObject()) continue;
            out.write(1, 1);
            writeList(list.getAsJsonObject().deepCopy(), out);
        }
        out.write(0, 1);
        byte[] bytes = out.finish();
        byte[] checked = Arrays.copyOf(bytes, bytes.length + 1);
        checked[bytes.length] = check(VERSION, bytes, bytes.length);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(checked);
    }

    /** The JSON inside a code. Throws IllegalArgumentException if it isn't a usable code. */
    public static String decode(String code) {
        // Chat apps wrap long lines.
        String text = code == null ? "" : code.replaceAll("\\s", "");
        if (text.length() > MAX_CODE) {
            throw new IllegalArgumentException("not a MineTuner share code");
        }
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(text);
            int length = bytes.length - 1;
            if (version(bytes) != VERSION) {
                throw new IllegalArgumentException("not a MineTuner share code");
            }
            Bits in = new Bits(Arrays.copyOf(bytes, length));
            JsonArray lists = new JsonArray();
            while (in.read(1) == 1) lists.add(readList(in));
            return lists.toString();
        } catch (IndexOutOfBoundsException | java.nio.BufferUnderflowException e) {
            throw new IllegalArgumentException("damaged share code", e);
        }
    }

    /**
     * The format a code's bytes were made with, or -1 if none. A new format takes the next
     * number and is tested for here; older numbers keep their own readers.
     */
    private static int version(byte[] bytes) {
        int length = bytes.length - 1;
        return length > 0 && bytes[length] == check(VERSION, bytes, length) ? VERSION : -1;
    }

    private static byte check(int version, byte[] bytes, int length) {
        CRC32 crc = new CRC32();
        crc.update(version);
        crc.update(bytes, 0, length);
        return (byte) crc.getValue();
    }

    // A list is: stats switched on or off, stats drawn as graphs, stat moves, then
    // anything else as packed JSON. Each repeated item is led by a 1 bit and ended by a 0.
    private static void writeList(JsonObject list, Bits out) {
        JsonObject enabled = object(list, "statEnabled");
        for (String key : List.copyOf(enabled.keySet())) {
            JsonElement on = enabled.get(key);
            if (stat(key) < 0 || !on.isJsonPrimitive() || !on.getAsJsonPrimitive().isBoolean()) continue;
            out.write(1, 1);
            out.write(stat(key), 6);
            out.write(on.getAsBoolean() ? 1 : 0, 1);
            enabled.remove(key);
        }
        out.write(0, 1);
        if (enabled.isEmpty()) list.remove("statEnabled");

        JsonObject settings = object(list, "statSettings");
        JsonObject graph = new JsonObject();
        graph.addProperty("renderAsGraph", true);
        for (String key : List.copyOf(settings.keySet())) {
            if (stat(key) < 0 || !graph.equals(settings.get(key))) continue;
            out.write(1, 1);
            out.write(stat(key), 6);
            settings.remove(key);
        }
        out.write(0, 1);
        if (settings.isEmpty()) list.remove("statSettings");

        // Moves are ordered, so they are packed all together or not at all.
        JsonElement moves = list.get("moves");
        if (moves != null && moves.getAsJsonArray().asList().stream().allMatch(m ->
                stat(m.getAsJsonArray().get(0).getAsString()) >= 0 && m.getAsJsonArray().get(1).getAsInt() < 64)) {
            for (JsonElement move : moves.getAsJsonArray()) {
                out.write(1, 1);
                out.write(stat(move.getAsJsonArray().get(0).getAsString()), 6);
                out.write(move.getAsJsonArray().get(1).getAsInt(), 6);
            }
            list.remove("moves");
        }
        out.write(0, 1);

        out.write(list.isEmpty() ? 0 : 1, 1);
        if (list.isEmpty()) return;
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        pack(list, packed);
        byte[] rest = packed.toByteArray();
        byte[] small = deflate(rest);
        boolean deflated = small.length < rest.length;
        if (deflated) rest = small;
        out.write(deflated ? 1 : 0, 1);
        out.write(rest.length, 16);
        for (byte value : rest) out.write(value, 8);
    }

    private static JsonObject readList(Bits in) {
        JsonObject list = new JsonObject();
        JsonObject enabled = new JsonObject();
        while (in.read(1) == 1) {
            String key = statName(in.read(6));
            enabled.addProperty(key, in.read(1) == 1);
        }
        JsonObject settings = new JsonObject();
        while (in.read(1) == 1) {
            JsonObject graph = new JsonObject();
            graph.addProperty("renderAsGraph", true);
            settings.add(statName(in.read(6)), graph);
        }
        JsonArray moves = new JsonArray();
        while (in.read(1) == 1) {
            JsonArray move = new JsonArray();
            move.add(statName(in.read(6)));
            move.add(in.read(6));
            moves.add(move);
        }
        if (in.read(1) == 1) {
            boolean deflated = in.read(1) == 1;
            byte[] rest = new byte[in.read(16)];
            for (int i = 0; i < rest.length; i++) rest[i] = (byte) in.read(8);
            ByteBuffer packed = ByteBuffer.wrap(deflated ? inflate(rest) : rest);
            JsonElement json = unpack(packed, packed.get() & 0xFF, 0);
            if (!json.isJsonObject() || packed.hasRemaining()) {
                throw new IllegalArgumentException("damaged share code");
            }
            list = json.getAsJsonObject();
        }
        put(list, "statEnabled", enabled);
        put(list, "statSettings", settings);
        if (!moves.isEmpty()) list.add("moves", moves);
        return list;
    }

    private static JsonObject object(JsonObject parent, String key) {
        JsonElement child = parent.get(key);
        return child != null && child.isJsonObject() ? child.getAsJsonObject() : new JsonObject();
    }

    /** Adds the compactly coded entries back beside any that travelled in the rest. */
    private static void put(JsonObject list, String key, JsonObject entries) {
        if (entries.isEmpty()) return;
        JsonObject target = object(list, key);
        entries.entrySet().forEach(e -> target.add(e.getKey(), e.getValue()));
        list.add(key, target);
    }

    /** A stat's 6-bit number, or -1. */
    private static int stat(String name) {
        int id = WORDS.indexOf(name) - WORDS.indexOf("TPS");
        return WORDS.contains(name) && id >= 0 && id < 64 ? id : -1;
    }

    private static String statName(int id) {
        return WORDS.get(WORDS.indexOf("TPS") + id);
    }

    private static final class Bits {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final byte[] source;
        private int position, pending;

        Bits() {
            this(new byte[0]);
        }

        Bits(byte[] source) {
            this.source = source;
        }

        void write(int value, int width) {
            for (int i = width - 1; i >= 0; i--) {
                pending |= ((value >>> i) & 1) << (7 - position % 8);
                if (++position % 8 == 0) {
                    bytes.write(pending);
                    pending = 0;
                }
            }
        }

        /** Writes out a last, partly filled byte. */
        byte[] finish() {
            if (position % 8 != 0) bytes.write(pending);
            return bytes.toByteArray();
        }

        int read(int width) {
            int value = 0;
            for (int i = 0; i < width; i++, position++) {
                value = value << 1 | (source[position / 8] >>> (7 - position % 8)) & 1;
            }
            return value;
        }
    }

    private static void pack(JsonElement e, ByteArrayOutputStream out) {
        if (e.isJsonObject()) {
            out.write(OBJECT);
            for (var entry : e.getAsJsonObject().entrySet()) {
                pack(new JsonPrimitive(entry.getKey()), out);
                pack(entry.getValue(), out);
            }
            out.write(END);
        } else if (e.isJsonArray()) {
            out.write(ARRAY);
            for (JsonElement item : e.getAsJsonArray()) pack(item, out);
            out.write(END);
        } else if (e.isJsonNull()) {
            out.write(NULL);
        } else if (e.getAsJsonPrimitive().isBoolean()) {
            out.write(e.getAsBoolean() ? TRUE : FALSE);
        } else if (e.getAsJsonPrimitive().isString()) {
            int word = WORDS.indexOf(e.getAsString());
            if (word >= 0) out.write(WORD + word);
            else text(STRING, e.getAsString(), out);
        } else {
            String number = e.getAsString();
            if (number.matches("[0-9]|[1-4][0-9]|5[0-5]")) out.write(SMALL_INT + Integer.parseInt(number));
            else text(NUMBER, number, out);
        }
    }

    private static void text(int tag, String text, ByteArrayOutputStream out) {
        out.write(tag);
        out.writeBytes(text.getBytes(StandardCharsets.UTF_8));
        out.write(STOP);
    }

    private static String text(ByteBuffer in) {
        int start = in.position();
        while ((in.get() & 0xFF) != STOP) {
            // scan to the end of the text
        }
        return new String(in.array(), start, in.position() - 1 - start, StandardCharsets.UTF_8);
    }

    private static JsonElement unpack(ByteBuffer in, int tag, int depth) {
        if (depth > MAX_DEPTH) throw new IllegalArgumentException("damaged share code");
        if (tag >= WORD) return new JsonPrimitive(WORDS.get(tag - WORD));
        if (tag >= SMALL_INT) return new JsonPrimitive(tag - SMALL_INT);
        switch (tag) {
            case TRUE, FALSE:
                return new JsonPrimitive(tag == TRUE);
            case STRING:
                return new JsonPrimitive(text(in));
            case NUMBER:
                return new JsonPrimitive(new BigDecimal(text(in)));
            case NULL:
                return JsonNull.INSTANCE;
            case ARRAY: {
                JsonArray array = new JsonArray();
                for (int next; (next = in.get() & 0xFF) != END; ) array.add(unpack(in, next, depth + 1));
                return array;
            }
            case OBJECT: {
                JsonObject object = new JsonObject();
                for (int next; (next = in.get() & 0xFF) != END; ) {
                    JsonElement key = unpack(in, next, depth + 1);
                    if (!key.isJsonPrimitive()) throw new IllegalArgumentException("damaged share code");
                    object.add(key.getAsString(), unpack(in, in.get() & 0xFF, depth + 1));
                }
                return object;
            }
            default:
                throw new IllegalArgumentException("damaged share code");
        }
    }

    // Raw deflate: the zlib header and checksum would add 8 characters to every code.
    private static byte[] deflate(byte[] data) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
        try {
            deflater.setInput(data);
            deflater.finish();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] chunk = new byte[1024];
            while (!deflater.finished()) bytes.write(chunk, 0, deflater.deflate(chunk));
            return bytes.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static byte[] inflate(byte[] data) {
        Inflater inflater = new Inflater(true);
        try {
            inflater.setInput(data);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] chunk = new byte[1024];
            while (!inflater.finished()) {
                int n = inflater.inflate(chunk);
                if (n == 0 && !inflater.finished()) throw new IllegalArgumentException("damaged share code");
                bytes.write(chunk, 0, n);
                if (bytes.size() > MAX_PACKED) throw new IllegalArgumentException("share code too large");
            }
            if (inflater.getRemaining() > 0) throw new IllegalArgumentException("damaged share code");
            return bytes.toByteArray();
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("damaged share code", e);
        } finally {
            inflater.end();
        }
    }
}
