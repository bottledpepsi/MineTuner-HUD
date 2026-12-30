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
        String code = ScenarioFiles.encode(scenario);
        assertEquals(new Scenario("", 1.5f, 0, 2560, 1440, -1, 8192, List.of()), ScenarioFiles.decode(code));
        assertTrue(code.length() <= 20, code);
        for (int end = 1; end < code.length(); end++) {
            String cut = code.substring(0, end);
            assertThrows(IllegalArgumentException.class, () -> ScenarioFiles.decode(cut), cut);
        }
        for (String bad : new String[]{null, "", "hello", code + "0", ShareCode.encode("[{}]")}) {
            assertThrows(IllegalArgumentException.class, () -> ScenarioFiles.decode(bad), String.valueOf(bad));
        }
    }

    @Test
    void codesCarrySettings() {
        var tweaked = new Scenario("", 0, 0, 0, 0, 0, 0, List.of(), Tweaks.of(new int[]{60, 8, 5, 3, 1, 75, 90, 2, -1, 1, 50, 75, 32, 40, 150, 10}));
        assertEquals(tweaked, ScenarioFiles.decode(ScenarioFiles.encode(tweaked)));
    }

    @Test
    void anEstimateReadsAsARun(@TempDir Path dir) throws IOException {
        Path run = ScenarioFiles.saveEstimate(dir, new float[]{10, 20}, scenario, "x", Projector.Quality.ROUGH);
        assertTrue(ScenarioFiles.label(run).endsWith("(estimate), rough"), ScenarioFiles.label(run));
        assertArrayEquals(new float[]{10, 20}, BenchmarkRuns.frametimes(run), .01f);
        assertTrue(ScenarioFiles.isEstimate(run));
        assertTrue(BenchmarkRuns.label(run).endsWith("(estimate)"));
    }
}
