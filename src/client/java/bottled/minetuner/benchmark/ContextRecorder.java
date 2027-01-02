package bottled.minetuner.benchmark;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.core.RunContext;
import bottled.minetuner.sample.sources.EnvironmentInfoSource;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import oshi.ffm.SystemInfo;

/** Once a second of a recording, notes what the frames alone don't say. Render thread only. */
public final class ContextRecorder {

    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    /** How much of the recent past the live buffer keeps. */
    private static final int LIVE_SECONDS = 60;
    /** A minute at 1000 FPS. */
    private static final int LIVE_FRAMES = 60_000;

    /** One second being gathered: the benchmark and the live buffer each have their own. */
    private static final class Window {
        double ms;
        long cpuStart = -1, gcCount, gcMs, chunks;

        void reset() {
            ms = 0;
            cpuStart = threadCpuNanos();
            gcCount = gc(false);
            gcMs = gc(true);
            chunks = chunkArrivals;
        }
    }

    private static final Window RUN = new Window(), LIVE = new Window();
    private static final Deque<RunContext.Second> recent = new ArrayDeque<>();
    private static int recordingRun = -1;
    /** Every frame of the last minute while the buffer is on; the HUD's own history is far shorter. */
    private static float[] ring;
    private static int ringNext, ringCount;
    private static boolean awaitingCpu;
    private static boolean live;
    private static double liveClockMs;
    /** Chunks that have arrived since the game started. */
    private static long chunkArrivals;
    private static CompletableFuture<String> cpuName;

    private ContextRecorder() {
    }

    public static void chunkArrived() {
        chunkArrivals++;
    }

    /**
     * The processor's name, or empty until it is known. OSHI's first query is slow, so the first call starts
     * it off the render thread. Nothing is asked until the player records or opens What-If.
     */
    public static String cpuName() {
        if (cpuName == null) {
            cpuName = CompletableFuture.supplyAsync(() ->
                    new SystemInfo().getHardware().getProcessor().getProcessorIdentifier().getName());
        }
        return cpuName.isCompletedExceptionally() ? "" : cpuName.getNow("");
    }

    public static boolean live() {
        return live;
    }

