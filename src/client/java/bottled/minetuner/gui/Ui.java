package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.Controls;
import bottled.minetuner.core.EditBuffer;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.hud.HudShapes;
import bottled.minetuner.hud.HudText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The shared card, button, toggle, segmented control and slider, on a 4 px grid. */
final class Ui {

    // Inner radius = outer radius - padding.
    static final int PADDING = 8, RADIUS = 12, INNER_RADIUS = RADIUS - PADDING;
    static final int CONTROL_H = 16;
    static final int TOGGLE_W = 24;

    static final int CARD = 0xF0101318;
    private static final int FILL = 0x14FFFFFF, HOVER = 0x30FFFFFF;

    private Ui() {
    }

    /** 0 to 1 since {@code startedAt}, or 1 at once with Reduce motion. */
    static float motion(long startedAt) {
        return MineTunerConfig.getInstance().reduceMotion ? 1f : Controls.spring(System.nanoTime() - startedAt);
    }

    static void card(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        HudShapes.roundedRect(g, x, y, w, h, RADIUS, CARD);
    }

    /** A clickable surface; {@code active} marks the current choice. */
    static void surface(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean active, boolean hovered) {
        HudShapes.roundedRect(g, x, y, w, h, INNER_RADIUS,
                active ? ModernPalette.ACCENT : hovered ? HOVER : FILL);
    }

    /** A button waiting for a second press that will delete something. */
    static void danger(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        HudShapes.roundedRect(g, x, y, w, h, INNER_RADIUS, ModernPalette.BAD);
    }

    static void button(GuiGraphicsExtractor g, Font font, String label, int x, int y, int w, int h,
                       boolean hovered) {
        surface(g, x, y, w, h, false, hovered);
        centered(g, font, label, x + w / 2, y + (h - 8) / 2, w - 4, ModernPalette.VALUE);
    }

    /** A category bar: solid, bold and marked in the accent, so it can't pass for a stat row. */
    static void header(GuiGraphicsExtractor g, Font font, String label, boolean open, int x, int y, int w,
                       boolean hovered) {
        HudShapes.roundedRect(g, x, y, w, CONTROL_H, INNER_RADIUS, hovered ? 0x50FFFFFF : HOVER);
        HudShapes.roundedRect(g, x + 4, y + 4, 2, CONTROL_H - 8, 1, ModernPalette.ACCENT);
        HudText.draw(g, font, label, x + 12, y + 4, ModernPalette.VALUE, true);
        // Plain signs: the bundled Inter has no triangle glyphs.
        HudText.draw(g, font, open ? "\u2212" : "+", x + w - 12, y + 4, ModernPalette.VALUE, true);
    }

    /** {@code progress} is how far the knob has travelled towards its current state. */
    static void toggle(GuiGraphicsExtractor g, int x, int y, boolean on, float progress) {
        int h = 12;
        float position = on ? progress : 1f - progress;
        HudShapes.roundedRect(g, x, y, TOGGLE_W, h, h / 2, on ? ModernPalette.ACCENT : HOVER);
        HudShapes.roundedRect(g, x + 2 + Math.round(position * (TOGGLE_W - h)), y + 2, h - 4, h - 4,
                (h - 4) / 2, ModernPalette.VALUE);
    }

    static void segmented(GuiGraphicsExtractor g, Font font, List<String> labels, int selected,
                          int x, int y, int w) {
        surface(g, x, y, w, CONTROL_H, false, false);
        int n = labels.size();
        float at = slideTo(String.join("\n", labels), selected);
        int thumb = x + Math.round(w * at / n);
        surface(g, thumb, y, x + Math.round(w * (at + 1) / n) - thumb, CONTROL_H, true, false);
        for (int i = 0; i < n; i++) {
            int left = x + w * i / n;
            int right = x + w * (i + 1) / n;
            centered(g, font, labels.get(i), (left + right) / 2, y + 4, right - left - 2,
                    i == selected ? ModernPalette.VALUE : ModernPalette.LABEL);
        }
    }

    /** Where each segmented control's highlight is coming from, keyed by its labels. */
    private static final Map<String, Slide> SLIDES = new HashMap<>();

    private static final class Slide {
        float from;
        int to;
        long startedAt, drawnAt;
    }

    /** The highlight's position in segments, gliding from the last selection to {@code selected}. */
    private static float slideTo(String key, int selected) {
        long now = System.nanoTime();
        Slide slide = SLIDES.computeIfAbsent(key, k -> new Slide());
        // A control that was off screen appears already in place.
        if (now - slide.drawnAt > 250_000_000L) {
            slide.from = slide.to = selected;
        } else if (slide.to != selected) {
            slide.from += (slide.to - slide.from) * motion(slide.startedAt);
            slide.to = selected;
            slide.startedAt = now;
        }
        slide.drawnAt = now;
        return slide.from + (slide.to - slide.from) * motion(slide.startedAt);
    }

