package bottled.minetuner.hud;

import bottled.minetuner.MineTunerMod;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.hud.LineCache.GraphEntry;
import bottled.minetuner.hud.LineCache.RowKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/**
 * Renders the live stat overlay using the same panel geometry as the editor preview.
 * Strictly read-only with respect to sampling: data is collected by
 * {@link bottled.minetuner.sample.SamplingDriver} on client ticks, independent of whether
 * this overlay is visible.
 */
public class MineTunerRenderer {

    /** Enable with -Dminetuner.hudTiming=true. */
    private static final boolean TIMING = Boolean.getBoolean("minetuner.hudTiming");
    private static long timedNanos;
    private static int timedFrames;

    public static void drawRows(GuiGraphicsExtractor graphics, Font font,
                                LineCache cache, int baseX, int baseY, boolean shadow) {
        drawRows(graphics, font, cache, baseX, baseY, shadow, null, -1, false,
                HudPanelChrome.PADDING_X, HudPanelChrome.PADDING_Y);
    }

    /**
     * Draws relative to a panel's top-left corner. Keeping padding local means
     * scaled panels have exactly the same composition as their 1x counterpart.
     */
    public static void drawRows(GuiGraphicsExtractor graphics, Font font, LineCache cache,
                                int baseX, int baseY, boolean shadow, Integer shadowColor, int listId,
                                boolean animate,
                                int paddingX, int paddingY) {
        int lineH = font.lineHeight + HudPanelChrome.ROW_GAP;
        int px = HudPanelChrome.paddingX(paddingX);
        int py = HudPanelChrome.paddingY(paddingY);
        int contentX = baseX + px;
        // Only graphs are sized to the box, so text-only lists needn't be measured again here.
        int contentW = cache.graphEntries().isEmpty()
                ? 0 : HudPanelChrome.contentWidth(cache.boxW(font, px), px);
        int textIdx = 0;
        int graphIdx = 0;
        int cursorY = baseY + py;
        long now = System.nanoTime();

        for (RowKind kind : cache.rowKinds()) {
            if (kind == RowKind.TEXT) {
                drawColoredRuns(graphics, font, cache, textIdx, contentX, cursorY, shadow, shadowColor, animate, now);
                textIdx++;
                cursorY += lineH;
            } else {
                GraphEntry entry = cache.graphEntries().get(graphIdx++);
                GraphRenderer.drawGraph(graphics, font, entry, contentX, cursorY, contentW, entry.style().height);
                cursorY += entry.style().height + 1;
            }
        }
    }

    private static void drawColoredRuns(GuiGraphicsExtractor graphics, Font font, LineCache cache,
                                        int row, int x, int y, boolean shadow, Integer shadowColor,
                                        boolean animate, long now) {
        List<TemplateEngine.ColoredRun> runs = cache.runs().get(row);
        int cursorX = x;
        for (int i = 0; i < runs.size(); i++) {
            TemplateEngine.ColoredRun run = runs.get(i);
            int color = run.color();
            if (animate && run.band() != 0) {
                float pulse = HudMotion.pulse(cache.listId(), row, i, run.band(), now);
                if (pulse > 0f) {
                    // Flash the new band's colour; if already drawn in it, flash towards white.
                    int target = color == run.band() ? 0xFFFFFFFF : run.band();
                    color = ColorMath.blend(color, target, pulse * 0.6f);
                }
            }
            if (shadow && shadowColor != null) {
                // Minecraft picks its own shadow color, so a chosen one is drawn by hand.
                graphics.text(font, run.text(), cursorX + 1, y + 1, ListFade.color(shadowColor), false);
                graphics.text(font, run.text(), cursorX, y, ListFade.color(color), false);
            } else {
                graphics.text(font, run.text(), cursorX, y, ListFade.color(color), shadow);
            }
            cursorX += cache.slotWidth(font, row, i, now);
        }
    }

    public void render(GuiGraphicsExtractor graphics) {
        long started = TIMING ? System.nanoTime() : 0L;
        Minecraft mc = Minecraft.getInstance();
        MineTunerConfig root = MineTunerConfig.getInstance();
        var screen = mc.gui.screen();
        if (mc.getConnection() == null) return;
        // Before the checks below: these show whatever else is hidden.
        HardwareAlerts.draw(graphics, mc.font, RecordingPill.draw(graphics, mc.font));
        if (!root.overlayEnabled || mc.getDebugOverlay().showDebugScreen()
                || screen instanceof bottled.minetuner.gui.MineTunerGuiScreen
                || screen instanceof bottled.minetuner.gui.PresetScreen)
            return;

        LineCache.tickCache();

        Font font = mc.font;
        for (MineTunerConfig.StatListConfig listCfg : root.lists) {
            if (!ListFade.begin(listCfg, listCfg.visible && !SmartLists.hides(listCfg))) continue;
            LineCache cache = LineCache.getCachedLines(listCfg);
            if (cache.rowKinds().isEmpty()) continue;

            HudStyle style = HudStyle.of(listCfg);
            int[] size = style.size(font, cache, listCfg);
            int[] pos = ListPositioner.getPosition(listCfg, graphics.guiWidth(), graphics.guiHeight(), size[0], size[1]);
            style.draw(graphics, font, cache, listCfg, pos[0], pos[1], true);
        }
        ListFade.end();
        if (TIMING) recordTiming(System.nanoTime() - started);
    }

    /** CPU time only; GPU cost has to be read from frametimes with the HUD on and off. */
    private static void recordTiming(long nanos) {
        timedNanos += nanos;
        if (++timedFrames == 600) {
            MineTunerMod.LOGGER.info("HUD CPU cost: {} us per frame (average of {})",
                    timedNanos / timedFrames / 1000, timedFrames);
            timedNanos = 0;
            timedFrames = 0;
        }
    }
}
