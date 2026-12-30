package bottled.minetuner.gui;

import bottled.minetuner.MineTunerMod;
import bottled.minetuner.benchmark.BenchmarkSession;
import bottled.minetuner.benchmark.ContextRecorder;
import bottled.minetuner.core.BenchmarkRuns;
import bottled.minetuner.core.Calibration;
import bottled.minetuner.core.Controls;
import bottled.minetuner.core.HardwareList;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.Projector;
import bottled.minetuner.core.RunContext;
import bottled.minetuner.core.Scenario;
import bottled.minetuner.core.ScenarioFiles;
import bottled.minetuner.core.ZoomWindow;
import bottled.minetuner.hud.HudShapes;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** A recorded run beside an estimate of it with some things changed. */
public class WhatIfScreen extends Screen {

    private static final int MARGIN = 8, PADDING = Ui.PADDING, MAX_W = 460, GAP = 4, CARD_H = 42, ROW = 18;
    private static final int ORIGINAL = ModernPalette.ACCENT, ESTIMATE = ModernPalette.WARN;

    private static final float[] SPEEDS = {0, 0.5f, 0.75f, 1.25f, 1.5f, 2, 2.5f, 3};
    private static final int[][] SIZES = {{0, 0}, {1280, 720}, {1920, 1080}, {2560, 1440}, {3440, 1440},
            {3840, 2160}};
    private static final int[] CAPS = {0, -1, 30, 60, 120, 144, 165, 240};
    private static final int[] HEAPS = {0, 2048, 4096, 6144, 8192, 12288, 16384};
    private static final String[] GRAPHS = {"frametime", "cpu", "fps"};
    private static final int TABS_W = 150;
    private static final String[] BUTTONS = {"reset", "save", "load", "copy", "paste", "export", "measure", "live"};

    private record Data(float[] frames, RunContext context, Projector.Stats stats, double totalMs) {
    }

    private record Source(String label, Path path, Supplier<Data> load) {
    }

    /** One choice for a hardware row. */
    private record Speed(String label, float speed) {
    }

    private final long openedAt = System.nanoTime();
    private final List<Source> sources = new ArrayList<>();
    private int picked;
    private CompletableFuture<Data> loading;
    private Data data;

    private Scenario scenario = Scenario.NONE;
    private CompletableFuture<Projector.Result> projecting;
    private Scenario projectingFor, shownFor;
    private Projector.Result result;

    private List<Scenario> saved = new ArrayList<>();
    private List<HardwareList.Part> parts = List.of();
    /** The player's choice of their own part, for when the detected name isn't listed. */
    private static final Map<String, HardwareList.Part> CHOSEN = new HashMap<>();
    private int graph;
    private Source before;
    private String message = "";
    private boolean writable = true;

    private ZoomWindow zoom = ZoomWindow.ALL;
    private int plotX, plotTop, plotW, plotBottom;
    private float[] originalColumns, estimateColumns;
    private float peak;
    private Object columnsKey;

    public WhatIfScreen() {
        this(null);
    }

    /** {@code start} is the run to open with, or null for the newest. */
    public WhatIfScreen(Path start) {
        super(Component.translatable("gui.minetuner.whatif.title"));
        try {
            saved = new ArrayList<>(ScenarioFiles.load(scenarioFile()));
        } catch (IOException e) {
            writable = false; // leave a damaged file for the player to look at
            message = text("bad_file");
            MineTunerMod.LOGGER.warn("Could not read What-If scenarios: {}", e.getMessage());
        }
        try {
            parts = HardwareList.combine(HardwareList.load(folder().resolve("hardware.csv")),
                    HardwareList.load(folder().resolve("hardware-cache.csv")), HardwareList.bundled());
        } catch (IOException e) {
            MineTunerMod.LOGGER.warn("Could not read hardware.csv: {}", e.getMessage());
        }
        listSources();
        for (int i = 0; i < sources.size(); i++) {
            if (start != null && start.equals(sources.get(i).path())) picked = i;
        }
        pick(picked);
    }

