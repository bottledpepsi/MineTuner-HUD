package bottled.minetuner.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScenarioFilesTest {

    private final Scenario scenario = new Scenario("a", 1.5f, 0, 2560, 1440, -1, 8192,
            List.of(new Scenario.Measured("shaders off", 1, .5f, "card")));

    @Test
    void saves(@TempDir Path dir) throws IOException {
        ScenarioFiles.save(dir.resolve("s.json"), List.of(scenario));
        assertEquals(List.of(scenario), ScenarioFiles.load(dir.resolve("s.json")));
    }

    @Test
    void sharesWithoutMeasurements() {
        Scenario read = ScenarioFiles.decode(ScenarioFiles.encode(scenario));
        assertEquals(1.5f, read.gpuSpeed());
        assertEquals(List.of(), read.measured());
        String code = ScenarioFiles.encode(scenario);
        assertThrows(IllegalArgumentException.class, () -> ScenarioFiles.decode(code + "0"));
        assertThrows(IllegalArgumentException.class, () -> ScenarioFiles.decode("hello"));
    }

    @Test
    void anEstimateReadsAsARun(@TempDir Path dir) throws IOException {
        Path run = ScenarioFiles.saveEstimate(dir, new float[]{10, 20}, scenario, "x");
        assertArrayEquals(new float[]{10, 20}, BenchmarkRuns.frametimes(run), .01f);
        assertTrue(ScenarioFiles.isEstimate(run));
        assertTrue(BenchmarkRuns.label(run).endsWith("(estimate)"));
    }
}
