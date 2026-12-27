package bottled.minetuner.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ShadowUpgradeTest {

    @AfterEach
    void resetPath() {
        MineTunerConfig.setConfigPathSupplier(() -> {
            throw new IllegalStateException("config path not set");
        });
    }

    @Test
    void oldModernListsWithoutABackgroundKeepTheirShadowAndCanThenTurnItOff(@TempDir Path dir)
            throws IOException {
        Path file = Files.writeString(dir.resolve("minetuner.json"), "{\"lists\":["
                + "{\"id\":0,\"style\":\"MODERN\",\"showBackground\":false},"
                + "{\"id\":1,\"style\":\"MODERN\"},"
                + "{\"id\":2,\"style\":\"LEGACY\",\"showBackground\":false}]}");
        MineTunerConfig.setConfigPathSupplier(() -> file);
        MineTunerConfig config = MineTunerConfig.load();
        assertTrue(config.lists.get(0).textShadow);
        assertFalse(config.lists.get(1).textShadow);
        assertFalse(config.lists.get(2).textShadow);

        config.lists.get(0).textShadow = false;
        config.save();
        assertFalse(MineTunerConfig.load().lists.get(0).textShadow);
    }
}
