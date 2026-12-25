package bottled.minetuner.gui;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.MineTunerMod;
import bottled.minetuner.benchmark.BenchmarkSession;
import bottled.minetuner.core.BenchmarkRuns;
import bottled.minetuner.core.FpsMath;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.PercentileLowFps;
import bottled.minetuner.hud.HudShapes;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Two saved benchmark runs, their numbers side by side and their frametimes on one graph. */
public class CompareScreen extends Screen {

    private static final int MARGIN = 8, PADDING = Ui.PADDING, MAX_W = 360, ROW_H = 20, LINE_H = 12;
    private static final int[] COLORS = {ModernPalette.ACCENT, ModernPalette.VALUE};
    private static final String[] STATS = {"avg_fps", "one_pct_low", "point_one_pct_low", "longest", "length"};

    private record Run(float[] frames, double totalMs, String[] values) {
    }

    private List<Path> saved = List.of();
    private final int[] picked = new int[2];
    private final Run[] runs = new Run[2];

    public CompareScreen() {
        super(Component.translatable("gui.minetuner.compare.title"));
        try {
            saved = BenchmarkRuns.list(BenchmarkSession.savedRunsDir());
        } catch (IOException e) {
            MineTunerMod.LOGGER.error("Could not list saved benchmarks: {}", e.getMessage());
        }
        // Newest against the one before it.
        if (!saved.isEmpty()) {
            load(0, Math.min(1, saved.size() - 1));
            load(1, 0);
        }
    }

    private void load(int slot, int index) {
        picked[slot] = Math.floorMod(index, saved.size());
        float[] frames = new float[0];
        try {
            frames = BenchmarkRuns.frametimes(saved.get(picked[slot]));
        } catch (IOException e) {
            MineTunerMod.LOGGER.error("Could not read benchmark: {}", e.getMessage());
        }
        double total = BenchmarkRuns.totalMs(frames);
        var lows = PercentileLowFps.computeLows(frames,
                MineTunerDataHolder.FPS_1LOW_MIN_SAMPLES, MineTunerDataHolder.FPS_01LOW_MIN_SAMPLES);
        float longest = 0f;
        for (float ms : frames) longest = Math.max(longest, ms);
        runs[slot] = new Run(frames, total, new String[]{number(FpsMath.averageFps(frames)),
                number(lows.low1Pct()), number(lows.low01Pct()),
                number(longest) + " ms", number((float) (total / 1000.0)) + " s"});
    }

    private static String number(float value) {
        return Float.isNaN(value) ? "-" : String.format(Locale.ROOT, "%.1f", value);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(new BenchmarkGuiScreen());
    }

    // --- Geometry, shared by drawing and hit testing ---

    private int cardW() {
        return Math.min(MAX_W, width - MARGIN * 2);
    }

    private int innerX() {
        return (width - cardW()) / 2 + PADDING;
    }

    private int innerW() {
        return cardW() - PADDING * 2;
    }

    private static int pickerY(int slot) {
        return MARGIN + PADDING + ROW_H + slot * ROW_H;
    }

    private int doneY() {
        return height - MARGIN - PADDING - Ui.CONTROL_H;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        g.fill(0, 0, width, height, 0x80000000);
        Ui.card(g, innerX() - PADDING, MARGIN, cardW(), height - MARGIN * 2);
        int x = innerX();
        int w = innerW();
        Ui.text(g, font, I18n.get("gui.minetuner.compare.title"), x, MARGIN + PADDING + 4, w, ModernPalette.VALUE);

        if (saved.isEmpty()) {
            Ui.centered(g, font, I18n.get("gui.minetuner.compare.none"), width / 2, height / 2 - 4, w,
                    ModernPalette.LABEL);
        } else {
            for (int slot = 0; slot < 2; slot++) drawPicker(g, mx, my, slot);
            int y = drawTable(g, pickerY(2) + 4);
            drawGraph(g, x, y + 4, w, doneY() - y - 12);
        }
        Ui.button(g, font, I18n.get("gui.minetuner.preset.done"), x, doneY(), w, Ui.CONTROL_H,
                Ui.isOver(mx, my, x, doneY(), w, Ui.CONTROL_H));
        super.extractRenderState(g);
    }

    private void drawPicker(GuiGraphicsExtractor g, int mx, int my, int slot) {
        int x = innerX();
        int y = pickerY(slot);
        int nextX = x + innerW() - Ui.CONTROL_H;
        g.fill(x, y + 4, x + 8, y + 12, COLORS[slot]);
        Ui.button(g, font, "<", x + 12, y, Ui.CONTROL_H, Ui.CONTROL_H,
                Ui.isOver(mx, my, x + 12, y, Ui.CONTROL_H, Ui.CONTROL_H));
        Ui.button(g, font, ">", nextX, y, Ui.CONTROL_H, Ui.CONTROL_H,
                Ui.isOver(mx, my, nextX, y, Ui.CONTROL_H, Ui.CONTROL_H));
        Ui.centered(g, font, saved.get(picked[slot]).getFileName().toString(), x + innerW() / 2, y + 4,
                innerW() - 56, ModernPalette.VALUE);
    }

    /** Returns the y below the table. */
    private int drawTable(GuiGraphicsExtractor g, int y) {
        int x = innerX();
        int column = innerW() / 3;
        for (int i = 0; i < STATS.length; i++, y += LINE_H) {
            Ui.text(g, font, I18n.get("gui.minetuner.compare." + STATS[i]), x, y, column, ModernPalette.LABEL);
            for (int slot = 0; slot < 2; slot++) {
                Ui.text(g, font, runs[slot].values()[i], x + column * (slot + 1), y, column, COLORS[slot]);
            }
        }
        return y;
    }

    private void drawGraph(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        if (h < 16) return; // no room on a very short window
        Ui.surface(g, x, y, w, h, false, false);
        double span = Math.max(runs[0].totalMs(), runs[1].totalMs());
        int columns = w;
        float[][] data = new float[2][];
        float top = 1f;
        for (int slot = 0; slot < 2; slot++) {
            data[slot] = BenchmarkRuns.columns(runs[slot].frames(), span, columns);
            for (float v : data[slot]) {
                if (v > top) top = v;
            }
        }
        for (int slot = 0; slot < 2; slot++) {
            HudShapes.plot(g, data[slot], top, x + 4, y + 4, w - 8, h - 8, COLORS[slot]);
        }
        Ui.text(g, font, number(top) + " ms", x + 4, y + 4, w - 8, ModernPalette.LABEL);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int mx = (int) event.x();
            int my = (int) event.y();
            if (Ui.isOver(mx, my, innerX(), doneY(), innerW(), Ui.CONTROL_H)) {
                onClose();
                return true;
            }
            for (int slot = 0; slot < 2 && !saved.isEmpty(); slot++) {
                if (Ui.isOver(mx, my, innerX() + 12, pickerY(slot), Ui.CONTROL_H, Ui.CONTROL_H)) {
                    load(slot, picked[slot] + 1); // left is older: the list runs newest first
                    return true;
                }
                if (Ui.isOver(mx, my, innerX() + innerW() - Ui.CONTROL_H, pickerY(slot),
                        Ui.CONTROL_H, Ui.CONTROL_H)) {
                    load(slot, picked[slot] - 1);
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
