package bottled.minetuner.sample;

import bottled.minetuner.core.StutterDetector;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Records hitches and what happened during the same frame. These are coincidences: nothing
 * here shows that one caused the other. Render thread only.
 */
public final class StutterMonitor {

    /** {@code pauses} and {@code cycles} count stop-the-world and background collections. */
    public record Stutter(long nanos, float frameMs, long pauses, long pauseMs, long cycles, int chunks) {
    }

    private static final int KEPT = 30;
    private static final List<GarbageCollectorMXBean> GC_BEANS = ManagementFactory.getGarbageCollectorMXBeans();
    private static final boolean[] BACKGROUND = new boolean[GC_BEANS.size()];
    private static final StutterDetector DETECTOR = new StutterDetector();
    private static final Deque<Stutter> RECENT = new ArrayDeque<>();

    private static long pauses, pauseMs, cycles;
    private static int chunks;
    private static boolean enabled = true;
    private static boolean menuOpen;
    /** False until a frame has been watched, so the counters have somewhere to count from. */
    private static boolean counting;

    static {
        for (int i = 0; i < BACKGROUND.length; i++) {
            // ZGC and Shenandoah name their concurrent work "Cycles", G1 "Concurrent".
            String name = GC_BEANS.get(i).getName();
            BACKGROUND[i] = name.contains("Cycles") || name.contains("Concurrent");
        }
    }

    private StutterMonitor() {
    }

    public static void chunkLoaded() {
        chunks++;
    }

    /** The client passes these in each frame, so recording needs neither the game nor the config. */
    public static void frameContext(boolean detectorEnabled, boolean isMenuOpen) {
        enabled = detectorEnabled;
        menuOpen = isMenuOpen;
    }

    /** Called at the end of every frame. */
    public static void onFrame(float frameMs, long nanos) {
        if (!enabled) {
            counting = false;
            chunks = 0;
            return;
        }

        long newPauses = 0, newPauseMs = 0, newCycles = 0;
        for (int i = 0; i < BACKGROUND.length; i++) {
            GarbageCollectorMXBean gc = GC_BEANS.get(i);
            if (BACKGROUND[i]) {
                newCycles += Math.max(0, gc.getCollectionCount());
            } else {
                newPauses += Math.max(0, gc.getCollectionCount());
                newPauseMs += Math.max(0, gc.getCollectionTime());
            }
        }

        // Menus hitch for their own reasons, and aren't what the player is asking about.
        if (!menuOpen && DETECTOR.isHitch(frameMs) && counting) {
            RECENT.addFirst(new Stutter(nanos, frameMs,
                    newPauses - pauses, newPauseMs - pauseMs, newCycles - cycles, chunks));
            if (RECENT.size() > KEPT) RECENT.removeLast();
        }
        pauses = newPauses;
        pauseMs = newPauseMs;
        cycles = newCycles;
        chunks = 0;
        counting = true;
    }

    /** Newest first. */
    public static Iterable<Stutter> recent() {
        return RECENT;
    }

    public static void reset() {
        DETECTOR.reset();
        RECENT.clear();
        chunks = 0;
        counting = false;
    }
}
