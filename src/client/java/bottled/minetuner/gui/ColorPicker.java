package bottled.minetuner.gui;

import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.Hsb;
import net.minecraft.client.resources.language.I18n;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Color rows that open into sliders, one at a time. */
final class ColorPicker {

    private int hexColor;
    private String hex;

    private static final int[] SWATCHES = {0xFFFFFFFF, ModernPalette.BAND_GOOD, ModernPalette.BAND_WARN, ModernPalette.BAND_BAD,
            0xFF55FFFF, 0xFFFF55FF, 0xFF5555FF, 0xFFFFAA00};

    /** The color whose picker is open, or null. */
    private String open;
    private long openedAt;
    /** The sliders' own state: a color alone forgets its hue at black, white and grey. */
    private float[] hsb;
    private int hsbFor;

    float fade() {
        return Ui.motion(openedAt);
    }

    void close() {
        open = null;
    }

    /**
     * Adds the color's row, and its picker if open. {@code set} receives null to go back to the
     * default.
     */
    void add(List<Row> rows, String id, String label, int argb, Consumer<Integer> set) {
        rows.add(new Row(id, label, new Row.Color(argb, () -> {
            open = id.equals(open) ? null : id;
            openedAt = System.nanoTime();
            hsb = null;
        })));
        if (!id.equals(open)) return;
        if (hsb == null || hsbFor != argb) {
            hsb = Hsb.of(argb);
            hsbFor = argb;
        }
        float[] now = hsb;
        int alpha = argb >>> 24;
        rows.add(new Row("sub.color.swatches", "", new Row.Swatches(SWATCHES, argb | 0xFF000000,
                i -> set.accept(SWATCHES[i] & 0xFFFFFF | Math.max(alpha, 0x40) << 24))));
        rows.add(slider("hue", now[0], 1f / 360f, v -> pick(set, v, now[1], now[2], alpha),
                Math.round(now[0] * 360f) + "\u00b0"));
        rows.add(slider("saturation", now[1], 0.01f, v -> pick(set, now[0], v, now[2], alpha), null));
        rows.add(slider("brightness", now[2], 0.01f, v -> pick(set, now[0], now[1], v, alpha), null));
        rows.add(slider("opacity", alpha / 255f, 0.01f,
                v -> pick(set, now[0], now[1], now[2], Math.round(v * 255f)), null));
        rows.add(new Row("sub.color.hex", "", new Row.Field(hex(argb),
                "AARRGGBB", 9, typed -> {
            Integer parsed = Hsb.parse(typed, argb);
            if (parsed != null) set.accept(parsed);
        }, null, false)));
        rows.add(new Row("sub.color.reset", text("color_reset"), new Row.Action(() -> {
            set.accept(null);
            hsb = null;
        })));
    }

    private void pick(Consumer<Integer> set, float hue, float saturation, float brightness, int alpha) {
        hsb = new float[]{hue, saturation, brightness};
        hsbFor = Hsb.argb(hue, saturation, brightness, alpha);
        set.accept(hsbFor);
    }

    private static Row slider(String key, float value, float step, Consumer<Float> set, String shown) {
        return new Row("sub.color." + key, text(key), new Row.Slider(value, 0f, 1f, step, set, shown));
    }

    private static String text(String key) {
        return I18n.get("gui.minetuner.look." + key);
    }

    /** The text for {@code hexColor}, made again only when the color changes. */
    private String hex(int argb) {
        if (hex == null || argb != hexColor) {
            hexColor = argb;
            hex = String.format(Locale.ROOT, "%08X", argb);
        }
        return hex;
    }
}