    private void listSources() {
        sources.clear();
        if (BenchmarkSession.hasFrozenResult() && BenchmarkSession.saveState() != BenchmarkSession.SaveState.SAVED) {
            float[] frames = BenchmarkSession.finalFrametimeSeriesView();
            RunContext context = BenchmarkSession.finalContext();
            sources.add(new Source(text("last_run"), null, () -> data(frames, context)));
        }
        try {
            for (Path run : BenchmarkRuns.list(BenchmarkSession.savedRunsDir())) {
                if (ScenarioFiles.isEstimate(run)) continue;
                sources.add(new Source(BenchmarkRuns.label(run), run, () -> read(run)));
            }
        } catch (IOException e) {
            MineTunerMod.LOGGER.error("Could not list saved benchmarks: {}", e.getMessage());
        }
    }

    private static Data data(float[] frames, RunContext context) {
        return new Data(frames, context, Projector.Stats.of(frames), BenchmarkRuns.totalMs(frames));
    }

    private static Data read(Path run) {
        try {
            return data(BenchmarkRuns.frametimes(run), RunContext.read(run));
        } catch (IOException e) {
            MineTunerMod.LOGGER.error("Could not read benchmark: {}", e.getMessage());
            return data(new float[0], RunContext.EMPTY);
        }
    }

    private void pick(int index) {
        if (sources.isEmpty()) return;
        picked = Math.floorMod(index, sources.size());
        Supplier<Data> load = sources.get(picked).load();
        data = null;
        result = null;
        projecting = null;
        shownFor = null;
        zoom = ZoomWindow.ALL;
        loading = CompletableFuture.supplyAsync(load);
    }

    /** Takes in finished work and starts the next projection, so only the newest choice is computed. */
    private void update() {
        if (loading != null && loading.isDone()) {
            data = loading.join();
            loading = null;
        }
        if (projecting != null && projecting.isDone()) {
            result = projecting.join();
            shownFor = projectingFor;
            projecting = null;
        }
        if (data != null && projecting == null && !scenario.equals(shownFor)) {
            Data d = data;
            Scenario s = scenario;
            projectingFor = s;
            projecting = CompletableFuture.supplyAsync(() -> Projector.project(d.frames(), d.context(), s));
        }
    }

    private static Path folder() {
        return FabricLoader.getInstance().getGameDir().resolve("minetuner");
    }

    private static Path scenarioFile() {
        return folder().resolve("scenarios.json");
    }

    private static String text(String key, Object... args) {
        return I18n.get("gui.minetuner.whatif." + key, args);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(new BenchmarkGuiScreen());
    }

    // --- Geometry ---

    private int cardW() {
        return Math.min(MAX_W, width - MARGIN * 2);
    }

    private int x() {
        return (width - cardW()) / 2 + PADDING;
    }

    private int w() {
        return cardW() - PADDING * 2;
    }

    private static int pickerY() {
        return MARGIN + PADDING + 22;
    }

    private static final int DONE_W = 44;

    private int doneX() {
        return x() + w() - DONE_W;
    }

    private static int doneY() {
        return MARGIN + PADDING - 2;
    }

    private int buttonsY() {
        return height - MARGIN - PADDING - ROW * 2 + GAP / 2;
    }

    private int rowsY() {
        return buttonsY() - ROW * 2;
    }

    private int buttonX(int i) {
        return x() + (i % 4) * (w() + GAP) / 4;
    }

    private int buttonY(int i) {
        return buttonsY() + i / 4 * ROW;
    }

    private int buttonW() {
        return (w() + GAP) / 4 - GAP;
    }

    private int rowX(int i) {
        return x() + (i % 3) * (w() + GAP) / 3;
    }

    private int rowY(int i) {
        return rowsY() + i / 3 * ROW;
    }

    private int rowW() {
        return (w() + GAP) / 3 - GAP;
    }

