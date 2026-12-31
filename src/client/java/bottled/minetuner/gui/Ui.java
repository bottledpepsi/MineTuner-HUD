package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.Controls;
import bottled.minetuner.core.EditBuffer;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.hud.HudShapes;
import bottled.minetuner.hud.HudText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.function.IntPredicate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The shared card, button, toggle, segmented control and slider, on a 4 px grid. */
final class Ui {

    // Inner radius = outer radius - padding.
    static final int PADDING = 8, RADIUS = 12, INNER_RADIUS = RADIUS - PADDING;
    static final int CONTROL_H = 16;
    private static final int RISE = 12;
    static final int TOGGLE_W = 24;

    static final int CARD = 0xF0101318;
    private static final int FILL = 0x14FFFFFF, HOVER = 0x30FFFFFF;

    private Ui() {
    }

    /** 0 to 1 since {@code startedAt}, or 1 at once with Reduce motion. */
    static float motion(long startedAt) {
        return MineTunerConfig.getInstance().reduceMotion ? 1f : Controls.spring(System.nanoTime() - startedAt);
    }

    /**
     * Starts a screen's entrance: what's drawn until {@link #entered} fades in and rises into
     * place. Nothing moves with Reduce motion.
     */
    static void enter(GuiGraphicsExtractor g, long openedAt) {
        float in = motion(openedAt);
        g.pose().pushMatrix();
        g.pose().translate(0f, Math.round((1f - in) * RISE));
        HudShapes.opacity(in);
    }

    static void entered(GuiGraphicsExtractor g) {
        HudShapes.opacity(1f);
        g.pose().popMatrix();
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

    /** {@code id} names the control, so its thumb can slide from one frame to the next. */
    static void segmented(GuiGraphicsExtractor g, Font font, String id, List<String> labels, int selected,
                          int x, int y, int w) {
        surface(g, x, y, w, CONTROL_H, false, false);
        int n = labels.size();
        float at = slideTo(id, selected);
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
        // Drop from the start until the caret fits, then from the end until the rest does.
        String whole = left;
        int before = left.codePointCount(0, left.length());
        int drop = fewest(before, n -> HudText.width(font, left(n, whole)) <= room);
        left = left(drop, whole);
        String shownLeft = left;
        int after = right.codePointCount(0, right.length());
        String wholeRight = right;
        int cut = fewest(after, n -> HudText.width(font, shownLeft + wholeRight.substring(0,
                wholeRight.offsetByCodePoints(wholeRight.length(), -n))) <= room);
        right = right.substring(0, right.offsetByCodePoints(right.length(), -cut));
        String shown = left + right;
        if (focused && buffer.hasSelection()) {
            int all = Math.min(room, HudText.width(font, shown));
            HudShapes.roundedRect(g, x + 3, y + 3, all + 2, CONTROL_H - 6, 2, 0x660A84FF);
        }
        HudText.draw(g, font, shown, x + 4, y + 4, ModernPalette.VALUE, false);
        if (focused && System.nanoTime() / CARET_BLINK_NANOS % 2 == 0) {
            HudShapes.roundedRect(g, x + 4 + HudText.width(font, left), y + 3, 1, CONTROL_H - 6, 0,
                    ModernPalette.VALUE);
        }
    }

    /** A minus on the left, a plus on the right, the value between. */
    /** The text before the caret without its first {@code dropped} characters. */
    private static String left(int dropped, String left) {
        return left.substring(left.offsetByCodePoints(0, dropped));
    }

    /** The smallest number from 0 to {@code max} that fits, given that every larger one does too. */
    private static int fewest(int max, IntPredicate fits) {
        int low = 0, high = max;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (fits.test(mid)) high = mid;
            else low = mid + 1;
        }
        return low;
    }

    static void stepper(GuiGraphicsExtractor g, Font font, String value, int x, int y, int w) {
        stepper(g, font, value, x, y, w, ModernPalette.VALUE, -1, -1);
    }

    /** {@code color} is the value's; the end under the pointer lights up. */
    static void stepper(GuiGraphicsExtractor g, Font font, String value, int x, int y, int w, int color,
                        int mx, int my) {
        surface(g, x, y, w, CONTROL_H, false, false);
        if (isOver(mx, my, x, y, CONTROL_H, CONTROL_H)) surface(g, x, y, CONTROL_H, CONTROL_H, false, true);
        int plus = x + w - CONTROL_H;
        if (isOver(mx, my, plus, y, CONTROL_H, CONTROL_H)) surface(g, plus, y, CONTROL_H, CONTROL_H, false, true);
        centered(g, font, "\u2212", x + CONTROL_H / 2, y + 4, CONTROL_H, ModernPalette.VALUE);
        centered(g, font, "+", x + w - CONTROL_H / 2, y + 4, CONTROL_H, ModernPalette.VALUE);
        centered(g, font, value, x + w / 2, y + 4, w - CONTROL_H * 2, color);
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
        int full = HudText.width(font, text);
        // Text that fits has already been measured; only a shortened one needs measuring again.
        String shown = full <= max ? text : shorten(font, text, max);
        int width = full <= max ? full : HudText.width(font, shown);
        HudText.draw(g, font, shown, centerX - width / 2, y, color, false);
    }

    private static String fit(Font font, String text, int max) {
        return HudText.width(font, text) <= max ? text : shorten(font, text, max);
    }

    private static String shorten(Font font, String text, int max) {
        // Width only grows with length, so the longest prefix that fits can be searched for.
        int fits = 0, tooLong = text.length();
        while (fits < tooLong) {
            int mid = (fits + tooLong + 1) >>> 1;
            if (HudText.width(font, text.substring(0, mid) + "…") <= max) fits = mid;
            else tooLong = mid - 1;
        }
        return text.substring(0, fits) + "…";
    }

    private static final int BADGE_H = 14, BADGE_GAP = 3, BADGE_DOT = 4;

    /**
     * A small capsule naming the state of the box at {@code x, y}: just above it, or below
     * when there is no room, and kept on screen. It leaves the box itself uncovered.
     */
    static void badge(GuiGraphicsExtractor g, Font font, String label, int dot,
                      int x, int y, int w, int h, int screenW) {
        int badgeW = HudText.width(font, label) + BADGE_DOT + 17;
        int badgeX = Math.max(0, Math.min(screenW - badgeW, x));
        int badgeY = y >= BADGE_H + BADGE_GAP ? y - BADGE_H - BADGE_GAP : y + h + BADGE_GAP;
        HudShapes.roundedRect(g, badgeX, badgeY, badgeW, BADGE_H, BADGE_H / 2, CARD);
        HudShapes.roundedRect(g, badgeX + 6, badgeY + (BADGE_H - BADGE_DOT) / 2, BADGE_DOT, BADGE_DOT,
                BADGE_DOT / 2, dot);
        HudText.draw(g, font, label, badgeX + 6 + BADGE_DOT + 4, badgeY + 3, ModernPalette.VALUE, false);
    }

    static boolean isOver(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
