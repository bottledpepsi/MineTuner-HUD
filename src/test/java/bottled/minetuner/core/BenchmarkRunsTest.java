package bottled.minetuner.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BenchmarkRunsTest {

    @Test
    void sortsSameSecondSuffixesAsNumbers(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws java.io.IOException {
        for (String name : new String[]{"2026-01-01_10-00-00-2", "2026-01-01_10-00-00-10", "2026-01-01_10-00-00"}) {
            java.nio.file.Files.createDirectories(dir.resolve(name));
            java.nio.file.Files.writeString(dir.resolve(name).resolve("samples.csv"), "");
        }
        org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of("2026-01-01_10-00-00-10", "2026-01-01_10-00-00-2", "2026-01-01_10-00-00"),
                BenchmarkRuns.list(dir).stream().map(p -> p.getFileName().toString()).toList());
    }

    @Test
    void readsWhatTheReportWrites(@TempDir Path dir) throws IOException {
        float[] frames = {8f, 16f, 100f};
        float[] none = {-1f, -1f, -1f};
        try (Writer w = Files.newBufferedWriter(dir.resolve("samples.csv"))) {
            BenchmarkReport.writeCsv(w, frames, none, none, frames.length);
        }
        assertArrayEquals(frames, BenchmarkRuns.frametimes(dir), 0.05f);
        BenchmarkRuns.Samples samples = BenchmarkRuns.read(dir, 3, 99);
        assertArrayEquals(BenchmarkRuns.frametimes(dir), samples.frames(), 0f);
        assertEquals(samples.frames().length, samples.readings()[0].length);
        assertTrue(Float.isNaN(samples.readings()[1][0])); // no such column
    }

    @Test
    void listsOnlyRunsNewestFirst(@TempDir Path root) throws IOException {
        for (String name : new String[]{"2026-01-01_10-00-00", "2026-02-01_10-00-00"}) {
            Files.createDirectory(root.resolve(name));
            Files.writeString(root.resolve(name).resolve("samples.csv"), "junk\n1,2\n0,0,x\n");
        }
        Files.createDirectory(root.resolve("empty"));
        List<Path> runs = BenchmarkRuns.list(root);
        assertEquals(2, runs.size());
        assertEquals("2026-02-01_10-00-00", runs.get(0).getFileName().toString());
        assertEquals(0, BenchmarkRuns.frametimes(runs.get(0)).length);
        assertTrue(BenchmarkRuns.list(root.resolve("missing")).isEmpty());
    }

    @Test
    void columnsKeepSpikesAndStopWhenARunEnds() {
        float[] c = BenchmarkRuns.columns(new float[]{10f, 30f, 10f}, 100, 10);
        assertEquals(10f, c[0]);
        assertEquals(30f, c[1]);
        assertEquals(30f, c[3]);
        assertEquals(10f, c[4]);
        assertTrue(Float.isNaN(c[5]));
    }
    @Test
    void labelsRunsByDateAndMarksTheBetterValue() {
        assertEquals("26 Dec 2026, 14:03:05", BenchmarkRuns.label(java.nio.file.Path.of("2026-12-26_14-03-05")));
        assertEquals("26 Dec 2026, 14:03:05 (2)",
                BenchmarkRuns.label(java.nio.file.Path.of("2026-12-26_14-03-05-2")));
        assertEquals("my run", BenchmarkRuns.label(java.nio.file.Path.of("my run")));
        assertEquals(0, BenchmarkRuns.better(144f, 120f, true));
        assertEquals(1, BenchmarkRuns.better(40f, 25f, false));
        assertEquals(-1, BenchmarkRuns.better(Float.NaN, 25f, false));
        assertEquals(-1, BenchmarkRuns.better(5f, 5f, true));
    }

    @Test
    void keepsTheOtherPickerWhereItWasAfterADelete() {
        var a = java.nio.file.Path.of("a");
        var b = java.nio.file.Path.of("b");
        var c = java.nio.file.Path.of("c");
        var runs = java.util.List.of(a, b, c);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[]{0, 2}, BenchmarkRuns.afterDelete(runs, 0, c));
        // The run that moved into the gap is already in the other picker.
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[]{0, 1}, BenchmarkRuns.afterDelete(runs, 1, b));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[]{1, 0}, BenchmarkRuns.afterDelete(runs, 0, a));
        // Both pickers were on the run that went.
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[]{1, 2}, BenchmarkRuns.afterDelete(
                java.util.List.of(a, b, c), 5, java.nio.file.Path.of("gone")) );
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[]{0, 0},
                BenchmarkRuns.afterDelete(java.util.List.of(a), 1, java.nio.file.Path.of("gone")));
    }
}
