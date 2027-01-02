package bottled.minetuner.gui;

import bottled.minetuner.stat.Stat;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import bottled.minetuner.core.Keys;
import bottled.minetuner.core.EditBuffer;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.MineTunerMod;
import bottled.minetuner.benchmark.BenchmarkSession;
import bottled.minetuner.core.BenchmarkRuns;
import bottled.minetuner.core.ScenarioFiles;
import bottled.minetuner.core.Controls;
import bottled.minetuner.core.FpsMath;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.PercentileLowFps;
import bottled.minetuner.core.ZoomWindow;
import bottled.minetuner.hud.HudShapes;
import bottled.minetuner.hud.HudText;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Two saved runs side by side: what they did in numbers, and their frametimes over the same
 * time axis. The better of each pair is highlighted.
 */
public class CompareScreen extends Screen implements TextKeys.Clipboard {

    private static final int MARGIN = 8, PADDING = Ui.PADDING, MAX_W = 460, ROW_H = 18, LINE_H = 11, DONE_W = 80, PICKER_W = 320;
    private static final int NAME_W = 70, BETTER = 0xFF30D158;
    private static final int[] COLORS = {ModernPalette.ACCENT, ModernPalette.WARN};

    /** A row of the table; {@code better} is +1 if higher wins, -1 if lower does, 0 if neither. */
    private record Stat(String key, int better, String unit) {
    }

    /** A heading and its rows. */
    private record Group(String key, List<Stat> stats) {
    }

    private static final List<Group> GROUPS = List.of(
            new Group("speed", List.of(new Stat("avg_fps", 1, ""), new Stat("one_pct_low", 1, ""),
                    new Stat("point_one_pct_low", 1, ""))),
            new Group("frametime", List.of(new Stat("average", -1, ""), new Stat("longest", -1, ""))),
            new Group("run", List.of(new Stat("length", 0, " s"), new Stat("frames", 0, ""))));

    /** The graphs on offer, and the samples.csv column of each after frametime. */
    private static final String[] GRAPHS = {"frametime", "cpu", "gpu"};
    private static final int[] CSV_COLUMN = {0, 3, 4};
    private static final int TAB_W = 56;

    /** {@code graphs} has a bit set for each of {@link #GRAPHS} that has at least one reading. */
    private record Run(float[] frames, float[][] readings, double totalMs, Map<String, Float> values, int graphs,
                       Map<String, String> shown) {
    }

    /** The graphs on offer for each combination of CPU (bit 0) and GPU (bit 1) readings. */
    private static final List<List<Integer>> GRAPH_SETS =
            List.of(List.of(0), List.of(0, 1), List.of(0, 2), List.of(0, 1, 2));

    /** Shown while a run is loading, or if it can't be read. */
    private static final Run NOTHING = summarize(new float[0], new float[GRAPHS.length][0]);

    /** Everything the graph's columns depend on. Runs are compared by identity. */
    private record GraphKey(Run first, Run second, int graph, double from, double span, int width) {
        @Override
        public boolean equals(Object other) {
            return other instanceof GraphKey key && first == key.first && second == key.second
                    && graph == key.graph && from == key.from && span == key.span && width == key.width;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(first) * 31 + graph;
        }
    }

    private List<Path> saved = List.of();
    private final int[] picked = new int[2];
    private final String[] labels = new String[2];
    private final Run[] runs = new Run[2];
    @SuppressWarnings("unchecked")
    private final CompletableFuture<Run>[] loading = new CompletableFuture[2];
    private int graph;
    private GraphKey graphKey;
    private final float[][] graphData = new float[2][];
    private float peak;
    private ZoomWindow zoom = ZoomWindow.ALL;
    /** Where the graph was last drawn, for scrolling and dragging on it. */
    private int plotX, plotY0, plotW, plotBottom;
    private final long openedAt = System.nanoTime();
    /** The picker being renamed, and the one whose delete was pressed once; -1 without. */
    private int editing = -1, armed = -1;
    private long armedAt;
    private EditBuffer edit;
    /** Why the last rename or delete failed. */
    private String error;

    public CompareScreen() {
        super(Component.translatable("gui.minetuner.compare.title"));
        list();
    }

    /** Reads the saved runs afresh, showing the newest against the one before it. */
    private void list() {
        saved = List.of();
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
        zoom = ZoomWindow.ALL;
        runs[slot] = NOTHING;
        Path path = saved.get(picked[slot]);
        labels[slot] = ScenarioFiles.label(path);
        // A long run is megabytes of text, too much to parse between two frames.
        loading[slot] = CompletableFuture.supplyAsync(() -> read(path));
    }

