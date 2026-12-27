package bottled.minetuner.sample;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.GpuReading;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/** Merging, fallback and the OSHI poller's lifecycle, with a fake GPU. */
class GpuSensorsTest {

    private static final GpuReading LHM = new GpuReading(60, 1500, 50, 2000, 8000);

    @TempDir
    Path dir;
    private OshiGpuPoller poller;

    @BeforeEach
    void config() throws IOException {
        Path file = dir.resolve("minetuner.json");
        Files.writeString(file, """
                {"gpuSource":"AUTO","hardwareSensorsEnabled":true,"hardwareSensorPollIntervalMs":100}""");
        MineTunerConfig.setConfigPathSupplier(() -> file);
        MineTunerConfig.getInstance();
    }

    @AfterEach
    void reset() {
        if (poller != null) poller.stop(2000);
        GpuSensors.setDemand(false, "");
        GpuSensors.offerLhm(null);
        if (poller != null) GpuSensors.offerOshi(new OshiGpuPoller(List::of), null);
        MineTunerConfig.setConfigPathSupplier(() -> {
            throw new IllegalStateException("config path not set");
        });
    }

    private static void oshi(GpuReading reading) {
        GpuSensors.offerOshi(new OshiGpuPoller(List::of), reading);
    }

    private static void assertPublished(GpuReading r) {
        assertEquals(r, new GpuReading(MineTunerDataHolder.gpuTempC, MineTunerDataHolder.gpuClockMhz,
                MineTunerDataHolder.gpuUsagePercent, MineTunerDataHolder.vramUsedMb,
                MineTunerDataHolder.vramMaxMb));
    }

    @Test
    void lhmFillsOnlyWhatOshiLacks() {
        GpuSensors.offerLhm(LHM);
        oshi(new GpuReading(70, -1, 90, -1, 16000));
        assertPublished(new GpuReading(70, 1500, 90, 2000, 8000));
    }

    @Test
    void oneSourceFailingKeepsTheOthersValues() {
        oshi(new GpuReading(70, -1, -1, -1, -1));
        GpuSensors.offerLhm(LHM);
        GpuSensors.offerLhm(null);
        assertPublished(new GpuReading(70, -1, -1, -1, -1));

        GpuSensors.offerLhm(LHM);
        oshi(null);
        assertPublished(LHM);
        oshi(GpuReading.NONE);
        assertPublished(LHM);
    }

    @Test
    void staleReadingsReturnToUnavailable() {
        oshi(new GpuReading(70, 1, 2, 3, 4));
        GpuSensors.publish(System.nanoTime() + 4_000_000_000L);
        assertEquals(70, MineTunerDataHolder.gpuTempC);
        GpuSensors.publish(System.nanoTime() + 60_000_000_000L);
        assertPublished(GpuReading.NONE);
    }

    @Test
    void theSourceSettingDecidesWhoIsUsed() {
        oshi(new GpuReading(70, -1, -1, -1, -1));
        GpuSensors.offerLhm(LHM);
        MineTunerConfig cfg = MineTunerConfig.getInstance();

        cfg.gpuSource = MineTunerConfig.GpuSource.OSHI;
        GpuSensors.publish(System.nanoTime());
        assertPublished(new GpuReading(70, -1, -1, -1, -1));

        cfg.gpuSource = MineTunerConfig.GpuSource.LHM;
        GpuSensors.publish(System.nanoTime());
        assertPublished(LHM);

        cfg.gpuSource = MineTunerConfig.GpuSource.OFF;
        GpuSensors.publish(System.nanoTime());
        assertPublished(GpuReading.NONE);
    }

    @Test
    void negativeNanAndZeroTotalAreUnavailable() {
        assertEquals(GpuReading.NONE, new GpuReading(-1, Double.NaN, -0.5, -1.0 / 1048576, 0));
    }

    private static final class FakeGpu implements OshiGpuPoller.Gpu {
        final String name;
        final AtomicInteger reads = new AtomicInteger(), closes = new AtomicInteger();
        Supplier<GpuReading> next = () -> new GpuReading(55, 1800, 40, 100, 200);

        FakeGpu(String name) {
            this.name = name;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public String vendor() {
            return "";
        }

        @Override
        public OshiGpuPoller.Session open() {
            return new OshiGpuPoller.Session() {
                @Override
                public GpuReading read() {
                    reads.incrementAndGet();
                    return next.get();
                }

                @Override
                public void close() {
                    closes.incrementAndGet();
                }
            };
        }
    }

    private void start(Supplier<List<OshiGpuPoller.Gpu>> gpus) {
        poller = new OshiGpuPoller(gpus);
        poller.start();
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) Thread.sleep(10);
        assertTrue(condition.getAsBoolean());
    }

    @Test
    void pollsOnlyWhileWantedAndClosesTheSession() throws Exception {
        FakeGpu gpu = new FakeGpu("Fake GPU");
        AtomicInteger listed = new AtomicInteger();
        start(() -> {
            listed.incrementAndGet();
            return List.of(gpu);
        });
        Thread.sleep(250);
        assertEquals(0, listed.get(), "nothing may touch the hardware before a stat needs it");

        GpuSensors.setDemand(true, "Fake GPU");
        await(() -> MineTunerDataHolder.gpuTempC == 55);

        GpuSensors.setDemand(false, "Fake GPU");
        await(() -> gpu.closes.get() == 1 && MineTunerDataHolder.gpuTempC == -1);

        GpuSensors.setDemand(true, "Fake GPU");
        await(() -> MineTunerDataHolder.gpuTempC == 55);
        poller.stop(2000);
        assertEquals(2, gpu.closes.get());
    }

    @Test
    void readsTheRenderingCardAndFollowsTheOverride() throws Exception {
        FakeGpu igpu = new FakeGpu("Intel(R) UHD Graphics 770");
        FakeGpu dgpu = new FakeGpu("NVIDIA GeForce RTX 4070");
        GpuSensors.setDemand(true, "NVIDIA GeForce RTX 4070/PCIe/SSE2");
        start(() -> new ArrayList<>(List.of(igpu, dgpu)));
        await(() -> dgpu.reads.get() > 0);
        assertEquals(0, igpu.reads.get());

        MineTunerConfig.getInstance().gpuName = "uhd";
        await(() -> igpu.reads.get() > 0 && dgpu.closes.get() == 1);
    }

    @Test
    void nativeErrorsDoNotKillThePollerOrTheLhmValues() throws Exception {
        FakeGpu gpu = new FakeGpu("Fake GPU");
        AtomicInteger attempts = new AtomicInteger();
        GpuSensors.offerLhm(LHM);
        GpuSensors.setDemand(true, "Fake GPU");
        AtomicBoolean driverMissing = new AtomicBoolean(true);
        start(() -> {
            attempts.incrementAndGet();
            if (driverMissing.get()) throw new UnsatisfiedLinkError("no driver");
            return List.of(gpu);
        });
        await(() -> attempts.get() >= 2);
        assertEquals(60, MineTunerDataHolder.gpuTempC);
        driverMissing.set(false);
        await(() -> MineTunerDataHolder.gpuTempC == 55);
    }
}