    // --- Choices ---

    private List<Speed> speeds(String kind) {
        List<Speed> out = new ArrayList<>();
        for (float s : SPEEDS) out.add(new Speed(s == 0 ? text("unchanged") : text("times", s), s));
        String current = detected(kind);
        current(kind, current).ifPresent(now -> {
            for (HardwareList.Part part : parts) {
                if (part.kind().equals(kind) && part != now) {
                    out.add(new Speed(part.name(), part.score() / now.score()));
                }
            }
        });
        return out;
    }

    private Optional<HardwareList.Part> current(String kind, String detected) {
        return HardwareList.match(parts, kind, detected).or(() -> Optional.ofNullable(CHOSEN.get(kind)));
    }

    private String detected(String kind) {
        return kind.equals("cpu") ? ContextRecorder.cpuName()
                : data != null && data.context().meta() != null ? data.context().meta().gpu()
                : RenderSystem.getDevice().getDeviceInfo().name();
    }

    private List<Scenario.Measured> measurements() {
        return saved.stream().flatMap(s -> s.measured().stream()).distinct().toList();
    }

    private String rowText(int row) {
        String value = switch (row) {
            case 0 -> speedLabel("gpu", scenario.gpuSpeed());
            case 1 -> speedLabel("cpu", scenario.cpuSpeed());
            case 2 -> scenario.width() == 0 ? text("unchanged") : scenario.width() + "x" + scenario.height();
            case 3 -> scenario.fpsCap() == 0 ? text("unchanged")
                    : scenario.fpsCap() < 0 ? text("no_limit") : Integer.toString(scenario.fpsCap());
            case 4 -> scenario.heapMb() == 0 ? text("unchanged") : text("megabytes", scenario.heapMb());
            default -> scenario.measured().isEmpty() ? text("unchanged")
                    : scenario.measured().size() == 1 ? scenario.measured().get(0).label()
                    : text("changes", scenario.measured().size());
        };
        return text("row." + row, value);
    }

    private String speedLabel(String kind, float speed) {
        if (speed == 0) {
            // Say what they have, so an upgrade is picked against something.
            String have = current(kind, detected(kind)).map(HardwareList.Part::name).orElse(detected(kind));
            return have.isEmpty() ? text("unchanged") : text("now", have);
        }
        // Codes carry speeds in hundredths.
        return speeds(kind).stream().filter(s -> Math.abs(s.speed() - speed) < 0.006f).map(Speed::label).findFirst()
                .orElseGet(() -> text("times", String.format(Locale.ROOT, "%.2f", speed)));
    }

    // --- Pickers ---

    private void open(String title, Supplier<List<WhatIfPicker.Item>> items,
                      Function<String, WhatIfPicker.Item> typed) {
        message = "";
        Minecraft.getInstance().gui.setScreen(new WhatIfPicker(this, title, items, typed));
    }

    private void setSpeed(boolean gpu, float speed) {
        Scenario s = scenario;
        scenario = new Scenario(s.name(), gpu ? speed : s.gpuSpeed(), gpu ? s.cpuSpeed() : speed, s.width(),
                s.height(), s.fpsCap(), s.heapMb(), s.measured(), s.tweaks());
    }

