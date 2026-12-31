package bottled.minetuner.config;

import bottled.minetuner.core.SmartRules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Lists saved before conditions existed always show, and conditions persist. */
class SmartRulesUpgradeTest {

    @TempDir
    Path dir;

    @Test
    void oldAndBrokenListsHaveNoConditions() throws IOException {
        Path file = dir.resolve("minetuner.json");
        Files.writeString(file, "{\"nextId\":2,\"lists\":[{\"id\":0},{\"id\":1,\"smart\":null}]}");
        MineTunerConfig.setConfigPathSupplier(() -> file);

        MineTunerConfig config = MineTunerConfig.getInstance();
        assertEquals(0, config.lists.get(0).smart.count());
        assertEquals(0, config.lists.get(1).smart.count());

        SmartRules rules = config.lists.get(1).smart;
        rules.inDimension = true;
        rules.dimension = SmartRules.Dimension.END;
        rules.matchAny = true;
        config.save();
        SmartRules loaded = MineTunerConfig.load().lists.get(1).smart;
        assertTrue(loaded.inDimension);
        assertEquals(SmartRules.Dimension.END, loaded.dimension);
        assertTrue(loaded.matchAny);
    }

    @Test
    void duplicatesKeepTheirOwnConditions() {
        MineTunerConfig.setConfigPathSupplier(() -> dir.resolve("copy.json"));
        MineTunerConfig config = MineTunerConfig.getInstance();
        config.lists.get(0).smart.multiplayer = true;
        MineTunerConfig.StatListConfig copy = config.duplicateList(config.lists.get(0).id);
        assertTrue(copy.smart.multiplayer);
        copy.smart.multiplayer = false;
        assertTrue(config.lists.get(0).smart.multiplayer);
    }
}
