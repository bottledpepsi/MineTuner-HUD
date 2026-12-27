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
        assertEquals("List " + added.id, added.name); // names are not shared
        assertEquals(1.25f, added.textScale);
        assertEquals(MineTunerConfig.Corner.TOP_LEFT, added.anchorCorner); // placement is not shared
        assertEquals(original.getVisibleStats(), added.getVisibleStats());
    }

    @Test
    void hostileValuesAreRepaired() {
        MineTunerConfig cfg = MineTunerConfig.load();
        String code = ShareCode.encode("[null,{\"textScale\":1e9,\"statOrder\":null,"
                + "\"statSettings\":{\"FPS\":null},\"anchorFracX\":50}]");
        assertEquals(1, cfg.importLists(code));
        MineTunerConfig.StatListConfig added = cfg.lists.get(1);
        assertTrue(added.textScale <= MineTunerConfig.TEXT_SCALE_MAX);
        assertEquals(0.06, added.anchorFracX, 1e-9); // a code cannot place a list
        assertNotNull(added.getStatSettings(MineTunerConfig.Stat.FPS));
    }

    @Test
    void badCodesChangeNothing() {
        MineTunerConfig cfg = MineTunerConfig.load();
        for (String bad : new String[]{"nope", ShareCode.encode("[]"), "c!!!"}) {
            assertThrows(IllegalArgumentException.class, () -> cfg.importLists(bad), bad);
        }
        assertEquals(1, cfg.lists.size());
    }
    @Test
    void aTypicalCodeIsShortAndRebuildsEverything() {
        MineTunerConfig cfg = MineTunerConfig.load();
        MineTunerConfig.StatListConfig list = cfg.createList();
        list.name = "PvP HUD";
        list.anchorCorner = MineTunerConfig.Corner.TOP_RIGHT;
        list.anchorFracX = 0.0062;
        list.anchorFracY = 0.0125;
        for (var stat : List.of(MineTunerConfig.Stat.PING, MineTunerConfig.Stat.FPS_1PCT_LOW)) {
            list.setEnabled(stat, true);
        }
        list.statOrder.remove("PING");
        list.statOrder.add(0, "PING");
        list.statOrder.remove("FPS_1PCT_LOW");
        list.statOrder.add(3, "FPS_1PCT_LOW");
        list.getStatSettings(MineTunerConfig.Stat.FPS).renderAsGraph = true;

        String code = cfg.shareCode(List.of(list));

        assertTrue(code.length() <= 24, code.length() + " characters: " + code);
        assertSameList(cfg, list, code);
    }

    @Test
    void aHeavilyChangedListStillRebuildsExactly() {
        MineTunerConfig cfg = MineTunerConfig.load();
        MineTunerConfig.StatListConfig list = cfg.lists.get(0);
        java.util.Collections.shuffle(list.statOrder, new java.util.Random(7));
        list.style = MineTunerConfig.ListStyle.LEGACY;
        list.textScale = 0.7f;
        list.useTemplate = true;
        list.templateLines.add("&a{fps} \u00fc");
        list.getThreshold(MineTunerConfig.Stat.FPS).enabled = true;
        list.getThreshold(MineTunerConfig.Stat.FPS).goodMin = 144.5f;
        list.getStatSettings(MineTunerConfig.Stat.CPU).graphStyle.window = MineTunerConfig.GraphWindow.SECONDS_60;

        assertSameList(cfg, list, cfg.shareCode(List.of(list)));
    }

    @Test
    void hiddenStatsCostNothing() {
        MineTunerConfig cfg = MineTunerConfig.load();
        MineTunerConfig.StatListConfig list = cfg.lists.get(0);
        String before = cfg.shareCode(List.of(list));
        java.util.Collections.swap(list.statOrder, 20, 30);
        list.getStatSettings(MineTunerConfig.Stat.CPU).decimals = 4;
        assertEquals(before, cfg.shareCode(List.of(list)));
    }

    private static void assertSameList(MineTunerConfig cfg, MineTunerConfig.StatListConfig original, String code) {
        original.backFill(); // defaults a fresh list fills in lazily
        cfg.importLists(code);
        var gson = new com.google.gson.Gson();
        var expected = gson.toJsonTree(original).getAsJsonObject();
        var actual = gson.toJsonTree(cfg.lists.get(cfg.lists.size() - 1)).getAsJsonObject();
        if (!original.useTemplate) assertEquals(original.getVisibleStats(), cfg.lists.get(cfg.lists.size() - 1).getVisibleStats());
        assertEquals(original.templateLines, cfg.lists.get(cfg.lists.size() - 1).templateLines);
        var fresh = new MineTunerConfig.StatListConfig(0);
        fresh.backFill();
        var defaults = gson.toJsonTree(fresh).getAsJsonObject();
        MineTunerConfig.dropUnseen(expected, defaults);
        MineTunerConfig.dropUnseen(actual, defaults);
        for (String key : List.of("id", "name", "anchorCorner", "anchorFracX", "anchorFracY", "snapX", "snapY")) {
            expected.remove(key);
            actual.remove(key);
        }
        assertEquals(expected, actual);
    }
}
