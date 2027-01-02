package bottled.minetuner.gui;

import bottled.minetuner.core.TimeText;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import bottled.minetuner.core.Keys;
import bottled.minetuner.core.EditBuffer;
import bottled.minetuner.core.BenchmarkTimer;
import bottled.minetuner.benchmark.BenchmarkSession;
import bottled.minetuner.core.BenchmarkRuns;
import bottled.minetuner.core.Controls;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.SeriesPlot;
import bottled.minetuner.hud.HudShapes;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Record a run, stop, save and compare, with each number explained. */
public class BenchmarkGuiScreen extends Screen implements TextKeys.Clipboard {

    private static final int MARGIN = 8, PADDING = Ui.PADDING, MAX_W = 420, GAP = 4, DONE_W = 80, TILE_H = 24, SCALE_W = 42;
    private static final long MESSAGE_MS = 4000;
    private static final int FRAMETIME = 0;
    private static final String[] GRAPHS = {"frametime", "cpu", "gpu"};
    private static final int LIMIT_W = 56, LIMIT_DIGITS = 6;
    /** What was last typed as the time limit, kept for as long as the game runs. */
    private static String typedLimit = "";
    private final EditBuffer limit = new EditBuffer(LIMIT_DIGITS, typedLimit);
    private boolean typing;

    private int graph = FRAMETIME;
    private boolean awaitingSave;
    private String message;
    private long messageAt;
    // Downsampling a long run is too slow to repeat every frame, so the last one is kept.
    private float[] plotted;
    private int plottedW;
    private float[] columns = new float[0];
    private final long openedAt = System.nanoTime();