    public static void setLive(boolean on) {
        ringNext = ringCount = 0;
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
            if (ring == null) ring = new float[LIVE_FRAMES];
            ring[ringNext] = deltaMs;
            ringNext = (ringNext + 1) % ring.length;
            ringCount = Math.min(ringCount + 1, ring.length);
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
            awaitingCpu = cpuName().isEmpty();
            RUN.reset();
        }
        RUN.ms += deltaMs;
        if (RUN.ms < 1000) return;
        BenchmarkSession.addSecond(sample(RUN, BenchmarkSession.capturedMs()));
        if (awaitingCpu && !cpuName().isEmpty()) {
            BenchmarkSession.setMeta(meta());
            awaitingCpu = false;
        }
        RUN.reset();
    }

    /** A copy of the last frames the mod holds, with the seconds that cover them. */
    public static Frozen freeze() {
        float[] frames = lastMinute();
        double start = liveClockMs;
        for (float ms : frames) start -= ms;
        List<RunContext.Second> seconds = new ArrayList<>();
        for (RunContext.Second s : recent) {
            if (s.atMs() <= start) continue;
            seconds.add(new RunContext.Second(s.atMs() - start, s.gpu(), s.thread(), s.heapUsedMb(), s.gcPauses(),
                    s.gcPauseMs(), s.entities(), s.chunks(), s.renderDist(), s.simDist(), s.width(), s.height(),
                    s.shaders(), s.mspt(), s.extra()));
        }
        return new Frozen(frames, new RunContext(seconds, meta()));
    }

    private static float[] lastMinute() {
        if (ringCount == 0) {
            float[] buffer = new float[MineTunerDataHolder.HISTORY_SIZE];
            return Arrays.copyOf(buffer, MineTunerDataHolder.copyRawFrametimes(buffer));
        }
        int take = 0;
        for (double ms = 0; take < ringCount && ms < LIVE_SECONDS * 1000; take++) {
            ms += ring[Math.floorMod(ringNext - 1 - take, ring.length)];
        }
        float[] out = new float[take];
        for (int i = 0; i < take; i++) out[i] = ring[Math.floorMod(ringNext - take + i, ring.length)];
        return out;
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
                : MineTunerDataHolder.mspt, extra(mc, window.chunks));
    }

    private static RunContext.Extra extra(Minecraft mc, long chunksBefore) {
        int hostiles = 0, passives = 0, items = 0, players = 0, other = 0;
        if (mc.level != null) {
            // Once a second, so walking the list costs little.
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (entity instanceof Player) players++;
                else if (entity instanceof ItemEntity) items++;
                else if (entity.getType().getCategory() == MobCategory.MONSTER) hostiles++;
                else if (entity.getType().getCategory() != MobCategory.MISC) passives++;
                else other++;
            }
        }
        double cpu = MineTunerDataHolder.cpuPercent;
        return new RunContext.Extra(
                reading(MineTunerDataHolder.gpuTempC), reading(MineTunerDataHolder.gpuClockMhz),
                reading(MineTunerDataHolder.vramUsedMb), reading(MineTunerDataHolder.vramMaxMb),
                cpu < 0 ? Float.NaN : (float) (cpu / 100),
                mc.level == null ? Float.NaN : MineTunerDataHolder.renderedSections,
                chunkArrivals - chunksBefore,
                hostiles, passives, items, players, other,
                particles(mc),
                mc.level == null ? Float.NaN : mc.level.isThundering() ? 2 : mc.level.isRaining() ? 1 : 0,
                fov(mc),
                Math.round(mc.getWindow().getWidth() / (float) Math.max(1, mc.getWindow().getGuiScaledWidth())),
                mc.options.entityDistanceScaling().get().floatValue(),
                mc.options.particles().get().ordinal());
    }

    private static float reading(double value) {
        return value < 0 ? Float.NaN : (float) value;
    }

    // shortcut: these two names could not be checked against the game's source, so they are looked up
    // by reflection and read as unknown if missing. Call them directly once a build confirms them.

    private static final java.util.Set<String> WARNED = new java.util.HashSet<>();

    private static void warnOnce(String what, Exception e) {
        if (WARNED.add(what)) {
            bottled.minetuner.MineTunerMod.LOGGER.warn("Recordings will not include the {}: {}", what, e.toString());
        }
    }

    /** The particle engine reports its count as text. */
    private static float particles(Minecraft mc) {
        try {
            Object count = mc.particleEngine.getClass().getMethod("countParticles").invoke(mc.particleEngine);
            return Float.parseFloat(String.valueOf(count));
        } catch (ReflectiveOperationException | NumberFormatException e) {
            warnOnce("particle count", e);
            return Float.NaN;
        }
    }

    private static float fov(Minecraft mc) {
        try {
            Object option = mc.options.getClass().getMethod("fov").invoke(mc.options);
            Object value = option.getClass().getMethod("get").invoke(option);
            return value instanceof Number n ? n.floatValue() : Float.NaN;
        } catch (ReflectiveOperationException e) {
            warnOnce("field of view", e);
            return Float.NaN;
        }
    }

    /** 0 where the JVM can't say; the com.sun API is not on every one. */
    private static int systemRamMb() {
        return ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean sun
                ? (int) (sun.getTotalMemorySize() / (1024 * 1024)) : 0;
    }

    private static RunContext.Meta meta() {
        Minecraft mc = Minecraft.getInstance();
        int limit = mc.options.framerateLimit().get();
        return new RunContext.Meta(RenderSystem.getDevice().getDeviceInfo().name(), cpuName(),
                (int) (Runtime.getRuntime().maxMemory() / (1024 * 1024)),
                limit >= 260 ? 0 : limit, mc.options.enableVsync().get(), // 260 is the slider's "unlimited"
                systemRamMb(),
                EnvironmentInfoSource.shaderPackName());
    }
}
