package bottled.minetuner.config;

import bottled.minetuner.config.MineTunerConfig.GpuSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class GpuSourceMigrationTest {

    @TempDir
    Path dir;

    @AfterEach
    void reset() {
        MineTunerConfig.setConfigPathSupplier(() -> {
            throw new IllegalStateException("config path not set");
        });
    }

    private MineTunerConfig load(String lists, String global) throws IOException {
        Path file = dir.resolve("minetuner.json");
        if (lists != null) Files.writeString(file, lists);
        if (global != null) Files.writeString(dir.resolve("minetuner-global.json"), global);
        MineTunerConfig.setConfigPathSupplier(() -> file);
        return MineTunerConfig.load();
    }

    @Test
    void lhmUsersMoveToAuto() throws IOException {
        MineTunerConfig cfg = load("{\"hardwareSensorsEnabled\":true}", null);
        assertEquals(GpuSource.AUTO, cfg.gpuSource);
        assertTrue(cfg.usesOshi());
        assertTrue(cfg.usesLhm());
        assertTrue(Files.readString(dir.resolve("minetuner-global.json")).contains("\"gpuSource\": \"AUTO\""));
    }

    @Test
    void lhmUsersMoveToAutoWhenOnlyTheGlobalFileRemains() throws IOException {
        assertEquals(GpuSource.AUTO, load(null, "{\"hardwareSensorsEnabled\":true}").gpuSource);
    }

    @Test
    void everyoneElseStaysOff() throws IOException {
        MineTunerConfig cfg = load(null, null);
        assertEquals(GpuSource.OFF, cfg.gpuSource);
        assertFalse(cfg.usesOshi());
        assertFalse(cfg.usesLhm());
    }

    @Test
    void anExplicitChoiceSurvivesAndBadValuesAreRepaired() throws IOException {
        assertEquals(GpuSource.OFF,
                load("{}", "{\"hardwareSensorsEnabled\":true,\"gpuSource\":\"OFF\"}").gpuSource);
        MineTunerConfig cfg = load("{}", "{\"gpuSource\":\"NVML\",\"gpuName\":null}");
        assertEquals(GpuSource.OFF, cfg.gpuSource);
        assertEquals("", cfg.gpuName);
    }
}
