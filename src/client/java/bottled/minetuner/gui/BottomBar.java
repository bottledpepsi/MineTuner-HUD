package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.Controls;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;

import java.util.List;

/** Settings for the whole mod, just above the hotbar: switches on top, places to go below. */
final class BottomBar {

    static final int WIDTH = 272, HEIGHT = Ui.PADDING * 2 + Ui.CONTROL_H * 2 + 4;
    private static final int GAP = 4, HOTBAR = 26;

    /** A button on the lower row. */
    record Button(String key, Runnable press) {
    }

    private final List<Button> buttons;

    BottomBar(List<Button> buttons) {
        this.buttons = buttons;
    }

    static int x(int screenW) {
        return (screenW - WIDTH) / 2;
    }

    static int y(int screenH) {
        return screenH - HOTBAR - HEIGHT;
    }

    private static int cellX(int screenW, int i, int count) {
        return x(screenW) + Ui.PADDING + i * (WIDTH - Ui.PADDING * 2 + GAP) / count;
    }

    private static int cellW(int count) {
        return (WIDTH - Ui.PADDING * 2 + GAP) / count - GAP;
    }

    private static int switchY(int screenH) {
        return y(screenH) + Ui.PADDING;
    }

    private static int buttonY(int screenH) {
        return switchY(screenH) + Ui.CONTROL_H + GAP;
    }

    void render(GuiGraphicsExtractor g, Font font, int mx, int my, int screenW, int screenH) {
        MineTunerConfig config = MineTunerConfig.getInstance();
        Ui.card(g, x(screenW), y(screenH), WIDTH, HEIGHT);
        boolean[] on = {config.overlayEnabled, config.vanillaFont, config.reduceMotion};
        String[] switches = {"bar.show_lists", "panel.vanilla_font", "panel.reduce_motion"};
        for (int i = 0; i < switches.length; i++) {
            int cx = cellX(screenW, i, switches.length), w = cellW(switches.length);
            Ui.surface(g, cx, switchY(screenH), w, Ui.CONTROL_H, on[i],
                    Ui.isOver(mx, my, cx, switchY(screenH), w, Ui.CONTROL_H));
            Ui.centered(g, font, I18n.get("gui.minetuner." + switches[i]), cx + w / 2, switchY(screenH) + 4,
                    w - 2, 0xFFFFFFFF);
        }
        for (int i = 0; i < buttons.size(); i++) {
            int cx = cellX(screenW, i, buttons.size()), w = cellW(buttons.size());
            Ui.button(g, font, I18n.get("gui.minetuner." + buttons.get(i).key()), cx, buttonY(screenH), w,
                    Ui.CONTROL_H, Ui.isOver(mx, my, cx, buttonY(screenH), w, Ui.CONTROL_H));
        }
    }

    /** True if the click landed on the bar. */
    boolean click(int mx, int my, int screenW, int screenH) {
        if (!Ui.isOver(mx, my, x(screenW), y(screenH), WIDTH, HEIGHT)) return false;
        int inner = x(screenW) + Ui.PADDING, innerW = WIDTH - Ui.PADDING * 2;
        if (my >= switchY(screenH) && my < switchY(screenH) + Ui.CONTROL_H) {
            flip(Controls.segmentAt(mx, inner, innerW, 3));
        } else if (my >= buttonY(screenH) && my < buttonY(screenH) + Ui.CONTROL_H) {
            buttons.get(Controls.segmentAt(mx, inner, innerW, buttons.size())).press().run();
        }
        return true;
    }

    private static void flip(int which) {
        MineTunerConfig config = MineTunerConfig.getInstance();
        if (which == 0) config.overlayEnabled = !config.overlayEnabled;
        else if (which == 1) config.vanillaFont = !config.vanillaFont;
        else config.reduceMotion = !config.reduceMotion;
        config.requestSave();
    }
}
