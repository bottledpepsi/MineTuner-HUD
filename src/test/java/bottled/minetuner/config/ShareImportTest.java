package bottled.minetuner.config;

import bottled.minetuner.core.ShareCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ShareImportTest {

    @TempDir
    Path dir;

    @BeforeEach
    void usePath() {
        MineTunerConfig.setConfigPathSupplier(() -> dir.resolve("minetuner.json"));
    }

    @AfterEach
    void resetPath() {
        MineTunerConfig.setConfigPathSupplier(() -> {
            throw new IllegalStateException("config path not set");
        });
    }

    @Test
    void importAddsCopiesAndKeepsExistingLists() {
        MineTunerConfig cfg = MineTunerConfig.load();
        MineTunerConfig.StatListConfig original = cfg.lists.get(0);
        original.name = "Mine";
        original.textScale = 1.25f;
        original.anchorCorner = MineTunerConfig.Corner.BOTTOM_RIGHT;

        assertEquals(1, cfg.importLists(cfg.shareCode(List.of(original))));

        assertEquals(2, cfg.lists.size());
        assertSame(original, cfg.lists.get(0));
        MineTunerConfig.StatListConfig added = cfg.lists.get(1);
        assertNotEquals(original.id, added.id);
        assertEquals("Mine", added.name);
        assertEquals(1.25f, added.textScale);
        assertEquals(MineTunerConfig.Corner.BOTTOM_RIGHT, added.anchorCorner);
        assertEquals(original.getVisibleStats(), added.getVisibleStats());
    }

    @Test
    void hostileValuesAreRepaired() {
        MineTunerConfig cfg = MineTunerConfig.load();
        String code = ShareCode.encode("{\"lists\":[null,{\"textScale\":1e9,\"statOrder\":null,"
                + "\"statSettings\":{\"FPS\":null},\"anchorFracX\":50}]}");
        assertEquals(1, cfg.importLists(code));
        MineTunerConfig.StatListConfig added = cfg.lists.get(1);
        assertTrue(added.textScale <= cfg.textScaleMax);
        assertEquals(1.0, added.anchorFracX);
        assertNotNull(added.getStatSettings(MineTunerConfig.Stat.FPS));
    }

    @Test
    void badCodesChangeNothing() {
        MineTunerConfig cfg = MineTunerConfig.load();
        for (String bad : new String[]{"nope", ShareCode.encode("[]"), ShareCode.encode("{}"),
                ShareCode.encode("{{{")}) {
            assertThrows(IllegalArgumentException.class, () -> cfg.importLists(bad), bad);
        }
        assertEquals(1, cfg.lists.size());
    }
}
