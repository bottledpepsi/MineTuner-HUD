package bottled.minetuner.core;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.zip.CRC32;

/** Saved scenarios, their share codes, and estimates saved as runs. */
public final class ScenarioFiles {

    private static final String PREFIX = "MTW1-";
    private static final int MAX_CODE = 16 * 1024;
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

    /** Measured changes stay behind: they describe one machine. */
    public static String encode(Scenario s) {
        Scenario shared = new Scenario(s.name(), s.gpuSpeed(), s.cpuSpeed(), s.width(), s.height(), s.fpsCap(),
                s.heapMb(), List.of());
        byte[] json = new Gson().toJson(shared).getBytes(StandardCharsets.UTF_8);
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(json) + "." + check(json);
    }

    /** Throws IllegalArgumentException if it isn't a usable code. */
    public static Scenario decode(String code) {
        String text = code == null ? "" : code.replaceAll("\\s", "");
        int dot = text.lastIndexOf('.');
        if (text.length() > MAX_CODE || !text.startsWith(PREFIX) || dot < 0) {
            throw new IllegalArgumentException("not a What-If code");
        }
        byte[] json = Base64.getUrlDecoder().decode(text.substring(PREFIX.length(), dot));
        if (!check(json).equals(text.substring(dot + 1))) throw new IllegalArgumentException("damaged code");
        try {
            Scenario s = new Gson().fromJson(new String(json, StandardCharsets.UTF_8), Scenario.class);
            if (s == null) throw new IllegalArgumentException("empty code");
            return new Scenario(s.name(), s.gpuSpeed(), s.cpuSpeed(), s.width(), s.height(), s.fpsCap(),
                    s.heapMb(), List.of());
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("damaged code", e);
        }
    }

    private static String check(byte[] bytes) {
        CRC32 crc = new CRC32();
        crc.update(bytes);
        return Long.toHexString(crc.getValue());
    }

    /**
     * Writes an estimate as a run folder, so the compare screen can show it. Its name ends in "-estimate",
     * which the screen prints beside the date.
     */
    public static Path saveEstimate(Path root, float[] frames, Scenario scenario, String source) throws IOException {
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
                new Gson().toJson(java.util.Map.of("source", source, "scenario", scenario)));
        return run;
    }

    public static boolean isEstimate(Path run) {
        return run.getFileName().toString().contains(ESTIMATE);
    }
}
