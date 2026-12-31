package bottled.minetuner.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.zip.CRC32;

/**
 * Text that can be pasted into a chat. The lists are entropy coded (rANS with an unbounded
 * state) into one big number, a check byte is appended, and the result is written in base 64.
 * Each setting has a type, so no names are sent, and likely values cost a fraction of a bit.
 *
 * <p>The format version is not written out; the check byte is computed over it, so
 * {@link #version} can tell which one a string was made with.
 */
public final class ShareCode {

    static final int VERSION = 5;
    /** Version 4 had 64 stat slots and picked order names from exactly the 52 stats of its day. */
    private static final int V4_SLOTS = 64, V4_NAMES = 52;
    private static final String DIGITS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    /** Codes come from other people, so unpacking is not bounded by their say-so. */
    private static final int MAX_CODE = 16 * 1024;

    /** Decoded template limits, which the editor shares. */
    public static final int MAX_LINES = 64, MAX_LINE_CHARS = 512;
    /** A tiny code can expand enormously, so the work done and the arrays built are capped. */
    private static final int MAX_SYMBOLS = 100_000, MAX_ITEMS = 256;

    // Everything below is part of the format: only ever append, and keep the radices.
    private static final List<String> STATS = List.of(("TPS MSPT FPS FRAMETIME FPS_AVG FPS_MIN FPS_MAX FPS_1PCT_LOW "
            + "FPS_01PCT_LOW PING MEMORY CPU ENTITIES CHUNKS RENDERED_SECTIONS COORDS X Y Z FACING YAW PITCH SPEED "
            + "GC_TIME BIOME LIGHT_LEVEL DIMENSION HEALTH HUNGER SATURATION ARMOR AIR XP_LEVEL XP_PROGRESS GAME_MODE "
            + "SELECTED_SLOT HELD_ITEM WEATHER DIFFICULTY SKY_LIGHT BLOCK_LIGHT CAN_SEE_SKY PLAYERS_ONLINE "
            + "DISTANCE_FROM_SPAWN CHUNK_POS VERTICAL_SPEED LOOKING_AT MOVING GPU_TEMP GPU_CLOCK GPU_USAGE VRAM_USED "
            + "RENDER_DIST SIM_DIST SERVER_VIEW RESOLUTION SHADERS MODS MC_VERSION LOADER JAVA OS "
            + "SPRINTING SNEAKING MOVE_STATE VEHICLE MOUNT_HP ATTACK_CD BREAK_PROGRESS "
            + "ABSORPTION XP_NEXT XP_TOTAL EFFECTS DEATHS_SESSION "
            + "DURABILITY ARMOR_DUR OFFHAND STACK_SIZE EMPTY_SLOTS COOLDOWNS "
            + "CLOCK GAME_TIME DAY SESSION")
            .split(" "));
    private static final Map<String, Integer> STAT_NUMBERS = IntStream.range(0, STATS.size()).boxed()
            .collect(Collectors.toUnmodifiableMap(STATS::get, i -> i));

    private static int statNumber(String name) {
        return STAT_NUMBERS.getOrDefault(name, -1);
    }

    /** Radix for stat numbers. Fixed, so appending a stat keeps older codes readable. */
    private static final int STAT_SLOTS = 256;

    private interface Type {
        void write(JsonElement value, Writer out);

        JsonElement read(Reader in);
    }

    private static final Type BOOL = bool(8), LIKELY = bool(15);
    private static final Type INT = of((v, out) -> out.signed(v.getAsInt()), in -> new JsonPrimitive(in.signed()));
    private static final Type DECIMAL = of((v, out) -> {
        BigDecimal number = v.getAsBigDecimal().stripTrailingZeros();
        // More than 9 digits means float noise or a huge value; 9 is all a float holds.
        number = number.round(new java.math.MathContext(9));
        out.signed(number.scale());
        out.signed(number.unscaledValue().intValueExact());
    }, in -> {
        int scale = in.signed();
        return new JsonPrimitive(new BigDecimal(BigInteger.valueOf(in.signed()), scale));
    });
    private static final Type COLOR = of((v, out) -> {
        int color = v.getAsInt();
        boolean opaque = color >>> 24 == 0xFF;
        out.bit(opaque, 12);
        out.uniform(color & 0xFFFF, 1 << 16);
        out.uniform(color >>> 16 & 0xFF, 1 << 8);
        if (!opaque) out.uniform(color >>> 24, 1 << 8);
    }, in -> {
        boolean opaque = in.bit(12);
        int color = in.uniform(1 << 16) | in.uniform(1 << 8) << 16;
        return new JsonPrimitive(color | (opaque ? 0xFF : in.uniform(1 << 8)) << 24);
    });

