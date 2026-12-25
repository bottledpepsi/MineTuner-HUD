package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.Preset;
import bottled.minetuner.gui.render.ListPreviewRenderer;
import bottled.minetuner.hud.LineCache;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * First-run choice of a starting layout, in a side panel. Picking a card applies it at once,
 * so the HUD itself is the preview; closing keeps whatever is showing.
 */
public class PresetScreen extends Screen {

    private static final int MARGIN = 8, PADDING = Ui.PADDING, GAP = 4;
    private static final int PANEL_W = 176, TITLE_H = 16, CARD_H = 28, BUTTON_H = 20;

    private static final Preset[] PRESETS = Preset.values();
    private static final int PANEL_H =
            PADDING * 2 + TITLE_H + PRESETS.length * (CARD_H + GAP) + GAP + BUTTON_H;

    private final long shownAt = System.nanoTime();
    private Preset selected;

    public PresetScreen() {
        super(Component.translatable("gui.minetuner.preset.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false; // keeps the preview's values live in singleplayer
    }

    @Override
    public void onClose() {
        MineTunerConfig config = MineTunerConfig.getInstance();
        config.presetPending = false;
        config.save();
        super.onClose();
    }

    private int panelX() {
        return width - PANEL_W - MARGIN;
    }

    private int panelY() {
        return Math.max(0, (height - PANEL_H) / 2);
    }

    /** Top of card {@code i}; {@code PRESETS.length} is the Done button. */
    private int rowY(int i) {
        int y = panelY() + PADDING + TITLE_H + i * (CARD_H + GAP);
        return i == PRESETS.length ? y + GAP : y;
    }

    private boolean isOver(int mx, int my, int i) {
        int x = panelX() + PADDING;
        int h = i == PRESETS.length ? BUTTON_H : CARD_H;
        return mx >= x && mx < x + PANEL_W - PADDING * 2 && my >= rowY(i) && my < rowY(i) + h;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        LineCache.tickCache();
        for (MineTunerConfig.StatListConfig list : MineTunerConfig.getInstance().lists) {
            ListPreviewRenderer.drawList(g, font, list, -1, -1, false, 0, 0, width, height);
        }

        int x = panelX();
        int innerX = x + PADDING;
        int innerW = PANEL_W - PADDING * 2;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(24f * (1f - Ui.motion(shownAt)), 0f);
        Ui.card(g, x, panelY(), PANEL_W, PANEL_H);
        Ui.text(g, font, I18n.get("gui.minetuner.preset.title"), innerX, panelY() + PADDING + 2, innerW,
                ModernPalette.VALUE);

        for (int i = 0; i < PRESETS.length; i++) {
            boolean active = PRESETS[i] == selected;
            String key = "gui.minetuner.preset." + PRESETS[i].name().toLowerCase(Locale.ROOT);
            int y = rowY(i);
            Ui.surface(g, innerX, y, innerW, CARD_H, active, isOver(mx, my, i));
            Ui.text(g, font, I18n.get(key), innerX + 8, y + 5, innerW - 16, ModernPalette.VALUE);
            Ui.text(g, font, I18n.get(key + ".desc"), innerX + 8, y + 16, innerW - 16,
                    active ? ModernPalette.VALUE : ModernPalette.LABEL);
        }

        int done = PRESETS.length;
        Ui.button(g, font, I18n.get("gui.minetuner.preset.done"), innerX, rowY(done), innerW, BUTTON_H,
                isOver(mx, my, done));
        pose.popMatrix();
        super.extractRenderState(g);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int mx = (int) event.x();
            int my = (int) event.y();
            for (int i = 0; i < PRESETS.length; i++) {
                if (isOver(mx, my, i)) {
                    select(PRESETS[i]);
                    return true;
                }
            }
            if (isOver(mx, my, PRESETS.length)) {
                onClose();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Number keys pick a card, so the choice doesn't need a mouse. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        int index = event.key() - '1';
        if (index >= 0 && index < PRESETS.length) {
            select(PRESETS[index]);
            return true;
        }
        return super.keyPressed(event);
    }

    private void select(Preset preset) {
        selected = preset;
        MineTunerConfig.getInstance().applyPreset(preset);
    }
}