    private void pickPart(String kind) {
        boolean gpu = kind.equals("gpu");
        float set = gpu ? scenario.gpuSpeed() : scenario.cpuSpeed();
        open(text("pick." + kind, detected(kind)), () -> {
            List<WhatIfPicker.Item> out = new ArrayList<>();
            Optional<HardwareList.Part> now = current(kind, detected(kind));
            out.add(new WhatIfPicker.Item(text("unchanged"), set == 0, () -> setSpeed(gpu, 0)));
            for (HardwareList.Part part : parts) {
                if (!part.kind().equals(kind)) continue;
                String name = describe(part);
                if (now.isEmpty()) {
                    // Not listed: the player names the closest part, then picks the one to try.
                    out.add(new WhatIfPicker.Item(text("mine", name), false, false,
                            () -> CHOSEN.put(kind, part), null, null));
                } else {
                    float speed = part.score() / now.get().score();
                    out.add(new WhatIfPicker.Item(text("part", name, String.format(Locale.ROOT, "%.2f", speed)),
                            Math.abs(set - speed) < 0.006f, () -> setSpeed(gpu, speed)));
                }
            }
            return out;
        }, typed -> {
            try {
                float speed = Float.parseFloat(typed.replace("x", ""));
                if (speed < 0.05f || speed > 20) return null;
                return new WhatIfPicker.Item(text("times", speed), false, () -> setSpeed(gpu, speed));
            } catch (NumberFormatException e) {
                return null;
            }
        });
    }

    private static String describe(HardwareList.Part p) {
        StringBuilder out = new StringBuilder(p.name());
        if (p.vramGb() > 0) out.append(", ").append(p.vramGb()).append(" GB");
        if (p.watts() > 0) out.append(", ").append(p.watts()).append(" W");
        if (p.year() > 0) out.append(", ").append(p.year());
        return out.toString();
    }

    private void pickMeasured() {
        open(text("pick.measured"), () -> measurements().stream().map(m -> new WhatIfPicker.Item(m.label(),
                scenario.measured().contains(m), false, () -> toggle(m), null, null)).toList(), null);
    }

    private void toggle(Scenario.Measured m) {
        Scenario s = scenario;
        List<Scenario.Measured> next = new ArrayList<>(s.measured());
        if (!next.remove(m)) next.add(m);
        scenario = new Scenario(s.name(), s.gpuSpeed(), s.cpuSpeed(), s.width(), s.height(), s.fpsCap(), s.heapMb(),
                next, s.tweaks());
    }

    private void pickSaved() {
        open(text("pick.saved"), () -> {
            List<WhatIfPicker.Item> out = new ArrayList<>();
            for (int i = 0; i < saved.size(); i++) {
                int at = i;
                Scenario s = saved.get(i);
                String name = s.name().isEmpty() ? text("scenario", i + 1) : s.name();
                out.add(new WhatIfPicker.Item(name, s.equals(scenario), true, () -> scenario = s,
                        () -> store(without(at)), renamed -> store(renamed(at, renamed))));
            }
            return out;
        }, null);
    }

    private List<Scenario> without(int index) {
        List<Scenario> next = new ArrayList<>(saved);
        next.remove(index);
        return next;
    }

    private List<Scenario> renamed(int index, String name) {
        Scenario s = saved.get(index);
        List<Scenario> next = new ArrayList<>(saved);
        next.set(index, new Scenario(name, s.gpuSpeed(), s.cpuSpeed(), s.width(), s.height(), s.fpsCap(), s.heapMb(),
                s.measured(), s.tweaks()));
        return next;
    }

    private static int step(int index, int by, int size) {
        return Math.floorMod(Math.max(index, 0) + by, size);
    }

    private static int indexOf(int[] values, int value) {
        for (int i = 0; i < values.length; i++) if (values[i] == value) return i;
        return 0;
    }