    private static final Type GRAPH = object(0,
            "showPanelBackground", BOOL, "showGridlines", BOOL, "showPeakMarkers", BOOL,
            "valueDisplay", choice("NONE CURRENT MIN_CURRENT_MAX"), "smoothing", INT, "autoScale", BOOL,
            "fixedMin", DECIMAL, "fixedMax", DECIMAL, "width", INT, "height", INT,
            "window", choice("SECONDS_15 SECONDS_30 SECONDS_60"),
            "colorMode", choice("CURRENT_THRESHOLD PER_SEGMENT_THRESHOLD FIXED_ACCENT GRADIENT"),
            "accentColor", COLOR);
    private static final Type SETTINGS = object(1,
            "renderAsGraph", LIKELY, "showPrefix", BOOL, "decimals", INT, "graphStyle", GRAPH);
    private static final Type THRESHOLD = object(3, "enabled", LIKELY, "goodMin", DECIMAL, "warnMin", DECIMAL);

    private static final Type LIST = list(STAT_SLOTS, STAT_SLOTS);
    private static final Type LIST_V4 = list(V4_SLOTS, V4_NAMES);

    private static Type list(int slots, int names) {
        return object(3,
                // Most stats are off by default, so a change is nearly always "on" past the first three.
                "statEnabled", byStat(slots, (stat, v, out) -> out.bit(v.getAsBoolean() == stat >= 3, 15),
                        (stat, in) -> new JsonPrimitive(in.bit(15) == stat >= 3)),
                "statSettings", byStat(slots, (stat, v, out) -> SETTINGS.write(v, out), (stat, in) -> SETTINGS.read(in)),
                "moves", moves(slots),
                "statThresholds", byStat(slots, (stat, v, out) -> THRESHOLD.write(v, out), (stat, in) -> THRESHOLD.read(in)),
                "style", choice("LEGACY MODERN"), "showBackground", BOOL, "textShadow", BOOL,
                "modernTheme", choice("CLASSIC MINIMAL HIGH_CONTRAST"),
                "cardColor", COLOR, "edgeColor", COLOR, "shadowColor", COLOR, "shadowFollowsToggle", BOOL,
                "useCustomColor", BOOL, "overrideColor", COLOR, "overrideFillColor", COLOR,
                "overrideOutlineColor", COLOR, "textScale", DECIMAL, "paddingX", INT, "paddingY", INT,
                "useTemplate", BOOL, "templateLines", strings(), "statOrder", names(names));
    }

    private ShareCode() {
    }

    public static String encode(String json) {
        Writer out = new Writer();
        for (JsonElement list : JsonParser.parseString(json).getAsJsonArray()) {
            if (!list.isJsonObject()) continue;
            out.bit(true, 8);
            LIST.write(list, out);
        }
        out.bit(false, 8);
        BigInteger payload = out.pack();
        return text(payload.shiftLeft(8).or(BigInteger.valueOf(check(VERSION, payload))));
    }

    /** A packed number and its check byte in base 64. What-If codes are written the same way. */
    static String text(BigInteger number) {
        StringBuilder code = new StringBuilder();
        for (; number.signum() > 0; number = number.shiftRight(6)) code.append(DIGITS.charAt(number.intValue() & 63));
        return code.reverse().toString();
    }

