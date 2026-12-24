package bottled.minetuner.core;

import java.util.List;
import java.util.Set;

/** The starting layouts offered on first run. Stats are named, in display order. */
public enum Preset {
    MINIMAL(List.of("FPS")),
    PVP(List.of("FPS", "FPS_1PCT_LOW", "PING")),
    BUILDER(List.of("COORDS", "FACING", "BIOME", "LIGHT_LEVEL", "FPS")),
    PERFORMANCE(List.of("FPS", "FPS_1PCT_LOW", "FRAMETIME", "MSPT", "MEMORY", "GC_TIME"), "FRAMETIME");

    public final List<String> stats;
    public final Set<String> graphs;

    Preset(List<String> stats, String... graphs) {
        this.stats = stats;
        this.graphs = Set.of(graphs);
    }
}