    private void change(int row, int by) {
        message = "";
        Scenario s = scenario;
        float gpu = s.gpuSpeed(), cpu = s.cpuSpeed();
        int width = s.width(), height = s.height(), cap = s.fpsCap(), heap = s.heapMb();
        List<Scenario.Measured> measured = s.measured();
        if (row < 2) {
            List<Speed> choices = speeds(row == 0 ? "gpu" : "cpu");
            float now = row == 0 ? gpu : cpu;
            int at = 0;
            for (int i = 0; i < choices.size(); i++) if (choices.get(i).speed() == now) at = i;
            float next = choices.get(step(at, by, choices.size())).speed();
            if (row == 0) gpu = next;
            else cpu = next;
        } else if (row == 2) {
            int at = 0;
            for (int i = 0; i < SIZES.length; i++) if (SIZES[i][0] == width && SIZES[i][1] == height) at = i;
            int[] size = SIZES[step(at, by, SIZES.length)];
            width = size[0];
            height = size[1];
        } else if (row == 3) {
            cap = CAPS[step(indexOf(CAPS, cap), by, CAPS.length)];
        } else if (row == 4) {
            heap = HEAPS[step(indexOf(HEAPS, heap), by, HEAPS.length)];
        } else {
            List<Scenario.Measured> all = measurements();
            int at = measured.isEmpty() ? 0 : all.indexOf(measured.get(0)) + 1;
            int next = step(at, by, all.size() + 1);
            measured = next == 0 ? List.of() : List.of(all.get(next - 1));
        }
        scenario = new Scenario(s.name(), gpu, cpu, width, height, cap, heap, measured, s.tweaks());
    }

    // --- Actions ---

    private boolean enabled(int button) {
        return switch (button) {
            case 1 -> writable && !scenario.equals(Scenario.NONE);
            case 2 -> writable && !saved.isEmpty();
            case 3 -> !scenario.equals(Scenario.NONE);
            case 5 -> result != null && scenario.equals(shownFor) && !scenario.equals(Scenario.NONE)
                    && result.quality() != Projector.Quality.NONE;
            case 6 -> writable && data != null && sources.get(picked).path() != null;
            default -> true;
        };
    }

    private void press(int button) {
        var keyboard = Minecraft.getInstance().keyboardHandler;
        switch (button) {
            case 0 -> scenario = Scenario.NONE;
            case 1 -> {
                if (keep(scenario)) message = text("saved");
            }
            case 2 -> pickSaved();
            case 3 -> {
                keyboard.setClipboard(ScenarioFiles.encode(scenario));
                message = text(scenario.measured().isEmpty() ? "copied" : "copied_without_measured");
            }
            case 4 -> {
                try {
                    scenario = ScenarioFiles.decode(keyboard.getClipboard());
                    message = text("pasted");
                } catch (IllegalArgumentException e) {
                    message = text("bad_code");
                }
            }
            case 5 -> {
                try {
                    ScenarioFiles.saveEstimate(BenchmarkSession.savedRunsDir(), result.frames(), scenario,
                            sources.get(picked).label());
                    message = text("exported");
                } catch (IOException e) {
                    MineTunerMod.LOGGER.error("Could not save the estimate: {}", e.getMessage());
                    message = text("save_failed");
                }
            }
            case 6 -> measure();
            default -> live();
        }
    }

    private boolean keep(Scenario s) {
        List<Scenario> next = new ArrayList<>(saved);
        next.add(s);
        return store(next);
    }

    private boolean store(List<Scenario> next) {
        try {
            ScenarioFiles.save(scenarioFile(), next);
            saved = next;
            return true;
        } catch (IOException e) {
            MineTunerMod.LOGGER.error("Could not save What-If scenarios: {}", e.getMessage());
            message = text("save_failed");
            return false;
        }
    }

    /** The first press marks the run from before the change, the second compares it with the one on show. */
    private void measure() {
        Source now = sources.get(picked);
        if (before == null || before.path().equals(now.path())) {
            before = now;
            message = text("measure_next");
            return;
        }
        // shortcut: read on the render thread, so a very long run hitches once; move off it if that shows.
        Data first = read(before.path());
        before = null;
        try {
            Scenario.Measured measured = Calibration.measure(first.frames(), first.context(), data.frames(),
                    data.context());
            Scenario next = new Scenario(measured.label(), 0, 0, 0, 0, 0, 0, List.of(measured));
            if (keep(next)) message = text("measured", measured.label());
        } catch (IllegalArgumentException e) {
            message = text("measure_" + e.getMessage());
        }
    }

