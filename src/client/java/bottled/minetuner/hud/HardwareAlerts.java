package bottled.minetuner.hud;

import net.minecraft.core.Holder;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.AlertLatch;
import bottled.minetuner.core.ModernPalette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * Warnings for a hot GPU and nearly full memory. Readings are checked twice a second on
 * the client tick; a warning is a short banner at the top of the screen.
 */
public final class HardwareAlerts {

    private static final long CHECK_MS = 500, SHOWN_MS = 8_000, FADE_MS = 300;
    private static final int HEIGHT = 28, GAP = 4, RISE = 8;

    private static final class Alert {
        final String key;
        final AlertLatch latch;
        String detail = "";
        /** When the banner went up, or -1 without one. */
        long raisedAt = -1;

        Alert(String key, long persistMs) {
            this.key = key;
            this.latch = new AlertLatch(persistMs, 5);
        }

        void off() {
            latch.reset();
            raisedAt = -1;
        }
    }

    private static final Alert GPU = new Alert("gpu_temp", 5_000);
    // The heap climbs and drops as garbage is collected, so it has to stay full for longer.
    private static final Alert HEAP = new Alert("heap", 15_000);
    private static final Alert VRAM = new Alert("vram", 5_000);
    private static final Alert[] ALL = {GPU, HEAP, VRAM};

    private static long checkedAt;

    private HardwareAlerts() {
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            for (Alert alert : ALL) alert.off();
            return;
        }
        long now = System.nanoTime() / 1_000_000;
        if (now - checkedAt < CHECK_MS) return;
        checkedAt = now;
        MineTunerConfig config = MineTunerConfig.getInstance();

        check(GPU, config.alertGpuTemp, gpuTemp(), config.alertGpuTempC, now);
        check(HEAP, config.alertHeap, heapPercent(), config.alertHeapPercent, now);
        check(VRAM, config.alertVram, vramPercent(), config.alertVramPercent, now);
    }

    /** The readings the limits are compared with; NaN where there is none. */
    public static double gpuTemp() {
        double temp = MineTunerDataHolder.gpuTempC;
        return temp < 0 ? Double.NaN : temp;
    }

    public static double heapPercent() {
        Runtime runtime = Runtime.getRuntime();
        return 100.0 * (runtime.totalMemory() - runtime.freeMemory()) / runtime.maxMemory();
    }

    public static double vramPercent() {
        double used = MineTunerDataHolder.vramUsedMb, max = MineTunerDataHolder.vramMaxMb;
        return used < 0 || max <= 0 ? Double.NaN : 100.0 * used / max;
    }

    public static void playSound() {
        Minecraft.getInstance().getSoundManager()
                // This sound is a plain SoundEvent and forUI wants a holder. Pitch 0.6, quiet.
                .play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.EXPERIENCE_ORB_PICKUP), 0.6f, 0.25f));
    }

    private static void check(Alert alert, boolean enabled, double value, int limit, long now) {
        if (!enabled) {
            alert.off();
            return;
        }
        if (!alert.latch.update(value, limit, now)) return;
        alert.raisedAt = now;
        alert.detail = I18n.get("minetuner.alert." + alert.key + ".detail", Math.round(value));
        if (MineTunerConfig.getInstance().alertSound) playSound();
    }

    /** Draws any banners from {@code top} down. */
    static void draw(GuiGraphicsExtractor g, Font font, int top) {
        long now = System.nanoTime() / 1_000_000;
        boolean still = MineTunerConfig.getInstance().reduceMotion;
        int y = top;
        for (Alert alert : ALL) {
            if (alert.raisedAt < 0) continue;
            long age = now - alert.raisedAt;
            if (age >= SHOWN_MS) {
                alert.raisedAt = -1;
                continue;
            }
            float shown = still ? 1f : Math.min(1f, Math.min(age, SHOWN_MS - age) / (float) FADE_MS);
            String title = I18n.get("minetuner.alert." + alert.key);
            int w = Math.max(HudText.width(font, title), HudText.width(font, alert.detail)) + 28;
            int x = (g.guiWidth() - w) / 2;
            int at = y - Math.round((1f - shown) * RISE);
            HudShapes.opacity(shown);
            HudShapes.roundedRect(g, x, at, w, HEIGHT, 8, ModernPalette.CARD);
            HudShapes.roundedRect(g, x + 8, at + 6, 3, HEIGHT - 12, 1, ModernPalette.WARN);
            HudText.draw(g, font, title, x + 18, at + 5, ModernPalette.VALUE, false);
            HudText.draw(g, font, alert.detail, x + 18, at + 16, ModernPalette.LABEL, false);
            HudShapes.opacity(1f);
            y += HEIGHT + GAP;
        }
    }
}
