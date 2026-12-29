package bottled.minetuner.config;

import bottled.minetuner.core.Sanitize;

import java.util.LinkedHashMap;
import java.util.Map;


public class ListTheme {

    /**
     * Display name shown in the Theme panel and settings screen.
     */
    public String name;
    /**
     * True for the small set of themes shipped by MineTuner itself — built-in
     * themes cannot be deleted, renamed, or overwritten by "re-save."
     */
    public boolean builtin = false;

    // --- Appearance fields: everything a theme captures; stats, order, name and position are not part of a theme. ---
    public boolean showBackground = true;
    public boolean textShadow = false;
    public boolean useCustomColor = false;
    public int overrideColor = 0xFFFFFFFF;
    public int overrideFillColor = 0xB8141820;
    public int overrideOutlineColor = 0x5E9BA9BE;
    public float textScale = 1.0f;
    /** How a Modern list looks with this theme. Built-ins are told apart by name, see {@link #modernTheme()}. */
    public MineTunerConfig.ModernTheme modernTheme;
    public Integer cardColor;
    public Integer edgeColor;
    public Integer shadowColor;
    /**
     * Horizontal and vertical content padding, in GUI pixels at 1x scale.
     */
    static final int MAX_PADDING = 64;
    public int paddingX = 6;
    public int paddingY = 5;


    public Map<String, MineTunerConfig.GraphStyle> graphStyles = new LinkedHashMap<>();

    public ListTheme() {
    }

    public ListTheme(String name) {
        this.name = name;
    }

    /**
     * Builds a new theme named {@code themeName} by capturing {@code lc}'s current
     * appearance. The returned theme is never marked {@link #builtin}.
     */
    public static ListTheme captureFrom(String themeName, MineTunerConfig.StatListConfig lc) {
        ListTheme t = new ListTheme(themeName);
        t.builtin = false;
        t.showBackground = lc.showBackground;
        t.modernTheme = lc.modernTheme;
        t.cardColor = lc.cardColor;
        t.edgeColor = lc.edgeColor;
        t.shadowColor = lc.shadowColor;
        t.textShadow = lc.textShadow;
        t.useCustomColor = lc.useCustomColor;
        t.overrideColor = lc.overrideColor;
        t.overrideFillColor = lc.overrideFillColor;
        t.overrideOutlineColor = lc.overrideOutlineColor;
        t.textScale = lc.textScale;
        t.paddingX = lc.paddingX;
        t.paddingY = lc.paddingY;
        t.graphStyles = captureGraphStyles(lc);
        return t;
    }

    /**
     * Deep copy of every stat's current GraphStyle (a missing one captures as defaults).
     */
    private static Map<String, MineTunerConfig.GraphStyle> captureGraphStyles(MineTunerConfig.StatListConfig lc) {
        Map<String, MineTunerConfig.GraphStyle> out = new LinkedHashMap<>();
        lc.statSettings.forEach((key, settings) -> {
            MineTunerConfig.GraphStyle style = settings.graphStyle;
            out.put(key, (style != null ? style : new MineTunerConfig.GraphStyle()).copy());
        });
        return out;
    }

    /**
     * Repairs null collections and clamps numerics of a theme read from disk.
     */
    void normalize(float textScaleMin, float textScaleMax) {
        if (graphStyles == null) graphStyles = new LinkedHashMap<>();
        graphStyles.values().removeIf(java.util.Objects::isNull);
        for (MineTunerConfig.GraphStyle g : graphStyles.values()) g.normalize();
        textScale = Sanitize.clamp(textScale, textScaleMin, textScaleMax, 1.0f);
        paddingX = Math.max(0, Math.min(MAX_PADDING, paddingX));
        paddingY = Math.max(0, Math.min(MAX_PADDING, paddingY));
    }

    /**
     * Deep-copies this theme into a brand-new instance, nested mutable maps
     * included, so editing the copy can never affect the original. Matches
     * {@link MineTunerConfig.StatListConfig#duplicate(int)}'s copy pattern.
     */
    public ListTheme duplicate() {
        ListTheme copy = new ListTheme(name);
        copy.builtin = builtin;
        copy.showBackground = showBackground;
        copy.modernTheme = modernTheme;
        copy.cardColor = cardColor;
        copy.edgeColor = edgeColor;
        copy.shadowColor = shadowColor;
        copy.textShadow = textShadow;
        copy.useCustomColor = useCustomColor;
        copy.overrideColor = overrideColor;
        copy.overrideFillColor = overrideFillColor;
        copy.overrideOutlineColor = overrideOutlineColor;
        copy.textScale = textScale;
        copy.paddingX = paddingX;
        copy.paddingY = paddingY;
        copy.graphStyles = new LinkedHashMap<>();
        graphStyles.forEach((key, src) -> copy.graphStyles.put(key, src.copy()));
        return copy;
    }

    /**
     * Re-captures this EXISTING theme's fields from {@code lc}'s current appearance
     * in place (used by the Theme panel's "update"/re-save action). No-op guarded
     * against built-ins by the caller — see {@link MineTunerConfig#saveTheme}.
     */
    public void recaptureFrom(MineTunerConfig.StatListConfig lc) {
        showBackground = lc.showBackground;
        modernTheme = lc.modernTheme;
        cardColor = lc.cardColor;
        edgeColor = lc.edgeColor;
        shadowColor = lc.shadowColor;
        textShadow = lc.textShadow;
        useCustomColor = lc.useCustomColor;
        overrideColor = lc.overrideColor;
        overrideFillColor = lc.overrideFillColor;
        overrideOutlineColor = lc.overrideOutlineColor;
        textScale = lc.textScale;
        paddingX = lc.paddingX;
        paddingY = lc.paddingY;
        graphStyles = captureGraphStyles(lc);
    }

    /**
     * Built-ins saved before Modern had themes carry no value, so their name decides.
     */
    private MineTunerConfig.ModernTheme modernTheme() {
        if (!builtin) return modernTheme;
        if ("Minimal".equals(name)) return MineTunerConfig.ModernTheme.MINIMAL;
        if ("High Contrast".equals(name)) return MineTunerConfig.ModernTheme.HIGH_CONTRAST;
        return null;
    }

    /**
     * Overwrites only {@code lc}'s appearance fields with this theme's, leaving
     * stats/order/name/position completely untouched. Any stat this theme has no
     * captured GraphStyle for (e.g. a stat added to MineTuner after this theme was
     * saved) simply keeps its current GraphStyle.
     */
    public void applyTo(MineTunerConfig.StatListConfig lc) {
        lc.showBackground = showBackground;
        lc.textShadow = textShadow;
        lc.modernTheme = modernTheme();
        lc.cardColor = cardColor;
        lc.edgeColor = edgeColor;
        lc.shadowColor = shadowColor;
        // Legacy High Contrast is yellow text. Modern's is white and keeps the warning colors.
        lc.useCustomColor = useCustomColor
                && !(lc.style == MineTunerConfig.ListStyle.MODERN && builtin && "High Contrast".equals(name));
        lc.overrideColor = overrideColor;
        lc.overrideFillColor = overrideFillColor;
        lc.overrideOutlineColor = overrideOutlineColor;
        lc.textScale = textScale;
        lc.paddingX = paddingX;
        lc.paddingY = paddingY;
        graphStyles.forEach((key, style) -> {
            MineTunerConfig.StatSettings settings = lc.statSettings.computeIfAbsent(
                    key, k -> new MineTunerConfig.StatSettings());
            settings.graphStyle = style.copy();
        });
    }
}
