package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.hud.HudShapes;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Settings for the whole mod. Every change applies at once. */
public class SettingsScreen extends Screen {

    private static final int MARGIN = 8, PADDING = Ui.PADDING, MAX_W = 260, ROW_H = 20, GAP = 4;
    private static final int CONTROL_W = 96, DONE_W = 80, TITLE_H = 16;

    private final Screen parent;
    private final long openedAt = System.nanoTime();
    private int scroll;

    /** {@code parent} is where Done and Escape go; null closes the menu. */
    public SettingsScreen(Screen parent) {
        super(Component.translatable("gui.minetuner.settings.title"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        MineTunerConfig.getInstance().flushSave();
        Minecraft.getInstance().gui.setScreen(parent);
    }

    private static String text(String key) {
        return I18n.get("gui.minetuner." + key);
    }

    private List<Row> rows() {
        MineTunerConfig config = MineTunerConfig.getInstance();
        List<Row> rows = new ArrayList<>();
        rows.add(toggle("lists", "bar.show_lists", config.overlayEnabled,
                () -> config.overlayEnabled = !config.overlayEnabled));
        rows.add(toggle("font", "panel.vanilla_font", config.vanillaFont,
                () -> config.vanillaFont = !config.vanillaFont));
        rows.add(toggle("motion", "panel.reduce_motion", config.reduceMotion,
                () -> config.reduceMotion = !config.reduceMotion));
        rows.add(toggle("stutters", "stutter.detect", config.stutterDetector,
                () -> config.stutterDetector = !config.stutterDetector));
        rows.add(new Row("theme", text("settings.default_theme"), new Row.Segmented(
                List.of(config.resolveDefaultTheme().name), 0, i -> nextDefaultTheme(config))));
        return rows;
    }

    private static Row toggle(String id, String key, boolean on, Runnable flip) {
        return new Row(id, text(key), new Row.Toggle(on, flip));
    }

    private static void nextDefaultTheme(MineTunerConfig config) {
        List<String> names = new ArrayList<>(config.themes.keySet());
        config.defaultThemeName = names.get((names.indexOf(config.defaultThemeName) + 1) % names.size());
    }

    // --- Geometry, shared by drawing and hit testing ---

    private int cardW() {
        return Math.min(MAX_W, width - MARGIN * 2);
    }

    private int innerX() {
        return (width - cardW()) / 2 + PADDING;
    }

    private int innerW() {
        return cardW() - PADDING * 2;
    }

    private int bodyH(int rows) {
        int room = height - MARGIN * 2 - PADDING * 2 - TITLE_H - Ui.CONTROL_H - GAP * 2;
        return Math.min(rows * ROW_H, room);
    }

    private int cardH(int rows) {
        return PADDING * 2 + TITLE_H + bodyH(rows) + GAP * 2 + Ui.CONTROL_H;
    }

    private int cardY(int rows) {
        return (height - cardH(rows)) / 2;
    }

    private int bodyY(int rows) {
        return cardY(rows) + PADDING + TITLE_H;
    }

    private int doneX() {
        return (width - DONE_W) / 2;
    }

    private int doneY(int rows) {
        return bodyY(rows) + bodyH(rows) + GAP * 2;
    }

    // --- Drawing ---

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        List<Row> rows = rows();
        int count = rows.size();
        float in = Ui.motion(openedAt);
        g.fill(0, 0, width, height, Math.round(0x80 * in) << 24);

        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(0f, Math.round((1f - in) * 12f));
        HudShapes.opacity(in);
        Ui.card(g, innerX() - PADDING, cardY(count), cardW(), cardH(count));
        Ui.text(g, font, text("settings.title"), innerX(), cardY(count) + PADDING, innerW(), ModernPalette.VALUE);

        int top = bodyY(count), h = bodyH(count);
        scroll = Math.max(0, Math.min(scroll, count * ROW_H - h));
        g.enableScissor(innerX(), top, innerX() + innerW(), top + h);
        HudShapes.clip(innerX(), top, innerW(), h);
        for (int i = 0; i < count; i++) {
            drawRow(g, mx, my >= top && my < top + h ? my : -1, rows.get(i), top + i * ROW_H - scroll);
        }
        HudShapes.unclip();
        g.disableScissor();

        Ui.button(g, font, text("preset.done"), doneX(), doneY(count), DONE_W, Ui.CONTROL_H,
                Ui.isOver(mx, my, doneX(), doneY(count), DONE_W, Ui.CONTROL_H));
        HudShapes.opacity(1f);
        pose.popMatrix();
        super.extractRenderState(g);
    }

    private int controlX() {
        return innerX() + innerW() - CONTROL_W;
    }

    private void drawRow(GuiGraphicsExtractor g, int mx, int my, Row row, int y) {
        int x = innerX();
        if (row.control() instanceof Row.Toggle toggle) {
            Ui.text(g, font, row.label(), x, y + 4, innerW() - Ui.TOGGLE_W - GAP, ModernPalette.LABEL);
            Ui.toggle(g, x + innerW() - Ui.TOGGLE_W, y + 2, toggle.on(), 1f);
        } else if (row.control() instanceof Row.Segmented choice) {
            // One choice at a time: a button that steps through them.
            Ui.text(g, font, row.label(), x, y + 4, innerW() - CONTROL_W - GAP, ModernPalette.LABEL);
            Ui.button(g, font, choice.labels().get(0), controlX(), y, CONTROL_W, Ui.CONTROL_H,
                    Ui.isOver(mx, my, controlX(), y, CONTROL_W, Ui.CONTROL_H));
        }
    }

    // --- Input ---

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int mx = (int) event.x();
            int my = (int) event.y();
            List<Row> rows = rows();
            int count = rows.size();
            if (Ui.isOver(mx, my, doneX(), doneY(count), DONE_W, Ui.CONTROL_H)) {
                onClose();
                return true;
            }
            if (Ui.isOver(mx, my, innerX(), bodyY(count), innerW(), bodyH(count))) {
                int index = (my - bodyY(count) + scroll) / ROW_H;
                if (index < count) clickRow(mx, rows.get(index));
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void clickRow(int mx, Row row) {
        if (row.control() instanceof Row.Toggle toggle) toggle.flip().run();
        else if (row.control() instanceof Row.Segmented choice && mx >= controlX()) choice.pick().accept(0);
        else return;
        MineTunerConfig.getInstance().requestSave();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll -= (int) Math.round(verticalAmount * ROW_H);
        return true;
    }
}
