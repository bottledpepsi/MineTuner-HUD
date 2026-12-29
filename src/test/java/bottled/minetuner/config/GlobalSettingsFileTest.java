package bottled.minetuner.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalSettingsFileTest {

    @TempDir
    Path dir;

    @AfterEach
    void tearDown() {
        MineTunerConfig.setConfigPathSupplier(() -> {
            throw new IllegalStateException("config path not set");
        });
    }

    @Test
    void failedGlobalWriteKeepsTheNewerSettings() throws IOException {
        Path lists = Files.writeString(dir.resolve("minetuner.json"), "{\"hudScale\": 1.5}");
        MineTunerConfig.setConfigPathSupplier(() -> lists);
        MineTunerConfig config = MineTunerConfig.load();

        // A folder in the way of the temporary file makes the global write fail.
        Path blocker = Files.createDirectory(dir.resolve("minetuner-global.json.tmp"));
        Files.writeString(blocker.resolve("x"), "");
        config.hudScale = 1.75f;
        config.save();

        assertEquals(1.75f, MineTunerConfig.load().hudScale);
    }

    @Test
    void settingsMoveToTheirOwnFileAndSurviveAReload() throws IOException {
        Path lists = Files.writeString(dir.resolve("minetuner.json"),
                "{\"reduceMotion\": true, \"hudScale\": 1.5, \"hardwareSensorBaseUrl\": \"http://pc:1\"}");
        MineTunerConfig.setConfigPathSupplier(() -> lists);

        MineTunerConfig.load();
        MineTunerConfig again = MineTunerConfig.load();

        assertTrue(again.reduceMotion);
        assertEquals(1.5f, again.hudScale);
        assertEquals("http://pc:1", again.hardwareSensorBaseUrl);
        assertFalse(Files.readString(lists).contains("reduceMotion"));
        assertTrue(Files.readString(dir.resolve("minetuner-global.json")).contains("reduceMotion"));
    }
}