    public BenchmarkGuiScreen() {
        super(Component.translatable("gui.minetuner.benchmark.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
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

    private static int buttonsY() {
        return MARGIN + PADDING + 26;
    }

    private int buttonW() {
        return (innerW() + GAP) / 5 - GAP;
    }

    private int buttonX(int i) {
        return innerX() + i * (innerW() + GAP) / 5;
    }

    private static int tilesY() {
        return buttonsY() + Ui.CONTROL_H + GAP;
    }

    private static int graphTabsY() {
        return tilesY() + (TILE_H + 2) * 2 + 2;
    }

    private int doneX() {
        return (width - DONE_W) / 2;
    }

    private int doneY() {
        return height - MARGIN - PADDING - Ui.CONTROL_H;
    }

    private int limitX() {
        return innerX() + innerW() - LIMIT_W;
    }

    private static int limitY() {
        return MARGIN + PADDING - 4;
    }

    // --- Drawing ---

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        g.fill(0, 0, width, height, 0x80000000);
        Ui.enter(g, openedAt);
        Ui.card(g, innerX() - PADDING, MARGIN, cardW(), height - MARGIN * 2);
        int x = innerX(), w = innerW();
        BenchmarkSession.State state = BenchmarkSession.state();
        String limitLabel = I18n.get("gui.minetuner.benchmark.limit");
        int labelW = bottled.minetuner.hud.HudText.width(font, limitLabel);
        Ui.text(g, font, I18n.get("gui.minetuner.benchmark.title"), x, MARGIN + PADDING,
                w - LIMIT_W - labelW - GAP * 3, ModernPalette.VALUE);
        Ui.text(g, font, limitLabel, limitX() - GAP - labelW, MARGIN + PADDING, labelW, ModernPalette.LABEL);
        Ui.field(g, font, limit, typing, I18n.get("gui.minetuner.benchmark.limit_off"), limitX(), limitY(), LIMIT_W);
        drawStatus(g, state, x, MARGIN + PADDING + 12, w);
        drawButtons(g, mx, my, state);
        if (state == BenchmarkSession.State.STOPPED) {
            drawResults(g, x, w);
        } else {
            // Centred in the space the results will fill.
            Ui.centered(g, font, I18n.get("gui.minetuner.benchmark.no_result"), x + w / 2,
                    (tilesY() + doneY()) / 2 - 4, w, ModernPalette.LABEL);
        }
        Ui.button(g, font, I18n.get("gui.minetuner.preset.done"), doneX(), doneY(), DONE_W, Ui.CONTROL_H,
                Ui.isOver(mx, my, doneX(), doneY(), DONE_W, Ui.CONTROL_H));
        Ui.entered(g);
        super.extractRenderState(g);
    }

    /** One line saying what is happening and what to press next. */
    private void drawStatus(GuiGraphicsExtractor g, BenchmarkSession.State state, int x, int y, int w) {
        pickUpSaveResult();
        String text;
        int color = ModernPalette.LABEL;
        int seconds = BenchmarkTimer.parse(limit.toString());
        if (state != BenchmarkSession.State.RECORDING && seconds < 0) {
            text = seconds == BenchmarkTimer.TOO_LONG
                    ? I18n.get("gui.minetuner.benchmark.limit_too_long", BenchmarkTimer.MAX_SECONDS)
                    : I18n.get("gui.minetuner.benchmark.limit_invalid");
            color = ModernPalette.BAD;
        } else if (BenchmarkSession.saveState() == BenchmarkSession.SaveState.SAVING) {
            text = I18n.get("gui.minetuner.benchmark.saving");
        } else if (message != null && System.currentTimeMillis() - messageAt < MESSAGE_MS) {
            text = message;
            color = ModernPalette.VALUE;
        } else if (state == BenchmarkSession.State.RECORDING) {
            int timed = BenchmarkSession.limitSeconds();
            text = timed > 0
                    ? I18n.get("gui.minetuner.benchmark.status.timed",
                            TimeText.duration(BenchmarkTimer.remaining(BenchmarkSession.elapsedNanos(), timed)),
                            BenchmarkSession.liveSampleCount())
                    : I18n.get("gui.minetuner.benchmark.status.recording",
                            duration(BenchmarkSession.elapsedNanos()), BenchmarkSession.liveSampleCount());
            color = ModernPalette.BAD;
        } else if (state == BenchmarkSession.State.STOPPED) {
            text = I18n.get(BenchmarkSession.wasAutoStopped() ? "gui.minetuner.benchmark.status.limit"
                            : "gui.minetuner.benchmark.status.stopped",
                    duration(BenchmarkSession.finalDurationNanos()), BenchmarkSession.finalSampleCount());
        } else {
            text = seconds > 0
                    ? I18n.get("gui.minetuner.benchmark.status.idle_timed", TimeText.duration(seconds))
                    : I18n.get("gui.minetuner.benchmark.status.idle");
        }
        Ui.text(g, font, text, x, y, w, color);
    }

    private void pickUpSaveResult() {
        BenchmarkSession.SaveState save = BenchmarkSession.saveState();
        if (!awaitingSave || save == BenchmarkSession.SaveState.SAVING || save == BenchmarkSession.SaveState.IDLE) {
            return;
        }
        awaitingSave = false;
        Path saved = BenchmarkSession.lastSavedPath();
        message = save == BenchmarkSession.SaveState.SAVED && saved != null
                ? I18n.get("gui.minetuner.benchmark.saved", saved.getFileName().toString())
                : I18n.get("gui.minetuner.benchmark.save_failed");
        messageAt = System.currentTimeMillis();
    }

    private static boolean enabled(int button, BenchmarkSession.State state) {
        if (button == 1) return state == BenchmarkSession.State.RECORDING;
        if (button == 2) {
            return state == BenchmarkSession.State.STOPPED
                    && BenchmarkSession.saveState() != BenchmarkSession.SaveState.SAVING;
        }
        return true;
    }

    private void drawButtons(GuiGraphicsExtractor g, int mx, int my, BenchmarkSession.State state) {
        String start = switch (state) {
            case IDLE -> "gui.minetuner.benchmark.button.start";
            case RECORDING -> "gui.minetuner.benchmark.button.restart";
            case STOPPED -> "gui.minetuner.benchmark.button.reset";
        };
        String[] labels = {start, "gui.minetuner.benchmark.button.stop", "gui.minetuner.benchmark.button.save",
                "gui.minetuner.compare.open", "gui.minetuner.whatif.open"};
        for (int i = 0; i < labels.length; i++) {
            boolean on = enabled(i, state);
            boolean hovered = on && Ui.isOver(mx, my, buttonX(i), buttonsY(), buttonW(), Ui.CONTROL_H);
            Ui.surface(g, buttonX(i), buttonsY(), buttonW(), Ui.CONTROL_H, false, hovered);
            Ui.centered(g, font, I18n.get(labels[i]), buttonX(i) + buttonW() / 2, buttonsY() + 4, buttonW() - 4,
                    on ? ModernPalette.VALUE : 0x60FFFFFF);
        }
    }

    private void drawResults(GuiGraphicsExtractor g, int x, int w) {
        Results shown = results();
        int half = (w - GAP) / 2;
        drawTile(g, x, tilesY(), half, "avg_fps", shown.avgFps());
        drawTile(g, x + half + GAP, tilesY(), half, "avg_cpu", shown.avgCpu());
        drawTile(g, x, tilesY() + TILE_H + 2, half, "one_pct_low", shown.low1());
        drawTile(g, x + half + GAP, tilesY() + TILE_H + 2, half, "point_one_pct_low", shown.low01());
        Ui.segmented(g, font, "benchmark.graph", List.of(I18n.get("gui.minetuner.benchmark.graph.frametime"),
                I18n.get("gui.minetuner.benchmark.graph.cpu"), I18n.get("gui.minetuner.benchmark.graph.gpu")),
                graph, x, graphTabsY(), w);
        int top = graphTabsY() + Ui.CONTROL_H + 2;
        drawGraph(g, x, top, w, doneY() - GAP - top);
    }

    /** A stopped run's figures as text. They don't change until another run stops. */
    private record Results(float[] run, boolean lowsReady, String avgFps, String avgCpu, String low1, String low01, String duration) {
    }

    private Results results;

    private Results results() {
        // Each run's frametimes are a new array, so it identifies the run.
        float[] run = BenchmarkSession.finalFrametimeSeriesView();
        boolean lowsReady = BenchmarkSession.lowsReady();
        if (results == null || results.run() != run || results.lowsReady() != lowsReady) {
            double cpu = BenchmarkSession.finalAvgCpuPercent();
            results = new Results(run, lowsReady, fps(BenchmarkSession.finalAvgFps()),
                    cpu >= 0 ? String.format(Locale.ROOT, "%.1f%%", cpu) : na(),
                    fps(BenchmarkSession.final1LowFps()), fps(BenchmarkSession.final01LowFps()),
                    duration(BenchmarkSession.finalDurationNanos()));
        }
        return results;
    }

    private static String na() {
        return I18n.get("gui.minetuner.benchmark.not_enough_samples");
    }

    private static String fps(float value) {
        return Float.isNaN(value) ? na() : String.format(Locale.ROOT, "%.1f", value);
    }

    /** A number with its name, and underneath what it means. */
    private void drawTile(GuiGraphicsExtractor g, int x, int y, int w, String key, String value) {
        Ui.surface(g, x, y, w, TILE_H, false, false);
        String name = "gui.minetuner.benchmark." + key;
        int valueW = bottled.minetuner.hud.HudText.width(font, value);
        Ui.text(g, font, I18n.get(name), x + 4, y + 3, w - valueW - 12, ModernPalette.VALUE);
        Ui.text(g, font, value, x + w - 4 - valueW, y + 3, valueW, ModernPalette.VALUE);
        Ui.text(g, font, I18n.get(name + ".meaning"), x + 4, y + 13, w - 8, ModernPalette.LABEL);
    }

    private float[] series() {
        if (graph == FRAMETIME) return BenchmarkSession.finalFrametimeSeriesView();
        return graph == 1 ? BenchmarkSession.finalCpuSeriesView() : BenchmarkSession.finalGpuSeriesView();
    }

    /** Frametime keeps the worst frame in each column, so a spike can't fall between pixels. */
    private float[] downsample(float[] series, int w) {
        if (series != plotted || w != plottedW) {
            plotted = series;
            plottedW = w;
            columns = graph == FRAMETIME
                    ? BenchmarkRuns.columns(series, BenchmarkRuns.totalMs(series), w)
                    : SeriesPlot.compute(series, w).columns();
        }
        return columns;
    }

    private void drawGraph(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        if (h < 30) return; // no room on a very short window
        Ui.surface(g, x, y, w, h, false, false);
        Ui.text(g, font, I18n.get("gui.minetuner.benchmark.axis." + GRAPHS[graph]), x + 4, y + 2, w - 8,
                ModernPalette.LABEL);
        int plotY = y + 16, plotH = h - 28;
        // The labels down the side get their own strip.
        int plotX = x + 4 + SCALE_W, plotW = w - 8 - SCALE_W;
        float[] values = downsample(series(), plotW);
        float top = 0f;
        for (float v : values) {
            if (v > top) top = v;
        }
        if (values.length == 0 || top <= 0f) {
            Ui.centered(g, font, I18n.get("gui.minetuner.benchmark.graph.no_data"), x + w / 2, y + h / 2 - 4,
                    w - 8, ModernPalette.LABEL);
            return;
        }
        if (graph != FRAMETIME) top = 100f;
        drawScale(g, x + 4, plotX, plotY, plotW, plotH, top);
        HudShapes.plot(g, values, top, plotX, plotY, plotW, plotH, ModernPalette.ACCENT);
        String end = results().duration();
        int endW = bottled.minetuner.hud.HudText.width(font, end);
        Ui.text(g, font, "0 s", plotX, y + h - 10, 30, ModernPalette.LABEL);
        Ui.text(g, font, end, x + w - 4 - endW, y + h - 10, endW, ModernPalette.LABEL);
        Ui.centered(g, font, I18n.get("gui.minetuner.benchmark.axis.time"), x + w / 2, y + h - 10, w / 2,
                ModernPalette.LABEL);
    }

    /** Lines at the top, middle and bottom of the plot, each with its value beside it. */
    private void drawScale(GuiGraphicsExtractor g, int labelX, int x, int y, int w, int h, float top) {
        for (int i = 0; i <= 2; i++) {
            int lineY = y + h * i / 2;
            HudShapes.roundedRect(g, x, lineY, w, 1, 0, i == 2 ? 0x40FFFFFF : 0x20FFFFFF);
            float value = top * (2 - i) / 2f;
            String label = String.format(Locale.ROOT, graph == FRAMETIME ? "%.1f ms" : "%.0f%%", value);
            Ui.text(g, font, label, labelX, lineY - 4, SCALE_W - 2, ModernPalette.LABEL);
        }
    }

    private static String duration(long nanos) {
        long tenths = nanos / 100_000_000L;
        long minutes = tenths / 600;
        return minutes > 0
                ? String.format(Locale.ROOT, "%d:%02d", minutes, tenths / 10 % 60)
                : String.format(Locale.ROOT, "%d.%d s", tenths / 10, tenths % 10);
    }

    // --- Input ---

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        int mx = (int) event.x();
        int my = (int) event.y();
        typing = Ui.isOver(mx, my, limitX(), limitY(), LIMIT_W, Ui.CONTROL_H);
        if (typing) {
            limit.selectAll();
            return true;
        }
        if (Ui.isOver(mx, my, doneX(), doneY(), DONE_W, Ui.CONTROL_H)) {
            onClose();
            return true;
        }
        for (int i = 0; i < 5; i++) {
            if (Ui.isOver(mx, my, buttonX(i), buttonsY(), buttonW(), Ui.CONTROL_H)) {
                if (enabled(i, BenchmarkSession.state())) press(i);
                return true;
            }
        }
        if (BenchmarkSession.hasFrozenResult() && Ui.isOver(mx, my, innerX(), graphTabsY(), innerW(), Ui.CONTROL_H)) {
            graph = Controls.segmentAt(mx, innerX(), innerW(), GRAPHS.length);
            plotted = null;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!typing) return super.keyPressed(event);
        if (event.key() == Keys.ESCAPE) typing = false;
        else if (Keys.isEnter(event.key())) {
            typing = false;
            // Enter after typing a time means "go".
            if (!limit.toString().isBlank() && enabled(0, BenchmarkSession.state())) press(0);
        } else TextKeys.handle(limit, event, this);
        typedLimit = limit.toString();
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!typing) return super.charTyped(event);
        if (event.codepoint() >= '0' && event.codepoint() <= '9') limit.appendCodePoint(event.codepoint());
        typedLimit = limit.toString();
        return true;
    }

    @Override
    public String readClipboard() {
        return Minecraft.getInstance().keyboardHandler.getClipboard();
    }

    @Override
    public void writeClipboard(String text) {
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
    }

    private void press(int button) {
        if (button == 0) {
            int seconds = BenchmarkTimer.parse(limit.toString());
            if (seconds < 0) return; // the status line already says why
            BenchmarkSession.start(seconds);
            message = null;
            awaitingSave = false;
        } else if (button == 1) {
            BenchmarkSession.stop();
        } else if (button == 2) {
            BenchmarkSession.saveToFolderAsync();
            awaitingSave = true;
            message = null;
        } else if (button == 4) {
            Minecraft.getInstance().gui.setScreen(new WhatIfScreen());
        } else {
            Minecraft.getInstance().gui.setScreen(new CompareScreen());
        }
    }
}
