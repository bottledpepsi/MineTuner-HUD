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
    /** Holds a run's chosen name. The folder keeps its timestamp, which orders the runs. */
    private static final String NAME = "name.txt";
    public static final int NAME_MAX = 40;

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

    /** A run's frametimes, and for each column asked for, its value at each of those frames. */
    public record Samples(float[] frames, float[][] readings) {
    }

    /** Reads samples.csv once. A reading that is blank, missing or damaged is NaN. */
    public static Samples read(Path run, int... columns) throws IOException {
        float[] frames = new float[1024];
        float[][] readings = new float[columns.length][1024];
        int n = 0;
        try (BufferedReader reader = Files.newBufferedReader(run.resolve(SAMPLES))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                float fps = fps(line);
                if (!(fps > 0f)) continue; // the header, or a damaged line
                if (n == frames.length) {
                    frames = Arrays.copyOf(frames, n * 2);
                    for (int c = 0; c < readings.length; c++) readings[c] = Arrays.copyOf(readings[c], n * 2);
                }
                frames[n] = 1000f / fps;
                for (int c = 0; c < columns.length; c++) readings[c][n] = number(line, columns[c]);
                n++;
            }
        }
        for (int c = 0; c < readings.length; c++) readings[c] = Arrays.copyOf(readings[c], n);
        return new Samples(Arrays.copyOf(frames, n), readings);
    }

    public static float[] frametimes(Path run) throws IOException {
        return read(run).frames();
    }

    private static float fps(String line) {
        float fps = number(line, 2);
        return Float.isNaN(fps) ? 0f : fps;
    }

    /** The number in a line's column, found without splitting the line; NaN if there is none. */
    private static float number(String line, int column) {
        int from = 0;
        for (int i = 0; i < column; i++) {
            int comma = line.indexOf(',', from);
            if (comma < 0) return Float.NaN;
            from = comma + 1;
        }
        int to = line.indexOf(',', from);
        if (to < 0) to = line.length();
        if (from == to) return Float.NaN;
        try {
            return Float.parseFloat(line.substring(from, to));
        } catch (NumberFormatException e) {
            return Float.NaN;
        }
    }

    private static final DateTimeFormatter FOLDER = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final DateTimeFormatter READABLE =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm:ss", Locale.ENGLISH);

    /** The name given to a run, or null without one. */
    public static String customName(Path run) {
        Path file = run.resolve(NAME);
        if (!Files.isRegularFile(file)) return null;
        try {
            String name = Files.readString(file).strip();
            if (name.isEmpty()) return null;
            int line = name.indexOf('\n');
            if (line >= 0) name = name.substring(0, line).strip();
            return name.substring(0, Math.min(name.length(), NAME_MAX));
        } catch (IOException e) {
            return null; // an unreadable name only loses the name
        }
    }

    /** A blank name goes back to the date and time. */
    public static void rename(Path run, String name) throws IOException {
        if (name == null || name.isBlank()) Files.deleteIfExists(run.resolve(NAME));
        else Files.writeString(run.resolve(NAME), name.strip());
    }

    /** Removes a saved run: its files, then the folder. Refuses anything that isn't one. */
    public static void delete(Path run) throws IOException {
        if (!Files.isRegularFile(run.resolve(SAMPLES))) throw new IOException("not a saved run: " + run);
        List<Path> files;
        try (Stream<Path> inside = Files.list(run)) {
            files = inside.toList();
        }
        for (Path file : files) Files.delete(file);
        Files.delete(run);
    }

    /**
     * Where the two pickers go once a run is gone: {the one that deleted, the other}. The
     * other stays on its run; the first takes what moved into its place, avoiding a run
     * compared with itself. {@code runs} is what is left and mustn't be empty.
     */
    public static int[] afterDelete(List<Path> runs, int deletedAt, Path kept) {
        int last = runs.size() - 1;
        int other = runs.indexOf(kept);
        int next = Math.max(0, Math.min(deletedAt, last));
        if (other < 0) other = Math.min(next + 1, last);
        if (next == other && last > 0) next = next > 0 ? next - 1 : 1;
        return new int[]{next, other};
    }

    /** The chosen name, or else the date and time. A renamed estimate still says it is one. */
    public static String label(Path run) {
        String custom = customName(run);
        if (custom == null) return dateLabel(run);
        return ScenarioFiles.isEstimate(run) ? custom + " (estimate)" : custom;
    }

    /** A run's folder name as a date and time; a name the mod didn't make is returned as it is. */
    public static String dateLabel(Path run) {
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
