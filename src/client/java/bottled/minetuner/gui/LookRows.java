package bottled.minetuner.gui;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.config.ListTheme;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.ModernPalette;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** The Look tab: style, colors, themes and template mode. */
final class LookRows {

    private static final int THEME_NAME_MAX = 32;

    private enum Target {TEXT, BACKGROUND, OUTLINE, SHADOW}

    private final ColorPicker picker = new ColorPicker();

    float pickerFade() {
        return picker.fade();
    }

    void reset() {
        picker.close();
    }

    /** {@code themeRefused} is told why a theme name couldn't be used. */
    List<Row> rows(MineTunerConfig.StatListConfig list, Consumer<String> themeRefused) {
        List<Row> rows = new ArrayList<>();
        addBasics(rows, list);
        addColors(rows, list);
        addThemes(rows, list, themeRefused);
        addTemplate(rows, list);
        return rows;
    }

    private static void addBasics(List<Row> rows, MineTunerConfig.StatListConfig list) {
        MineTunerConfig config = MineTunerConfig.getInstance();
        boolean modern = list.style == MineTunerConfig.ListStyle.MODERN;
        rows.add(row("style", "panel.style", new Row.Segmented(
                List.of(text("panel.modern"), text("panel.legacy")), modern ? 0 : 1,
                i -> list.style = i == 0 ? MineTunerConfig.ListStyle.MODERN : MineTunerConfig.ListStyle.LEGACY)));
        rows.add(row("background", "panel.background",
                new Row.Toggle(list.showBackground, () -> list.showBackground = !list.showBackground)));
        rows.add(row("shadow", "menu.shadow",
                new Row.Toggle(list.textShadow, () -> list.textShadow = !list.textShadow)));
        if (modern) {
            rows.add(row("hudScale", "panel.hud_size",
                    new Row.Slider(config.hudScale, 0.75f, 2f, 0.25f, v -> config.hudScale = v)));
        } else {
            rows.add(row("textScale", "panel.text_size", new Row.Slider(
                    list.textScale, MineTunerConfig.TEXT_SCALE_MIN, MineTunerConfig.TEXT_SCALE_MAX, 0.05f, v -> list.textScale = v)));
        }
        addGraphWindow(rows, list);
    }

    /** One window for all of the list's graphs; hidden while it has none. */
    private static void addGraphWindow(List<Row> rows, MineTunerConfig.StatListConfig list) {
        List<MineTunerConfig.GraphStyle> graphs = new ArrayList<>();
        for (Stat stat : list.getVisibleStats()) {
            var settings = list.getStatSettings(stat);
            if (settings.renderAsGraph) graphs.add(settings.graphStyle);
        }
        if (graphs.isEmpty()) return;
        rows.add(row("window", "panel.window", new Row.Segmented(
                List.of("15s", "30s", "60s"), graphs.get(0).window.ordinal(),
                i -> graphs.forEach(style -> style.window = MineTunerConfig.GraphWindow.values()[i]))));
    }

    private void addColors(List<Row> rows, MineTunerConfig.StatListConfig list) {
        rows.add(Row.info("colors", text("look.colors"), true));
        for (Target target : Target.values()) {
            String key = "look.color_" + target.name().toLowerCase(Locale.ROOT);
            picker.add(rows, "color." + target, text(key), colorOf(list, target),
                    argb -> setColor(list, target, argb));
        }
    }

    /** What the list draws now, chosen or not. */
    private static int colorOf(MineTunerConfig.StatListConfig list, Target target) {
        boolean modern = list.style == MineTunerConfig.ListStyle.MODERN;
        boolean contrast = list.modernTheme == MineTunerConfig.ModernTheme.HIGH_CONTRAST;
        return switch (target) {
            case TEXT -> list.useCustomColor ? list.overrideColor : ModernPalette.VALUE;
            case BACKGROUND -> !modern ? list.overrideFillColor
                    : list.cardColor != null ? list.cardColor
                    : contrast ? 0xFF000000 : ModernPalette.CARD;
            case OUTLINE -> !modern ? list.overrideOutlineColor
                    : list.edgeColor != null ? list.edgeColor
                    : contrast ? 0xFFFFFFFF
                    : list.modernTheme == MineTunerConfig.ModernTheme.MINIMAL ? 0 : ModernPalette.CARD_EDGE;
            case SHADOW -> list.shadowColor != null ? list.shadowColor : modern ? 0xC0000000 : 0xFF3F3F3F;
        };
    }

    /** Null goes back to the look's own color. */
    private static void setColor(MineTunerConfig.StatListConfig list, Target target, Integer argb) {
        boolean modern = list.style == MineTunerConfig.ListStyle.MODERN;
        switch (target) {
            case TEXT -> {
                list.useCustomColor = argb != null;
                list.overrideColor = argb != null ? argb : ModernPalette.VALUE;
            }
            case BACKGROUND -> {
                if (modern) list.cardColor = argb;
                else list.overrideFillColor = argb != null ? argb : 0xB8141820;
            }
            case OUTLINE -> {
                if (modern) list.edgeColor = argb;
                else list.overrideOutlineColor = argb != null ? argb : 0x5E9BA9BE;
            }
            case SHADOW -> list.shadowColor = argb;
        }
    }

    private static void addThemes(List<Row> rows, MineTunerConfig.StatListConfig list,
                                  Consumer<String> refused) {
        MineTunerConfig config = MineTunerConfig.getInstance();
        rows.add(Row.info("themes", text("look.themes"), true));
        for (boolean builtin : new boolean[]{true, false}) { // built-in themes first
            for (var theme : config.themes.entrySet()) {
                if (theme.getValue().builtin != builtin) continue;
                String name = theme.getKey();
                ListTheme colors = theme.getValue();
                rows.add(new Row("theme." + name, name, new Row.Pick(() -> colors.applyTo(list),
                        builtin ? null : () -> config.deleteTheme(name))));
            }
        }
        rows.add(new Row("themeName", "", new Row.Field("", text("look.save_theme"), THEME_NAME_MAX, typed -> {
            String name = typed.trim();
            if (!name.isEmpty() && !config.saveTheme(name, list)) refused.accept(text("look.theme_taken"));
        }, null, false)));
    }

    private static void addTemplate(List<Row> rows, MineTunerConfig.StatListConfig list) {
        rows.add(Row.info("template", text("look.template"), true));
        rows.add(row("useTemplate", "menu.template_mode",
                new Row.Toggle(list.useTemplate, () -> list.useTemplate = !list.useTemplate)));
    }

    private static Row row(String id, String key, Row.Control control) {
        return new Row(id, text(key), control);
    }

    private static String text(String key) {
        return I18n.get("gui.minetuner." + key);
    }
}
