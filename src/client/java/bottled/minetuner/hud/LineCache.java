package bottled.minetuner.hud;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.TimedSeries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;


public record LineCache(List<List<TemplateEngine.ColoredRun>> runs,
                        List<LineCache.GraphEntry> graphEntries, List<LineCache.RowKind> rowKinds, int listId,
                        Map<TemplateEngine.ColoredRun, Integer> textWidths) {

    /**
     * Fallback size for the empty-list placeholder.
     */
    private static final Map<Integer, LineCache> FRAME_CACHE = new HashMap<>();

    /**
     * Drops the built lines. Called once per client tick, which is as often as their values change.
     */
    public static void tickCache() {
        FRAME_CACHE.clear();
    }

    /**
     * Returns cached lines for this list, building them if needed this tick.
     */
    public static LineCache getCachedLines(MineTunerConfig.StatListConfig cfg) {
        return FRAME_CACHE.computeIfAbsent(cfg.id, id -> {
            List<List<TemplateEngine.ColoredRun>> runs = new ArrayList<>();
            List<GraphEntry> graphEntries = new ArrayList<>();
            List<RowKind> rowKinds = new ArrayList<>();
            LineBuilder.buildLines(cfg, runs, graphEntries, rowKinds);
            return new LineCache(runs, graphEntries, rowKinds, cfg.id, new IdentityHashMap<>());
        });
    }

    public int boxW(net.minecraft.client.gui.Font font) {
        return boxW(font, HudPanelChrome.PADDING_X);
    }

    public int boxW(net.minecraft.client.gui.Font font, int paddingX) {
        // Plain loops — the stream versions allocated a pipeline + lambdas twice per
        // frame per list (boxW is called for both measurement and drawing).
        long now = System.nanoTime();
        int textW = 0;
        for (int row = 0; row < runs.size(); row++) {
            int rowW = 0;
            for (int i = 0; i < runs.get(row).size(); i++) {
                rowW += slotWidth(font, row, i, now);
            }
            textW = Math.max(textW, rowW);
        }
        int graphW = 0;
        for (int i = 0; i < graphEntries.size(); i++) {
            GraphEntry e = graphEntries.get(i);
            int labelW = HudMotion.reservedWidth(listId, -1, i, font.width(e.label()) + 4, now);
            graphW = Math.max(graphW, Math.max(e.style().width, labelW));
        }
        int px = HudPanelChrome.paddingX(paddingX);
        return Math.max(textW, graphW) + px * 2;
    }

    /** Width taken by one run; values keep the width of their widest recent text. */
    int slotWidth(net.minecraft.client.gui.Font font, int row, int run, long now) {
        TemplateEngine.ColoredRun r = runs.get(row).get(run);
        // One map per built cache and font: the HUD and the editor both draw with the game's font.
        int width = textWidths.computeIfAbsent(r, key -> font.width(key.text()));
        return r.value() ? HudMotion.reservedWidth(listId, row, run, width, now) : width;
    }

    public int boxH(net.minecraft.client.gui.Font font) {
        return boxH(font, HudPanelChrome.PADDING_Y);
    }

    public int boxH(net.minecraft.client.gui.Font font, int paddingY) {
        int lineH = font.lineHeight + HudPanelChrome.ROW_GAP;
        int py = HudPanelChrome.paddingY(paddingY);
        int h = py * 2;
        for (int i = 0, g = 0; i < rowKinds.size(); i++) {
            if (rowKinds.get(i) == RowKind.GRAPH) {
                h += graphEntries.get(g).style().height + 1;
                g++;
            } else {
                h += lineH;
            }
        }
        // Each row reserves a trailing gap for the row below it; the last row has
        // none, so drop it or the box ends up bottom-heavy (more space under the
        // final row than above the first).
        if (!rowKinds.isEmpty()) {
            h -= rowKinds.get(rowKinds.size() - 1) == RowKind.GRAPH ? 1 : HudPanelChrome.ROW_GAP;
        }
        return h;
    }

    /**
     * Which underlying list a given display row pulls from.
     */
    public enum RowKind {TEXT, GRAPH}

    public record GraphEntry(Stat stat, TimedSeries series, int color, String label,
                             MineTunerConfig.GraphStyle style, MineTunerConfig.ThresholdSettings threshold) {
    }
}
