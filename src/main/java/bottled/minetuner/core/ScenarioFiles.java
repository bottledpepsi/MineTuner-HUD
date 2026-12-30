package bottled.minetuner.core;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.io.BufferedWriter;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Saved scenarios, their share codes, and estimates saved as runs. */
public final class ScenarioFiles {

    private static final String ESTIMATE = "-estimate";

    private ScenarioFiles() {
    }

    public static List<Scenario> load(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return List.of();
        try {
            Scenario[] all = new Gson().fromJson(Files.readString(file), Scenario[].class);
            return all == null ? List.of() : Arrays.stream(all).filter(s -> s != null).toList();
        } catch (JsonParseException e) {
            throw new IOException("damaged scenario file", e);
        }
    }

    public static void save(Path file, List<Scenario> scenarios) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, new Gson().toJson(scenarios));
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Written like a list share code. Each field is a "changed" bit, then its value. Names and measured
     * changes stay behind: they describe one machine. Changing what is written means a new check value.
     */
    public static String encode(Scenario s) {
        ShareCode.Writer out = new ShareCode.Writer();
        // Speeds travel in hundredths and heap in steps of 256 MB.
        for (float speed : new float[]{s.gpuSpeed(), s.cpuSpeed()}) {
            out.bit(speed > 0, 6);
            if (speed > 0) out.number(Math.round(speed * 100));
        }
        out.bit(s.width() > 0, 6);
        if (s.width() > 0) {
            out.number(s.width());
            out.number(s.height());
        }
        out.bit(s.fpsCap() != 0, 6);
        if (s.fpsCap() != 0) out.signed(s.fpsCap());
        out.bit(s.heapMb() > 0, 6);
        if (s.heapMb() > 0) out.number(s.heapMb() / 256);
        // Appended later; absent fields cost nothing, so earlier codes still read.
        for (int value : s.tweaks().values()) {
            out.bit(value != 0, 6);
            if (value != 0) out.signed(value);
        }
        BigInteger payload = out.pack();
        return ShareCode.text(payload.shiftLeft(8).or(BigInteger.valueOf(check(payload))));
    }

    /** Throws IllegalArgumentException if it isn't a usable code. */
    public static Scenario decode(String code) {
        // Chat apps wrap long lines.
        BigInteger number = ShareCode.number(code == null ? "" : code.replaceAll("\\s", ""));
        BigInteger payload = number.shiftRight(8);
        if ((number.intValue() & 0xFF) != check(payload)) throw new IllegalArgumentException("not a What-If code");
        ShareCode.Reader in = new ShareCode.Reader(payload);
        float gpu = in.bit(6) ? in.number() / 100f : 0;
        float cpu = in.bit(6) ? in.number() / 100f : 0;
        int width = 0, height = 0;
        if (in.bit(6)) {
            width = in.number();
            height = in.number();
        }
        int cap = in.bit(6) ? in.signed() : 0;
        int heap = in.bit(6) ? in.number() * 256 : 0;
        int[] tweaks = new int[Tweaks.NONE.values().length];
        for (int i = 0; i < tweaks.length; i++) tweaks[i] = in.bit(6) ? in.signed() : 0;
        if (in.state.signum() != 0) throw new IllegalArgumentException("damaged code");
        return new Scenario("", gpu, cpu, width, height, cap, heap, List.of(), Tweaks.of(tweaks));
    }

    /** Differs from the list codes' check, so neither kind pastes as the other. */
    private static int check(BigInteger payload) {
        return ShareCode.check(ShareCode.VERSION, payload) ^ 0xFF;
    }

    /**
     * Writes an estimate as a run folder, so the compare screen can show it. Its name ends in "-estimate",
     * which the screen prints beside the date.
     */
    public static Path saveEstimate(Path root, float[] frames, Scenario scenario, String source,
                                    Projector.Quality quality) throws IOException {
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
        Path run = root.resolve(time + ESTIMATE);
        for (int i = 2; Files.exists(run); i++) run = root.resolve(time + ESTIMATE + "-" + i);
        Files.createDirectories(run);
        float[] blank = new float[frames.length];
        Arrays.fill(blank, -1);
        try (BufferedWriter w = Files.newBufferedWriter(run.resolve("samples.csv"))) {
            BenchmarkReport.writeCsv(w, frames, blank, blank, frames.length);
        }
        Files.writeString(run.resolve("projection.json"),
                new Gson().toJson(java.util.Map.of("source", source, "scenario", scenario, "quality", quality)));
        return run;
    }

    /** The run's usual label; an estimate also says how far to trust it. */
    public static String label(Path run) {
        String label = BenchmarkRuns.label(run);
        if (!isEstimate(run)) return label;
        try {
            var saved = new Gson().fromJson(Files.readString(run.resolve("projection.json")), com.google.gson.JsonObject.class);
            var quality = saved == null ? null : saved.get("quality");
            return quality == null ? label : label + ", " + quality.getAsString().toLowerCase(Locale.ROOT);
        } catch (IOException | RuntimeException e) {
            return label; // a missing or damaged note only loses the rating
        }
    }

    public static boolean isEstimate(Path run) {
        return run.getFileName().toString().contains(ESTIMATE);
    }
}
