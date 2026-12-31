package bottled.minetuner.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Lists saved before they had an on/off switch stay on, and the switch persists. */
class ListVisibilityUpgradeTest {

    @TempDir
    Path dir;

    @Test
    void oldListsAreOnAndOffPersists() throws IOException {
        Path file = dir.resolve("minetuner.json");
        Files.writeString(file, "{\"nextId\":2,\"lists\":[{\"id\":0,\"name\":\"A\"},{\"id\":1,\"name\":\"B\"}]}");
        MineTunerConfig.setConfigPathSupplier(() -> file);

        MineTunerConfig config = MineTunerConfig.getInstance();
        assertTrue(config.lists.get(0).visible);
        assertTrue(config.lists.get(1).visible);

        config.lists.get(1).visible = false;
        config.save();
        assertFalse(MineTunerConfig.load().lists.get(1).visible);
        assertEquals(2, MineTunerConfig.load().lists.size());
    }

    @Test
    void shareCodesLeaveTheSwitchBehind() {
        MineTunerConfig.setConfigPathSupplier(() -> dir.resolve("shared.json"));
        MineTunerConfig config = MineTunerConfig.getInstance();
        config.lists.get(0).visible = false;
        config.importLists(config.shareCode(config.lists));
        assertTrue(config.lists.get(1).visible);
    }
}