    /** The JSON inside a code. Throws IllegalArgumentException if it isn't a usable code. */
    public static String decode(String code) {
        // Chat apps wrap long lines.
        String text = code == null ? "" : code.replaceAll("\\s", "");
        BigInteger number = number(text);
        int version = version(number);
        if (version < 0) throw new IllegalArgumentException("not a MineTuner share code");
        Reader in = new Reader(number.shiftRight(8));
        Type list = version == VERSION ? LIST : LIST_V4;
        JsonArray lists = new JsonArray();
        try {
            while (in.bit(8)) lists.add(list.read(in));
        } catch (IndexOutOfBoundsException e) { // a number naming no stat or field
            throw new IllegalArgumentException("damaged share code", e);
        }
        if (in.state.signum() != 0) throw new IllegalArgumentException("damaged share code");
        return lists.toString();
    }

    static BigInteger number(String text) {
        if (text.isEmpty() || text.length() > MAX_CODE || text.charAt(0) == DIGITS.charAt(0)) {
            throw new IllegalArgumentException("not a MineTuner share code");
        }
        BigInteger number = BigInteger.ZERO;
        for (char c : text.toCharArray()) {
            int digit = DIGITS.indexOf(c);
            if (digit < 0) throw new IllegalArgumentException("not a MineTuner share code");
            number = number.shiftLeft(6).or(BigInteger.valueOf(digit));
        }
        return number;
    }

    /**
     * The format a code was made with, or -1 if none. A new format takes the next number and is
     * tested for here; older numbers keep their own readers.
     */
    private static int version(BigInteger number) {
        int stored = number.intValue() & 0xFF;
        BigInteger payload = number.shiftRight(8);
        if (stored == check(VERSION, payload)) return VERSION;
        return stored == check(4, payload) ? 4 : -1;
    }

    static int check(int version, BigInteger payload) {
        CRC32 crc = new CRC32();
        crc.update(4);
        crc.update(payload.toByteArray());
        // CRC32 of a different version byte can collide in its low 8 bits, so later versions flip bits instead.
        return ((int) crc.getValue() ^ (version == 4 ? 0 : 0x5A)) & 0xFF;
    }

    // --- rANS: symbols are read in the order written; each costs log2(total / frequency) bits ---

    static final class Writer {
        private int[] starts = new int[256];
        private int[] frequencies = new int[256];
        private int[] totals = new int[256];
        private int count;

        void symbol(int start, int frequency, int total) {
            if (count == starts.length) {
                starts = Arrays.copyOf(starts, count * 2);
                frequencies = Arrays.copyOf(frequencies, count * 2);
                totals = Arrays.copyOf(totals, count * 2);
            }
            starts[count] = start;
            frequencies[count] = frequency;
            totals[count] = total;
            count++;
        }

        void uniform(int value, int radix) {
            if (value < 0 || value >= radix) throw new IllegalStateException("value out of range: " + value);
            symbol(value, 1, radix);
        }

        /** A yes/no whose "yes" is expected {@code sixteenths} times out of 16. "No" sits first, so is free at the end. */
        void bit(boolean value, int sixteenths) {
            symbol(value ? 16 - sixteenths : 0, value ? sixteenths : 16 - sixteenths, 16);
        }

        /** Exp-Golomb: small numbers are short, any int fits. */
        void number(int value) {
            long shifted = (value & 0xFFFFFFFFL) + 1;
            int width = 63 - Long.numberOfLeadingZeros(shifted);
            for (int i = 0; i < width; i++) bit(true, 8);
            bit(false, 8);
            for (int i = width - 1; i >= 0; i--) uniform((int) (shifted >>> i & 1), 2);
        }

        void signed(int value) {
            number(value << 1 ^ value >> 31);
        }

        BigInteger pack() {
            BigInteger state = BigInteger.ZERO;
            for (int i = count - 1; i >= 0; i--) {
                BigInteger[] split = state.divideAndRemainder(BigInteger.valueOf(frequencies[i]));
                state = split[0].multiply(BigInteger.valueOf(totals[i]))
                        .add(split[1].add(BigInteger.valueOf(starts[i])));
            }
            return state;
        }
    }

    static final class Reader {
        BigInteger state;
        private int symbols;

        Reader(BigInteger state) {
            this.state = state;
        }

        /** Where in 0..total the next symbol lies; follow with {@link #take}. */
        int peek(int total) {
            return state.mod(BigInteger.valueOf(total)).intValue();
        }

