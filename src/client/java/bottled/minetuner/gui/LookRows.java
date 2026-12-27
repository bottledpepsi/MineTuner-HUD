package bottled.minetuner.gui;

import bottled.minetuner.config.ListTheme;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.hud.TemplateEngine;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** The Look tab: style, colors, themes and template lines. */
final class LookRows {

    private static final int THEME_NAME_MAX = 32, LINE_MAX = 200;
    private static final long CONFIRM_NANOS = 3_000_000_000L;

    /** The template line whose delete button was pressed once. */
    private int armedLine = -1;
    private long armedAt;

    private enum Target {TEXT, BACKGROUND, OUTLINE, SHADOW}

    private final ColorPicker picker = new ColorPicker();

    float pickerFade() {
        return picker.fade();
    }

    void reset() {
        picker.close();
        armedLine = -1;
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
                    list.textScale, config.textScaleMin, config.textScaleMax, 0.05f, v -> list.textScale = v)));
        }
        addGraphWindow(rows, list);
    }

    /** One window for all of the list's graphs; hidden while it has none. */
    private static void addGraphWindow(List<Row> rows, MineTunerConfig.StatListConfig list) {
        List<MineTunerConfig.GraphStyle> graphs = new ArrayList<>();
        for (MineTunerConfig.Stat stat : list.getVisibleStats()) {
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
        config.themes.entrySet().stream()
                .sorted(Comparator.comparing((java.util.Map.Entry<String, ListTheme> e) -> !e.getValue().builtin))
                .forEach(e -> rows.add(new Row("theme." + e.getKey(), e.getKey(), new Row.Pick(
                        () -> e.getValue().applyTo(list),
                        e.getValue().builtin ? null : () -> config.deleteTheme(e.getKey())))));
        rows.add(new Row("themeName", "", new Row.Field("", text("look.save_theme"), THEME_NAME_MAX, typed -> {
            String name = typed.trim();
            if (!name.isEmpty() && !config.saveTheme(name, list)) refused.accept(text("look.theme_taken"));
        }, null, false)));
    }

    private void addTemplate(List<Row> rows, MineTunerConfig.StatListConfig list) {
        rows.add(Row.info("template", text("look.template"), true));
        rows.add(row("useTemplate", "menu.template_mode",
                new Row.Toggle(list.useTemplate, () -> list.useTemplate = !list.useTemplate)));
        if (!list.useTemplate) return;
        boolean armedStill = System.nanoTime() - armedAt < CONFIRM_NANOS;
        for (int i = 0; i < list.templateLines.size(); i++) {
            int line = i;
            boolean armed = armedStill && line == armedLine;
            rows.add(new Row("line" + i, "", new Row.Field(list.templateLines.get(i), text("template.empty_line"),
                    LINE_MAX, typed -> {
                list.templateLines.set(line, typed);
                TemplateEngine.invalidate(list.id);
            }, () -> deleteLine(list, line, armed), armed)));
        }
        rows.add(row("addLine", "template.add_line", new Row.Action(() -> {
            list.templateLines.add("");
            TemplateEngine.invalidate(list.id);
        })));
    }

    /** The first press asks, the second deletes. */
    private void deleteLine(MineTunerConfig.StatListConfig list, int line, boolean armed) {
        if (!armed) {
            armedLine = line;
            armedAt = System.nanoTime();
            return;
        }
        armedLine = -1;
        list.templateLines.remove(line);
        TemplateEngine.invalidate(list.id);
    }

    private static Row row(String id, String key, Row.Control control) {
        return new Row(id, text(key), control);
    }

    private static String text(String key) {
        return I18n.get("gui.minetuner." + key);
    }
}
