package bottled.minetuner.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Lists from before profiles become the first one, and no list is lost by switching. */
class ProfilesUpgradeTest {

    @TempDir
    Path dir;
    private Path file;

    @BeforeEach
    void oldFile() throws IOException {
        file = dir.resolve("minetuner.json");
        Files.writeString(file, "{\"nextId\":2,\"lists\":[{\"id\":0,\"name\":\"A\"},{\"id\":1,\"name\":\"B\"}]}");
        MineTunerConfig.setConfigPathSupplier(() -> file);
    }

    private static List<String> names(MineTunerConfig config) {
        return config.lists.stream().map(l -> l.name).toList();
    }

    @Test
    void oldListsBecomeTheFirstProfile() {
        MineTunerConfig config = MineTunerConfig.getInstance();
        assertEquals(List.of("Main"), config.profileNames());
        assertEquals(0, config.activeProfile);
        assertEquals(List.of("A", "B"), names(config));
    }

    @Test
    void eachProfileKeepsItsOwnListsAcrossSavingAndSwitching() {
        MineTunerConfig config = MineTunerConfig.getInstance();
        config.createProfile("PvP");
        assertEquals(1, config.lists.size());
        config.lists.get(0).name = "C";
        config.save();

        MineTunerConfig loaded = MineTunerConfig.load();
        assertEquals(List.of("Main", "PvP"), loaded.profileNames());
        assertEquals(1, loaded.activeProfile);
        assertEquals(List.of("C"), names(loaded));
        loaded.switchProfile(0);
        assertEquals(List.of("A", "B"), names(loaded));
        loaded.switchProfile(1);
        assertEquals(List.of("C"), names(loaded));
    }

    @Test
    void copiesAreSeparateAndIdsStayUnique() {
        MineTunerConfig config = MineTunerConfig.getInstance();
        int copy = config.duplicateProfile(0);
        assertEquals("Main copy", config.profileNames().get(copy));
        assertEquals(0, config.activeProfile);
        config.switchProfile(copy);
        assertEquals(List.of("A", "B"), names(config));
        assertTrue(config.lists.stream().allMatch(l -> l.id > 1));
        config.lists.get(0).name = "changed";
        config.switchProfile(0);
        assertEquals(List.of("A", "B"), names(config));
    }

    @Test
    void namesStayDistinctAndTheLastProfileStays() {
        MineTunerConfig config = MineTunerConfig.getInstance();
        config.deleteProfile(0);
        assertEquals(1, config.profiles.size());
        config.createProfile("main");
        assertEquals("main 2", config.profileNames().get(1));
        config.renameProfile(1, "  ");
        assertEquals("main 2", config.profileNames().get(1));
        assertEquals(1, config.findProfile("MAIN 2"));

        config.deleteProfile(1); // the one in use
        assertEquals(0, config.activeProfile);
        assertEquals(List.of("A", "B"), names(config));
    }

    @Test
    void deletingAnEarlierProfileKeepsTheOneInUse() {
        MineTunerConfig config = MineTunerConfig.getInstance();
        config.createProfile("PvP");
        config.lists.get(0).name = "C";
        config.deleteProfile(0);
        assertEquals(List.of("PvP"), config.profileNames());
        assertEquals(0, config.activeProfile);
        assertEquals(List.of("C"), names(config));
    }
}