    /** Off, then on, then each press freezes what has gathered. */
    private void live() {
        if (!ContextRecorder.live()) {
            ContextRecorder.setLive(true);
            message = text("live_on");
            return;
        }
        ContextRecorder.Frozen frozen = ContextRecorder.freeze();
        if (frozen.frames().length == 0) return;
        listSources();
        String label = text("live_source", String.format(Locale.ROOT, "%.0f",
                BenchmarkRuns.totalMs(frozen.frames()) / 1000));
        sources.add(0, new Source(label, null, () -> data(frozen.frames(), frozen.context())));
        pick(0);
    }

    // --- Drawing ---

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        update();
        int mx = g.mouseX(), my = g.mouseY();
        g.fill(0, 0, width, height, 0x80000000);
        Ui.enter(g, openedAt);
        Ui.card(g, x() - PADDING, MARGIN, cardW(), height - MARGIN * 2);
        Ui.text(g, font, text("title"), x(), MARGIN + PADDING, w() - DONE_W - GAP, ModernPalette.VALUE);
        Ui.text(g, font, message.isEmpty() ? text("subtitle") : message, x(), MARGIN + PADDING + 10,
                w() - DONE_W - GAP, ModernPalette.LABEL);
        if (sources.isEmpty()) {
            Ui.centered(g, font, text("none"), width / 2, pickerY() + 4, w(), ModernPalette.LABEL);
        } else {
            drawPicker(g, mx, my);
            drawCards(g);
            drawQuality(g);
            drawBottleneck(g);
            for (int i = 0; i < 6; i++) Ui.stepper(g, font, rowText(i), rowX(i), rowY(i), rowW());
            int top = pickerY() + ROW + CARD_H + 26;
            drawGraph(g, top, rowsY() - GAP - top);
        }
        for (int i = 0; i < BUTTONS.length; i++) {
            boolean on = sources.isEmpty() ? i == 7 : enabled(i);
            boolean hovered = on && Ui.isOver(mx, my, buttonX(i), buttonY(i), buttonW(), Ui.CONTROL_H);
            Ui.surface(g, buttonX(i), buttonY(i), buttonW(), Ui.CONTROL_H, false, hovered);
            String key = i == 7 && ContextRecorder.live() ? "freeze" : BUTTONS[i];
            Ui.centered(g, font, text("button." + key), buttonX(i) + buttonW() / 2, buttonY(i) + 4, buttonW() - 4,
                    on ? ModernPalette.VALUE : 0x60FFFFFF);
        }
        Ui.button(g, font, I18n.get("gui.minetuner.preset.done"), doneX(), doneY(), DONE_W, Ui.CONTROL_H,
                Ui.isOver(mx, my, doneX(), doneY(), DONE_W, Ui.CONTROL_H));
        Ui.entered(g);
        super.extractRenderState(g);
    }

    private void drawPicker(GuiGraphicsExtractor g, int mx, int my) {
        int y = pickerY(), right = x() + w() - Ui.CONTROL_H;
        Ui.button(g, font, "<", x(), y, Ui.CONTROL_H, Ui.CONTROL_H,
                Ui.isOver(mx, my, x(), y, Ui.CONTROL_H, Ui.CONTROL_H));
        Ui.button(g, font, ">", right, y, Ui.CONTROL_H, Ui.CONTROL_H,
                Ui.isOver(mx, my, right, y, Ui.CONTROL_H, Ui.CONTROL_H));
        String label = sources.get(picked).label();
        if (data != null && data.context().seconds().isEmpty()) label = text("no_context", label);
        Ui.centered(g, font, label, x() + w() / 2, y + 4, w() - 44, ModernPalette.VALUE);
    }

    private void drawCards(GuiGraphicsExtractor g) {
        int y = pickerY() + ROW, cardW = (w() - GAP * 3) / 4;
        String[] names = {"avg_fps", "one_pct_low", "point_one_pct_low", "stutters"};
        for (int i = 0; i < 4; i++) {
            int left = x() + i * (cardW + GAP);
            Ui.surface(g, left, y, cardW, CARD_H, false, false);
            Ui.text(g, font, text("card." + names[i]), left + 4, y + 3, cardW - 8, ModernPalette.LABEL);
            if (data == null) continue;
            Ui.text(g, font, value(data.stats(), i), left + 4, y + 13, cardW - 8, ORIGINAL);
            if (result == null || result.quality() == Projector.Quality.NONE) continue;
            Ui.text(g, font, text("est", value(result.mid(), i)), left + 4, y + 22, cardW - 8, ESTIMATE);
            String slow = value(result.slow(), i), fast = value(result.fast(), i);
            if (!slow.equals(fast)) {
                Ui.text(g, font, text("range", slow, fast), left + 4, y + 31, cardW - 8, ModernPalette.LABEL);
            }
        }
    }

    private static String value(Projector.Stats s, int card) {
        if (card == 3) return Integer.toString(s.stutters());
        float v = card == 0 ? s.avgFps() : card == 1 ? s.low1() : s.low01();
        return Float.isNaN(v) ? "-" : String.format(Locale.ROOT, "%.1f", v);
    }

    private void drawQuality(GuiGraphicsExtractor g) {
        if (result == null || scenario.equals(Scenario.NONE)) return;
        String line = text("quality." + result.quality().name().toLowerCase(Locale.ROOT));
        if (!result.reason().isEmpty()) line += " " + text("reason." + result.reason());
        Ui.text(g, font, line, x(), pickerY() + ROW + CARD_H + 4, w(),
                result.quality() == Projector.Quality.GOOD ? ModernPalette.VALUE : ModernPalette.WARN);
    }

    private void drawBottleneck(GuiGraphicsExtractor g) {
        if (result == null) return;
        String line = text("bottleneck", side(result.now()));
        if (!scenario.equals(Scenario.NONE) && scenario.equals(shownFor) && result.quality() != Projector.Quality.NONE) {
            line += " " + text("bottleneck.est", side(result.then()));
        }
        Ui.text(g, font, line, x(), pickerY() + ROW + CARD_H + 14, w(), ModernPalette.VALUE);
    }

    private static String side(Projector.Bottleneck b) {
        String name = text("side." + b.side().name().toLowerCase(Locale.ROOT));
        return b.side() == Projector.Side.UNKNOWN ? name : text("share", name, b.percent());
    }

    private void drawGraph(GuiGraphicsExtractor g, int y, int h) {
        plotX = x() + 4;
        plotW = w() - 8;
        plotTop = y;
        plotBottom = y + h;
        if (h < 40 || plotW < 60 || data == null || data.frames().length == 0) {
            plotBottom = plotTop;
            return;
        }
        Ui.surface(g, x(), y, w(), h, false, false);
        double from = zoom.start() * data.totalMs(), span = zoom.span() * data.totalMs();
        Object key = List.of(System.identityHashCode(data), System.identityHashCode(result), graph, from, span, plotW);
        if (!key.equals(columnsKey)) {
            columnsKey = key;
            boolean estimated = result != null && result.quality() != Projector.Quality.NONE;
            // Recorded load doesn't depend on the scenario, but it arrives with the first projection.
            originalColumns = graph != 1 ? columns(data.frames(), data.frames(), from, span)
                    : result == null ? new float[0] : columns(result.load(), data.frames(), from, span);
            // Laid over the original's time axis, so the same moment is in the same place.
            estimateColumns = !estimated ? new float[0]
                    : columns(graph == 1 ? result.estimatedLoad() : result.frames(), data.frames(), from, span);
            peak = 1;
            for (float v : originalColumns) if (v > peak) peak = v;
            for (float v : estimateColumns) if (v > peak) peak = v;
            if (graph == 1) peak = 100;
        }
        String axis = graph == 1 ? text("axis.cpu")
                : text("axis." + GRAPHS[graph], String.format(Locale.ROOT, "%.1f", peak));
        Ui.text(g, font, axis, plotX, y + 6, plotW - TABS_W - GAP, ModernPalette.LABEL);
        Ui.segmented(g, font, "whatif.graph", Arrays.stream(GRAPHS).map(name -> text("graph." + name)).toList(),
                graph, tabsX(), y + 2, TABS_W);
        int top = y + 21, plotH = h - 28;
        HudShapes.plot(g, originalColumns, peak, plotX, top, plotW, plotH, ORIGINAL);
        HudShapes.plot(g, estimateColumns, peak, plotX, top, plotW, plotH, ESTIMATE);
        // What held each second back.
        double start = 0;
        for (RunContext.Second s : data.context().seconds()) {
            int left = plotX + (int) (Math.max(0, start - from) / span * plotW);
            int right = plotX + (int) (Math.min(span, s.atMs() - from) / span * plotW);
            float gap = s.gpu() - s.thread();
            int color = Float.isNaN(gap) ? 0x30FFFFFF : gap >= 0.15f ? 0xFF30D158 : gap <= -0.15f ? 0xFFBF5AF2
                    : 0xFF8E8E93;
            if (right > left) HudShapes.roundedRect(g, left, y + h - 5, right - left, 3, 0, color);
            start = s.atMs();
        }
    }

    /**
     * The graphed value of each column. A column keeps its highest value, so for FPS the longest frame is taken
     * first and turned into its frame rate, which is the column's lowest.
     */
    private float[] columns(float[] values, float[] frames, double from, double span) {
        float[] out = BenchmarkRuns.columns(values, frames, from, span, plotW);
        if (graph == 1) for (int i = 0; i < out.length; i++) out[i] *= 100;
        if (graph == 2) for (int i = 0; i < out.length; i++) out[i] = 1000 / out[i];
        return out;
    }

    private int tabsX() {
        return x() + w() - 2 - TABS_W;
    }

    // --- Input ---

    private boolean onGraph(double mx, double my) {
        return mx >= plotX && mx < plotX + plotW && my >= plotTop && my < plotBottom;
    }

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

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        int mx = (int) event.x(), my = (int) event.y();
        if (Ui.isOver(mx, my, doneX(), doneY(), DONE_W, Ui.CONTROL_H)) {
            onClose();
            return true;
        }
        for (int i = 0; i < BUTTONS.length; i++) {
            if (Ui.isOver(mx, my, buttonX(i), buttonY(i), buttonW(), Ui.CONTROL_H)) {
                if (sources.isEmpty() ? i == 7 : enabled(i)) press(i);
                return true;
            }
        }
        if (!sources.isEmpty()) {
            if (plotBottom > plotTop && Ui.isOver(mx, my, tabsX(), plotTop + 2, TABS_W, Ui.CONTROL_H)) {
                graph = Controls.segmentAt(mx, tabsX(), TABS_W, GRAPHS.length);
                return true;
            }
            if (Ui.isOver(mx, my, x(), pickerY(), Ui.CONTROL_H, Ui.CONTROL_H)) {
                pick(picked + 1); // left is older: the list runs newest first
                return true;
            }
            if (Ui.isOver(mx, my, x() + w() - Ui.CONTROL_H, pickerY(), Ui.CONTROL_H, Ui.CONTROL_H)) {
                pick(picked - 1);
                return true;
            }
            for (int i = 0; i < 6; i++) {
                if (Ui.isOver(mx, my, rowX(i), rowY(i), Ui.CONTROL_H, Ui.CONTROL_H)) {
                    change(i, -1);
                    return true;
                }
                if (Ui.isOver(mx, my, rowX(i) + rowW() - Ui.CONTROL_H, rowY(i), Ui.CONTROL_H, Ui.CONTROL_H)) {
                    change(i, 1);
                    return true;
                }
                if (Ui.isOver(mx, my, rowX(i), rowY(i), rowW(), Ui.CONTROL_H)) {
                    if (i < 2) pickPart(i == 0 ? "gpu" : "cpu");
                    else if (i == 5) pickMeasured();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
