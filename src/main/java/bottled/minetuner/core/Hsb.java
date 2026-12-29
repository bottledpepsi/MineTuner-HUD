package bottled.minetuner.core;

import java.util.regex.Pattern;

/** Hue, saturation and brightness for the color picker, each from 0 to 1. */
public final class Hsb {

    private static final Pattern HEX = Pattern.compile("[0-9a-fA-F]{6}([0-9a-fA-F]{2})?");

    private Hsb() {
    }

    public static float[] of(int argb) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        int max = Math.max(r, Math.max(g, b));
        int spread = max - Math.min(r, Math.min(g, b));
        float hue = 0f;
        if (spread != 0) {
            if (max == r) hue = (g - b) / (float) spread;
            else if (max == g) hue = 2f + (b - r) / (float) spread;
            else hue = 4f + (r - g) / (float) spread;
            hue /= 6f;
            if (hue < 0f) hue += 1f;
        }
        return new float[]{hue, max == 0 ? 0f : spread / (float) max, max / 255f};
    }

    /** {@code alpha} is 0 to 255. */
    public static int argb(float hue, float saturation, float brightness, int alpha) {
        return alpha << 24 | channel(5, hue, saturation, brightness) << 16
                | channel(3, hue, saturation, brightness) << 8 | channel(1, hue, saturation, brightness);
    }

    private static int channel(int offset, float hue, float saturation, float brightness) {
        float k = (offset + hue * 6f) % 6f;
        return Math.round(255f * brightness * (1f - saturation * Math.max(0f, Math.min(1f, Math.min(k, 4f - k)))));
    }

    /** "RRGGBB" keeps {@code current}'s opacity, "AARRGGBB" sets it; null if it's neither. */
    public static Integer parse(String typed, int current) {
        String hex = typed.trim();
        if (hex.startsWith("#")) hex = hex.substring(1);
        if (!HEX.matcher(hex).matches()) return null;
        int value = (int) Long.parseLong(hex, 16);
        return hex.length() == 8 ? value : current & 0xFF000000 | value;
    }
}
