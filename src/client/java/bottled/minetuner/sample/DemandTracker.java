package bottled.minetuner.sample;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.benchmark.BenchmarkSession;
import bottled.minetuner.benchmark.ContextRecorder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.hud.TemplateEngine;

import java.util.EnumSet;
import java.util.Set;

/**
 * Works out which stats are needed right now: every stat visible in a list (classic mode,
 * including graph mode), every stat token of a template-mode list, and whatever a running
 * benchmark records. Recomputed once per client tick, never per frame.
 */
public final class DemandTracker {

    /**
     * Scratch set reused between ticks: {@code currentDemand} is consumed within a
     * single SamplingDriver tick (its result is never retained), so one shared
     * EnumSet removes the per-tick EnumSet + per-list ArrayList churn. EnumSet
     * iterates in enum-declaration order, which is fine — demand is a membership
     * test, not an ordering. Tick-thread only.
     */
    private static final EnumSet<Stat> SCRATCH =
            EnumSet.noneOf(Stat.class);

    private DemandTracker() {
    }

    /** Works out this tick's demand. Called once a tick, before anything reads {@link #currentDemand}. */
    public static void refresh() {
        SCRATCH.clear();
        fill(SCRATCH, MineTunerConfig.getInstance(), BenchmarkSession.isRecording());
        if (BenchmarkSession.isRecording() || ContextRecorder.live()) {
            SCRATCH.addAll(EnumSet.of(Stat.CPU, Stat.GPU_USAGE,
                    Stat.GPU_TEMP, Stat.GPU_CLOCK, Stat.VRAM_USED,
                    Stat.RENDERED_SECTIONS));
        }
    }

    /** Whether this tick needs a stat; lets a source skip the rest of its group. */
    public static boolean needs(Stat stat) {
        return SCRATCH.contains(stat);
    }

    /** The set made by the last {@link #refresh}. The next one rewrites it, so don't keep it. */
    public static Set<Stat> currentDemand() {
        return SCRATCH;
    }

    /**
     * Pure function of its inputs (fresh set, safe to retain), for tests.
     */
    public static Set<Stat> compute(MineTunerConfig cfg, boolean benchmarkRecording) {
        EnumSet<Stat> needed = EnumSet.noneOf(Stat.class);
        fill(needed, cfg, benchmarkRecording);
        return needed;
    }

    private static void fill(EnumSet<Stat> out, MineTunerConfig cfg, boolean benchmarkRecording) {
        // Lists count even while the overlay is hidden: graphs keep their history, and the
        // editor preview renders from the same data.
        for (MineTunerConfig.StatListConfig list : cfg.lists) addList(out, list);
        if (benchmarkRecording) {
            out.add(Stat.CPU);
            out.add(Stat.GPU_USAGE);
        }
    }

    private static void addList(EnumSet<Stat> out, MineTunerConfig.StatListConfig list) {
        if (list.useTemplate) {
            for (var line : TemplateEngine.getParsedLines(list)) {
                for (TemplateEngine.Token token : line) {
                    if (token instanceof TemplateEngine.StatToken st) out.add(st.stat());
                }
            }
        } else {
            // Order-free, allocation-free collector — see StatListConfig's doc.
            list.collectVisibleStats(out);
        }
    }
}
