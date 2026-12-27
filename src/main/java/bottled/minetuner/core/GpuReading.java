package bottled.minetuner.core;

/** One GPU sample. -1 in any field means unavailable. */
public record GpuReading(double tempC, double clockMhz, double usagePercent, double vramUsedMb, double vramMaxMb) {

    public static final GpuReading NONE = new GpuReading(-1, -1, -1, -1, -1);

    public GpuReading {
        tempC = known(tempC);
        clockMhz = known(clockMhz);
        usagePercent = known(usagePercent);
        vramUsedMb = known(vramUsedMb);
        vramMaxMb = vramMaxMb > 0 ? known(vramMaxMb) : -1;
    }

    private static double known(double v) {
        return v >= 0 && Double.isFinite(v) ? v : -1;
    }

    /** Takes each value this reading lacks from {@code fallback}. */
    public GpuReading or(GpuReading fallback) {
        // Used and total VRAM travel together when the fallback supplies "used", so they describe one card.
        boolean fallbackVram = vramUsedMb < 0 && fallback.vramUsedMb >= 0 && fallback.vramMaxMb > 0;
        return new GpuReading(
                tempC >= 0 ? tempC : fallback.tempC,
                clockMhz >= 0 ? clockMhz : fallback.clockMhz,
                usagePercent >= 0 ? usagePercent : fallback.usagePercent,
                vramUsedMb >= 0 ? vramUsedMb : fallback.vramUsedMb,
                fallbackVram || vramMaxMb < 0 ? fallback.vramMaxMb : vramMaxMb);
    }
}
