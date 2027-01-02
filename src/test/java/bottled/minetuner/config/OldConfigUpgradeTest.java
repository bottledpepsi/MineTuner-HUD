package bottled.minetuner.config;

import bottled.minetuner.stat.Stat;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class OldConfigUpgradeTest {

    @TempDir
    Path dir;

    @AfterEach
    void resetPath() {
        MineTunerConfig.setConfigPathSupplier(() -> {
            throw new IllegalStateException("config path not set");
        });
    }

    @Test
    void aOnePointXConfigKeepsItsListsAndLooks() throws IOException {
        // As 1.x wrote it: no style, pixel anchors, and the popup sizing keys that are now gone.
        Path file = Files.writeString(dir.resolve("minetuner.json"), "{\"nextId\":4,\"panelRowHeight\":20,"
                + "\"panelWidth\":200,\"widePanelWidth\":260,\"panelPadding\":6,\"reorderPanelMaxVisibleRows\":9,"
                + "\"lists\":[{\"id\":3,\"name\":\"Old\",\"textScale\":1.4,\"anchorDx\":32,\"anchorDy\":24,"
                + "\"statEnabled\":{\"PING\":true},\"statOrder\":[\"PING\",\"FPS\"]}]}");
        MineTunerConfig.setConfigPathSupplier(() -> file);

        MineTunerConfig.StatListConfig list = MineTunerConfig.load().lists.get(0);

        assertEquals("Old", list.name);
        assertEquals(MineTunerConfig.ListStyle.LEGACY, list.style);
        assertEquals(1.4f, list.textScale);
        assertEquals(0.1, list.anchorFracX);
        assertTrue(list.isEnabled(Stat.PING));
        assertEquals("PING", list.statOrder.get(0));
    }
}
