package bottled.minetuner.sample;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.GpuReading;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Owns the OSHI and LibreHardwareMonitor pollers and is the only writer of the GPU fields in
 * {@link MineTunerDataHolder}. Each poller hands in its own latest reading; they are merged per
 * field here, so one source failing never erases the other's values.
 */
public final class GpuSensors {

    private static final long MIN_STALE_NANOS = 5_000_000_000L;
    private static final Set<MineTunerConfig.Stat> GPU_STATS = EnumSet.of(MineTunerConfig.Stat.GPU_TEMP,
            MineTunerConfig.Stat.GPU_CLOCK, MineTunerConfig.Stat.GPU_USAGE, MineTunerConfig.Stat.VRAM_USED);

    private record Sample(GpuReading reading, long atNanos) {
    }

    // Guarded by GpuSensors.class.
    private static Sample oshi, lhm;

    // Written by the client thread, read by the pollers.
    private static volatile boolean wanted;
    private static volatile String renderer = "";
    private static volatile String rendererVendor = "";

    private static OshiGpuPoller oshiPoller; // client thread only

    private GpuSensors() {
    }

    /** Once per client tick. {@code gpuName} and {@code gpuVendor} are what Minecraft renders on. */
    public static void tick(boolean inWorld, String gpuName, String gpuVendor) {
        rendererVendor = gpuVendor == null ? "" : gpuVendor;
        setDemand(inWorld && (MineTunerConfig.getInstance().alertsWantGpu()
                || !Collections.disjoint(DemandTracker.currentDemand(), GPU_STATS)), gpuName);
        publish(System.nanoTime()); // expires readings from a source that has hung
    }

    static void setDemand(boolean gpuStatsNeeded, String gpuName) {
        renderer = gpuName == null ? "" : gpuName;
        wanted = gpuStatsNeeded;
    }

    /** Starts, stops or restarts the pollers to match the config. Client thread only. */
    public static void reconcile() {
        if (MineTunerConfig.getInstance().usesOshi()) {
            if (oshiPoller == null) {
                oshiPoller = new OshiGpuPoller(() -> OshiGpus.list()); // OSHI loads on the poller thread
                oshiPoller.start();
            }
        } else {
            stopOshi(0);
        }
        HardwareSensorPoller.reconcileWithConfig();
        publish(System.nanoTime());
    }

    public static void shutdown() {
        stopOshi(1000); // long enough to close the session; a wedged native call is abandoned
        HardwareSensorPoller.stop();
    }

    private static void stopOshi(long joinMs) {
        if (oshiPoller == null) return;
        oshiPoller.stop(joinMs);
        oshiPoller = null;
        synchronized (GpuSensors.class) {
            oshi = null;
        }
    }

    static boolean wanted() {
        return wanted;
    }

    static String renderer() {
        return renderer;
    }

    static String rendererVendor() {
        return rendererVendor;
    }

    static synchronized void offerOshi(OshiGpuPoller from, GpuReading reading) {
        if (from.stopped()) return; // a stopped poller may still be returning from a slow read
        oshi = stamp(reading);
        publish(System.nanoTime());
    }

    /** Lock order: a poller's class lock first, then this one. Never take them the other way round. */
    static synchronized void offerLhm(GpuReading reading) {
        lhm = stamp(reading);
        publish(System.nanoTime());
    }

    private static Sample stamp(GpuReading reading) {
        return reading == null ? null : new Sample(reading, System.nanoTime());
    }

    static synchronized void publish(long nowNanos) {
        MineTunerConfig cfg = MineTunerConfig.getInstance();
        long staleAfter = Math.max(MIN_STALE_NANOS, 1_000_000L
                * (3L * cfg.hardwareSensorPollIntervalMs + cfg.hardwareSensorRequestTimeoutMs));
        boolean oshiLive = cfg.usesOshi() && oshi != null && nowNanos - oshi.atNanos <= staleAfter;
        boolean lhmLive = cfg.usesLhm() && lhm != null && nowNanos - lhm.atNanos <= staleAfter;
        GpuReading merged = (oshiLive ? oshi.reading : GpuReading.NONE)
                .or(lhmLive ? lhm.reading : GpuReading.NONE);
        MineTunerDataHolder.gpuTempC = merged.tempC();
        MineTunerDataHolder.gpuClockMhz = merged.clockMhz();
        MineTunerDataHolder.gpuUsagePercent = merged.usagePercent();
        MineTunerDataHolder.vramUsedMb = merged.vramUsedMb();
        MineTunerDataHolder.vramMaxMb = merged.vramMaxMb();
        MineTunerDataHolder.hardwareSensorsReachable = lhmLive;
    }
}
