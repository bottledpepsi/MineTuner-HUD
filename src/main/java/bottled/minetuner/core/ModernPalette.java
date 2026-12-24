package bottled.minetuner.core;

/** Modern's colors: white numbers, one accent, orange or red only when something is wrong. */
public final class ModernPalette {

    public static final int VALUE = 0xFFFFFFFF;
    public static final int LABEL = 0xFF9B9BA3;
    public static final int ACCENT = 0xFF0A84FF;
    public static final int WARN = 0xFFFF9F0A;
    public static final int BAD = 0xFFFF453A;
    public static final int CARD = 0xE8141519;
    public static final int CARD_EDGE = 0x24FFFFFF;

    /** The HUD's built-in threshold band colors. */
    private static final int BAND_GOOD = 0xFF55FF55;
    private static final int BAND_WARN = 0xFFFFFF55;
    private static final int BAND_BAD = 0xFFFF5555;

    private ModernPalette() {
    }

    /**
     * @param runColor the color the classic renderer would use
     * @param band     the threshold band color, or 0 if the stat has no threshold
     */
    public static int value(int runColor, int band) {
        int state = band != 0 ? band : runColor;
        if (state == BAND_WARN) return WARN;
        if (state == BAND_BAD) return BAD;
        // A color the user wrote into a template line is kept.
        return runColor == BAND_GOOD || runColor == BAND_WARN || runColor == BAND_BAD ? VALUE : runColor;
    }

    /** Graph color for a sample: the accent unless its band says something is wrong. */
    public static int graph(int bandColor) {
        if (bandColor == BAND_WARN) return WARN;
        if (bandColor == BAND_BAD) return BAD;
        return ACCENT;
    }
}
