package bottled.minetuner.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ToggleByNameTest {

    @TempDir
    Path dir;

    @Test
    void everyListWithTheNameFollowsTheFirst() {
        MineTunerConfig.setConfigPathSupplier(() -> dir.resolve("minetuner.json"));
        MineTunerConfig config = MineTunerConfig.getInstance();
        config.lists.get(0).name = "PvP stats";
        config.createList().name = "pvp stats";
        config.lists.get(1).visible = false;

        assertEquals(Boolean.FALSE, config.toggleListsNamed(" PVP STATS "));
        assertFalse(config.lists.get(0).visible);
        assertFalse(config.lists.get(1).visible);
        assertEquals(Boolean.TRUE, config.toggleListsNamed("pvp stats"));
        assertTrue(config.lists.get(1).visible);
        assertNull(config.toggleListsNamed("nothing"));
    }
}
