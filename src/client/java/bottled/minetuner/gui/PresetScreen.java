package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.Preset;
import bottled.minetuner.gui.render.ListPreviewRenderer;
import bottled.minetuner.hud.HudShapes;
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

    // 4 px grid. Inner radius = outer radius - padding.
    private static final int MARGIN = 8, PADDING = 8, GAP = 4;
    private static final int RADIUS = 12, INNER_RADIUS = RADIUS - PADDING;
    private static final int PANEL_W = 176, TITLE_H = 16, CARD_H = 28, BUTTON_H = 20;

    private static final Preset[] PRESETS = Preset.values();
    private static final int PANEL_H =
            PADDING * 2 + TITLE_H + PRESETS.length * (CARD_H + GAP) + GAP + BUTTON_H;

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
        HudShapes.roundedRect(g, x, panelY(), PANEL_W, PANEL_H, RADIUS, 0xF0101318);
        g.text(font, I18n.get("gui.minetuner.preset.title"), innerX, panelY() + PADDING + 2,
                ModernPalette.VALUE, false);

        for (int i = 0; i < PRESETS.length; i++) {
            boolean active = PRESETS[i] == selected;
            String key = "gui.minetuner.preset." + PRESETS[i].name().toLowerCase(Locale.ROOT);
            int y = rowY(i);
            HudShapes.roundedRect(g, innerX, y, innerW, CARD_H, INNER_RADIUS,
                    active ? ModernPalette.ACCENT : isOver(mx, my, i) ? 0x30FFFFFF : 0x14FFFFFF);
            g.text(font, I18n.get(key), innerX + 8, y + 5, ModernPalette.VALUE, false);
            g.text(font, I18n.get(key + ".desc"), innerX + 8, y + 16,
                    active ? ModernPalette.VALUE : ModernPalette.LABEL, false);
        }

        int done = PRESETS.length;
        HudShapes.roundedRect(g, innerX, rowY(done), innerW, BUTTON_H, INNER_RADIUS,
                isOver(mx, my, done) ? 0x40FFFFFF : 0x24FFFFFF);
        g.centeredText(font, I18n.get("gui.minetuner.preset.done"), x + PANEL_W / 2, rowY(done) + 6,
                ModernPalette.VALUE);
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
