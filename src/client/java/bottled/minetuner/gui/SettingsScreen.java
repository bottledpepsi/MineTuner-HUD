package bottled.minetuner.gui;

import bottled.minetuner.hud.HardwareAlerts;
import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.EditBuffer;
import bottled.minetuner.core.Keys;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.SensorSettings;
import bottled.minetuner.hud.HudShapes;
import bottled.minetuner.sample.GpuSensors;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Settings for the whole mod. Every change applies at once. */
public class SettingsScreen extends Screen implements TextKeys.Clipboard {

    private static final int MARGIN = 8, PADDING = Ui.PADDING, MAX_W = 260, ROW_H = 20, GAP = 4;
    private static final int CONTROL_W = 96, DONE_W = 80, TITLE_H = 16, URL_MAX = 200, GPU_NAME_MAX = 100;

    private final Screen parent;
    private final long openedAt = System.nanoTime();
    private int scroll;
    /** The text field being edited, if any. */
    private String editId;
    private EditBuffer edit;
    private Consumer<String> commit;
    /** Why the last typed value was turned down. */
    private String error = "";

    /** {@code parent} is where Done and Escape go; null closes the menu. */
    public SettingsScreen(Screen parent) {
        super(Component.translatable("gui.minetuner.settings.title"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        finishEditing();
        MineTunerConfig.getInstance().flushSave();
        Minecraft.getInstance().gui.setScreen(parent);
    }

    private static String text(String key) {
        return I18n.get("gui.minetuner." + key);
    }

    private List<Row> rows() {
        MineTunerConfig config = MineTunerConfig.getInstance();
        List<Row> rows = new ArrayList<>();
        rows.add(toggle("lists", "bar.show_lists", config.overlayEnabled,
                () -> config.overlayEnabled = !config.overlayEnabled));
        rows.add(toggle("font", "panel.vanilla_font", config.vanillaFont,
                () -> config.vanillaFont = !config.vanillaFont));
        rows.add(toggle("motion", "panel.reduce_motion", config.reduceMotion,
                () -> config.reduceMotion = !config.reduceMotion));
        rows.add(toggle("stutters", "stutter.detect", config.stutterDetector,
                () -> config.stutterDetector = !config.stutterDetector));
        rows.add(new Row("theme", text("settings.default_theme"), new Row.Segmented(
                List.of(config.resolveDefaultTheme().name), 0, i -> nextDefaultTheme(config))));
        rows.add(new Row("clock", text("stats.clock_style"), new Row.Segmented(
                List.of(text("stats.clock_24"), text("stats.clock_12")), config.twelveHourClock ? 1 : 0,
                i -> config.twelveHourClock = i == 1)));
        var time = java.time.LocalTime.now();
        rows.add(Row.info("clockNow", I18n.get("gui.minetuner.stats.clock_now",
                bottled.minetuner.core.TimeText.clock(time.getHour(), time.getMinute(), config.twelveHourClock)), false));
        addSensors(rows, config);
        addAlerts(rows, config);
        return rows;
    }

    private void addSensors(List<Row> rows, MineTunerConfig config) {
        rows.add(Row.info("sensors", text("settings.sensors"), true));
        rows.add(new Row("gpuSource", text("settings.gpu_source"), new Row.Segmented(
                List.of(text("settings.gpu_source." + config.gpuSource.name().toLowerCase(Locale.ROOT))), 0,
                i -> {
                    var all = MineTunerConfig.GpuSource.values();
                    config.gpuSource = all[(config.gpuSource.ordinal() + 1) % all.length];
                    applySensors();
                })));
        if (config.usesOshi()) {
            rows.add(Row.info("gpuNameLabel", text("settings.gpu_name"), false));
            rows.add(new Row("gpuName", "", field(config.gpuName, GPU_NAME_MAX, typed -> {
                config.gpuName = typed.trim();
                applySensors();
            })));
        }
        if (config.gpuSource == MineTunerConfig.GpuSource.AUTO) {
            rows.add(toggle("sensorsOn", "settings.sensors_enabled", config.hardwareSensorsEnabled, () -> {
                config.hardwareSensorsEnabled = !config.hardwareSensorsEnabled;
                applySensors();
            }));
        }
        if (config.usesLhm()) {
            rows.add(Row.info("urlLabel", text("settings.sensor_url"), false));
            rows.add(new Row("url", "", field(config.hardwareSensorBaseUrl, URL_MAX, typed -> {
                if (!SensorSettings.isHttpUrl(typed)) {
                    error = text("settings.invalid_url");
                    return;
                }
                config.hardwareSensorBaseUrl = typed.trim();
                applySensors();
            })));
        }
        if (config.usesOshi() || config.usesLhm()) {
            rows.add(millis("poll", "settings.sensor_poll", config.hardwareSensorPollIntervalMs, 100, 60_000,
                    v -> config.hardwareSensorPollIntervalMs = v));
        }
        if (config.usesLhm()) {
            rows.add(millis("timeout", "settings.sensor_timeout", config.hardwareSensorRequestTimeoutMs, 50, 10_000,
                    v -> config.hardwareSensorRequestTimeoutMs = v));
        }
        if (!error.isEmpty()) rows.add(Row.info("error", error, false));
    }

    private void addAlerts(List<Row> rows, MineTunerConfig config) {
        rows.add(Row.info("alerts", text("settings.alerts"), true));
        rows.add(toggle("alertGpuTemp", "settings.alert_gpu_temp", config.alertGpuTemp,
                () -> config.alertGpuTemp = !config.alertGpuTemp));
        if (config.alertGpuTemp) {
            rows.add(limit("alertGpuTempC", "settings.alert_at_temp", config.alertGpuTempC,
                    MineTunerConfig.ALERT_TEMP_MIN, MineTunerConfig.ALERT_TEMP_MAX, v -> config.alertGpuTempC = v));
            now(rows, "nowTemp", "settings.alert_now_temp", HardwareAlerts.gpuTemp());
            sensorNote(rows, config, "warnTemp", MineTunerDataHolder.gpuTempC < 0, "settings.no_temp");
        }
        rows.add(toggle("alertHeap", "settings.alert_heap", config.alertHeap,
                () -> config.alertHeap = !config.alertHeap));
        if (config.alertHeap) {
            rows.add(limit("alertHeapPercent", "settings.alert_at_percent", config.alertHeapPercent,
                    MineTunerConfig.ALERT_PERCENT_MIN, MineTunerConfig.ALERT_PERCENT_MAX,
                    v -> config.alertHeapPercent = v));
            now(rows, "nowHeap", "settings.alert_now_percent", HardwareAlerts.heapPercent());
        }
        rows.add(toggle("alertVram", "settings.alert_vram", config.alertVram,
                () -> config.alertVram = !config.alertVram));
        if (config.alertVram) {
            rows.add(limit("alertVramPercent", "settings.alert_at_percent", config.alertVramPercent,
                    MineTunerConfig.ALERT_PERCENT_MIN, MineTunerConfig.ALERT_PERCENT_MAX,
                    v -> config.alertVramPercent = v));
            now(rows, "nowVram", "settings.alert_now_percent", HardwareAlerts.vramPercent());
            sensorNote(rows, config, "warnVram",
                    MineTunerDataHolder.vramUsedMb < 0 || MineTunerDataHolder.vramMaxMb <= 0, "settings.no_vram");
        }
        rows.add(toggle("alertSound", "settings.alert_sound", config.alertSound,
                () -> {
                    config.alertSound = !config.alertSound;
                    if (config.alertSound) HardwareAlerts.playSound(); // so you know what to listen for
                }));
    }

    /** The reading a limit is about, to set it by. Only shown in a world, and when there is one. */
    private static void now(List<Row> rows, String id, String key, double value) {
        if (Double.isNaN(value) || Minecraft.getInstance().level == null) return;
        rows.add(Row.info(id, I18n.get("gui.minetuner." + key, Math.round(value)), false));
    }

    /** Says why an alert that is on can't work. Readings only exist in a world. */
    private static void sensorNote(List<Row> rows, MineTunerConfig config, String id, boolean missing, String key) {
        if (config.gpuSource == MineTunerConfig.GpuSource.OFF) {
            rows.add(Row.info(id, text("settings.needs_source"), false));
        } else if (missing && Minecraft.getInstance().level != null) {
            rows.add(Row.info(id, text(key), false));
        }
    }

    private Row limit(String id, String key, int value, int min, int max, IntConsumer set) {
        return new Row(id, text(key), field(Integer.toString(value), 3, typed -> {
            var parsed = SensorSettings.millis(typed, min, max); // a whole number in range
            if (parsed.isEmpty()) {
                error = I18n.get("gui.minetuner.settings.out_of_range", min, max);
                return;
            }
            set.accept(parsed.getAsInt());
            MineTunerConfig.getInstance().requestSave();
        }));
    }

    private Row millis(String id, String key, int value, int min, int max, IntConsumer set) {
        return new Row(id, text(key), field(Integer.toString(value), 6, typed -> {
            var parsed = SensorSettings.millis(typed, min, max);
            if (parsed.isEmpty()) {
                error = I18n.get("gui.minetuner.settings.out_of_range", min, max);
                return;
            }
            set.accept(parsed.getAsInt());
            applySensors();
        }));
    }

    private static Row.Field field(String value, int max, Consumer<String> save) {
        return new Row.Field(value, "", max, save, null, false);
    }

    /** Saves and lets the pollers start, stop or reconnect. */
    private static void applySensors() {
        MineTunerConfig.getInstance().save();
        GpuSensors.reconcile();
    }

    private void finishEditing() {
        if (editId == null) return;
        editId = null;
        error = "";
        commit.accept(edit.toString());
    }

    private static Row toggle(String id, String key, boolean on, Runnable flip) {
        return new Row(id, text(key), new Row.Toggle(on, flip));
    }

    private static void nextDefaultTheme(MineTunerConfig config) {
        List<String> names = new ArrayList<>(config.themes.keySet());
        config.defaultThemeName = names.get((names.indexOf(config.defaultThemeName) + 1) % names.size());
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

    private int bodyH(int rows) {
        int room = height - MARGIN * 2 - PADDING * 2 - TITLE_H - Ui.CONTROL_H - GAP * 2;
        return Math.min(rows * ROW_H, room);
    }

    private int cardH(int rows) {
        return PADDING * 2 + TITLE_H + bodyH(rows) + GAP * 2 + Ui.CONTROL_H;
    }

    private int cardY(int rows) {
        return (height - cardH(rows)) / 2;
    }

    private int bodyY(int rows) {
        return cardY(rows) + PADDING + TITLE_H;
    }

    private int doneX() {
        return (width - DONE_W) / 2;
    }

    private int doneY(int rows) {
        return bodyY(rows) + bodyH(rows) + GAP * 2;
    }

    // --- Drawing ---

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        List<Row> rows = rows();
        int count = rows.size();
        float in = Ui.motion(openedAt);
        g.fill(0, 0, width, height, Math.round(0x80 * in) << 24);

        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(0f, Math.round((1f - in) * 12f));
        HudShapes.opacity(in);
        Ui.card(g, innerX() - PADDING, cardY(count), cardW(), cardH(count));
        Ui.text(g, font, text("settings.title"), innerX(), cardY(count) + PADDING, innerW(), ModernPalette.VALUE);

        int top = bodyY(count), h = bodyH(count);
        scroll = Math.max(0, Math.min(scroll, count * ROW_H - h));
        g.enableScissor(innerX(), top, innerX() + innerW(), top + h);
        HudShapes.clip(innerX(), top, innerW(), h);
        for (int i = 0; i < count; i++) {
            drawRow(g, mx, my >= top && my < top + h ? my : -1, rows.get(i), top + i * ROW_H - scroll);
        }
        HudShapes.unclip();
        g.disableScissor();

        Ui.button(g, font, text("preset.done"), doneX(), doneY(count), DONE_W, Ui.CONTROL_H,
                Ui.isOver(mx, my, doneX(), doneY(count), DONE_W, Ui.CONTROL_H));
        HudShapes.opacity(1f);
        pose.popMatrix();
        super.extractRenderState(g);
    }

    private int controlX() {
        return innerX() + innerW() - CONTROL_W;
    }

    private void drawRow(GuiGraphicsExtractor g, int mx, int my, Row row, int y) {
        int x = innerX();
        if (row.control() instanceof Row.Toggle toggle) {
            Ui.text(g, font, row.label(), x, y + 4, innerW() - Ui.TOGGLE_W - GAP, ModernPalette.LABEL);
            Ui.toggle(g, x + innerW() - Ui.TOGGLE_W, y + 2, toggle.on(), 1f);
        } else if (row.control() instanceof Row.Segmented choice) {
            // One choice at a time: a button that steps through them.
            Ui.text(g, font, row.label(), x, y + 4, innerW() - CONTROL_W - GAP, ModernPalette.LABEL);
            Ui.button(g, font, choice.labels().get(0), controlX(), y, CONTROL_W, Ui.CONTROL_H,
                    Ui.isOver(mx, my, controlX(), y, CONTROL_W, Ui.CONTROL_H));
        } else if (row.control() instanceof Row.Field field) {
            drawField(g, mx, my, row, field, y);
        } else if (row.control() instanceof Row.Info info) {
            int color = row.id().equals("error") ? ModernPalette.BAD
                    : row.id().startsWith("warn") ? ModernPalette.WARN
                    : info.strong() ? ModernPalette.VALUE : ModernPalette.LABEL;
            Ui.text(g, font, row.label(), x, y + 4, innerW(), color);
        }
    }

    /** A field without a label takes the whole row. */
    private void drawField(GuiGraphicsExtractor g, int mx, int my, Row row, Row.Field field, int y) {
        boolean wide = row.label().isEmpty();
        int left = wide ? innerX() : controlX();
        int w = wide ? innerW() : CONTROL_W;
        if (!wide) Ui.text(g, font, row.label(), innerX(), y + 4, innerW() - CONTROL_W - GAP, ModernPalette.LABEL);
        if (row.id().equals(editId)) {
            Ui.field(g, font, edit, true, "", left, y, w);
        } else {
            Ui.surface(g, left, y, w, Ui.CONTROL_H, false, Ui.isOver(mx, my, left, y, w, Ui.CONTROL_H));
            Ui.text(g, font, field.value(), left + 4, y + 4, w - 8, ModernPalette.VALUE);
        }
    }

    // --- Input ---

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int mx = (int) event.x();
            int my = (int) event.y();
            // Saved first: it may add or remove the error row, moving what's underneath.
            finishEditing();
            List<Row> rows = rows();
            int count = rows.size();
            if (Ui.isOver(mx, my, doneX(), doneY(count), DONE_W, Ui.CONTROL_H)) {
                onClose();
                return true;
            }
            if (Ui.isOver(mx, my, innerX(), bodyY(count), innerW(), bodyH(count))) {
                int index = (my - bodyY(count) + scroll) / ROW_H;
                if (index < count) clickRow(mx, rows.get(index));
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void clickRow(int mx, Row row) {
        if (row.control() instanceof Row.Field field) {
            if (!row.label().isEmpty() && mx < controlX()) return;
            editId = row.id();
            edit = new EditBuffer(field.maxLength(), field.value());
            edit.selectAll();
            commit = field.save();
            return;
        }
        if (row.control() instanceof Row.Toggle toggle) toggle.flip().run();
        else if (row.control() instanceof Row.Segmented choice && mx >= controlX()) choice.pick().accept(0);
        else return;
        MineTunerConfig.getInstance().requestSave();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (editId == null) return super.keyPressed(event);
        if (event.key() == Keys.ESCAPE) editId = null;
        else if (Keys.isEnter(event.key())) finishEditing();
        else TextKeys.handle(edit, event, this);
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (editId == null) return super.charTyped(event);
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

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll -= (int) Math.round(verticalAmount * ROW_H);
        return true;
    }
}