        void take(int start, int frequency, int total) {
            if (++symbols > MAX_SYMBOLS) throw new IllegalArgumentException("damaged share code");
            state = state.divide(BigInteger.valueOf(total)).multiply(BigInteger.valueOf(frequency))
                    .add(BigInteger.valueOf(peek(total) - start));
        }

        int uniform(int radix) {
            int value = peek(radix);
            take(value, 1, radix);
            return value;
        }

        boolean bit(int sixteenths) {
            boolean value = peek(16) >= 16 - sixteenths;
            take(value ? 16 - sixteenths : 0, value ? sixteenths : 16 - sixteenths, 16);
            return value;
        }

        int number() {
            int width = 0;
            while (bit(8)) {
                if (++width > 32) throw new IllegalArgumentException("damaged share code");
            }
            long value = 1;
            for (int i = 0; i < width; i++) value = value << 1 | uniform(2);
            return (int) (value - 1);
        }

        int signed() {
            int value = number();
            return value >>> 1 ^ -(value & 1);
        }
    }

    // --- Types ---

    private static Type of(java.util.function.BiConsumer<JsonElement, Writer> write,
                           java.util.function.Function<Reader, JsonElement> read) {
        return new Type() {
            public void write(JsonElement value, Writer out) {
                write.accept(value, out);
            }

            public JsonElement read(Reader in) {
                return read.apply(in);
            }
        };
    }

    private static Type bool(int sixteenths) {
        return of((v, out) -> out.bit(v.getAsBoolean(), sixteenths),
                in -> new JsonPrimitive(in.bit(sixteenths)));
    }

    private static Type choice(String names) {
        List<String> all = List.of(names.split(" "));
        return of((v, out) -> out.uniform(all.indexOf(v.getAsString()), all.size()),
                in -> new JsonPrimitive(all.get(in.uniform(all.size()))));
    }

    /**
     * A set of numbers below {@code slots}, sent in ascending order. Each is picked only from
     * those above the last, so the order costs nothing.
     */
    private static <T> void writeSet(TreeMap<Integer, T> set, int slots, Writer out,
                                     java.util.function.BiConsumer<Integer, T> value) {
        int next = 0;
        for (var entry : set.entrySet()) {
            out.bit(true, 8);
            out.uniform(entry.getKey() - next, slots - next);
            value.accept(entry.getKey(), entry.getValue());
            next = entry.getKey() + 1;
        }
        out.bit(false, 8);
    }

    private static void readSet(Reader in, int slots, java.util.function.IntConsumer item) {
        int next = 0;
        while (in.bit(8)) {
            if (next >= slots) throw new IllegalArgumentException("damaged share code");
            int key = next + in.uniform(slots - next);
            item.accept(key);
            next = key + 1;
        }
    }

    /**
     * An object with known fields. Each gets a "present" bit, weighted to the odds of it having
     * changed: even for the first {@code usual} fields, 1 in 16 for the rest, so an unchanged
     * setting costs under a tenth of a bit. A new field needs a new format version.
     */
    private static Type object(int usual, Object... namesAndTypes) {
        return of((v, out) -> {
            JsonObject object = v.getAsJsonObject();
            for (int i = 0; i < namesAndTypes.length; i += 2) {
                JsonElement value = object.get((String) namesAndTypes[i]);
                // Nulls and unknown fields mean "leave the default".
                boolean present = value != null && !value.isJsonNull();
                out.bit(present, i / 2 < usual ? 8 : 1);
                if (present) ((Type) namesAndTypes[i + 1]).write(value, out);
            }
        }, in -> {
            JsonObject object = new JsonObject();
            for (int i = 0; i < namesAndTypes.length; i += 2) {
                if (in.bit(i / 2 < usual ? 8 : 1)) {
                    object.add((String) namesAndTypes[i], ((Type) namesAndTypes[i + 1]).read(in));
                }
            }
            return object;
        });
    }

    private interface StatWriter {
        void write(int stat, JsonElement value, Writer out);
    }

