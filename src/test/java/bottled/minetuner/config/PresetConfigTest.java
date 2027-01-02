package bottled.minetuner.config;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.core.Preset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PresetConfigTest {

    @AfterEach
    void resetPath() {
        MineTunerConfig.setConfigPathSupplier(() -> {
            throw new IllegalStateException("config path not set");
        });
    }

    @Test
    void firstRunAppliesEveryPresetAsOneModernList(@TempDir Path dir) {
        MineTunerConfig.setConfigPathSupplier(() -> dir.resolve("minetuner.json"));
        MineTunerConfig cfg = MineTunerConfig.load();
        assertTrue(cfg.presetPending);
        for (Preset preset : Preset.values()) {
            cfg.applyPreset(preset);
            assertEquals(1, cfg.lists.size());
            MineTunerConfig.StatListConfig list = cfg.lists.get(0);
            assertEquals(MineTunerConfig.ListStyle.MODERN, list.style);
            assertEquals(preset.stats, list.getVisibleStats().stream().map(Enum::name).toList());
            for (String name : preset.stats) {
                assertEquals(preset.graphs.contains(name),
                        list.getStatSettings(Stat.valueOf(name)).renderAsGraph, name);
            }
        }
    }

    @Test
    void unfinishedChoiceIsOfferedAgain(@TempDir Path dir) {
        MineTunerConfig.setConfigPathSupplier(() -> dir.resolve("minetuner.json"));
        MineTunerConfig.load();
        assertTrue(MineTunerConfig.load().presetPending);
    }

    @Test
    void existingConfigKeepsItsLists(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("minetuner.json");
        try (InputStream in = getClass().getResourceAsStream("/golden/minetuner-old-format.json")) {
            assertNotNull(in, "fixture missing");
            Files.copy(in, file);
        }
        MineTunerConfig.setConfigPathSupplier(() -> file);
        MineTunerConfig cfg = MineTunerConfig.load();
        assertFalse(cfg.presetPending);
        List<MineTunerConfig.StatListConfig> before = List.copyOf(cfg.lists);
        cfg.applyPreset(Preset.MINIMAL);
        assertEquals(before, cfg.lists);
    }
}
