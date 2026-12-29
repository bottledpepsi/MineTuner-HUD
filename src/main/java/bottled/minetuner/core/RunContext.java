package bottled.minetuner.core;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What was going on during a run: one row a second (context.csv) and the setup (meta.json). */
public record RunContext(List<Second> seconds, Meta meta) {

    public static final RunContext EMPTY = new RunContext(List.of(), null);

    /**
     * The second that ends {@code atMs} of frame time into the run. {@code gpu} and {@code thread} are how busy
     * the GPU and the render thread were, 0 to 1, or NaN if unknown. {@code shaders} is 1, 0, or -1 if unknown.
     */
    public record Second(double atMs, float gpu, float thread, int heapUsedMb, int gcPauses, int gcPauseMs,
                         int entities, int chunks, int renderDist, int simDist, int width, int height,
                         int shaders, float mspt) {
    }

    /** {@code fpsCap} is 0 when there is no limit. */
    public record Meta(String gpu, String cpu, int heapMaxMb, int fpsCap, boolean vsync) {
    }

    private static final String HEADER = "at_ms,gpu,thread,heap_used_mb,gc_pauses,gc_pause_ms,entities,chunks,"
            + "render_dist,sim_dist,width,height,shaders,mspt";

    public void write(Path run) throws IOException {
        StringBuilder csv = new StringBuilder(HEADER).append('\n');
        for (Second s : seconds) {
            csv.append(String.format(Locale.ROOT, "%.1f,%s,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%s%n",
                    s.atMs(), number(s.gpu()), number(s.thread()), s.heapUsedMb(), s.gcPauses(), s.gcPauseMs(),
                    s.entities(), s.chunks(), s.renderDist(), s.simDist(), s.width(), s.height(), s.shaders(),
                    number(s.mspt())));
        }
        Files.writeString(run.resolve("context.csv"), csv);
        if (meta != null) Files.writeString(run.resolve("meta.json"), new Gson().toJson(meta));
    }

    private static String number(float value) {
        return Float.isNaN(value) ? "" : String.format(Locale.ROOT, "%.3f", value);
    }

    /** A run saved without context reads as empty; damaged rows are skipped. */
    public static RunContext read(Path run) throws IOException {
        Path csv = run.resolve("context.csv");
        if (!Files.isRegularFile(csv)) return EMPTY;
        List<Second> seconds = new ArrayList<>();
        for (String line : Files.readAllLines(csv)) {
            String[] c = line.split(",", -1);
            if (c.length < 14) continue;
            try {
                seconds.add(new Second(Double.parseDouble(c[0]), parse(c[1]), parse(c[2]), integer(c[3]),
                        integer(c[4]), integer(c[5]), integer(c[6]), integer(c[7]), integer(c[8]), integer(c[9]),
                        integer(c[10]), integer(c[11]), integer(c[12]), parse(c[13])));
            } catch (NumberFormatException e) {
                // The header, or a damaged line.
            }
        }
        Meta meta = null;
        Path json = run.resolve("meta.json");
        if (Files.isRegularFile(json)) {
            try {
                meta = new Gson().fromJson(Files.readString(json), Meta.class);
            } catch (JsonParseException e) {
                meta = null; // damaged: the run still opens
            }
        }
        return new RunContext(List.copyOf(seconds), meta);
    }

    private static float parse(String text) {
        return text.isEmpty() ? Float.NaN : Float.parseFloat(text);
    }

    private static int integer(String text) {
        return Integer.parseInt(text.trim());
    }
}