    private static Run read(Path path) {
        try {
            BenchmarkRuns.Samples samples = BenchmarkRuns.read(path,
                    Arrays.copyOfRange(CSV_COLUMN, 1, CSV_COLUMN.length));
            float[][] readings = new float[GRAPHS.length][];
            readings[0] = samples.frames();
            System.arraycopy(samples.readings(), 0, readings, 1, GRAPHS.length - 1);
            return summarize(samples.frames(), readings);
        } catch (IOException e) {
            MineTunerMod.LOGGER.error("Could not read benchmark: {}", e.getMessage());
            return NOTHING;
        }
    }

    private static Run summarize(float[] frames, float[][] readings) {
        double total = BenchmarkRuns.totalMs(frames);
        var lows = PercentileLowFps.computeLows(frames,
                MineTunerDataHolder.FPS_1LOW_MIN_SAMPLES, MineTunerDataHolder.FPS_01LOW_MIN_SAMPLES);
        float longest = frames.length == 0 ? Float.NaN : 0f;
        for (float ms : frames) longest = Math.max(longest, ms);
        int graphs = 0;
        for (int i = 0; i < readings.length; i++) {
            if (hasReading(readings[i])) graphs |= 1 << i;
        }
        Map<String, Float> values = Map.of(
                "avg_fps", FpsMath.averageFps(frames),
                "one_pct_low", lows.low1Pct(),
                "point_one_pct_low", lows.low01Pct(),
                "average", frames.length == 0 ? Float.NaN : (float) (total / frames.length),
                "longest", longest,
                "length", (float) (total / 1000.0),
                "frames", (float) frames.length);
        Map<String, String> shown = new HashMap<>();
        values.forEach((key, value) -> shown.put(key, number(key, value)));
        return new Run(frames, readings, total, values, graphs, shown);
    }

    /** Takes in any run that has finished loading. */
    private void collectLoaded() {
        for (int slot = 0; slot < 2; slot++) {
            if (loading[slot] != null && loading[slot].isDone()) {
                runs[slot] = loading[slot].join();
                loading[slot] = null;
            }
        }
    }

