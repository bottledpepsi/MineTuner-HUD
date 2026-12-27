package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.LangKeys;
import bottled.minetuner.stat.StatRegistry;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.Map;

/**
 * The Stats tab: every stat in the list's own order, one with its settings open at most.
 * While a stat is dragged the others show where it would land.
 */
final class StatList {

    private static final int MAX_DECIMALS = 4;

    private MineTunerConfig.Stat open;
    /** Stats whose settings are rolling out or back in. */
    private final Map<MineTunerConfig.Stat, Roll> rolls = new EnumMap<>(MineTunerConfig.Stat.class);

    private record Roll(float from, long startedAt) {
    }
    private String dragged;
    /** Where the dragged stat sits among the shown ones. */
    private int slot;

    void reset() {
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
    float reveal(List<Row> rows, int index) {
        for (int i = index; i >= 0; i--) {
            if (rows.get(i).control() instanceof Row.Item item) return reveal(item.stat());
        }
        return 1f;
    }

    private void toggleSettings(MineTunerConfig.Stat stat) {
        long now = System.nanoTime();
        if (open != null) rolls.put(open, new Roll(reveal(open), now));
        if (stat != open) rolls.put(stat, new Roll(reveal(stat), now));
        open = open == stat ? null : stat;
    }

    /** Stats matching {@code search}, in the list's order. */
    static List<String> shown(MineTunerConfig.StatListConfig list, String search) {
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
                    () -> toggleSettings(stat))));
            if (stat == open || reveal(stat) > 0.001f) addSettings(rows, list, stat);
        }
        if (rows.isEmpty()) rows.add(Row.info("none", I18n.get("gui.minetuner.stats.no_match"), false));
        return rows;
    }

    private static void addSettings(List<Row> rows, MineTunerConfig.StatListConfig list,
                                    MineTunerConfig.Stat stat) {
        var definition = StatRegistry.get(stat);
        var settings = list.getStatSettings(stat);
        rows.add(sub("prefix", "show_prefix", new Row.Toggle(settings.showPrefix,
                () -> settings.showPrefix = !settings.showPrefix)));
        if (definition.supportsDecimals()) {
            rows.add(sub("decimals", "decimals", new Row.Stepper(Integer.toString(settings.decimals),
                    by -> settings.decimals = Math.max(0, Math.min(MAX_DECIMALS, settings.decimals + by)), null)));
        }
        if (definition.supportsGraph()) {
            rows.add(sub("graph", "graph", new Row.Toggle(settings.renderAsGraph,
                    () -> settings.renderAsGraph = !settings.renderAsGraph)));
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
        return value == Math.floor(value) ? Integer.toString((int) value)
                : String.format(Locale.ROOT, "%.1f", value);
    }
}
