package bottled.minetuner.sample;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.hud.TemplateEngine;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The demand contract: which stats get sampled is exactly the union of every classic
 * list's visible stats, every template list's parsed tokens, and the benchmark's own
 * needs while recording — and nothing else. Also pins the allocation-free collector's
 * membership equality with the order-sensitive getVisibleStats().
 */
class DemandTrackerTest {

    // TemplateEngine must not warn into a real log for the synthetic token above.
    static {
        TemplateEngine.invalidate(0);
    }

    private static MineTunerConfig configWith(MineTunerConfig.StatListConfig list) {
        MineTunerConfig cfg = new MineTunerConfig();
        cfg.lists.add(list);
        return cfg;
    }

    @Test
    void classicListDemandIsItsVisibleStats() {
        MineTunerConfig.StatListConfig list = new MineTunerConfig.StatListConfig(0);
        list.setEnabled(Stat.FPS, true);
        list.setEnabled(Stat.TPS, true);

        var demand = DemandTracker.compute(configWith(list), false);
        assertTrue(demand.contains(Stat.FPS));
        assertTrue(demand.contains(Stat.TPS));
        assertFalse(demand.contains(Stat.BIOME));
    }

    @Test
    void templateListDemandIsItsTokens() {
        MineTunerConfig.StatListConfig list = new MineTunerConfig.StatListConfig(0);
        list.useTemplate = true;
        list.templateLines.add("FPS {fps} vs {ping}");

        var demand = DemandTracker.compute(configWith(list), false);
        assertTrue(demand.contains(Stat.FPS));
        assertTrue(demand.contains(Stat.PING));
        assertFalse(demand.contains(Stat.TPS));
    }

    @Test
    void recordingBenchmarkAddsItsOwnStats() {
        var demand = DemandTracker.compute(configWith(new MineTunerConfig.StatListConfig(0)), true);
        assertTrue(demand.contains(Stat.CPU));
        assertTrue(demand.contains(Stat.GPU_USAGE));
    }

    @Test
    void collectVisibleStatsMembershipMatchesGetVisibleStats() {
        MineTunerConfig.StatListConfig list = new MineTunerConfig.StatListConfig(0);
        // Enable an arbitrary, order-scattered selection.
        list.statOrder.remove(Stat.HEALTH.name());
        list.statOrder.add(2, Stat.HEALTH.name());
        for (Stat s : List.of(Stat.HEALTH, Stat.FPS,
                Stat.DIMENSION, Stat.GPU_TEMP)) {
            list.setEnabled(s, true);
        }

        EnumSet<Stat> collected = EnumSet.noneOf(Stat.class);
        list.collectVisibleStats(collected);
        assertEquals(EnumSet.copyOf(list.getVisibleStats()), collected,
                "the allocation-free collector must be membership-identical to getVisibleStats");
    }
}
