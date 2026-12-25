package bottled.minetuner.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Reads back benchmark runs saved by {@link BenchmarkReport} so two can be compared. */
public final class BenchmarkRuns {

    private static final String SAMPLES = "samples.csv";

    private BenchmarkRuns() {
    }

    /** Run folders under {@code root}, newest first (their names are timestamps). */
    public static List<Path> list(Path root) throws IOException {
        if (!Files.isDirectory(root)) return List.of();
        try (Stream<Path> dirs = Files.list(root)) {
            return dirs.filter(d -> Files.isRegularFile(d.resolve(SAMPLES)))
                    .sorted(Comparator.comparing((Path d) -> d.getFileName().toString()).reversed())
                    .toList();
        }
    }

    /** Frametimes in ms from a run folder, taken from the fps column. Damaged lines are skipped. */
    public static float[] frametimes(Path run) throws IOException {
        float[] out = new float[1024];
        int n = 0;
        try (BufferedReader reader = Files.newBufferedReader(run.resolve(SAMPLES))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                float fps = fps(line);
                if (!(fps > 0f)) continue; // the header, or a damaged line
                if (n == out.length) out = Arrays.copyOf(out, n * 2);
                out[n++] = 1000f / fps;
            }
        }
        return Arrays.copyOf(out, n);
    }

    private static float fps(String line) {
        String[] cells = line.split(",", 4);
        if (cells.length < 3) return 0f;
        try {
            return Float.parseFloat(cells[2]);
        } catch (NumberFormatException e) {
            return 0f;
        }
    }

    public static double totalMs(float[] frametimes) {
        double total = 0;
        for (float ms : frametimes) total += ms;
        return total;
    }

    /**
     * The longest frame in each of {@code n} equal time columns spanning {@code spanMs}, so two
     * runs share a time axis. {@code NaN} after a run ends.
     */
    public static float[] columns(float[] frametimes, double spanMs, int n) {
        float[] out = new float[Math.max(0, n)];
        Arrays.fill(out, Float.NaN);
        if (n <= 0 || !(spanMs > 0)) return out;
        double start = 0;
        for (float ms : frametimes) {
            int from = (int) Math.min(n - 1, start / spanMs * n);
            start += ms;
            int to = (int) Math.min(n - 1, Math.ceil(start / spanMs * n) - 1);
            for (int c = from; c <= Math.max(from, to); c++) {
                if (!(out[c] >= ms)) out[c] = ms;
            }
        }
        return out;
    }
}
