package bottled.minetuner.gui;

import bottled.minetuner.MineTunerMod;
import bottled.minetuner.benchmark.BenchmarkSession;
import bottled.minetuner.benchmark.ContextRecorder;
import bottled.minetuner.core.BenchmarkRuns;
import bottled.minetuner.core.Calibration;
import bottled.minetuner.core.Controls;
import bottled.minetuner.core.HardwareList;
import bottled.minetuner.core.HardwareUpdate;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.Projector;
import bottled.minetuner.core.RunContext;
import bottled.minetuner.core.Scenario;
import bottled.minetuner.core.ScenarioFiles;
import bottled.minetuner.core.Tweaks;
import bottled.minetuner.core.ZoomWindow;
import bottled.minetuner.hud.HudShapes;
import bottled.minetuner.hud.HudText;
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
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** A recorded run beside an estimate of it with some things changed. */
public class WhatIfScreen extends Screen {

    private static final int MARGIN = 8, PADDING = Ui.PADDING, MAX_W = 460, GAP = 4, CARD_H = 42, ROW = 18;
    private static final int ORIGINAL = ModernPalette.ACCENT, ESTIMATE = ModernPalette.WARN;
    private static final int BETTER = 0xFF30D158, WORSE = 0xFFFF453A;

    private static final float[] SPEEDS = {0, 0.5f, 0.75f, 1.25f, 1.5f, 2, 2.5f, 3};
    private static final int[][] SIZES = {{0, 0}, {1280, 720}, {1920, 1080}, {1920, 1200}, {2560, 1080},
            {2560, 1440}, {2560, 1600}, {3440, 1440}, {3840, 2160}, {5120, 1440}};
    private static final int[] CAPS = {0, -1, 30, 60, 120, 144, 165, 240};
    private static final int[] HEAPS = {0, 2048, 4096, 6144, 8192, 12288, 16384};
    private static final Pattern RESOLUTION = Pattern.compile("(\\d{3,5})\\s*x\\s*(\\d{3,5})");
    private static final String[] GRAPHS = {"frametime", "cpu", "fps"};
    private static final int TABS_W = 150;
    private static final String[] BUTTONS = {"presets", "changes", "saved", "export", "more"};

    private static final String[] PAGES = {"hardware", "display", "world", "entities"};
    /** Up to six rows to a page. A number is a {@link Tweaks} value's place; the names have handling of their own. */
    private static final String[][] ROWS = {
            {"gpu", "cpu", "heap", "12", "measured", "11"},
            {"resolution", "cap", "8", "6", "shaders"},
            {"1", "2", "3", "4"},
            {"0", "13", "14", "15", "5"}};
    /** The steps of each {@link Tweaks} value, in its order. Shaders and their cost are stepped together. */
    private static final int[][] STEPS = {
            {0, 10, 25, 50, 60, 75, 150, 200}, {0, 4, 6, 8, 10, 12, 16, 24, 32}, {0, 5, 6, 8, 10, 12},
            {0, 1, 2, 3}, {0, 1, 2, 3}, {0, 50, 75, 100, 150, 200}, {0, 50, 70, 90, 110}, {0, 1, 2, 3, 4},
            {0, -1, 60, 75, 120, 144, 165, 240}, {}, {}, {0, 50, 67, 75, 150}, {0, 8, 16, 32, 64},
            {0, 10, 25, 50, 75, 150, 200}, {0, 10, 25, 50, 75, 150, 200}, {0, 10, 25, 50, 75, 150, 200}};
    private static final int[][] SHADERS = {{0, 0}, {1, 0}, {2, 0}, {0, 50}, {0, 75}, {0, 150}, {0, 200}};

    private record Data(float[] frames, RunContext context, Projector.Stats stats, double totalMs) {
    }

    private record Source(String label, Path path, Supplier<Data> load) {
    }

    /** One choice for a hardware row. */
    private record Speed(String label, float speed) {
    }

    private final long openedAt = System.nanoTime();
    /** Where Done and Escape go: the screen this was opened from. */
    private final Screen back;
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
    private int page;
    /** The cards show frametime percentiles instead of FPS and stutters. */
    private boolean times;
    private float[] originalTimes, estimatedTimes;
    private Object timesKey;
    private CompletableFuture<String> updating;
    private Source before;
    private static final long MESSAGE_MS = 6000;
    private String message = "";
    private long messageAt;
    private boolean writable = true;

