package bottled.minetuner.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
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
                    .sorted(Comparator.comparing((Path d) -> d.getFileName().toString(), BenchmarkRuns::compareNames)
                            .reversed())
                    .toList();
        }
    }

    /** By the 19-character time, then by the "-2", "-10" suffix as a number. */
    private static int compareNames(String a, String b) {
        int time = a.substring(0, Math.min(19, a.length())).compareTo(b.substring(0, Math.min(19, b.length())));
        if (time != 0) return time;
        // With equal times, a longer suffix is a larger number.
        return a.length() != b.length() ? Integer.compare(a.length(), b.length()) : a.compareTo(b);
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

    /**
     * One value of {@code column} per frame of {@link #frametimes}, in the same order.
     * {@code NaN} where the run has none, such as a CPU reading that wasn't available.
     */
    public static float[] readings(Path run, int column) throws IOException {
        float[] out = new float[1024];
        int n = 0;
        try (BufferedReader reader = Files.newBufferedReader(run.resolve(SAMPLES))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (!(fps(line) > 0f)) continue;
                if (n == out.length) out = Arrays.copyOf(out, n * 2);
                String[] cells = line.split(",", -1);
                out[n] = Float.NaN;
                if (column < cells.length) {
                    try {
                        out[n] = Float.parseFloat(cells[column]);
                    } catch (NumberFormatException ignored) {
                        // blank or damaged: no reading
                    }
                }
                n++;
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

    private static final DateTimeFormatter FOLDER = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final DateTimeFormatter READABLE =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm:ss", Locale.ENGLISH);

    /** A run's folder name as a date and time; a name the mod didn't make is returned as it is. */
    public static String label(Path run) {
        String name = run.getFileName().toString();
        try {
            // Two saves in one second get a "-2" style suffix after the 19 characters of the time.
            String suffix = name.length() > 19 ? " (" + name.substring(20) + ")" : "";
            return LocalDateTime.parse(name.substring(0, Math.min(19, name.length())), FOLDER).format(READABLE)
                    + suffix;
        } catch (DateTimeParseException | IndexOutOfBoundsException e) {
            return name;
        }
    }

    /** Which of two values is better: 0 or 1, or -1 if they tie or either is missing. */
    public static int better(float first, float second, boolean higherIsBetter) {
        if (Float.isNaN(first) || Float.isNaN(second) || first == second) return -1;
        return (first > second) == higherIsBetter ? 0 : 1;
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
        return columns(frametimes, 0, spanMs, n);
    }

    /** The same, for the {@code spanMs} that start {@code fromMs} into the run. */
    public static float[] columns(float[] frametimes, double fromMs, double spanMs, int n) {
        return columns(frametimes, frametimes, fromMs, spanMs, n);
    }

    /**
     * The highest of {@code values} in each time column; each value lasts as long as its frame.
     */
    public static float[] columns(float[] values, float[] frametimes, double fromMs, double spanMs, int n) {
        float[] out = new float[Math.max(0, n)];
        Arrays.fill(out, Float.NaN);
        if (n <= 0 || !(spanMs > 0)) return out;
        double start = -fromMs;
        for (int i = 0; i < frametimes.length; i++) {
            float value = values[i];
            double end = start + frametimes[i];
            if (end > 0 && start < spanMs && !Float.isNaN(value)) {
                int from = (int) Math.max(0, Math.min(n - 1, start / spanMs * n));
                int to = (int) Math.min(n - 1, Math.ceil(end / spanMs * n) - 1);
                for (int c = from; c <= Math.max(from, to); c++) {
                    if (!(out[c] >= value)) out[c] = value;
                }
            }
            start = end;
        }
        return out;
    }
}
