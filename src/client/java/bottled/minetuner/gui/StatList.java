package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.FastFormat;
import bottled.minetuner.core.LangKeys;
import bottled.minetuner.core.Sanitize;
import bottled.minetuner.stat.StatRegistry;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * The Stats tab: every stat in the list's own order, one with its settings open at most.
 * While a stat is dragged the others show where it would land.
 */
final class StatList {

    private static final int MAX_DECIMALS = 4;
    private static final MineTunerConfig.GraphValueDisplay[] DISPLAYS = MineTunerConfig.GraphValueDisplay.values();
    private static final MineTunerConfig.GraphColorMode[] MODES = MineTunerConfig.GraphColorMode.values();

    private MineTunerConfig.Stat open;
    /** Stats whose settings are rolling out or back in. */
    private final Map<MineTunerConfig.Stat, Roll> rolls = new EnumMap<>(MineTunerConfig.Stat.class);

    private record Roll(float from, long startedAt) {
    }
    /** Whether the open stat's graph options are showing too. */
    private boolean graphOptions;
    private final ColorPicker picker = new ColorPicker();
    private String dragged;
    /** Where the dragged stat sits among the shown ones. */
    private int slot;

    float pickerFade() {
        return picker.fade();
    }

    void reset() {
        picker.close();
        graphOptions = false;
        open = null;
        rolls.clear();
        dragged = null;
    }

    String dragged() {
        return dragged;
    }

    void startDrag(MineTunerConfig.Stat stat, int at) {
        open = null; // rows must all be one height to aim between
        rolls.clear();
        dragged = stat.name();
        slot = at;
    }

    void dragTo(int at, int count) {
        slot = Math.max(0, Math.min(count - 1, at));
    }

    /** How far a stat's settings have rolled out, 0 to 1. */
    float reveal(MineTunerConfig.Stat stat) {
        float to = stat == open ? 1f : 0f;
        Roll roll = rolls.get(stat);
        return roll == null ? to : roll.from() + (to - roll.from()) * Ui.motion(roll.startedAt());
    }

    /** The reveal of the settings row at {@code index}: its stat is the nearest row above. */
    private void toggleSettings(MineTunerConfig.Stat stat) {
        long now = System.nanoTime();
        if (open != null) rolls.put(open, new Roll(reveal(open), now));
        if (stat != open) rolls.put(stat, new Roll(reveal(stat), now));
        open = open == stat ? null : stat;
    }

    /** Stats matching {@code search}, in the list's order. */
    /** The last search, and what it was a search of. */
    private static String cachedSearch, cachedLanguage;
    private static List<String> cachedOrder, cachedShown;

    /** The names in order that match the search. A fresh list each time, so callers may change it. */
    static List<String> shown(MineTunerConfig.StatListConfig list, String search) {
        // Any translated string changes with the language, so one stands for all of them.
        String language = I18n.get("gui.minetuner.stats.search");
        if (!search.equals(cachedSearch) || !language.equals(cachedLanguage) || !list.statOrder.equals(cachedOrder)) {
            cachedSearch = search;
            cachedLanguage = language;
            cachedOrder = List.copyOf(list.statOrder);
            cachedShown = matching(list, search);
        }
        return new ArrayList<>(cachedShown);
    }

