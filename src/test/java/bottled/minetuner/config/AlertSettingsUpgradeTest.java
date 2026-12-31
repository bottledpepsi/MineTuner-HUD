package bottled.minetuner.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Alerts start off for existing players, persist globally and never choose a GPU source. */
class AlertSettingsUpgradeTest {

    @TempDir
    Path dir;

    @Test
    void offByDefaultAndSavedWithTheGlobalSettings() throws IOException {
        Path file = dir.resolve("minetuner.json");
        Files.writeString(file, "{\"nextId\":1,\"lists\":[{\"id\":0}]}");
        MineTunerConfig.setConfigPathSupplier(() -> file);

        MineTunerConfig config = MineTunerConfig.getInstance();
        assertFalse(config.alertGpuTemp || config.alertHeap || config.alertVram || config.alertSound);

        config.alertGpuTemp = true;
        config.alertGpuTempC = 500;
        config.save();
        assertEquals(MineTunerConfig.GpuSource.OFF, config.gpuSource);
        assertFalse(config.alertsWantGpu());
        assertTrue(Files.readString(dir.resolve("minetuner-global.json")).contains("alertGpuTemp"));
        assertFalse(Files.readString(file).contains("alertGpuTemp"));

        MineTunerConfig loaded = MineTunerConfig.load();
        assertTrue(loaded.alertGpuTemp);
        assertEquals(MineTunerConfig.ALERT_TEMP_MAX, loaded.alertGpuTempC);
    }
}
