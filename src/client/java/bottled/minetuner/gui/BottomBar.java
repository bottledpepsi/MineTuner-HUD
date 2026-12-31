package bottled.minetuner.gui;

import bottled.minetuner.core.Controls;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;

import java.util.List;

/** A small row of places to go, at the bottom of the screen. */
final class BottomBar {

    private static final int PADDING = 4, GAP = 4, MARGIN = 4;
    static final int WIDTH = 316, HEIGHT = PADDING * 2 + Ui.CONTROL_H;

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
        return screenH - MARGIN - HEIGHT;
    }

    private int cellX(int screenW, int i) {
        return x(screenW) + PADDING + i * (WIDTH - PADDING * 2 + GAP) / buttons.size();
    }

    private int cellW() {
        return (WIDTH - PADDING * 2 + GAP) / buttons.size() - GAP;
    }

    void render(GuiGraphicsExtractor g, Font font, int mx, int my, int screenW, int screenH) {
        Ui.card(g, x(screenW), y(screenH), WIDTH, HEIGHT);
        int cy = y(screenH) + PADDING;
        for (int i = 0; i < buttons.size(); i++) {
            int cx = cellX(screenW, i);
            Ui.button(g, font, I18n.get("gui.minetuner." + buttons.get(i).key()), cx, cy, cellW(),
                    Ui.CONTROL_H, Ui.isOver(mx, my, cx, cy, cellW(), Ui.CONTROL_H));
        }
    }

    /** True if the click landed on the bar. */
    boolean click(int mx, int my, int screenW, int screenH) {
        if (!Ui.isOver(mx, my, x(screenW), y(screenH), WIDTH, HEIGHT)) return false;
        buttons.get(Controls.segmentAt(mx, x(screenW) + PADDING, WIDTH - PADDING * 2, buttons.size()))
                .press().run();
        return true;
    }
}