    private static String number(String key, float value) {
        if (Float.isNaN(value)) return "-";
        return String.format(Locale.ROOT, key.equals("frames") ? "%.0f" : "%.1f", value);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        finishRename();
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

    /** The legend's rows double as the pickers. */
    private static int pickerY(int slot) {
        return MARGIN + PADDING + 22 + slot * ROW_H;
    }

    /** The pickers keep their arrows close to the name, in the middle of the card. */
    private int pickerW() {
        return Math.min(PICKER_W, innerW());
    }

    private int pickerX() {
        return innerX() + (innerW() - pickerW()) / 2;
    }

    private int doneX() {
        return (width - DONE_W) / 2;
    }

    private int doneY() {
        return height - MARGIN - PADDING - Ui.CONTROL_H;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        g.fill(0, 0, width, height, 0x80000000);
        Ui.enter(g, openedAt);
        Ui.card(g, innerX() - PADDING, MARGIN, cardW(), height - MARGIN * 2);
        int x = innerX();
        int w = innerW();
        Ui.text(g, font, text("title"), x, MARGIN + PADDING, w, ModernPalette.VALUE);
        if (saved.isEmpty()) {
            Ui.centered(g, font, text("none"), width / 2, height / 2 - 4, w, ModernPalette.LABEL);
        } else {
            collectLoaded();
            Ui.text(g, font, error != null ? error : text("hint"), x, MARGIN + PADDING + 11, w,
                    error != null ? ModernPalette.BAD : ModernPalette.LABEL);
            for (int slot = 0; slot < 2; slot++) drawPicker(g, mx, my, slot);
            int top = pickerY(2) + 2;
            int below = drawTable(g, x, top, w) + 4;
            drawGraph(g, x, below, w, doneY() - below - 4);
        }
        Ui.button(g, font, I18n.get("gui.minetuner.preset.done"), doneX(), doneY(), DONE_W, Ui.CONTROL_H,
                Ui.isOver(mx, my, doneX(), doneY(), DONE_W, Ui.CONTROL_H));
        if (!saved.isEmpty()) {
            Ui.button(g, font, I18n.get("gui.minetuner.whatif.open"), innerX(), doneY(), DONE_W, Ui.CONTROL_H,
                    Ui.isOver(mx, my, innerX(), doneY(), DONE_W, Ui.CONTROL_H));
        }
        Ui.entered(g);
        super.extractRenderState(g);
    }

    private static String text(String key) {
        return I18n.get("gui.minetuner.compare." + key);
    }

    private static final long CONFIRM_NANOS = 3_000_000_000L;

    private int deleteX() {
        return pickerX() + pickerW() - Ui.CONTROL_H;
    }

    private int nextX() {
        return deleteX() - Ui.CONTROL_H - 4;
    }

    private int nameX() {
        return pickerX() + 12 + Ui.CONTROL_H + 4;
    }

    private int nameW() {
        return nextX() - 4 - nameX();
    }

    private void drawPicker(GuiGraphicsExtractor g, int mx, int my, int slot) {
        int x = pickerX();
        int y = pickerY(slot);
        HudShapes.roundedRect(g, x, y + 4, 8, 8, 4, COLORS[slot]);
        Ui.button(g, font, "<", x + 12, y, Ui.CONTROL_H, Ui.CONTROL_H,
                Ui.isOver(mx, my, x + 12, y, Ui.CONTROL_H, Ui.CONTROL_H));
        Ui.button(g, font, ">", nextX(), y, Ui.CONTROL_H, Ui.CONTROL_H,
                Ui.isOver(mx, my, nextX(), y, Ui.CONTROL_H, Ui.CONTROL_H));
        if (armed == slot && System.nanoTime() - armedAt > CONFIRM_NANOS) armed = -1;
        if (armed == slot) Ui.danger(g, deleteX(), y, Ui.CONTROL_H, Ui.CONTROL_H);
        else Ui.surface(g, deleteX(), y, Ui.CONTROL_H, Ui.CONTROL_H, false,
                Ui.isOver(mx, my, deleteX(), y, Ui.CONTROL_H, Ui.CONTROL_H));
        Ui.centered(g, font, "\u00d7", deleteX() + Ui.CONTROL_H / 2, y + 4, Ui.CONTROL_H, ModernPalette.VALUE);
        if (editing == slot) {
            Ui.field(g, font, edit, true, "", nameX(), y, nameW());
            return;
        }
        if (Ui.isOver(mx, my, nameX(), y, nameW(), Ui.CONTROL_H)) {
            Ui.surface(g, nameX(), y, nameW(), Ui.CONTROL_H, false, false);
        }
        String name = I18n.get("gui.minetuner.compare.run_" + (slot == 0 ? "a" : "b"), labels[slot]);
        Map<String, String> shown = runs[slot].shown();
        name = I18n.get("gui.minetuner.compare.run_details", name, shown.get("length"), shown.get("avg_fps"));
        if (armed == slot) name = I18n.get("gui.minetuner.compare.delete_confirm");
        Ui.centered(g, font, name, nameX() + nameW() / 2, y + 4, nameW() - 4,
                armed == slot ? ModernPalette.BAD : ModernPalette.VALUE);
    }

    // --- Managing saved runs ---

    private void startRename(int slot) {
        editing = slot;
        Path run = saved.get(picked[slot]);
        String custom = BenchmarkRuns.customName(run);
        edit = new EditBuffer(BenchmarkRuns.NAME_MAX, custom != null ? custom : BenchmarkRuns.dateLabel(run));
        edit.selectAll();
        error = null;
    }

    private void finishRename() {
        if (editing < 0) return;
        Path run = saved.get(picked[editing]);
        editing = -1;
        String typed = edit.toString().strip();
        if (typed.equals(BenchmarkRuns.dateLabel(run))) typed = ""; // the date is not a name
        try {
            BenchmarkRuns.rename(run, typed);
        } catch (IOException e) {
            MineTunerMod.LOGGER.error("Could not rename the benchmark: {}", e.getMessage());
            error = text("rename_failed");
        }
        for (int slot = 0; slot < 2; slot++) labels[slot] = ScenarioFiles.label(saved.get(picked[slot]));
    }

    private void delete(int slot) {
        int was = picked[slot];
        Path kept = saved.get(picked[1 - slot]);
        try {
            BenchmarkRuns.delete(saved.get(picked[slot]));
            error = null;
        } catch (IOException e) {
            MineTunerMod.LOGGER.error("Could not delete the benchmark: {}", e.getMessage());
            error = text("delete_failed");
        }
        graphKey = null;
        list();
        // list() picks the newest pair; put the pickers back where they were.
        if (!saved.isEmpty()) {
            int[] now = BenchmarkRuns.afterDelete(saved, was, kept);
            load(slot, now[0]);
            load(1 - slot, now[1]);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (editing < 0) {
            // Escape backs out of the delete question before it closes the screen.
            if (armed >= 0 && event.key() == Keys.ESCAPE) {
                armed = -1;
                return true;
            }
            return super.keyPressed(event);
        }
        if (event.key() == Keys.ESCAPE) editing = -1;
        else if (Keys.isEnter(event.key())) finishRename();
        else TextKeys.handle(edit, event, this);
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (editing < 0) return super.charTyped(event);
        edit.appendCodePoint(event.codepoint());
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

    /** One column per group, side by side. Returns where the table ends. */
    private int drawTable(GuiGraphicsExtractor g, int x, int y, int w) {
        // A narrow card drops the run's length and frame count (the pickers give the length) to fit the numbers.
        int groups = w < 360 ? GROUPS.size() - 1 : GROUPS.size();
        int groupW = w / groups;
        int nameW = Math.min(NAME_W, groupW * 2 / 5);
        int column = (groupW - nameW - 4) / 2;
        int bottom = y;
        for (int i = 0; i < groups; i++) {
            Group group = GROUPS.get(i);
            int left = x + groupW * i;
            int row = y;
            Ui.text(g, font, text("group." + group.key()), left, row, nameW, ModernPalette.VALUE);
            for (int slot = 0; slot < 2; slot++) {
                Ui.text(g, font, slot == 0 ? "A" : "B", left + nameW + column * slot + 2, row, column,
                        COLORS[slot]);
            }
            row += LINE_H;
            for (Stat stat : group.stats()) {
                drawStat(g, stat, left, row, nameW, column);
                row += LINE_H;
            }
            bottom = Math.max(bottom, row);
        }
        return bottom;
    }

    private void drawStat(GuiGraphicsExtractor g, Stat stat, int x, int y, int nameW, int column) {
        float first = runs[0].values().get(stat.key()), second = runs[1].values().get(stat.key());
        int winner = stat.better() == 0 ? -1 : BenchmarkRuns.better(first, second, stat.better() > 0);
        Ui.text(g, font, text(stat.key()), x + 4, y, nameW - 4, ModernPalette.LABEL);
        for (int slot = 0; slot < 2; slot++) {
            int cx = x + nameW + column * slot;
            String shown = runs[slot].shown().get(stat.key()) + stat.unit();
            Ui.text(g, font, shown, cx + 2, y, column - 4, ModernPalette.VALUE);
            if (slot == winner) {
                HudShapes.roundedRect(g, cx + 2, y + 9, Math.min(column - 4, HudText.width(font, shown)), 1, 0,
                        BETTER);
            }
        }
    }

    /** Frametime, plus CPU and GPU when both runs recorded them. */
    private List<Integer> graphs() {
        return GRAPH_SETS.get((runs[0].graphs() & runs[1].graphs()) >> 1);
    }

    private static boolean hasReading(float[] readings) {
        for (float v : readings) {
            if (!Float.isNaN(v)) return true;
        }
        return false;
    }

    private void drawGraph(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        if (h < 48 || w < 60) return; // no room on a very small window
        Ui.surface(g, x, y, w, h, false, false);
        plotX = x + 4;
        plotY0 = y;
        plotW = w - 8;
        plotBottom = y + h;
        double whole = Math.max(runs[0].totalMs(), runs[1].totalMs());
        double from = zoom.start() * whole, span = zoom.span() * whole;
        List<Integer> graphs = graphs();
        if (!graphs.contains(graph)) graph = 0;
        // Every sample is read to make these, so they are kept until what they show changes.
        GraphKey key = new GraphKey(runs[0], runs[1], graph, from, span, w - 8);
        if (!key.equals(graphKey)) {
            graphKey = key;
            peak = 1f;
            for (int slot = 0; slot < 2; slot++) {
                Run run = runs[slot];
                // A run whose file couldn't be read has no frames to lay readings over.
                graphData[slot] = run.readings()[graph].length == run.frames().length
                        ? BenchmarkRuns.columns(run.readings()[graph], run.frames(), from, span, w - 8)
                        : new float[0];
                for (float v : graphData[slot]) {
                    if (v > peak) peak = v;
                }
            }
        }
        float top = graph != 0 ? 100f : peak;
        int tabsW = graphs.size() > 1 ? graphs.size() * TAB_W : 0;
        Ui.text(g, font, text("axis." + GRAPHS[graph]), x + 4, y + 2, w - 12 - tabsW, ModernPalette.VALUE);
        if (graph == 0) {
            Ui.text(g, font, I18n.get("gui.minetuner.compare.axis.peak", number("", top)), x + 4, y + 12,
                    w - 8, ModernPalette.LABEL);
        } else {
            Ui.text(g, font, "0 to 100%", x + 4, y + 12, w - 8, ModernPalette.LABEL);
        }
        if (tabsW > 0) {
            Ui.segmented(g, font, "compare.graph", graphs.stream().map(i -> I18n.get("gui.minetuner.benchmark.graph." + GRAPHS[i]))
                    .toList(), graphs.indexOf(graph), x + w - 2 - tabsW, y + 2, tabsW);
        }
        int plotY = y + 22, plotH = h - 34;
        HudShapes.roundedRect(g, x + 4, plotY + plotH, w - 8, 1, 0, 0x40FFFFFF);
        for (int slot = 0; slot < 2; slot++) {
            HudShapes.plot(g, graphData[slot], top, x + 4, plotY, w - 8, plotH, COLORS[slot]);
        }
        String end = I18n.get("gui.minetuner.compare.axis.end", number("", (float) ((from + span) / 1000.0)));
        int endW = HudText.width(font, end);
        Ui.text(g, font, I18n.get("gui.minetuner.compare.axis.end", number("", (float) (from / 1000.0))),
                x + 4, y + h - 10, 40, ModernPalette.LABEL);
        Ui.text(g, font, end, x + w - 4 - endW, y + h - 10, endW, ModernPalette.LABEL);
        Ui.centered(g, font, text("axis.time"), x + w / 2, y + h - 10, w - 60, ModernPalette.LABEL);
    }

    private boolean onGraph(double mx, double my) {
        return mx >= plotX && mx < plotX + plotW && my >= plotY0 && my < plotBottom;
    }

    /** The wheel zooms time around the pointer; a horizontal wheel moves along it. */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (!onGraph(mouseX, mouseY)) {
            return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        }
        zoom = zoom.zoom((mouseX - plotX) / plotW, Math.pow(0.8, verticalAmount)).pan(-horizontalAmount * 0.1);
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!onGraph(event.x(), event.y())) return super.mouseDragged(event, dx, dy);
        zoom = zoom.pan(-dx / plotW);
        return true;
    }

    private boolean clickTabs(int mx, int my) {
        List<Integer> graphs = graphs();
        int tabsW = graphs.size() * TAB_W;
        int left = plotX + plotW + 2 - tabsW;
        if (graphs.size() < 2 || !Ui.isOver(mx, my, left, plotY0 + 2, tabsW, Ui.CONTROL_H)) return false;
        graph = graphs.get(Controls.segmentAt(mx, left, tabsW, graphs.size()));
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int mx = (int) event.x();
            int my = (int) event.y();
            if (editing >= 0 && Ui.isOver(mx, my, nameX(), pickerY(editing), nameW(), Ui.CONTROL_H)) return true;
            finishRename();
            int confirming = armed;
            armed = -1;
            if (Ui.isOver(mx, my, doneX(), doneY(), DONE_W, Ui.CONTROL_H)) {
                onClose();
                return true;
            }
            if (!saved.isEmpty() && Ui.isOver(mx, my, innerX(), doneY(), DONE_W, Ui.CONTROL_H)) {
                // Opens on run A.
                Minecraft.getInstance().gui.setScreen(new WhatIfScreen(saved.get(picked[0]), this));
                return true;
            }
            if (!saved.isEmpty() && clickTabs(mx, my)) return true;
            for (int slot = 0; slot < 2 && !saved.isEmpty(); slot++) {
                if (Ui.isOver(mx, my, pickerX() + 12, pickerY(slot), Ui.CONTROL_H, Ui.CONTROL_H)) {
                    load(slot, picked[slot] + 1); // left is older: the list runs newest first
                    return true;
                }
                if (Ui.isOver(mx, my, nextX(), pickerY(slot), Ui.CONTROL_H, Ui.CONTROL_H)) {
                    load(slot, picked[slot] - 1);
                    return true;
                }
                if (Ui.isOver(mx, my, nameX(), pickerY(slot), nameW(), Ui.CONTROL_H)) {
                    startRename(slot);
                    return true;
                }
                if (Ui.isOver(mx, my, deleteX(), pickerY(slot), Ui.CONTROL_H, Ui.CONTROL_H)) {
                    if (confirming == slot) {
                        delete(slot);
                    } else {
                        armed = slot;
                        armedAt = System.nanoTime();
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