    private static List<String> matching(MineTunerConfig.StatListConfig list, String search) {
        String needle = search.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String name : list.statOrder) {
            MineTunerConfig.Stat stat = MineTunerConfig.Stat.byName(name);
            if (stat == null) continue;
            if (I18n.get(LangKeys.stat(stat)).toLowerCase(Locale.ROOT).contains(needle)) out.add(name);
        }
        return out;
    }

    /** Puts the dragged stat where it was dropped. */
    void drop(MineTunerConfig.StatListConfig list, String search) {
        List<String> shown = shown(list, search);
        if (dragged != null && slot < shown.size()) move(list.statOrder, dragged, shown.get(slot));
        dragged = null;
    }

    /** Moves {@code name} to where {@code target} is: after it when moving down, before it when up. */
    static void move(List<String> order, String name, String target) {
        int to = order.indexOf(target);
        if (to >= 0 && order.remove(name)) order.add(to, name);
    }

    List<Row> rows(MineTunerConfig.StatListConfig list, String search) {
        List<String> names = shown(list, search);
        if (dragged != null && names.remove(dragged)) names.add(Math.min(slot, names.size()), dragged);
        List<Row> rows = new ArrayList<>();
        for (String name : names) {
            MineTunerConfig.Stat stat = MineTunerConfig.Stat.byName(name);
            boolean on = list.isEnabled(stat);
            rows.add(new Row(name, I18n.get(LangKeys.stat(stat)), new Row.Item(stat, on, stat == open,
                    () -> list.setEnabled(stat, !on),
                    () -> {
                        toggleSettings(stat);
                        if (open != null) {
                            graphOptions = false;
                            picker.close();
                        }
                    })));
            if (stat == open || reveal(stat) > 0.001f) addSettings(rows, list, stat);
        }
        if (rows.isEmpty()) rows.add(Row.info("none", I18n.get("gui.minetuner.stats.no_match"), false));
        return rows;
    }

    private void addSettings(List<Row> rows, MineTunerConfig.StatListConfig list,
                                    MineTunerConfig.Stat stat) {
        var definition = StatRegistry.get(stat);
        var settings = list.getStatSettings(stat);
        rows.add(sub("prefix", "show_prefix", new Row.Toggle(settings.showPrefix,
                () -> settings.showPrefix = !settings.showPrefix)));
        if (definition.supportsDecimals()) {
            rows.add(sub("decimals", "decimals", new Row.Stepper(Integer.toString(settings.decimals),
                    by -> settings.decimals = Math.max(0, Math.min(MAX_DECIMALS, settings.decimals + by)), null)));
        }
        if (stat == MineTunerConfig.Stat.CLOCK || stat == MineTunerConfig.Stat.GAME_TIME) {
            MineTunerConfig config = MineTunerConfig.getInstance();
            rows.add(sub("hours", "clock_style", new Row.Segmented(texts("clock_24", "clock_12"),
                    config.twelveHourClock ? 1 : 0, i -> config.twelveHourClock = i == 1)));
        }
        if (definition.supportsGraph()) {
            rows.add(sub("graph", "graph", new Row.Toggle(settings.renderAsGraph,
                    () -> settings.renderAsGraph = !settings.renderAsGraph)));
            if (settings.renderAsGraph) addGraphOptions(rows, settings.graphStyle);
        }
        var limits = list.getThreshold(stat);
        if (limits == null) return;
        boolean higher = definition.higherIsBetter();
        float step = definition.thresholdStep();
        rows.add(sub("limits", "custom_limits", new Row.Toggle(limits.enabled,
                () -> limits.enabled = !limits.enabled)));
        rows.add(sub("good", "good", new Row.Stepper(number(limits.goodMin),
                by -> limits.step(true, by * step, higher),
                typed -> parse(typed, value -> limits.step(true, value - limits.goodMin, higher)))));
        rows.add(sub("warn", "warn", new Row.Stepper(number(limits.warnMin),
                by -> limits.step(false, by * step, higher),
                typed -> parse(typed, value -> limits.step(false, value - limits.warnMin, higher)))));
    }

    private void addGraphOptions(List<Row> rows, MineTunerConfig.GraphStyle graph) {
        rows.add(new Row("sub.graphOptions",
                I18n.get("gui.minetuner.stats." + (graphOptions ? "graph_options_hide" : "graph_options")),
                new Row.Action(() -> graphOptions = !graphOptions)));
        if (!graphOptions) return;
        rows.add(sub("graph.panel", "graph_panel", new Row.Toggle(graph.showPanelBackground,
                () -> graph.showPanelBackground = !graph.showPanelBackground)));
        rows.add(sub("graph.grid", "graph_gridlines", new Row.Toggle(graph.showGridlines,
                () -> graph.showGridlines = !graph.showGridlines)));
        rows.add(sub("graph.peaks", "graph_peaks", new Row.Toggle(graph.showPeakMarkers,
                () -> graph.showPeakMarkers = !graph.showPeakMarkers)));
        rows.add(sub("graph.values", "graph_values", new Row.Segmented(
                texts("graph_values_none", "graph_values_current", "graph_values_range"),
                graph.valueDisplay.ordinal(), i -> graph.valueDisplay = DISPLAYS[i])));
        rows.add(sub("graph.smoothing", "graph_smoothing", new Row.Stepper(
                graph.smoothing == 0 ? I18n.get("gui.minetuner.stats.graph_smoothing_off")
                        : Integer.toString(graph.smoothing),
                by -> graph.smoothing = Sanitize.clamp(graph.smoothing + by, 0, 4), null)));
        rows.add(size("graph.width", "graph_width", graph.width, 10, v -> graph.width = Sanitize.clamp(v, 20, 400)));
        rows.add(size("graph.height", "graph_height", graph.height, 2,
                v -> graph.height = Sanitize.clamp(v, 10, 200)));
        rows.add(sub("graph.auto", "graph_auto_scale", new Row.Toggle(graph.autoScale,
                () -> graph.autoScale = !graph.autoScale)));
        if (!graph.autoScale) {
            rows.add(bound("graph.min", "graph_min", graph.fixedMin, v -> graph.fixedMin = v));
            rows.add(bound("graph.max", "graph_max", graph.fixedMax, v -> graph.fixedMax = v));
        }
        rows.add(sub("graph.colorTitle", "graph_color", new Row.Info(false)));
        rows.add(new Row("sub.graph.colorMode", "", new Row.Segmented(
                texts("graph_color_current", "graph_color_segment", "graph_color_fixed", "graph_color_gradient"),
                graph.colorMode.ordinal(), i -> graph.colorMode = MODES[i])));
        if (graph.colorMode == MineTunerConfig.GraphColorMode.FIXED_ACCENT) {
            picker.add(rows, "sub.graph.accent", I18n.get("gui.minetuner.stats.graph_accent"), graph.accentColor,
                    argb -> graph.accentColor = argb != null ? argb : new MineTunerConfig.GraphStyle().accentColor);
        }
    }

    private static Row size(String id, String key, int value, int step, IntConsumer set) {
        return sub(id, key, new Row.Stepper(Integer.toString(value), by -> set.accept(value + by * step),
                typed -> parse(typed, v -> set.accept(Math.round(v)))));
    }

    private static Row bound(String id, String key, float value, Consumer<Float> set) {
        return sub(id, key, new Row.Stepper(number(value), by -> set.accept(value + by),
                typed -> parse(typed, set)));
    }

    private static List<String> texts(String... keys) {
        return Arrays.stream(keys).map(key -> I18n.get("gui.minetuner.stats." + key)).toList();
    }

    /** Hands a typed number on; anything that isn't one is dropped, keeping the old value. */
    static void parse(String typed, Consumer<Float> then) {
        try {
            float value = Float.parseFloat(typed.trim().replace(',', '.'));
            if (Float.isFinite(value)) then.accept(value);
        } catch (NumberFormatException ignored) {
            // not a number
        }
    }

    private static Row sub(String id, String key, Row.Control control) {
        return new Row("sub." + id, I18n.get("gui.minetuner.stats." + key), control);
    }

    private static String number(float value) {
        if (value == Math.floor(value)) return Integer.toString((int) value);
        StringBuilder out = new StringBuilder(8);
        FastFormat.appendFixed(out, value, 1);
        return out.toString();
    }
}
