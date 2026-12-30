package bottled.minetuner.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RunContextTest {

    @Test
    void readsBackWhatItWrote(@TempDir Path run) throws IOException {
        RunContext context = new RunContext(
                List.of(new RunContext.Second(1000, 0.5f, Float.NaN, 900, 1, 12, 40, 300, 12, 8, 1920, 1080, -1, 3f)),
                new RunContext.Meta("GPU", "CPU", 4096, 0, false));
        context.write(run);
        assertEquals(context, RunContext.read(run));
    }

    @Test
    void keepsTheExtraReadings(@TempDir Path run) throws IOException {
        var extra = RunContext.Extra.of(new float[]{64, 2500, 3000, 8192, .5f, 900, 4, 1, 2, 3, 1, 0, 250, 1, 90, 3});
        RunContext context = new RunContext(
                List.of(new RunContext.Second(1000, 1, 1, 900, 0, 0, 7, 300, 12, 8, 1920, 1080, 0, 3, extra)),
                new RunContext.Meta("GPU", "CPU", 4096, 0, false, 16384, "Some Pack.zip"));
        context.write(run);
        assertEquals(context, RunContext.read(run));
    }

    /** Runs saved before the extra columns. */
    @Test
    void reads14ColumnRows(@TempDir Path run) throws IOException {
        Files.writeString(run.resolve("context.csv"), "1000.0,0.5,0.5,900,0,0,7,300,12,8,1920,1080,0,3\n");
        assertEquals(RunContext.Extra.NONE, RunContext.read(run).seconds().get(0).extra());
    }

    @Test
    void oldRunsAndDamagedRowsStillOpen(@TempDir Path run) throws IOException {
        assertEquals(RunContext.EMPTY, RunContext.read(run));
        Files.writeString(run.resolve("context.csv"), "at_ms,gpu\n1,2\nx,,,,,,,,,,,,,\n");
        Files.writeString(run.resolve("meta.json"), "{");
        assertEquals(RunContext.EMPTY, RunContext.read(run));
    }
}
