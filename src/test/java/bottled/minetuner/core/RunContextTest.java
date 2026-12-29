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
    void oldRunsAndDamagedRowsStillOpen(@TempDir Path run) throws IOException {
        assertEquals(RunContext.EMPTY, RunContext.read(run));
        Files.writeString(run.resolve("context.csv"), "at_ms,gpu\n1,2\nx,,,,,,,,,,,,,\n");
        Files.writeString(run.resolve("meta.json"), "{");
        assertEquals(RunContext.EMPTY, RunContext.read(run));
    }
}
