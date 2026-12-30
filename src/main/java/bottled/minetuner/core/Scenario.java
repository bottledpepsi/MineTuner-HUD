package bottled.minetuner.core;

import java.util.List;

/**
 * The changes to try on a run. Zero or empty means unchanged.
 *
 * @param gpuSpeed how many times as fast the other GPU is
 * @param fpsCap   a new frame limit, or -1 for none
 */
public record Scenario(String name, float gpuSpeed, float cpuSpeed, int width, int height, int fpsCap, int heapMb,
                       List<Measured> measured, Tweaks tweaks) {

    public static final Scenario NONE = new Scenario("", 0, 0, 0, 0, 0, 0, List.of());

    public Scenario(String name, float gpuSpeed, float cpuSpeed, int width, int height, int fpsCap, int heapMb,
                    List<Measured> measured) {
        this(name, gpuSpeed, cpuSpeed, width, height, fpsCap, heapMb, measured, Tweaks.NONE);
    }

    /** A change timed on one machine: what it multiplied CPU and GPU work by. */
    public record Measured(String label, float cpu, float gpu, String gpuName) {
    }

    /** Scenarios come from files and other people, so anything out of range reads as unchanged. */
    public Scenario {
        name = name == null ? "" : name.substring(0, Math.min(name.length(), 64));
        gpuSpeed = within(gpuSpeed, 0.05f, 20f) ? gpuSpeed : 0;
        cpuSpeed = within(cpuSpeed, 0.05f, 20f) ? cpuSpeed : 0;
        if (width < 320 || width > 16384 || height < 200 || height > 16384) width = height = 0;
        fpsCap = fpsCap == -1 || fpsCap >= 10 && fpsCap <= 1000 ? fpsCap : 0;
        heapMb = heapMb >= 512 && heapMb <= 262_144 ? heapMb : 0;
        measured = measured == null ? List.of() : measured.stream()
                .filter(m -> m != null && within(m.cpu(), 0.05f, 20f) && within(m.gpu(), 0.05f, 20f))
                .limit(8).toList();
        tweaks = tweaks == null ? Tweaks.NONE : tweaks;
    }

    private static boolean within(float v, float low, float high) {
        return v >= low && v <= high;
    }
}
