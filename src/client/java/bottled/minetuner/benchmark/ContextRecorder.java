package bottled.minetuner.benchmark;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.core.RunContext;
import bottled.minetuner.sample.sources.EnvironmentInfoSource;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;

/** Once a second of a recording, notes what the frames alone don't say. Render thread only. */
public final class ContextRecorder {

    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    private static double windowMs;
    private static long cpuStart = -1, gcCount, gcMs;
    private static int recordingRun = -1;

    private ContextRecorder() {
    }

    /** Called after each frame the benchmark has taken. */
    public static void onFrame(float deltaMs) {
        // No client in unit tests.
        if (!BenchmarkSession.isRecording() || Minecraft.getInstance() == null) return;
        if (recordingRun != BenchmarkSession.runId()) {
            recordingRun = BenchmarkSession.runId();
            BenchmarkSession.setMeta(meta());
            reset();
        }
        windowMs += deltaMs;
        if (windowMs < 1000) return;
        BenchmarkSession.addSecond(sample(BenchmarkSession.capturedMs()));
        reset();
    }

    private static void reset() {
        windowMs = 0;
        cpuStart = threadCpuNanos();
        gcCount = gc(false);
        gcMs = gc(true);
    }

    private static long threadCpuNanos() {
        return THREADS.isCurrentThreadCpuTimeSupported() ? THREADS.getCurrentThreadCpuTime() : -1;
    }

    /** Stop-the-world collections only; background cycles don't stall a frame. */
    private static long gc(boolean time) {
        long total = 0;
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            if (bean.getName().contains("Cycles") || bean.getName().contains("Concurrent")) continue;
            total += Math.max(0, time ? bean.getCollectionTime() : bean.getCollectionCount());
        }
        return total;
    }

    private static RunContext.Second sample(double atMs) {
        Minecraft mc = Minecraft.getInstance();
        long cpu = threadCpuNanos();
        // A menu's frames say nothing about the game's load, so its signals are left unknown.
        boolean playing = mc.level != null && mc.gui.screen() == null;
        float thread = playing && cpu >= 0 && cpuStart >= 0
                ? (float) Math.min(1, (cpu - cpuStart) / (windowMs * 1_000_000)) : Float.NaN;
        double usage = MineTunerDataHolder.gpuUsagePercent;
        float gpu = playing && usage >= 0 ? (float) Math.min(1, usage / 100) : Float.NaN;
        Boolean shaders = EnvironmentInfoSource.shadersInUse();
        return new RunContext.Second(atMs, gpu, thread, (int) MineTunerDataHolder.memUsedMb,
                (int) (gc(false) - gcCount), (int) (gc(true) - gcMs),
                mc.level == null ? 0 : mc.level.getEntityCount(),
                mc.level == null ? 0 : mc.level.getChunkSource().getLoadedChunksCount(),
                mc.options.renderDistance().get(), mc.options.simulationDistance().get(),
                mc.getWindow().getWidth(), mc.getWindow().getHeight(),
                shaders == null ? -1 : shaders ? 1 : 0, MineTunerDataHolder.mspt < 0 ? Float.NaN
                : MineTunerDataHolder.mspt);
    }

    private static RunContext.Meta meta() {
        Minecraft mc = Minecraft.getInstance();
        int limit = mc.options.framerateLimit().get();
        return new RunContext.Meta(RenderSystem.getDevice().getDeviceInfo().name(), "",
                (int) (Runtime.getRuntime().maxMemory() / (1024 * 1024)),
                limit >= 260 ? 0 : limit, mc.options.enableVsync().get()); // 260 is the slider's "unlimited"
    }
}