    static void slider(GuiGraphicsExtractor g, int x, int y, int w, float fraction) {
        int filled = Math.round(Math.max(0f, Math.min(1f, fraction)) * w);
        HudShapes.roundedRect(g, x, y + 6, w, 4, 2, HOVER);
        HudShapes.roundedRect(g, x, y + 6, filled, 4, 2, ModernPalette.ACCENT);
        HudShapes.roundedRect(g, x + filled - 4, y + 4, 8, 8, 4, ModernPalette.VALUE);
    }

    private static final long CARET_BLINK_NANOS = 530_000_000L;

    /** A one-line text field. Long text scrolls so the caret stays in view. */
    static void field(GuiGraphicsExtractor g, Font font, EditBuffer buffer, boolean focused, String placeholder,
                      int x, int y, int w) {
        surface(g, x, y, w, CONTROL_H, false, focused);
        int room = w - 8;
        if (!focused && buffer.isEmpty()) {
            text(g, font, placeholder, x + 4, y + 4, room, ModernPalette.LABEL);
            return;
        }
        String left = buffer.textBeforeCursor(), right = buffer.textAfterCursor();
        while (!left.isEmpty() && HudText.width(font, left) > room) {
            left = left.substring(left.offsetByCodePoints(0, 1));
        }
        while (!right.isEmpty() && HudText.width(font, left + right) > room) {
            right = right.substring(0, right.offsetByCodePoints(right.length(), -1));
        }
        if (focused && buffer.hasSelection()) {
            int all = Math.min(room, HudText.width(font, left + right));
            HudShapes.roundedRect(g, x + 3, y + 3, all + 2, CONTROL_H - 6, 2, 0x660A84FF);
        }
        HudText.draw(g, font, left + right, x + 4, y + 4, ModernPalette.VALUE, false);
        if (focused && System.nanoTime() / CARET_BLINK_NANOS % 2 == 0) {
            HudShapes.roundedRect(g, x + 4 + HudText.width(font, left), y + 3, 1, CONTROL_H - 6, 0,
                    ModernPalette.VALUE);
        }
    }

    /** A minus on the left, a plus on the right, the value between. */
    static void stepper(GuiGraphicsExtractor g, Font font, String value, int x, int y, int w) {
        surface(g, x, y, w, CONTROL_H, false, false);
        centered(g, font, "\u2212", x + CONTROL_H / 2, y + 4, CONTROL_H, ModernPalette.VALUE);
        centered(g, font, "+", x + w - CONTROL_H / 2, y + 4, CONTROL_H, ModernPalette.VALUE);
        centered(g, font, value, x + w / 2, y + 4, w - CONTROL_H * 2, ModernPalette.VALUE);
    }

    /** A settings cog, drawn as a toothed ring so it needs no font glyph. */
    static void cog(GuiGraphicsExtractor g, int x, int y, boolean active, boolean hovered) {
        surface(g, x, y, CONTROL_H, CONTROL_H, active, hovered);
        int cx = x + CONTROL_H / 2, cy = y + CONTROL_H / 2;
        int color = ModernPalette.VALUE;
        HudShapes.roundedRect(g, cx - 1, cy - 6, 2, 12, 1, color);
        HudShapes.roundedRect(g, cx - 6, cy - 1, 12, 2, 1, color);
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dy = -1; dy <= 1; dy += 2) HudShapes.roundedRect(g, cx + dx * 3 - 1, cy + dy * 3 - 1, 2, 2, 1, color);
        }
        HudShapes.roundedRect(g, cx - 4, cy - 4, 8, 8, 4, color);
        HudShapes.roundedRect(g, cx - 2, cy - 2, 4, 4, 2, active ? ModernPalette.ACCENT : CARD | 0xFF000000);
    }

    /** One vertical line: this can be picked up. */
    static void grip(GuiGraphicsExtractor g, int x, int y, boolean hovered) {
        HudShapes.roundedRect(g, x + 5, y + 3, 2, CONTROL_H - 6, 1,
                hovered ? ModernPalette.VALUE : ModernPalette.LABEL);
    }

    /** {@code text} from the left, shortened with an ellipsis if wider than {@code max}. */
    static void text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int max, int color) {
        HudText.draw(g, font, fit(font, text, max), x, y, color, false);
    }

    static void centered(GuiGraphicsExtractor g, Font font, String text, int centerX, int y, int max,
                         int color) {
        String shown = fit(font, text, max);
        HudText.draw(g, font, shown, centerX - HudText.width(font, shown) / 2, y, color, false);
    }

    private static String fit(Font font, String text, int max) {
        if (HudText.width(font, text) <= max) return text;
        int end = text.length();
        while (end > 0 && HudText.width(font, text.substring(0, end) + "…") > max) end--;
        return text.substring(0, end) + "…";
    }

    static boolean isOver(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
