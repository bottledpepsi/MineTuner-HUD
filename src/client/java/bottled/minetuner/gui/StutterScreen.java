package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.Ago;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.hud.HudShapes;
import bottled.minetuner.hud.HudText;
import bottled.minetuner.sample.StutterMonitor;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;

/**
 * Recent hitches in plain words: how long the frame took, when, and what else happened in
 * it. Those are coincidences, and the screen says so.
 */
public class StutterScreen extends Screen {

    private static final int MARGIN = 8, PADDING = Ui.PADDING, MAX_W = 340, LINE = 10, GAP = 4, DONE_W = 80;

    private int scroll;
    private int contentH;
    private final long openedAt = System.nanoTime();

    public StutterScreen() {
        super(Component.translatable("gui.minetuner.stutter.heading"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        MineTunerConfig.getInstance().flushSave();
        Minecraft.getInstance().gui.setScreen(new MineTunerGuiScreen());
    }

    private int cardW() {
        return Math.min(MAX_W, width - MARGIN * 2);
    }

    /** Each hitch's description as wrapped to the current width. */
    private final Map<StutterMonitor.Stutter, List<String>> wrapped = new HashMap<>();
    private int wrappedW;

    private int innerX() {
        return (width - cardW()) / 2 + PADDING;
    }

    private int innerW() {
        return cardW() - PADDING * 2;
    }

    private int doneX() {
        return (width - DONE_W) / 2;
    }

    private int doneY() {
        return height - MARGIN - PADDING - Ui.CONTROL_H;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        g.fill(0, 0, width, height, 0x80000000);
        Ui.enter(g, openedAt);
        Ui.card(g, innerX() - PADDING, MARGIN, cardW(), height - MARGIN * 2);
        int x = innerX(), w = innerW();
        int y = MARGIN + PADDING;
        if (!MineTunerConfig.getInstance().stutterDetector) {
            y = paragraph(g, I18n.get("gui.minetuner.stutter.off"), x, y, w, ModernPalette.VALUE) + GAP;
        }
        y = paragraph(g, I18n.get("gui.minetuner.stutter.note"), x, y, w, ModernPalette.WARN);
        drawEntries(g, x, y + GAP, w, doneY() - GAP * 2 - y);

        Ui.button(g, font, I18n.get("gui.minetuner.preset.done"), doneX(), doneY(), DONE_W, Ui.CONTROL_H,
                Ui.isOver(mx, my, doneX(), doneY(), DONE_W, Ui.CONTROL_H));
        Ui.entered(g);
        super.extractRenderState(g);
    }

    private void drawEntries(GuiGraphicsExtractor g, int x, int top, int w, int h) {
        if (h < LINE) return;
        scroll = Math.max(0, Math.min(scroll, contentH - h));
        g.enableScissor(x, top, x + w, top + h);
        HudShapes.clip(x, top, w, h);
        int y = top - scroll;
        long now = System.nanoTime();
        if (w != wrappedW) {
            wrapped.clear();
            wrappedW = w;
        }
        for (StutterMonitor.Stutter stutter : StutterMonitor.recent()) {
            List<String> also = wrapped.computeIfAbsent(stutter, s -> wrap(sameFrame(s), w - PADDING * 2));
            int height = entryHeight(also);
            // Entries wholly outside the clipped area only take up their space.
            if (y + height > top && y < top + h) drawEntry(g, stutter, also, now, x, y, w);
            y += height + GAP;
        }
        if (y == top - scroll) {
            y = paragraph(g, I18n.get("gui.minetuner.stutter.none"), x, y, w, ModernPalette.LABEL);
        }
        contentH = y + scroll - top;
        HudShapes.unclip();
        g.disableScissor();
    }

    private static int entryHeight(List<String> also) {
        return PADDING + LINE * (1 + also.size());
    }

    /** Draws one hitch. */
    private void drawEntry(GuiGraphicsExtractor g, StutterMonitor.Stutter stutter, List<String> also, long now,
                           int x, int y, int w) {
        long secondsAgo = Math.max(0, (now - stutter.nanos()) / 1_000_000_000L);
        int h = entryHeight(also);
        Ui.surface(g, x, y, w, h, false, false);
        int ty = y + PADDING / 2;
        String title = I18n.get("gui.minetuner.stutter.title", Math.round(stutter.frameMs()));
        Ui.text(g, font, title, x + PADDING, ty, w - PADDING * 2, ModernPalette.VALUE);
        int after = HudText.width(font, title);
        Ui.text(g, font, " \u00b7 " + ago(secondsAgo), x + PADDING + after, ty, w - PADDING * 2 - after,
                ModernPalette.LABEL);
        for (int i = 0; i < also.size(); i++) {
            Ui.text(g, font, also.get(i), x + PADDING, ty + LINE * (1 + i), w - PADDING * 2, ModernPalette.VALUE);
        }
    }

    private static String ago(long seconds) {
        Ago ago = Ago.of(seconds);
        return I18n.get("gui.minetuner.stutter.ago." + ago.unit(), ago.count());
    }

    private static String sameFrame(StutterMonitor.Stutter stutter) {
        List<String> seen = new ArrayList<>();
        if (stutter.pauses() > 0) seen.add(I18n.get("gui.minetuner.stutter.pause", stutter.pauseMs()));
        if (stutter.cycles() > 0) seen.add(I18n.get("gui.minetuner.stutter.cycle"));
        if (stutter.chunks() > 0) seen.add(I18n.get("gui.minetuner.stutter.chunks", stutter.chunks()));
        if (seen.isEmpty()) return I18n.get("gui.minetuner.stutter.nothing");
        String line = String.join(", ", seen);
        return Character.toUpperCase(line.charAt(0)) + line.substring(1);
    }

    private List<String> wrap(String text, int max) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            String longer = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && HudText.width(font, longer) > max) {
                lines.add(line);
                line = word;
            } else {
                line = longer;
            }
        }
        lines.add(line);
        return lines;
    }

    private int paragraph(GuiGraphicsExtractor g, String text, int x, int y, int w, int color) {
        for (String line : wrap(text, w)) {
            Ui.text(g, font, line, x, y, w, color);
            y += LINE;
        }
        return y;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int mx = (int) event.x();
            int my = (int) event.y();
            if (Ui.isOver(mx, my, doneX(), doneY(), DONE_W, Ui.CONTROL_H)) {
                onClose();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll -= (int) Math.round(verticalAmount * LINE * 2);
        return true;
    }
}
