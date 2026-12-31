package bottled.minetuner.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Renaming and deleting saved runs. */
class BenchmarkRunsManageTest {

    @TempDir
    Path root;

    private Path run(String folder) throws IOException {
        Path run = Files.createDirectory(root.resolve(folder));
        Files.writeString(run.resolve("samples.csv"), "");
        return run;
    }

    @Test
    void aNameChangesTheLabelButNotTheOrder() throws IOException {
        Path older = run("2026-01-01_10-00-00"), newer = run("2026-01-02_10-00-00");
        BenchmarkRuns.rename(older, "  Zebra test ");
        assertEquals("Zebra test", BenchmarkRuns.label(older));
        assertEquals(List.of(newer, older), BenchmarkRuns.list(root));
        BenchmarkRuns.rename(older, " ");
        assertEquals("1 Jan 2026, 10:00:00", BenchmarkRuns.label(older));
    }

    @Test
    void aRenamedEstimateStillSaysSo() throws IOException {
        Path estimate = run("2026-01-01_10-00-00-estimate");
        BenchmarkRuns.rename(estimate, "New GPU");
        assertTrue(ScenarioFiles.isEstimate(estimate));
        assertEquals("New GPU (estimate)", BenchmarkRuns.label(estimate));
        assertEquals("New GPU (estimate)", ScenarioFiles.label(estimate));
    }

    @Test
    void deleteRemovesOnlyThatRun() throws IOException {
        Path gone = run("2026-01-01_10-00-00"), kept = run("2026-01-02_10-00-00");
        BenchmarkRuns.rename(gone, "x");
        BenchmarkRuns.delete(gone);
        assertFalse(Files.exists(gone));
        assertEquals(List.of(kept), BenchmarkRuns.list(root));
    }

    @Test
    void anythingElseIsNotDeleted() throws IOException {
        Path other = Files.createDirectory(root.resolve("photos"));
        Files.writeString(other.resolve("keep.txt"), "x");
        assertThrows(IOException.class, () -> BenchmarkRuns.delete(other));
        assertTrue(Files.exists(other.resolve("keep.txt")));
    }
}
