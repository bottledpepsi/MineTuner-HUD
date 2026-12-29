package bottled.minetuner.hud;

import bottled.minetuner.core.CrossingPulse;
import bottled.minetuner.core.WidthHold;

import java.util.Arrays;
import java.util.function.Supplier;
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

    private static final Map<Integer, Slots<WidthHold>> WIDTHS = new HashMap<>();
    private static final Map<Integer, Slots<CrossingPulse>> PULSES = new HashMap<>();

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
        Slots<WidthHold> slots = WIDTHS.get(listId);
        if (slots == null) WIDTHS.put(listId, slots = new Slots<>(WidthHold::new));
        return slots.get(row, slot).apply(width, now);
    }

    static float pulse(int listId, int row, int slot, int band, long now) {
        if (bottled.minetuner.config.MineTunerConfig.getInstance().reduceMotion) return 0f;
        Slots<CrossingPulse> slots = PULSES.get(listId);
        if (slots == null) PULSES.put(listId, slots = new Slots<>(CrossingPulse::new));
        return slots.get(row, slot).update(band, now);
    }

    /** One list's state, found by row (from -1, used for graphs) and slot without boxing a key. */
    private static final class Slots<T> {
        private final Supplier<T> create;
        private Object[][] rows = new Object[8][];

        Slots(Supplier<T> create) {
            this.create = create;
        }

        @SuppressWarnings("unchecked")
        T get(int row, int slot) {
            int r = row + 1;
            if (r >= rows.length) rows = Arrays.copyOf(rows, Math.max(r + 1, rows.length * 2));
            Object[] held = rows[r];
            if (held == null || slot >= held.length) {
                held = held == null ? new Object[Math.max(slot + 1, 4)]
                        : Arrays.copyOf(held, Math.max(slot + 1, held.length * 2));
                rows[r] = held;
            }
            if (held[slot] == null) held[slot] = create.get();
            return (T) held[slot];
        }
    }
}
