package bottled.minetuner.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An old-format config (no themes / overlayEnabled / hardware keys, legacy anchorDx/Dy and
 * "alignment", unknown stat names) must keep loading and normalise without exceptions.
 */
class GoldenConfigTest {

    @Test
    void oldFormatConfigLoadsAndNormalises(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("minetuner.json");
        try (InputStream in = getClass().getResourceAsStream("/golden/minetuner-old-format.json")) {
            assertNotNull(in, "fixture missing");
            Files.copy(in, file);
        }
        MineTunerConfig.setConfigPathSupplier(() -> file);
        try {
            MineTunerConfig cfg = MineTunerConfig.load();

            assertEquals(2, cfg.lists.size());
            assertTrue(cfg.overlayEnabled);
            assertFalse(cfg.hardwareSensorsEnabled);
            assertNotNull(cfg.themes.get(MineTunerConfig.BUILTIN_DEFAULT_THEME));
            assertEquals(MineTunerConfig.BUILTIN_DEFAULT_THEME, cfg.defaultThemeName);

            MineTunerConfig.StatListConfig main = cfg.lists.get(0);
            assertNull(main.anchorDx);
            assertNull(main.anchorDy);
            assertEquals(8 / 320.0, main.anchorFracX, 1e-9);
            assertEquals(12 / 240.0, main.anchorFracY, 1e-9);
            assertTrue(main.isEnabled(MineTunerConfig.Stat.TPS));
            // Every known stat has settings and an order entry after back-fill.
            for (MineTunerConfig.Stat s : MineTunerConfig.Stat.values()) {
                assertTrue(main.statOrder.contains(s.name()), s.name());
                assertNotNull(main.statSettings.get(s.name()).graphStyle);
            }

            MineTunerConfig.StatListConfig second = cfg.lists.get(1);
            assertTrue(second.statSettings.get("MEMORY").renderAsGraph);
            assertEquals(100, second.statSettings.get("MEMORY").graphStyle.width);
            // Lists saved by 1.x keep their look; lists created from now on are Modern.
            assertTrue(cfg.lists.stream().allMatch(l -> l.style == MineTunerConfig.ListStyle.LEGACY));
            MineTunerConfig.StatListConfig created = cfg.createList();
            assertEquals(MineTunerConfig.ListStyle.MODERN, created.style);
            assertEquals(MineTunerConfig.ListStyle.MODERN, cfg.duplicateList(created.id).style);
            assertEquals(MineTunerConfig.ListStyle.LEGACY, cfg.duplicateList(cfg.lists.get(0).id).style);
            cfg.lists.subList(cfg.lists.size() - 3, cfg.lists.size()).clear();
            assertEquals(1.0f, cfg.hudScale);
            // A 1.x graph has no window setting; it must pick up the default.
            assertEquals(MineTunerConfig.GraphWindow.SECONDS_30, second.statSettings.get("MEMORY").graphStyle.window);
            assertNotNull(second.anchorCorner);
        } finally {
            MineTunerConfig.setConfigPathSupplier(() -> {
                throw new IllegalStateException("config path not set");
            });
        }
    }
}
