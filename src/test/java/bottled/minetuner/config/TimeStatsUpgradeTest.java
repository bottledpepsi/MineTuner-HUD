package bottled.minetuner.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static bottled.minetuner.config.MineTunerConfig.Stat.*;
import static org.junit.jupiter.api.Assertions.*;

/** The time stats join older lists switched off, and older share codes still read the same. */
class TimeStatsUpgradeTest {

    /** Made before the time stats existed: BIOME and COOLDOWNS on, TPS moved to the end. */
    private static final String OLD_CODE = "CB4SFMPj2";

    @TempDir
    Path dir;

    @Test
    void oldListsGainTheStatsSwitchedOff() throws IOException {
        Path file = dir.resolve("minetuner.json");
        Files.writeString(file, "{\"nextId\":1,\"lists\":[{\"id\":0,\"statOrder\":[\"FPS\"]}]}");
        MineTunerConfig.setConfigPathSupplier(() -> file);

        MineTunerConfig config = MineTunerConfig.getInstance();
        for (MineTunerConfig.Stat stat : new MineTunerConfig.Stat[]{CLOCK, GAME_TIME, DAY, SESSION}) {
            assertFalse(config.lists.get(0).isEnabled(stat), stat.name());
            assertTrue(config.lists.get(0).statOrder.contains(stat.name()), stat.name());
        }
        assertFalse(config.twelveHourClock);
    }

    @Test
    void anOldShareCodeStillReads() {
        MineTunerConfig.setConfigPathSupplier(() -> dir.resolve("code.json"));
        MineTunerConfig config = MineTunerConfig.getInstance();
        assertEquals(1, config.importLists(OLD_CODE));
        MineTunerConfig.StatListConfig list = config.lists.get(config.lists.size() - 1);
        assertTrue(list.isEnabled(BIOME));
        assertTrue(list.isEnabled(COOLDOWNS));
        assertFalse(list.isEnabled(SESSION));
        assertTrue(list.statOrder.indexOf("TPS") > list.statOrder.indexOf("COOLDOWNS"));
    }
}
