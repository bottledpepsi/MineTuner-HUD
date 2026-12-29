package bottled.minetuner.benchmark;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.core.RunContext;
import bottled.minetuner.sample.sources.EnvironmentInfoSource;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

/** Once a second of a recording, notes what the frames alone don't say. Render thread only. */
public final class ContextRecorder {

    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    /** How much of the recent past the live buffer keeps. */
    private static final int LIVE_SECONDS = 60;

    /** One second being gathered: the benchmark and the live buffer each have their own. */
    private static final class Window {
        double ms;
        long cpuStart = -1, gcCount, gcMs;

        void reset() {
            ms = 0;
            cpuStart = threadCpuNanos();
            gcCount = gc(false);
            gcMs = gc(true);
        }
    }

    private static final Window RUN = new Window(), LIVE = new Window();
    private static final Deque<RunContext.Second> recent = new ArrayDeque<>();
    private static int recordingRun = -1;
    private static boolean live;
    private static double liveClockMs;

    private ContextRecorder() {
    }

    public static boolean live() {
        return live;
    }

    public static void setLive(boolean on) {
        live = on;
        recent.clear();
        liveClockMs = 0;
        if (on) LIVE.reset();
    }

    /** Called after each frame, once the benchmark and the frame history have taken it. */
    public static void onFrame(float deltaMs) {
        // No client in unit tests.
        if (Minecraft.getInstance() == null) return;
        if (live) {
            liveClockMs += deltaMs;
            LIVE.ms += deltaMs;
            if (LIVE.ms >= 1000) {
                recent.addLast(sample(LIVE, liveClockMs));
                if (recent.size() > LIVE_SECONDS) recent.removeFirst();
                LIVE.reset();
            }
        }
        if (!BenchmarkSession.isRecording()) return;
        if (recordingRun != BenchmarkSession.runId()) {
            recordingRun = BenchmarkSession.runId();
            BenchmarkSession.setMeta(meta());
            RUN.reset();
        }
        RUN.ms += deltaMs;
        if (RUN.ms < 1000) return;
        BenchmarkSession.addSecond(sample(RUN, BenchmarkSession.capturedMs()));
        RUN.reset();
    }

    /** A copy of the last frames the mod holds, with the seconds that cover them. */
    public static Frozen freeze() {
        float[] buffer = new float[MineTunerDataHolder.HISTORY_SIZE];
        float[] frames = Arrays.copyOf(buffer, MineTunerDataHolder.copyRawFrametimes(buffer));
        double start = liveClockMs;
        for (float ms : frames) start -= ms;
        List<RunContext.Second> seconds = new ArrayList<>();
        for (RunContext.Second s : recent) {
            if (s.atMs() <= start) continue;
            seconds.add(new RunContext.Second(s.atMs() - start, s.gpu(), s.thread(), s.heapUsedMb(), s.gcPauses(),
                    s.gcPauseMs(), s.entities(), s.chunks(), s.renderDist(), s.simDist(), s.width(), s.height(),
                    s.shaders(), s.mspt()));
        }
        return new Frozen(frames, new RunContext(seconds, meta()));
    }

    public record Frozen(float[] frames, RunContext context) {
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

    private static RunContext.Second sample(Window window, double atMs) {
        Minecraft mc = Minecraft.getInstance();
        long cpu = threadCpuNanos();
        // A menu's frames say nothing about the game's load, so its signals are left unknown.
        boolean playing = mc.level != null && mc.gui.screen() == null;
        float thread = playing && cpu >= 0 && window.cpuStart >= 0
                ? (float) Math.min(1, (cpu - window.cpuStart) / (window.ms * 1_000_000)) : Float.NaN;
        double usage = MineTunerDataHolder.gpuUsagePercent;
        float gpu = playing && usage >= 0 ? (float) Math.min(1, usage / 100) : Float.NaN;
        Boolean shaders = EnvironmentInfoSource.shadersInUse();
        return new RunContext.Second(atMs, gpu, thread, (int) MineTunerDataHolder.memUsedMb,
                (int) (gc(false) - window.gcCount), (int) (gc(true) - window.gcMs),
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
