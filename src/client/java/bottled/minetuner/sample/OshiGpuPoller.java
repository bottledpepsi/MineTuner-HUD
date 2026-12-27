package bottled.minetuner.sample;

import bottled.minetuner.MineTunerMod;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.GpuCardMatcher;
import bottled.minetuner.core.GpuReading;

import java.util.List;
import java.util.function.Supplier;

/**
 * Reads one graphics card on its own daemon thread. Every OSHI call happens on that thread, because
 * native GPU reads can be slow (oshi/oshi#3957).
 */
final class OshiGpuPoller {

    /** A listed card. The interfaces exist so tests can run without a GPU. */
    interface Gpu {
        String name();

        String vendor();

        Session open();
    }

    interface Session extends AutoCloseable {
        GpuReading read();

        @Override
        void close();
    }

    private final Supplier<List<Gpu>> source;
    private final Thread thread = new Thread(this::run, "minetuner-oshi-gpu-poller");
    private volatile boolean stopped;

    // Poller thread only.
    private List<Gpu> gpus;
    private Session session;
    private String selectedFor;
    private String loggedFor;
    private boolean warned;

    OshiGpuPoller(Supplier<List<Gpu>> source) {
        this.source = source;
        thread.setDaemon(true);
    }

    void start() {
        thread.start();
    }

    boolean stopped() {
        return stopped;
    }

    void stop(long joinMs) {
        stopped = true;
        thread.interrupt();
        if (joinMs <= 0) return;
        try {
            thread.join(joinMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void run() {
        try {
            while (!stopped) {
                try {
                    poll();
                } catch (Throwable t) { // includes LinkageError from a missing driver or native library
                    if (!warned) {
                        warned = true;
                        MineTunerMod.LOGGER.warn("OSHI GPU sensors are unavailable.", t);
                    }
                    GpuSensors.offerOshi(this, null);
                }
                Thread.sleep(Math.max(100, MineTunerConfig.getInstance().hardwareSensorPollIntervalMs));
            }
        } catch (InterruptedException ignored) {
            // stop() wakes us this way
        } finally {
            closeSession();
        }
    }

    private void poll() {
        String renderer = GpuSensors.renderer();
        if (!GpuSensors.wanted() || renderer.isEmpty()) {
            // Closed while idle, so the next usage figure isn't an average over the whole pause.
            closeSession();
            GpuSensors.offerOshi(this, null);
            return;
        }
        if (gpus == null) gpus = source.get();
        String override = MineTunerConfig.getInstance().gpuName;
        String key = renderer + '\n' + override;
        if (!key.equals(selectedFor)) {
            closeSession();
            session = select(renderer, override);
            selectedFor = key;
        }
        GpuSensors.offerOshi(this, session == null ? GpuReading.NONE : session.read());
    }

    private Session select(String renderer, String override) {
        List<GpuCardMatcher.Card> cards = gpus.stream()
                .map(g -> new GpuCardMatcher.Card(g.name(), g.vendor())).toList();
        int index = GpuCardMatcher.pick(renderer, GpuSensors.rendererVendor(), cards, override);
        // Sessions reopen whenever polling resumes; say which card only when the choice can differ.
        String key = renderer + '\n' + override;
        boolean log = !key.equals(loggedFor);
        loggedFor = key;
        if (index < 0) {
            if (log) MineTunerMod.LOGGER.warn("Cannot tell which GPU to read. Minecraft renders on \"{}\", OSHI lists {}. "
                    + "Set \"GPU name\" in MineTuner's settings to part of one of those names.",
                    renderer, cards.stream().map(GpuCardMatcher.Card::name).toList());
            return null;
        }
        if (log) MineTunerMod.LOGGER.info("Reading GPU sensors from \"{}\".", cards.get(index).name());
        return gpus.get(index).open();
    }

    private void closeSession() {
        selectedFor = null;
        if (session == null) return;
        Session closing = session;
        session = null;
        try {
            closing.close();
        } catch (Throwable t) {
            MineTunerMod.LOGGER.warn("Could not close the GPU sensor session.", t);
        }
    }
}
