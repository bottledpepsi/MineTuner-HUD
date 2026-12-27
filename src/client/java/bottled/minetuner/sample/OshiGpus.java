package bottled.minetuner.sample;

import bottled.minetuner.MineTunerMod;
import bottled.minetuner.core.GpuReading;
import oshi.ffm.SystemInfo;
import oshi.hardware.GpuStats;
import oshi.hardware.GraphicsCard;

import java.util.List;
import java.util.function.DoubleSupplier;

/** The real GPU source: the OSHI that Minecraft already ships. */
final class OshiGpus {

    private static final double BYTES_PER_MB = 1024.0 * 1024.0;
    private static volatile boolean warned;

    private OshiGpus() {
    }

    static List<OshiGpuPoller.Gpu> list() {
        return new SystemInfo().getHardware().getGraphicsCards().stream().map(OshiGpus::gpu).toList();
    }

    private static OshiGpuPoller.Gpu gpu(GraphicsCard card) {
        return new OshiGpuPoller.Gpu() {
            @Override
            public String name() {
                return card.getName();
            }

            @Override
            public String vendor() {
                return card.getVendor();
            }

            @Override
            public OshiGpuPoller.Session open() {
                GpuStats stats = card.createStatsSession();
                return new OshiGpuPoller.Session() {
                    @Override
                    public GpuReading read() {
                        return new GpuReading(
                                metric(stats::getTemperature),
                                metric(stats::getCoreClockMhz),
                                Math.min(100, metric(stats::getGpuUtilization)),
                                metric(() -> stats.getVramUsed() / BYTES_PER_MB),
                                metric(() -> card.getVRam() / BYTES_PER_MB));
                    }

                    @Override
                    public void close() {
                        stats.close();
                    }
                };
            }
        };
    }

    /** One failing native call must not take the other metrics with it. */
    private static double metric(DoubleSupplier read) {
        try {
            return read.getAsDouble();
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                MineTunerMod.LOGGER.warn("An OSHI GPU metric failed and will show as unavailable.", t);
            }
            return -1;
        }
    }
}
