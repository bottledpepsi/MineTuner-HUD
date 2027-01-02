package bottled.minetuner.benchmark;

import bottled.minetuner.core.BenchmarkTimer;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.MineTunerMod;
import bottled.minetuner.core.FpsMath;
import bottled.minetuner.core.PercentileLowFps;
import bottled.minetuner.core.RunContext;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class BenchmarkSession {

    /**
     * Ceiling on captured samples, see the class doc's "Cap" section above. Public so the
     * GUI can explain an auto-stop if it ever observes one (state flips STOPPED with no
     * user Stop keypress).
     */
    /** A run stops after this much captured frame time. */
    static final double MAX_CAPTURE_MS = 30 * 60 * 1000.0;
    /** Bounds memory if frames are very short: 30 minutes at 1,000 FPS. */
    public static final int MAX_SAMPLES = 1000 * 60 * 30;
    private static final ExecutorService SAVE_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MineTuner-BenchmarkSave");
        t.setDaemon(true);
        return t;
    });
    private static State state = State.IDLE;
    /**
     * True when the current/last frozen run ended via the {@link #MAX_SAMPLES}
     * auto-stop rather than a user Stop press — the GUI surfaces this so the
     * "you forgot it was running" case is visible in-game, not only in the log.
     */
    private static volatile boolean autoStopped = false;

    // --- Active capture ---
    // Manually-doubling float[] rather than List<Float> to avoid autoboxing on a buffer
    // that can grow into the hundreds of thousands of entries — this is appended to once
    // per rendered frame while recording, so avoiding a Float allocation per sample matters
    // here in a way it wouldn't for a UI-scale list.
    //
    // Three parallel arrays (frametime/cpu/gpu), all indexed by the same captureSize and
    // grown/reset together, rather than one array-of-records — keeps each series a plain
    // float[] for cheap graphing (MineTunerDataHolder.RingBuffer#snapshot()-style copy-out)
    // and for the CSV writer, with no per-sample object/boxing overhead either way.
    private static final int INITIAL_CAPACITY = 4096;
    private static float[] capture = new float[INITIAL_CAPACITY];
    /**
     * CPU% at each sample's frame, or -1f where CPU% was unavailable that frame — same
     * sentinel convention as MineTunerDataHolder#cpuPercent itself. Parallel to capture.
     */
    private static float[] cpuCapture = new float[INITIAL_CAPACITY];
    /**
     * GPU usage% at each sample's frame, or -1f where unavailable (hardware sensors off,
     * or not yet polled) — same sentinel convention as MineTunerDataHolder#gpuUsagePercent.
     * Parallel to capture.
     */
    private static float[] gpuCapture = new float[INITIAL_CAPACITY];
    private static int captureSize = 0;
    private static double capturedMs = 0;
    /** Kept up to date while capturing, so stop() needn't walk the series again. */
    private static double cpuWeighted = 0;
    private static double cpuMs = 0;
    private static boolean sawCpu = false;
    private static boolean sawGpu = false;

    private static long startNanos = 0L;
    private static long stopNanos = 0L;
    /**
     * Wall-clock instants of Start/Stop, for the saved summary's "Started" line. The
     * nanoTime fields above are monotonic and meaningless as calendar times.
     */
    private static Instant startedAt = Instant.EPOCH;
    // --- Frozen final results, valid only once state == STOPPED ---
    private static float finalAvgFps = 0f;
    /** Sorting a long run takes long enough to hitch, so the lows are worked out on the save thread. */
    private static CompletableFuture<PercentileLowFps.Lows> finalLows = noLows();
    private static double finalAvgCpuPercent = -1.0;
    /**
     * Whether each frozen series holds at least one real (non-sentinel) sample. Decided once
     * in stop() so the GUI never scans a series per frame.
     */
    private static boolean finalHasCpuData = false;
    private static long finalDurationNanos = 0L;
    private static int finalSampleCount = 0;
    private static boolean finalHasGpuData = false;
    private static float[] finalCpuSeries = new float[0];
    private static float[] finalGpuSeries = new float[0];
    // --- Lifecycle ---
    // Frozen copies of the full per-sample series, sized exactly to finalSampleCount, kept
    // around after stop() (unlike the older behavior of only keeping the derived summary
    // numbers) so the GUI's post-stop graphs and the background save both have real per-sample
    // history to draw/write from, not just the three headline numbers. Frozen separately
    // from the live `capture`/`cpuCapture`/`gpuCapture` buffers (rather than just trusting
    // captureSize to still be valid) so a subsequent start() — which resets captureSize back
    // to 0 to begin reusing the same backing arrays — can never retroactively invalidate or
    // truncate a previous run's already-stopped results out from under the GUI/writer.
    private static float[] finalFrametimes = new float[0];
    /**
     * Incremented by start()/reset(); lets an in-flight save notice that its run was
     * discarded and not report its outcome against the next run.
     */
    private static volatile int runId = 0;
    /** The run's time limit in seconds, or 0 without one. */
    private static int limitSeconds;
    /** A timed run has ended and nobody has been told yet. */
    private static boolean timeUpUnannounced;
    private static volatile SaveState saveState = SaveState.IDLE;
    private static volatile Path lastSavedPath = null;
    private static final List<RunContext.Second> seconds = new ArrayList<>();
    private static RunContext.Meta meta;
    private static RunContext finalContext = RunContext.EMPTY;

    private BenchmarkSession() {
    }

    static int runId() {
        return runId;
    }

    static double capturedMs() {
        return capturedMs;
    }

    static void setMeta(RunContext.Meta setup) {
        meta = setup;
    }

    static void addSecond(RunContext.Second second) {
        if (state == State.RECORDING) seconds.add(second);
    }

    /** The stopped run's context, empty before any run has stopped. */
    public static RunContext finalContext() {
        return finalContext;
    }

    // --- Per-frame hook ---

    /**
     * Appends one frametime sample if (and only if) a benchmark is currently RECORDING —
     * a no-op otherwise, so calling this unconditionally from MineTunerDataHolder's
     * existing per-frame hook is cheap even when no benchmark is running. Must be called
     * with the same raw (unsmoothed) per-frame deltaMs value already computed at Feature
     * 1's sampling point in MineTunerDataHolder#recordFrametime — the same value pushed
     * to rawFrametimeHistory there — not a second, independently-measured timing.
     *
     * <p>Alongside the frametime, this also records the current
     * {@link MineTunerDataHolder#cpuPercent} and {@link MineTunerDataHolder#gpuUsagePercent}
     * for this same frame. Both are read live rather than passed in: by the time a render
     * frame's recordFrametime() fires, MineTunerDataHolder's own fast/slow metric sampling
     * (FastMetricsSource/SlowMetricsSource, on SamplingDriver's own cadence — see those
     * classes) has already kept cpuPercent/gpuUsagePercent continuously fresh, so no second
     * sampling path is needed here; this simply captures a per-frame snapshot of values
     * that already exist. GPU usage in particular only truly updates roughly once every
     * ~1.5s (the sensor poll interval), so several
     * consecutive captured samples will legitimately repeat the same GPU reading between
     * polls; that's an accurate reflection of the source data, not a sampling bug.
     */
    public static void recordFrametimeIfRecording(float deltaMs) {
        if (state != State.RECORDING) return;
        if (stopIfTimeUp()) return;

        if (captureSize >= MAX_SAMPLES || capturedMs >= MAX_CAPTURE_MS) {
            // Auto-stop cleanly rather than growing the buffers indefinitely — see the
            // class doc's "Cap" section. This still computes a valid final result over
            // the (very long) capped window; it just means "you forgot this was running."
            autoStopped = true;
            MineTunerMod.LOGGER.warn(
                    "MineTuner benchmark hit its length limit after {} samples and was auto-stopped — "
                            + "if this wasn't intentional, remember to press Stop/Freeze "
                            + "when a benchmark run is done.", captureSize);
            stop();
            return;
        }

        if (captureSize == capture.length) {
            int newCap = Math.min(MAX_SAMPLES, capture.length * 2);
            capture = Arrays.copyOf(capture, newCap);
            cpuCapture = Arrays.copyOf(cpuCapture, newCap);
            gpuCapture = Arrays.copyOf(gpuCapture, newCap);
        }
        capture[captureSize] = deltaMs;
        cpuCapture[captureSize] = (float) MineTunerDataHolder.cpuPercent;
        gpuCapture[captureSize] = (float) MineTunerDataHolder.gpuUsagePercent;
        float cpu = cpuCapture[captureSize];
        if (cpu >= 0f) {
            sawCpu = true;
            if (deltaMs > 0f) {
                cpuWeighted += (double) cpu * deltaMs;
                cpuMs += deltaMs;
            }
        }
        sawGpu |= gpuCapture[captureSize] >= 0f;
        captureSize++;
        capturedMs += deltaMs;
    }

    private static boolean stopIfTimeUp() {
        if (!BenchmarkTimer.isUp(System.nanoTime() - startNanos, limitSeconds)) return false;
        stop();
        finalDurationNanos = limitSeconds * 1_000_000_000L; // noticed a frame or a tick late
        timeUpUnannounced = true;
        return true;
    }

    /**
     * Called every client tick, so a timed run also ends where no world is being drawn.
     * True once for each timed run that has ended.
     */
    public static boolean tick() {
        if (state == State.RECORDING) stopIfTimeUp();
        boolean ended = timeUpUnannounced;
        timeUpUnannounced = false;
        return ended;
    }

    /** The current or last run's time limit in seconds, or 0 without one. */
    public static int limitSeconds() {
        return limitSeconds;
    }

    // --- Live/state getters, for the GUI ---

    public static State state() {
        return state;
    }

    public static boolean isRecording() {
        return state == State.RECORDING;
    }

    /**
     * True when this run ended via the {@link #MAX_SAMPLES} auto-stop instead of a
     * user Stop press. Cleared by start()/reset().
     */
    public static boolean wasAutoStopped() {
        return autoStopped;
    }

    public static boolean hasFrozenResult() {
        return state == State.STOPPED;
    }

    /**
     * Samples captured so far in the active recording, or the frozen run's final count
     * once stopped. 0 while IDLE.
     */
    public static int liveSampleCount() {
        return state == State.IDLE ? 0 : captureSize;
    }

    /**
     * Elapsed nanos since Start while RECORDING, frozen duration once STOPPED, or 0
     * while IDLE. Safe to call every frame the GUI is open — this is a cheap
     * System.nanoTime() subtraction, not a recomputation of anything derived from the
     * capture buffer.
     */
    public static long elapsedNanos() {
        return switch (state) {
            case IDLE -> 0L;
            case RECORDING -> System.nanoTime() - startNanos;
            case STOPPED -> finalDurationNanos;
        };
    }

    // --- Frozen final-result getters, valid once hasFrozenResult() is true ---
    // Each returns a "not available"-style sentinel before a benchmark has ever
    // completed, following the same convention MineTunerDataHolder's own getters use
    // (NaN for percentile lows, -1 for CPU) rather than a misleading 0.

    public static float finalAvgFps() {
        return finalAvgFps;
    }

    private static CompletableFuture<PercentileLowFps.Lows> noLows() {
        return CompletableFuture.completedFuture(
                new PercentileLowFps.Lows(PercentileLowFps.UNAVAILABLE, PercentileLowFps.UNAVAILABLE));
    }

    /** False for a moment after Stop, while the lows are still being sorted. */
    public static boolean lowsReady() {
        return finalLows.isDone();
    }

    public static float final1LowFps() {
        return finalLows.getNow(noLows().join()).low1Pct();
    }

    public static float final01LowFps() {
        return finalLows.getNow(noLows().join()).low01Pct();
    }

    /**
     * -1.0 if CPU% was unavailable for the whole run (see MineTunerDataHolder#cpuPercent's
     * own -1 sentinel), matching getFormattedCpu()'s N/A convention.
     */
    public static double finalAvgCpuPercent() {
        return finalAvgCpuPercent;
    }

    public static long finalDurationNanos() {
        return finalDurationNanos;
    }

    public static int finalSampleCount() {
        return finalSampleCount;
    }

    // --- Frozen full-history getters, valid once hasFrozenResult() is true ---
    // Empty arrays before any run has completed (or after reset()), same "empty rather
    // than null" convention MineTunerDataHolder.RingBuffer#snapshot() uses, so the GUI's
    // graphing code never needs a null check before reading length/iterating.

    /**
     * Starts a fresh benchmark, discarding any previous run's results — matches RTSS's
     * F9 "start/reset" semantics: pressing Start while a previous run is STOPPED (still
     * showing old results) clearly discards those results and begins fresh rather than
     * blending two runs' data together, and pressing Start again while already RECORDING
     * restarts cleanly rather than corrupting/appending to the in-progress capture.
     */
    public static void start() {
        start(0);
    }

    /** The same, ending by itself after {@code length} seconds; 0 runs until stopped. */
    public static void start(int length) {
        limitSeconds = Math.max(0, Math.min(length, BenchmarkTimer.MAX_SECONDS));
        timeUpUnannounced = false;
        autoStopped = false;
        capturedMs = 0;
        captureSize = 0;
        cpuWeighted = 0;
        cpuMs = 0;
        sawCpu = false;
        sawGpu = false;
        startNanos = System.nanoTime();
        stopNanos = 0L;
        startedAt = Instant.now();
        runId++;
        seconds.clear();
        meta = null;
        saveState = SaveState.IDLE;
        lastSavedPath = null;
        finalAvgFps = 0f;
        finalLows = noLows();
        finalAvgCpuPercent = -1.0;
        finalHasCpuData = false;
        finalHasGpuData = false;
        finalDurationNanos = 0L;
        finalSampleCount = 0;
        // Deliberately NOT resetting finalFrametimes/finalCpuSeries/finalGpuSeries here,
        // unlike every scalar final* field above. Those scalars are safe to clear early
        // because nothing ever reads them outside state()==STOPPED (see drawLiveSection(),
        // which reads only elapsedNanos()/liveSampleCount() while RECORDING, never the
        // final* getters). The three series arrays are different: they're also the class's
        // documented on-the-record "valid once hasFrozenResult() is true" contract (see
        // their own field doc above), and hasFrozenResult() only flips to false once THIS
        // start() call's state=RECORDING below takes effect — clearing them here, before
        // stop() has produced this run's own data to replace them with, would leave a
        // (currently harmless, but contract-violating) window where a caller could observe
        // an empty series for a run whose headline numbers might still be visible elsewhere.
        // They're correctly overwritten only inside stop(), the one place that should ever
        // change them with real data — see stop()'s own finalFrametimes = window; line below.
        state = State.RECORDING;
    }

    /**
     * Stops recording and computes final avg/1%-low/0.1%-low over exactly the recorded
     * window, freezing them (and the full per-sample series behind {@link #finalFrametimeSeriesView()}
     * / {@link #finalCpuSeriesView()} / {@link #finalGpuSeriesView()}) for display until the next
     * {@link #start()}. A no-op if not currently RECORDING (e.g. a stray Stop keypress
     * while IDLE/STOPPED).
     */
    public static void stop() {
        if (state != State.RECORDING) return;

        stopNanos = System.nanoTime();
        finalDurationNanos = stopNanos - startNanos;
        finalSampleCount = captureSize;

        float[] window = Arrays.copyOf(capture, captureSize);
        finalFrametimes = window;
        finalCpuSeries = Arrays.copyOf(cpuCapture, captureSize);
        finalGpuSeries = Arrays.copyOf(gpuCapture, captureSize);
        // The frozen copies are all that is read from here on, so a long run's much larger
        // capture buffers don't need to stay allocated.
        capture = new float[INITIAL_CAPACITY];
        cpuCapture = new float[INITIAL_CAPACITY];
        gpuCapture = new float[INITIAL_CAPACITY];

        // True average: frames / elapsed time (not the mean of per-frame FPS, which
        // overstates the average whenever frame times vary). Matches the session Avg FPS stat.
        finalAvgFps = FpsMath.averageFps(captureSize, capturedMs);
        finalLows = CompletableFuture.supplyAsync(() -> PercentileLowFps.computeLows(window,
                MineTunerDataHolder.FPS_1LOW_MIN_SAMPLES, MineTunerDataHolder.FPS_01LOW_MIN_SAMPLES), SAVE_EXECUTOR);

        // Process CPU load averaged over the whole run: each frame's reading is held for
        // that frame's duration, unavailable (-1) frames are ignored.
        finalAvgCpuPercent = cpuMs > 0.0 ? cpuWeighted / cpuMs : -1.0;
        finalHasCpuData = sawCpu;
        finalHasGpuData = sawGpu;

        finalContext = new RunContext(List.copyOf(seconds), meta);
        state = State.STOPPED;
    }

    /**
     * Discards any frozen results and returns to IDLE, e.g. if a future settings/reset
     * action ever needs a "forget everything" path distinct from starting a new run.
     * Not currently wired to any keybind/button — {@link #start()} already covers the
     * "discard old results and go fresh" UX this feature calls for — but kept as a
     * small, clearly-named seam rather than folding "discard" logic only into start().
     */
    public static void reset() {
        limitSeconds = 0;
        timeUpUnannounced = false;
        autoStopped = false;
        captureSize = 0;
        capturedMs = 0;
        startNanos = 0L;
        stopNanos = 0L;
        startedAt = Instant.EPOCH;
        runId++;
        saveState = SaveState.IDLE;
        lastSavedPath = null;
        finalHasCpuData = false;
        finalHasGpuData = false;
        finalAvgFps = 0f;
        finalLows = noLows();
        finalAvgCpuPercent = -1.0;
        finalDurationNanos = 0L;
        finalSampleCount = 0;
        // Unlike start() above (which deliberately leaves these three alone — see its own
        // comment), reset()'s whole documented purpose is "discard everything and go back
        // to IDLE", so clearing them here is correct, not the same premature-clear bug
        // start() had.
        finalFrametimes = new float[0];
        finalCpuSeries = new float[0];
        finalGpuSeries = new float[0];
        seconds.clear();
        meta = null;
        finalContext = RunContext.EMPTY;
        state = State.IDLE;
    }

    /**
     * Read-only views of the frozen series for per-frame drawing: no copy is made, and
     * callers MUST NOT modify the returned arrays (they are the frozen backing arrays; a
     * new run replaces them with fresh arrays, it never edits them in place).
     */
    public static float[] finalFrametimeSeriesView() {
        return finalFrametimes;
    }

    public static float[] finalCpuSeriesView() {
        return finalCpuSeries;
    }

    public static float[] finalGpuSeriesView() {
        return finalGpuSeries;
    }

    // --- Saving ---

    /**
     * True if CPU load was available on at least one frame of the frozen run.
     */
    public static boolean hasCpuData() {
        return finalHasCpuData;
    }

    /**
     * True if GPU usage was available on at least one frame (false whenever hardware
     * sensors were off, which is the default).
     */
    public static boolean hasGpuData() {
        return finalHasGpuData;
    }

    public static SaveState saveState() {
        return saveState;
    }

    /**
     * Folder of the most recent successful save of this run, or null.
     */
    public static Path lastSavedPath() {
        return lastSavedPath;
    }

    /**
     * Saves the currently-frozen run on a background thread (see {@link BenchmarkResultWriter}
     * for the format and location); poll {@link #saveState()} for the outcome. A no-op unless
     * a frozen result exists and no save is already in flight. The frozen arrays are never
     * modified after stop(), so the writer reads them directly; a later start() replaces
     * them with fresh arrays and cannot corrupt a write that is still running.
     */
    /** Where saved runs live, one folder each. */
    public static Path savedRunsDir() {
        return BenchmarkResultWriter.root();
    }

    public static void saveToFolderAsync() {
        if (state != State.STOPPED || saveState == SaveState.SAVING) return;
        // Read on this thread: a new run may replace these before the save starts.
        final CompletableFuture<PercentileLowFps.Lows> lows = finalLows;
        final long duration = finalDurationNanos;
        final int samples = finalSampleCount;
        final float average = finalAvgFps;
        final double cpu = finalAvgCpuPercent;
        final float[] frames = finalFrametimes, cpuSeries = finalCpuSeries, gpuSeries = finalGpuSeries;
        final Instant started = startedAt;
        final RunContext context = finalContext;
        final int savingRun = runId;
        saveState = SaveState.SAVING;
        SAVE_EXECUTOR.execute(() -> {
            Path dir = null;
            try {
                PercentileLowFps.Lows done = lows.join(); // queued ahead of this on the same thread
                dir = BenchmarkResultWriter.write(new BenchmarkResultWriter.Result(duration, samples,
                        average, done.low1Pct(), done.low01Pct(), cpu, frames, cpuSeries, gpuSeries, started,
                        context));
            } catch (RuntimeException e) {
                MineTunerMod.LOGGER.error("Failed to save benchmark results.", e);
            } finally {
                if (runId == savingRun) { // else a newer run started: stay out of its state.
                    lastSavedPath = dir;
                    saveState = dir != null ? SaveState.SAVED : SaveState.FAILED;
                }
            }
        });
    }

    /** Lets a save that is under way finish before the game exits. */
    public static void shutdown() {
        SAVE_EXECUTOR.shutdown();
        try {
            if (!SAVE_EXECUTOR.awaitTermination(10, TimeUnit.SECONDS)) {
                MineTunerMod.LOGGER.warn("Gave up waiting for benchmark results to save.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Idle: no benchmark has ever run, or {@link #reset()} was called with nothing
     * frozen to show. Recording: actively capturing frametimes. Stopped: capture frozen,
     * final results available via the getters below.
     */
    public enum State {
        IDLE, RECORDING, STOPPED
    }

    /**
     * Progress of the background save of the frozen run.
     */
    public enum SaveState {
        IDLE, SAVING, SAVED, FAILED
    }
}
