package bottled.minetuner.hud;

import bottled.minetuner.benchmark.BenchmarkSession;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.BenchmarkTimer;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.TimeText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;

/** A small pill at the top of the screen while a benchmark is recording. */
public final class RecordingPill {

    private static final int TOP = 4, HEIGHT = 16, DOT = 6;
    private static final long PULSE_NANOS = 2_000_000_000L;

    /** The text only changes once a second, so it is kept between frames. */
    private static long shownSeconds = -1;
    private static int shownLimit;
    private static String label = "";

    private RecordingPill() {
    }

    /** Returns where the next thing at the top of the screen can start. */
    static int draw(GuiGraphicsExtractor g, Font font) {
        if (!BenchmarkSession.isRecording()) return TOP;
        int limit = BenchmarkSession.limitSeconds();
        long elapsed = BenchmarkSession.elapsedNanos();
        long seconds = limit > 0 ? BenchmarkTimer.remaining(elapsed, limit) : elapsed / 1_000_000_000L;
        if (seconds != shownSeconds || limit != shownLimit) {
            shownSeconds = seconds;
            shownLimit = limit;
            label = limit > 0 ? I18n.get("minetuner.recording.left", TimeText.duration(seconds))
                    : I18n.get("minetuner.recording.elapsed", TimeText.duration(seconds));
        }
        int w = DOT + HudText.width(font, label) + 22;
        int x = (g.guiWidth() - w) / 2;
        HudShapes.roundedRect(g, x, TOP, w, HEIGHT, HEIGHT / 2, ModernPalette.CARD);
        // A slow breath from full to half strength.
        float wave = MineTunerConfig.getInstance().reduceMotion ? 1f
                : 0.75f + 0.25f * (float) Math.cos(2 * Math.PI * (elapsed % PULSE_NANOS) / PULSE_NANOS);
        int dot = Math.round(wave * 255) << 24 | ModernPalette.BAD & 0xFFFFFF;
        HudShapes.roundedRect(g, x + 8, TOP + (HEIGHT - DOT) / 2, DOT, DOT, DOT / 2, dot);
        HudText.draw(g, font, label, x + 8 + DOT + 6, TOP + 4, ModernPalette.VALUE, false);
        if (limit > 0) {
            // A hairline along the bottom that fills as the run goes on.
            int track = w - HEIGHT;
            int filled = Math.round(track * BenchmarkTimer.progress(elapsed, limit));
            HudShapes.roundedRect(g, x + HEIGHT / 2, TOP + HEIGHT - 2, track, 1, 0, 0x30FFFFFF);
            if (filled > 0) {
                HudShapes.roundedRect(g, x + HEIGHT / 2, TOP + HEIGHT - 2, filled, 1, 0, ModernPalette.ACCENT);
            }
        }
        return TOP + HEIGHT + 4;
    }
}