    private ZoomWindow zoom = ZoomWindow.ALL;
    private int plotX, plotTop, plotW, plotBottom;
    private float[] originalColumns, estimateColumns;
    private float peak;
    private Object columnsKey;

    public WhatIfScreen() {
        this(null, null);
    }

    /** {@code start} is the run to open with, or null for the newest. */
    public WhatIfScreen(Path start, Screen back) {
        super(Component.translatable("gui.minetuner.whatif.title"));
        this.back = back;
        try {
            saved = new ArrayList<>(ScenarioFiles.load(scenarioFile()));
        } catch (IOException e) {
            writable = false; // leave a damaged file for the player to look at
            say(text("bad_file"));
            MineTunerMod.LOGGER.warn("Could not read What-If scenarios: {}", e.getMessage());
        }
        loadParts();
        listSources();
        for (int i = 0; i < sources.size(); i++) {
            if (start != null && start.equals(sources.get(i).path())) picked = i;
        }
        pick(picked);
    }

    private void say(String line) {
        message = line;
        messageAt = System.currentTimeMillis();
    }

    private void loadParts() {
        try {
            parts = HardwareList.combine(HardwareList.load(folder().resolve("hardware.csv")),
                    HardwareList.load(folder().resolve("hardware-cache.csv")), HardwareList.bundled());
        } catch (IOException e) {
            MineTunerMod.LOGGER.warn("Could not read the hardware list: {}", e.getMessage());
        }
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
        if (updating != null && updating.isDone()) {
            say(joined(updating, text("update_failed")));
            updating = null;
            loadParts();
            columnsKey = null;
        }
        if (loading != null && loading.isDone()) {
            data = joined(loading, data);
            loading = null;
        }
        if (projecting != null && projecting.isDone()) {
            result = joined(projecting, result);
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

    /** The finished future's value, or {@code fallback} with a message if it threw. */
    private <V> V joined(CompletableFuture<V> done, V fallback) {
        try {
            return done.join();
        } catch (CompletionException e) {
            MineTunerMod.LOGGER.error("What-If background work failed", e.getCause());
            say(text("failed"));
            return fallback;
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
        Minecraft.getInstance().gui.setScreen(back != null ? back : new BenchmarkGuiScreen());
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
        return height - MARGIN - PADDING - Ui.CONTROL_H;
    }

    private int rowsY() {
        return buttonsY() - ROW * ((6 + columns() - 1) / columns());
    }

    private int pagesY() {
        return rowsY() - ROW;
    }

    /** Small windows drop the range line from the cards to keep the graph. */
    private int cardH() {
        return height < 300 ? 33 : CARD_H;
    }

    private int buttonX(int i) {
        return x() + i * (w() + GAP) / BUTTONS.length;
    }

    private int buttonW() {
        return (w() + GAP) / BUTTONS.length - GAP;
    }

    /** Two on a narrow window, so the values can still be read. */
    private int columns() {
        return w() < 360 ? 2 : 3;
    }

    private int rowX(int i) {
        return x() + (i % columns()) * (w() + GAP) / columns();
    }

    private int rowY(int i) {
        return rowsY() + i / columns() * ROW;
    }

    private int rowW() {
        return (w() + GAP) / columns() - GAP;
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

    private String rowText(String row) {
        String value = switch (row) {
            case "gpu" -> speedLabel("gpu", scenario.gpuSpeed());
            case "cpu" -> speedLabel("cpu", scenario.cpuSpeed());
            case "resolution" -> scenario.width() == 0 ? text("unchanged") : scenario.width() + "x" + scenario.height();
            case "cap" -> scenario.fpsCap() == 0 ? text("unchanged")
                    : scenario.fpsCap() < 0 ? text("no_limit") : Integer.toString(scenario.fpsCap());
            case "heap" -> scenario.heapMb() == 0 ? text("unchanged") : text("megabytes", scenario.heapMb());
            case "measured" -> scenario.measured().isEmpty() ? text("unchanged")
                    : scenario.measured().size() == 1 ? scenario.measured().get(0).label()
                    : text("changes", scenario.measured().size());
            case "shaders" -> shaderText(scenario.tweaks().shaders(), scenario.tweaks().shaderLoad());
            default -> tweakText(Integer.parseInt(row), scenario.tweaks().values()[Integer.parseInt(row)]);
        };
        return text("row." + row, value);
    }

    private static String shaderText(int shaders, int load) {
        if (load > 0) return text("percent_cost", load);
        return text(shaders == 1 ? "off" : shaders == 2 ? "on" : "unchanged");
    }

    private String tweakText(int tweak, int value) {
        if (value == 0) {
            String now = recorded(tweak);
            return now.isEmpty() ? text("unchanged") : text("now", now);
        }
        return switch (tweak) {
            case 0, 5, 11, 13, 14, 15 -> value + "%";
            case 3 -> text("particles." + value);
            case 4 -> text("weather." + value);
            case 8 -> value < 0 ? text("off") : text("hertz", value);
            case 12 -> value + " GB";
            default -> Integer.toString(value);
        };
    }

    /** What the run being shown had, or empty if it doesn't say. */
    private String recorded(int tweak) {
        if (data == null || data.context().seconds().isEmpty()) return "";
        RunContext.Second s = data.context().seconds().get(data.context().seconds().size() / 2);
        RunContext.Extra x = s.extra();
        return switch (tweak) {
            case 0 -> s.entities() > 0 ? Integer.toString(s.entities()) : "";
            case 1 -> s.renderDist() > 0 ? Integer.toString(s.renderDist()) : "";
            case 2 -> s.simDist() > 0 ? Integer.toString(s.simDist()) : "";
            case 3 -> Float.isNaN(x.particleSetting()) ? "" : text("particles." + ((int) x.particleSetting() + 1));
            case 4 -> Float.isNaN(x.weather()) ? "" : text("weather." + ((int) x.weather() + 1));
            case 5 -> Float.isNaN(x.entityDistance()) ? "" : Math.round(x.entityDistance() * 100) + "%";
            case 6 -> Float.isNaN(x.fov()) ? "" : Integer.toString(Math.round(x.fov()));
            case 13 -> Float.isNaN(x.hostiles()) ? "" : Integer.toString(Math.round(x.hostiles()));
            case 14 -> Float.isNaN(x.passives()) ? "" : Integer.toString(Math.round(x.passives()));
            case 15 -> Float.isNaN(x.items()) ? "" : Integer.toString(Math.round(x.items()));
            case 12 -> {
                RunContext.Meta meta = data.context().meta();
                yield meta == null || meta.systemRamMb() <= 0 ? "" : Math.round(meta.systemRamMb() / 1024f) + " GB";
            }
            default -> "";
        };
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
        open(title, text("search"), items, typed);
    }

    private void open(String title, String hint, Supplier<List<WhatIfPicker.Item>> items,
                      Function<String, WhatIfPicker.Item> typed) {
        message = "";
        Minecraft.getInstance().gui.setScreen(new WhatIfPicker(this, title, hint, items, typed));
    }

    private void setSpeed(boolean gpu, float speed) {
        Scenario s = scenario;
        scenario = new Scenario(s.name(), gpu ? speed : s.gpuSpeed(), gpu ? s.cpuSpeed() : speed, s.width(),
                s.height(), s.fpsCap(), s.heapMb(), s.measured(), s.tweaks());
    }

    private void pickPart(String kind) {
        boolean gpu = kind.equals("gpu");
        float set = gpu ? scenario.gpuSpeed() : scenario.cpuSpeed();
        String mine = current(kind, detected(kind)).map(HardwareList.Part::name).orElse(detected(kind));
        open(text("pick." + kind), mine.isEmpty() ? text("search") : text("search.yours", mine), () -> {
            List<WhatIfPicker.Item> out = new ArrayList<>();
            Optional<HardwareList.Part> now = current(kind, detected(kind));
            out.add(new WhatIfPicker.Item(text("pick.unchanged"), set == 0, () -> setSpeed(gpu, 0)));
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

    private void setSize(int width, int height) {
        Scenario s = scenario;
        scenario = new Scenario(s.name(), s.gpuSpeed(), s.cpuSpeed(), width, height, s.fpsCap(), s.heapMb(),
                s.measured(), s.tweaks());
    }

    /** The listed sizes, or any "width x height" typed in, for other shapes of screen. */
    private void pickResolution() {
        open(text("pick.resolution"), text("search.resolution"), () -> Arrays.stream(SIZES).map(size -> new WhatIfPicker.Item(
                size[0] == 0 ? text("pick.unchanged") : size[0] + "x" + size[1],
                size[0] == scenario.width() && size[1] == scenario.height(), () -> setSize(size[0], size[1])))
                .toList(), typed -> {
            var match = RESOLUTION.matcher(typed);
            if (!match.matches()) return null;
            int width = Integer.parseInt(match.group(1)), height = Integer.parseInt(match.group(2));
            // Scenario drops sizes outside its limits; don't offer one that would do nothing.
            if (width < 320 || width > 16384 || height < 200 || height > 16384) return null;
            return new WhatIfPicker.Item(width + "x" + height, false, () -> setSize(width, height));
        });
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
            if (!scenario.equals(Scenario.NONE)) {
                if (writable) out.add(action("save", this::save));
                out.add(action("copy", this::copy));
            }
            out.add(action("paste", this::paste));
            for (int i = 0; writable && i < saved.size(); i++) {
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

    private void change(String row, int by) {
        message = "";
        Scenario s = scenario;
        float gpu = s.gpuSpeed(), cpu = s.cpuSpeed();
        int width = s.width(), height = s.height(), cap = s.fpsCap(), heap = s.heapMb();
        List<Scenario.Measured> measured = s.measured();
        int[] tweaks = s.tweaks().values();
        switch (row) {
            case "gpu", "cpu" -> {
                List<Speed> choices = speeds(row);
                float now = row.equals("gpu") ? gpu : cpu;
                int at = 0;
                for (int i = 0; i < choices.size(); i++) if (Math.abs(choices.get(i).speed() - now) < 0.006f) at = i;
                float next = choices.get(step(at, by, choices.size())).speed();
                if (row.equals("gpu")) gpu = next;
                else cpu = next;
            }
            case "resolution" -> {
                int at = 0;
                for (int i = 0; i < SIZES.length; i++) if (SIZES[i][0] == width && SIZES[i][1] == height) at = i;
                int[] size = SIZES[step(at, by, SIZES.length)];
                width = size[0];
                height = size[1];
            }
            case "cap" -> cap = CAPS[step(indexOf(CAPS, cap), by, CAPS.length)];
            case "heap" -> heap = HEAPS[step(indexOf(HEAPS, heap), by, HEAPS.length)];
            case "measured" -> {
                List<Scenario.Measured> all = measurements();
                int at = measured.size() != 1 ? 0 : all.indexOf(measured.get(0)) + 1;
                int next = step(at, by, all.size() + 1);
                measured = next == 0 ? List.of() : List.of(all.get(next - 1));
            }
            case "shaders" -> {
                int at = 0;
                for (int i = 0; i < SHADERS.length; i++) {
                    if (SHADERS[i][0] == tweaks[9] && SHADERS[i][1] == tweaks[10]) at = i;
                }
                int[] next = SHADERS[step(at, by, SHADERS.length)];
                tweaks[9] = next[0];
                tweaks[10] = next[1];
            }
            default -> {
                int i = Integer.parseInt(row);
                tweaks[i] = STEPS[i][step(indexOf(STEPS[i], tweaks[i]), by, STEPS[i].length)];
            }
        }
        scenario = new Scenario(s.name(), gpu, cpu, width, height, cap, heap, measured, Tweaks.of(tweaks));
    }

    /** Everything that differs from the recording, each removable, so nothing hides on another page. */
    private void pickChanges() {
        open(text("pick.changes"), () -> {
            List<WhatIfPicker.Item> out = new ArrayList<>();
            if (scenario.equals(Scenario.NONE)) return out;
            out.add(new WhatIfPicker.Item(text("button.reset"), false, () -> scenario = Scenario.NONE));
            for (String[] rows : ROWS) {
                for (String row : rows) {
                    Scenario without = without(scenario, row);
                    if (without.equals(scenario)) continue;
                    out.add(new WhatIfPicker.Item(text("remove", rowText(row)), false, false,
                            () -> scenario = without, null, null));
                }
            }
            return out;
        }, null);
    }

    private static Scenario without(Scenario s, String row) {
        int[] tweaks = s.tweaks().values();
        if (row.equals("shaders")) tweaks[9] = tweaks[10] = 0;
        else if (Character.isDigit(row.charAt(0))) tweaks[Integer.parseInt(row)] = 0;
        return new Scenario(s.name(), row.equals("gpu") ? 0 : s.gpuSpeed(), row.equals("cpu") ? 0 : s.cpuSpeed(),
                row.equals("resolution") ? 0 : s.width(), row.equals("resolution") ? 0 : s.height(),
                row.equals("cap") ? 0 : s.fpsCap(), row.equals("heap") ? 0 : s.heapMb(),
                row.equals("measured") ? List.of() : s.measured(), Tweaks.of(tweaks));
    }

    /** Presets add to what is already chosen. */
    private void pickPreset() {
        String[] names = {"shaders_off", "fewer_entities", "short_view", "few_particles", "clear", "faster_gpu",
                "faster_cpu"};
        int[][] tweaks = {{9, 1}, {0, 60}, {1, 8}, {3, 3}, {4, 1}};
        open(text("pick.presets"), () -> {
            List<WhatIfPicker.Item> out = new ArrayList<>();
            for (int i = 0; i < names.length; i++) {
                int at = i;
                out.add(new WhatIfPicker.Item(text("preset." + names[i]), false, () -> {
                    if (at < tweaks.length) {
                        Scenario s = scenario;
                        int[] values = s.tweaks().values();
                        values[tweaks[at][0]] = tweaks[at][1];
                        scenario = new Scenario(s.name(), s.gpuSpeed(), s.cpuSpeed(), s.width(), s.height(),
                                s.fpsCap(), s.heapMb(), s.measured(), Tweaks.of(values));
                    } else {
                        setSpeed(at == tweaks.length, at == tweaks.length ? 2 : 1.5f);
                    }
                }));
            }
            return out;
        }, null);
    }

    // --- Actions ---

    private boolean enabled(int button) {
        if (sources.isEmpty()) return button == 4;
        return switch (button) {
            case 1 -> !scenario.equals(Scenario.NONE);
            case 3 -> result != null && scenario.equals(shownFor) && !scenario.equals(Scenario.NONE)
                    && result.quality() != Projector.Quality.NONE;
            default -> true;
        };
    }

    private void press(int button) {
        switch (button) {
            case 0 -> pickPreset();
            case 1 -> pickChanges();
            case 2 -> pickSaved();
            case 3 -> export();
            default -> pickMore();
        }
    }

    private void save() {
        if (keep(scenario)) say(text("saved"));
    }

    private void copy() {
        Minecraft.getInstance().keyboardHandler.setClipboard(ScenarioFiles.encode(scenario));
        say(text(scenario.measured().isEmpty() ? "copied" : "copied_without_measured"));
    }

    private void paste() {
        try {
            scenario = ScenarioFiles.decode(Minecraft.getInstance().keyboardHandler.getClipboard());
            say(text("pasted"));
        } catch (IllegalArgumentException e) {
            say(text("bad_code"));
        }
    }

    private void export() {
        try {
            ScenarioFiles.saveEstimate(BenchmarkSession.savedRunsDir(), result.frames(), scenario,
                    sources.get(picked).label(), result.quality());
            say(text("exported"));
        } catch (IOException e) {
            MineTunerMod.LOGGER.error("Could not save the estimate: {}", e.getMessage());
            say(text("save_failed"));
        }
    }

    /** The less frequent actions, so the screen itself stays quiet. */
    private void pickMore() {
        open(text("button.more"), () -> {
            List<WhatIfPicker.Item> out = new ArrayList<>();
            if (writable && data != null && sources.get(picked).path() != null) {
                out.add(action("measure", this::measure));
            }
            out.add(action(ContextRecorder.live() ? "freeze" : "live", this::live));
            if (updating == null) out.add(action("update", this::updateList));
            return out;
        }, null);
    }

    private static WhatIfPicker.Item action(String key, Runnable run) {
        return new WhatIfPicker.Item(text("button." + key), false, run);
    }

    /** The only thing here that uses the network, and only on this press. */
    private void updateList() {
        Path cache = folder().resolve("hardware-cache.csv");
        say(text("updating"));
        updating = CompletableFuture.supplyAsync(() -> {
            try {
                return text(HardwareUpdate.refresh(cache) ? "updated" : "up_to_date");
            } catch (IOException e) {
                MineTunerMod.LOGGER.warn("Could not update the hardware list: {}", e.getMessage());
                return text("update_failed");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return text("update_failed");
            }
        });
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
            say(text("save_failed"));
            return false;
        }
    }

    /** The first press marks the run from before the change, the second compares it with the one on show. */
    private void measure() {
        Source now = sources.get(picked);
        if (before == null || before.path().equals(now.path())) {
            before = now;
            say(text("measure_next"));
            return;
        }
        // shortcut: read on the render thread, so a very long run hitches once; move off it if that shows.
        Data first = read(before.path());
        before = null;
        try {
            Scenario.Measured measured = Calibration.measure(first.frames(), first.context(), data.frames(),
                    data.context());
            Scenario next = new Scenario(measured.label(), 0, 0, 0, 0, 0, 0, List.of(measured));
            if (keep(next)) {
                say(Calibration.check(first.frames(), first.context(), data.frames(), data.context())
                        .map(c -> text("checked", String.format(Locale.ROOT, "%.0f", c.predictedFps()),
                                String.format(Locale.ROOT, "%.0f", c.actualFps())))
                        .orElseGet(() -> text("measured", measured.label())));
            }
        } catch (IllegalArgumentException e) {
            say(text("measure_" + e.getMessage()));
        }
    }

    /** Off, then on, then each press freezes what has gathered. */
    private void live() {
        if (!ContextRecorder.live()) {
            ContextRecorder.setLive(true);
            say(text("live_on"));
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
        boolean fresh = !message.isEmpty() && System.currentTimeMillis() - messageAt < MESSAGE_MS;
        Ui.text(g, font, fresh ? message : text("subtitle"), x(), MARGIN + PADDING + 10,
                w() - DONE_W - GAP, ModernPalette.LABEL);
        if (sources.isEmpty()) {
            Ui.centered(g, font, text("none"), width / 2, pickerY() + 4, w(), ModernPalette.LABEL);
        } else {
            drawPicker(g, mx, my);
            drawCards(g, mx, my);
            drawQuality(g);
            drawBottleneck(g);
            Ui.segmented(g, font, "whatif.page", Arrays.stream(PAGES).map(name -> text("page." + name)).toList(),
                    page, x(), pagesY(), w());
            for (int i = 0; i < ROWS[page].length; i++) {
                String row = ROWS[page][i];
                // What is still as recorded stays grey, so the changes stand out.
                boolean changed = !without(scenario, row).equals(scenario);
                Ui.stepper(g, font, rowText(row), rowX(i), rowY(i), rowW(),
                        changed ? ModernPalette.VALUE : ModernPalette.LABEL, mx, my);
            }
            int top = pickerY() + ROW + cardH() + 26;
            drawGraph(g, top, pagesY() - GAP - top);
        }
        for (int i = 0; i < BUTTONS.length; i++) {
            boolean on = enabled(i);
            boolean hovered = on && Ui.isOver(mx, my, buttonX(i), buttonsY(), buttonW(), Ui.CONTROL_H);
            Ui.surface(g, buttonX(i), buttonsY(), buttonW(), Ui.CONTROL_H, false, hovered);
            Ui.centered(g, font, text("button." + BUTTONS[i]), buttonX(i) + buttonW() / 2, buttonsY() + 4, buttonW() - 4,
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

    private void drawCards(GuiGraphicsExtractor g, int mx, int my) {
        int y = pickerY() + ROW, cardW = (w() - GAP * 3) / 4;
        String[] names = times ? new String[]{"median", "p95", "p99", "worst"}
                : new String[]{"avg_fps", "one_pct_low", "point_one_pct_low", "stutters"};
        boolean estimated = data != null && result != null && result.quality() != Projector.Quality.NONE
                && !scenario.equals(Scenario.NONE);
        Object key = Arrays.asList(data, result);
        if (times && data != null && !key.equals(timesKey)) {
            timesKey = key;
            originalTimes = Projector.percentiles(data.frames());
            estimatedTimes = estimated ? Projector.percentiles(result.frames()) : null;
        }
        boolean hovered = Ui.isOver(mx, my, x(), y, w(), cardH()); // a press flips all four
        for (int i = 0; i < 4; i++) {
            int left = x() + i * (cardW + GAP);
            Ui.surface(g, left, y, cardW, cardH(), false, hovered);
            Ui.text(g, font, text("card." + names[i]), left + 4, y + 3, cardW - 8, ModernPalette.LABEL);
            if (data == null) continue;
            float was = number(data.stats(), originalTimes, i);
            Ui.text(g, font, shown(was, i), left + 4, y + 13, cardW - 8, ORIGINAL);
            if (!estimated) continue;
            float is = number(result.mid(), estimatedTimes, i);
            String change = was > 0 && !Float.isNaN(is) && Math.abs(is - was) >= was * 0.01f
                    ? String.format(Locale.ROOT, "%+d%%", Math.round(100 * (is - was) / was)) : "";
            String line = text("est", shown(is, i));
            // A narrow card keeps the difference and drops the word; the colour already says which is which.
            if (cardW < 80) line = shown(is, i);
            Ui.text(g, font, line, left + 4, y + 22, cardW - 8, ESTIMATE);
            // Higher is better only for the three FPS figures.
            boolean higher = !times && i < 3;
            if (!change.isEmpty()) {
                int used = HudText.width(font, line) + 4;
                Ui.text(g, font, change, left + 4 + used, y + 22, cardW - 8 - used, is > was == higher ? BETTER : WORSE);
            }
            if (times || cardH() < CARD_H) continue;
            String slow = value(result.slow(), i), fast = value(result.fast(), i);
            if (!slow.equals(fast)) {
                Ui.text(g, font, text("range", slow, fast), left + 4, y + 31, cardW - 8, ModernPalette.LABEL);
            }
        }
    }

    private float number(Projector.Stats s, float[] percentiles, int card) {
        if (times) return percentiles == null ? Float.NaN : percentiles[card];
        return card == 0 ? s.avgFps() : card == 1 ? s.low1() : card == 2 ? s.low01() : s.stutters();
    }

    private String shown(float v, int card) {
        if (Float.isNaN(v)) return "-";
        return !times && card == 3 ? Integer.toString((int) v) : String.format(Locale.ROOT, "%.1f", v);
    }

    private static String value(Projector.Stats s, int card) {
        if (card == 3) return Integer.toString(s.stutters());
        float v = card == 0 ? s.avgFps() : card == 1 ? s.low1() : s.low01();
        return Float.isNaN(v) ? "-" : String.format(Locale.ROOT, "%.1f", v);
    }

    private void drawQuality(GuiGraphicsExtractor g) {
        if (result == null) return;
        if (scenario.equals(Scenario.NONE)) {
            Ui.text(g, font, text("start"), x(), pickerY() + ROW + cardH() + 4, w(), ModernPalette.LABEL);
            return;
        }
        String line = text("quality." + result.quality().name().toLowerCase(Locale.ROOT));
        if (!result.reason().isEmpty()) line += " " + text("reason." + result.reason());
        Ui.text(g, font, line, x(), pickerY() + ROW + cardH() + 4, w(),
                result.quality() == Projector.Quality.GOOD ? ModernPalette.VALUE : ModernPalette.WARN);
    }

    private void drawBottleneck(GuiGraphicsExtractor g) {
        if (result == null) return;
        boolean both = !scenario.equals(Scenario.NONE) && scenario.equals(shownFor)
                && result.quality() != Projector.Quality.NONE;
        String line = both ? text("bottleneck.both", side(result.now()), side(result.then()))
                : text("bottleneck", side(result.now()));
        Ui.text(g, font, line, x(), pickerY() + ROW + cardH() + 14, w(), ModernPalette.VALUE);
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
        if (h < 36 || plotW < 60 || data == null || data.frames().length == 0) {
            plotBottom = plotTop;
            return;
        }
        Ui.surface(g, x(), y, w(), h, false, false);
        double from = zoom.start() * data.totalMs(), span = zoom.span() * data.totalMs();
        Object key = List.of(System.identityHashCode(data), System.identityHashCode(result), graph, from, span, plotW,
                scenario.equals(Scenario.NONE));
        if (!key.equals(columnsKey)) {
            columnsKey = key;
            boolean estimated = result != null && result.quality() != Projector.Quality.NONE;
            // Recorded load doesn't depend on the scenario, but it arrives with the first projection.
            originalColumns = graph != 1 ? columns(data.frames(), data.frames(), from, span)
                    : result == null ? new float[0] : columns(result.load(), data.frames(), from, span);
            // Laid over the original's time axis, so the same moment is in the same place.
            estimateColumns = !estimated || scenario.equals(Scenario.NONE) ? new float[0]
                    : columns(graph == 1 ? result.estimatedLoad() : result.frames(), data.frames(), from, span);
            peak = 1;
            for (float v : originalColumns) if (v > peak) peak = v;
            for (float v : estimateColumns) if (v > peak) peak = v;
            if (graph == 1) peak = 100;
        }
        String axis = graph == 1 ? text("axis.cpu")
                : text("axis." + GRAPHS[graph], String.format(Locale.ROOT, "%.1f", peak));
        // Under the pointer, the header reads off that moment instead of naming the graph.
        int cursor = onGraph(g.mouseX(), g.mouseY()) && g.mouseY() >= y + 21 ? g.mouseX() - plotX : -1;
        if (cursor >= 0 && cursor < originalColumns.length && !Float.isNaN(originalColumns[cursor])) {
            double seconds = (from + span * cursor / plotW) / 1000;
            axis = text("cursor", String.format(Locale.ROOT, "%.1f", seconds), at(originalColumns, cursor));
            if (cursor < estimateColumns.length) axis += " " + text("cursor.est", at(estimateColumns, cursor));
            axis += busy(seconds * 1000); // names the coloured strip under the pointer
        }
        Ui.text(g, font, axis, plotX, y + 6, plotW - TABS_W - GAP, ModernPalette.LABEL);
        Ui.segmented(g, font, "whatif.graph", Arrays.stream(GRAPHS).map(name -> text("graph." + name)).toList(),
                graph, tabsX(), y + 2, TABS_W);
        int top = y + 21, plotH = h - 31;
        HudShapes.plot(g, originalColumns, peak, plotX, top, plotW, plotH, ORIGINAL);
        HudShapes.plot(g, estimateColumns, peak, plotX, top, plotW, plotH, ESTIMATE);
        if (cursor >= 0) HudShapes.roundedRect(g, plotX + cursor, top, 1, plotH, 0, ModernPalette.LABEL);
        // Where the estimate is better or worse, by more than 3%. Load has no better direction.
        if (graph != 1) {
            for (int i = 0; i < Math.min(originalColumns.length, estimateColumns.length); i++) {
                float ratio = estimateColumns[i] / originalColumns[i];
                if (!(Math.abs(ratio - 1) > 0.03f)) continue;
                boolean better = ratio > 1 == (graph == 2);
                HudShapes.roundedRect(g, plotX + i, y + h - 9, 1, 3, 0, better ? BETTER : WORSE);
            }
        }
        // What held each second back.
        double start = 0;
        for (RunContext.Second s : data.context().seconds()) {
            int left = plotX + (int) (Math.max(0, start - from) / span * plotW);
            int right = plotX + (int) (Math.min(span, s.atMs() - from) / span * plotW);
            float gap = s.gpu() - s.thread();
            int color = gap >= 0.15f ? 0xFF30D158 : gap <= -0.15f ? 0xFFBF5AF2 : 0;
            if (color != 0 && right > left) HudShapes.roundedRect(g, left, y + h - 5, right - left, 3, 0, color);
            start = s.atMs();
        }
    }

    /** Which side the recording waited on at a moment, or nothing if neither stood out. */
    private String busy(double atMs) {
        for (RunContext.Second s : data.context().seconds()) {
            if (s.atMs() < atMs) continue;
            float gap = s.gpu() - s.thread();
            return gap >= 0.15f ? " " + text("busy.gpu") : gap <= -0.15f ? " " + text("busy.cpu") : "";
        }
        return "";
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

    private String at(float[] columns, int i) {
        if (Float.isNaN(columns[i])) return "-";
        return String.format(Locale.ROOT, "%.1f", columns[i]) + (graph == 0 ? " ms" : graph == 1 ? "%" : " FPS");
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
            if (Ui.isOver(mx, my, buttonX(i), buttonsY(), buttonW(), Ui.CONTROL_H)) {
                if (enabled(i)) press(i);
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
            if (Ui.isOver(mx, my, x(), pickerY() + ROW, w(), cardH())) {
                times = !times;
                timesKey = null;
                return true;
            }
            if (Ui.isOver(mx, my, x(), pagesY(), w(), Ui.CONTROL_H)) {
                page = Controls.segmentAt(mx, x(), w(), PAGES.length);
                return true;
            }
            for (int i = 0; i < ROWS[page].length; i++) {
                if (Ui.isOver(mx, my, rowX(i), rowY(i), Ui.CONTROL_H, Ui.CONTROL_H)) {
                    change(ROWS[page][i], -1);
                    return true;
                }
                if (Ui.isOver(mx, my, rowX(i) + rowW() - Ui.CONTROL_H, rowY(i), Ui.CONTROL_H, Ui.CONTROL_H)) {
                    change(ROWS[page][i], 1);
                    return true;
                }
                if (Ui.isOver(mx, my, rowX(i), rowY(i), rowW(), Ui.CONTROL_H)) {
                    String row = ROWS[page][i];
                    if (row.equals("gpu") || row.equals("cpu")) pickPart(row);
                    else if (row.equals("measured")) pickMeasured();
                    else if (row.equals("resolution")) pickResolution();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
