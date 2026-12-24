package bottled.minetuner.hud;

import bottled.minetuner.core.CrossingPulse;
import bottled.minetuner.core.WidthHold;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-list display state that keeps the HUD calm: each value's reserved width, and the
 * pulse shown when a value crosses a threshold. Render-thread only.
 *
 * <p>List ids are never reused, so {@link #clear(int)} is called from the delete path to
 * stop a deleted list's entry leaking.
 */
public final class HudMotion {

    private static final Map<Integer, Map<Long, WidthHold>> WIDTHS = new HashMap<>();
    private static final Map<Integer, Map<Long, CrossingPulse>> PULSES = new HashMap<>();

    private HudMotion() {
    }

    public static void clear(int listId) {
        WIDTHS.remove(listId);
        PULSES.remove(listId);
    }

    /** Drops reserved widths so that a settings change resizes panels straight away. */
    public static void resetWidths() {
        WIDTHS.clear();
    }

    static int reservedWidth(int listId, int row, int slot, int width, long now) {
        return WIDTHS.computeIfAbsent(listId, k -> new HashMap<>())
                .computeIfAbsent(key(row, slot), k -> new WidthHold())
                .apply(width, now);
    }

    static float pulse(int listId, int row, int slot, int band, long now) {
        if (bottled.minetuner.config.MineTunerConfig.getInstance().reduceMotion) return 0f;
        return PULSES.computeIfAbsent(listId, k -> new HashMap<>())
                .computeIfAbsent(key(row, slot), k -> new CrossingPulse())
                .update(band, now);
    }

    private static long key(int row, int slot) {
        return ((long) row << 32) | slot;
    }
}