    private static Type byStat(int slots, StatWriter write, java.util.function.BiFunction<Integer, Reader, JsonElement> read) {
        return of((v, out) -> {
            TreeMap<Integer, JsonElement> present = new TreeMap<>();
            for (var entry : v.getAsJsonObject().entrySet()) {
                int stat = statNumber(entry.getKey());
                if (stat >= 0 && !entry.getValue().isJsonNull()) present.put(stat, entry.getValue());
            }
            writeSet(present, slots, out, (stat, value) -> write.write(stat, value, out));
        }, in -> {
            JsonObject object = new JsonObject();
            readSet(in, slots, stat -> object.add(STATS.get(stat), read.apply(stat, in)));
            return object;
        });
    }

    /** Stat moves, whose target positions only ever rise: each is sent as the gap since the last. */
    private static Type moves(int slots) {
        return of((v, out) -> {
            int next = 0;
            for (JsonElement move : v.getAsJsonArray()) {
                JsonArray pair = move.getAsJsonArray();
                int at = pair.get(1).getAsInt();
                out.bit(true, 8);
                out.uniform(statNumber(pair.get(0).getAsString()), slots);
                out.number(at - next);
                next = at + 1;
            }
            out.bit(false, 8);
        }, in -> {
            JsonArray moves = new JsonArray();
            for (int next = 0; in.bit(8); ) {
                if (moves.size() >= MAX_ITEMS) throw new IllegalArgumentException("damaged share code");
                JsonArray move = new JsonArray();
                move.add(STATS.get(in.uniform(slots)));
                int at = next + in.number();
                move.add(at);
                moves.add(move);
                next = at + 1;
            }
            return moves;
        });
    }

    /** Stat names by number. The radix may exceed the stats that exist, leaving room to append. */
    private static Type names(int radix) {
        return of((v, out) -> {
            for (JsonElement item : v.getAsJsonArray()) {
                out.bit(true, 15);
                out.uniform(statNumber(item.getAsString()), radix);
            }
            out.bit(false, 15);
        }, in -> {
            JsonArray array = new JsonArray();
            while (in.bit(15)) {
                if (array.size() >= MAX_ITEMS) throw new IllegalArgumentException("damaged share code");
                array.add(STATS.get(in.uniform(radix)));
            }
            return array;
        });
    }

    /**
     * Template text. An adaptive model: characters already seen in these lines get cheaper.
     * Symbol 0 ends a line, 1..95 are printable ASCII, 96 announces any other code point.
     */
    private static Type strings() {
        return of((v, out) -> {
            Model model = new Model();
            for (JsonElement line : v.getAsJsonArray()) {
                out.bit(true, 8);
                line.getAsString().codePoints().forEach(c -> {
                    int symbol = c >= 32 && c < 127 ? c - 31 : 96;
                    out.symbol(model.below(symbol), model.count[symbol], model.total);
                    model.add(symbol);
                    if (symbol == 96) out.number(c);
                });
                out.symbol(0, model.count[0], model.total);
                model.add(0);
            }
            out.bit(false, 8);
        }, in -> {
            Model model = new Model();
            JsonArray lines = new JsonArray();
            while (in.bit(8)) {
                if (lines.size() >= MAX_LINES) throw new IllegalArgumentException("damaged share code");
                StringBuilder line = new StringBuilder();
                while (true) {
                    int total = model.total, slot = in.peek(total), symbol = 0, start = 0;
                    while (start + model.count[symbol] <= slot) start += model.count[symbol++];
                    in.take(start, model.count[symbol], total);
                    model.add(symbol);
                    if (symbol == 0) break;
                    if (line.length() >= MAX_LINE_CHARS) throw new IllegalArgumentException("damaged share code");
                    line.appendCodePoint(symbol == 96 ? in.number() : symbol + 31);
                }
                lines.add(line.toString());
            }
            return lines;
        });
    }

    /** How often each symbol has been seen, with the sum kept as it changes. */
    private static final class Model {
        final int[] count = new int[97];
        int total = count.length;

        Model() {
            Arrays.fill(count, 1);
        }

        /** The combined count of every symbol before this one. */
        int below(int symbol) {
            int sum = 0;
            for (int i = 0; i < symbol; i++) sum += count[i];
            return sum;
        }

        void add(int symbol) {
            count[symbol] += 32;
            total += 32;
        }
    }
}
