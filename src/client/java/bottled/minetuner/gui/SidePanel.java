package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.Controls;
import bottled.minetuner.core.LangKeys;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.hud.HudShapes;
import bottled.minetuner.sample.StutterMonitor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The editor's side panel for the selected list. Every change applies at once. It sits on
 * the right, or on the left while the selected list is anchored to the right.
 */
final class SidePanel {

    /** Editors the panel opens rather than hosting. */
    interface Host {
        void editStats(MineTunerConfig.StatListConfig list);

        void editTemplate(MineTunerConfig.StatListConfig list);

        void editAppearance(MineTunerConfig.StatListConfig list);

        void rename(MineTunerConfig.StatListConfig list);

        String readClipboard();

        void writeClipboard(String text);
    }

    private static final int WIDTH = 176, MARGIN = 8, ROW_H = 20, GAP = 4, CONTROL_W = 84, CHIP_W = 32;
    private static final long CONFIRM_NANOS = 3_000_000_000L;

    private interface Control {
    }

    /** {@code graph} is non-null while the row also offers the "as a graph" chip. */
    private record Toggle(boolean on, Runnable flip, MineTunerConfig.StatSettings graph) implements Control {
        Toggle(boolean on, Runnable flip) {
            this(on, flip, null);
        }
    }

    private record Category(boolean open, Runnable flip) implements Control {
    }

    private record Segmented(List<String> labels, int selected, java.util.function.IntConsumer pick)
            implements Control {
    }

    private record Slider(float value, float min, float max, float step, java.util.function.Consumer<Float> set)
            implements Control {
    }

    private record Action(Runnable press) implements Control {
    }

    /** A line of text; {@code strong} is white, otherwise muted. */
    private record Info(boolean strong) implements Control {
    }

    private static final int STATS = 0, LOOK = 1, STUTTERS = 2;

    private record Row(String id, String label, Control control) {
    }

    private final Host host;
    private final Map<String, Long> flippedAt = new HashMap<>();
    private int selectedId = -1;
    private int tab = STATS;
    /** Scroll position in pixels: where the wheel put it, and what is on screen on its way there. */
    private int scrollTarget;
    private float scrollShown;
    private long scrolledAt;
    private final EnumSet<MineTunerConfig.StatCategory> closed = EnumSet.noneOf(MineTunerConfig.StatCategory.class);
    private long deleteArmedAt;
    private boolean deleteArmed;
    private String messageRow = "";
    private String message = "";
    private long messageAt;
    private String draggingSlider;
    private long shownAt = System.nanoTime();
    private boolean onRight = true;
    private int slide;
    private int screenW, screenH;

    SidePanel(Host host) {
        this.host = host;
    }

    void select(int listId) {
        if (listId == selectedId) return;
        selectedId = listId;
        resetScroll();
        deleteArmed = false;
    }

    /** The selected list, falling back to the first; null when there are none. */
    private MineTunerConfig.StatListConfig selected() {
        var lists = MineTunerConfig.getInstance().lists;
        for (MineTunerConfig.StatListConfig list : lists) {
            if (list.id == selectedId) return list;
        }
        if (lists.isEmpty()) return null;
        selectedId = lists.get(0).id;
        return lists.get(0);
    }

    // --- Geometry, shared by drawing and hit testing ---

    int x() {
        return onRight ? screenW - WIDTH - MARGIN : MARGIN;
    }

    boolean contains(int mx, int my) {
        return Ui.isOver(mx, my, x(), MARGIN, WIDTH, screenH - MARGIN * 2);
    }

    private int innerX() {
        return x() + Ui.PADDING;
    }

    private static int innerW() {
        return WIDTH - Ui.PADDING * 2;
    }

    private static int nameY() {
        return MARGIN + Ui.PADDING;
    }

    private static int actionsY() {
        return nameY() + Ui.CONTROL_H + GAP;
    }

    private static int tabsY() {
        return actionsY() + Ui.CONTROL_H + GAP;
    }

    private static int bodyY() {
        return tabsY() + Ui.CONTROL_H + GAP;
    }

    /** Rows are clipped just inside the card's bottom edge. */
    private int bodyH() {
        return Math.max(ROW_H, screenH - MARGIN - GAP - bodyY());
    }

    private void resetScroll() {
        scrollTarget = 0;
        scrollShown = 0f;
    }

    private void animateScroll(int rowCount) {
        int max = Math.max(0, rowCount * ROW_H - bodyH());
        scrollTarget = Math.max(0, Math.min(scrollTarget, max));
        long now = System.nanoTime();
        float seconds = Math.min(0.1f, (now - scrolledAt) / 1_000_000_000f);
        scrolledAt = now;
        // Same easing as the stat order panel.
        float blend = MineTunerConfig.getInstance().reduceMotion ? 1f : 1f - (float) Math.exp(-16f * seconds);
        scrollShown += (scrollTarget - scrollShown) * blend;
        if (Math.abs(scrollTarget - scrollShown) < 0.5f) scrollShown = scrollTarget;
        scrollShown = Math.max(0f, Math.min(scrollShown, max));
    }

    private int controlX() {
        return innerX() + innerW() - CONTROL_W;
    }

    private static int actionX(int innerX, int i) {
        return innerX + i * (innerW() + GAP) / 3;
    }

    private static int actionW() {
        return (innerW() + GAP) / 3 - GAP;
    }

    // --- Rows ---

    private List<Row> rows(MineTunerConfig.StatListConfig list) {
        return switch (tab) {
            case LOOK -> lookRows(list);
            case STUTTERS -> stutterRows();
            default -> statRows(list);
        };
    }

    private static List<Row> stutterRows() {
        MineTunerConfig config = MineTunerConfig.getInstance();
        List<Row> rows = new ArrayList<>();
        rows.add(new Row("detect", I18n.get("gui.minetuner.stutter.detect"),
                new Toggle(config.stutterDetector, () -> config.stutterDetector = !config.stutterDetector)));
        rows.add(info("note", I18n.get("gui.minetuner.stutter.note"), false));
        long now = System.nanoTime();
        int i = 0;
        for (StutterMonitor.Stutter s : StutterMonitor.recent()) {
            rows.add(info("hitch" + i, I18n.get("gui.minetuner.stutter.title",
                    Math.round(s.frameMs()), Math.max(0, (now - s.nanos()) / 1_000_000_000L)), true));
            rows.add(info("with" + i++, coincidences(s), false));
        }
        if (i == 0) rows.add(info("none", I18n.get("gui.minetuner.stutter.none"), false));
        return rows;
    }

    private static String coincidences(StutterMonitor.Stutter s) {
        List<String> seen = new ArrayList<>();
        if (s.pauses() > 0) seen.add(I18n.get("gui.minetuner.stutter.pause", s.pauseMs()));
        if (s.cycles() > 0) seen.add(I18n.get("gui.minetuner.stutter.cycle"));
        if (s.chunks() > 0) seen.add(I18n.get("gui.minetuner.stutter.chunks", s.chunks()));
        return seen.isEmpty() ? I18n.get("gui.minetuner.stutter.nothing") : String.join(", ", seen);
    }

    private static Row info(String id, String text, boolean strong) {
        return new Row(id, text, new Info(strong));
    }

    private List<Row> statRows(MineTunerConfig.StatListConfig list) {
        List<Row> rows = new ArrayList<>();
        if (list.useTemplate) {
            rows.add(new Row("template", I18n.get("gui.minetuner.menu.edit_template"),
                    new Action(() -> host.editTemplate(list))));
            return rows;
        }
        rows.add(new Row("order", I18n.get("gui.minetuner.panel.stat_details"),
                new Action(() -> host.editStats(list))));
        for (MineTunerConfig.StatCategory category : MineTunerConfig.StatCategory.values()) {
            boolean open = !closed.contains(category);
            rows.add(new Row("category." + category, I18n.get(LangKeys.category(category)),
                    new Category(open, () -> {
                        if (!closed.remove(category)) closed.add(category);
                    })));
            if (open) addStats(rows, list, category);
        }
        return rows;
    }

    private static void addStats(List<Row> rows, MineTunerConfig.StatListConfig list,
                                 MineTunerConfig.StatCategory category) {
        for (String name : list.statOrder) {
            MineTunerConfig.Stat stat = MineTunerConfig.Stat.byName(name);
            if (stat == null || MineTunerConfig.categoryOf(stat) != category) continue;
            boolean on = list.isEnabled(stat);
            var graph = on && MineTunerConfig.GRAPHABLE_STATS.contains(stat) ? list.getStatSettings(stat) : null;
            rows.add(new Row(name, I18n.get(LangKeys.stat(stat)),
                    new Toggle(on, () -> list.setEnabled(stat, !on), graph)));
        }
    }

    private List<Row> lookRows(MineTunerConfig.StatListConfig list) {
        MineTunerConfig config = MineTunerConfig.getInstance();
        boolean modern = list.style == MineTunerConfig.ListStyle.MODERN;
        List<Row> rows = new ArrayList<>();
        rows.add(new Row("style", I18n.get("gui.minetuner.panel.style"), new Segmented(
                List.of(I18n.get("gui.minetuner.panel.modern"), I18n.get("gui.minetuner.panel.legacy")),
                modern ? 0 : 1,
                i -> list.style = i == 0 ? MineTunerConfig.ListStyle.MODERN : MineTunerConfig.ListStyle.LEGACY)));
        rows.add(new Row("background", I18n.get("gui.minetuner.panel.background"),
                new Toggle(list.showBackground, () -> list.showBackground = !list.showBackground)));
        rows.add(new Row("shadow", I18n.get("gui.minetuner.menu.shadow"),
                new Toggle(list.textShadow, () -> list.textShadow = !list.textShadow)));
        rows.add(new Row("textScale", I18n.get("gui.minetuner.panel.text_size"), new Slider(
                list.textScale, config.textScaleMin, config.textScaleMax, 0.05f, v -> list.textScale = v)));
        if (modern) {
            rows.add(new Row("hudScale", I18n.get("gui.minetuner.panel.hud_size"),
                    new Slider(config.hudScale, 0.75f, 2f, 0.25f, v -> config.hudScale = v)));
        }
        addGraphWindow(rows, list);
        rows.add(new Row("font", I18n.get("gui.minetuner.panel.vanilla_font"),
                new Toggle(config.vanillaFont, () -> config.vanillaFont = !config.vanillaFont)));
        rows.add(new Row("motion", I18n.get("gui.minetuner.panel.reduce_motion"),
                new Toggle(config.reduceMotion, () -> config.reduceMotion = !config.reduceMotion)));
        rows.add(new Row("share", shareLabel("share_one"),
                new Action(() -> copy(config.shareCode(List.of(list)), "share_one"))));
        rows.add(new Row("shareAll", shareLabel("share_all"),
                new Action(() -> copy(config.shareCode(config.lists), "share_all"))));
        rows.add(new Row("paste", shareLabel("paste"), new Action(this::paste)));
        rows.add(new Row("advanced", I18n.get("gui.minetuner.panel.advanced"),
                new Action(() -> host.editAppearance(list))));
        return rows;
    }

    /** The button's name, or for a moment what pressing it did. */
    private String shareLabel(String id) {
        boolean recent = System.nanoTime() - messageAt < CONFIRM_NANOS;
        return recent && id.equals(messageRow) ? message : I18n.get("gui.minetuner.share." + id);
    }

    private void say(String row, String text) {
        messageRow = row;
        message = text;
        messageAt = System.nanoTime();
    }

    private void copy(String code, String row) {
        host.writeClipboard(code);
        say(row, I18n.get("gui.minetuner.share.copied"));
    }

    private void paste() {
        MineTunerConfig config = MineTunerConfig.getInstance();
        try {
            int added = config.importLists(host.readClipboard());
            config.save();
            select(config.lists.get(config.lists.size() - added).id);
        } catch (IllegalArgumentException e) {
            say("paste", I18n.get("gui.minetuner.share.invalid"));
        }
    }

    /** One window for all of the list's graphs; hidden while it has none. */
    private static void addGraphWindow(List<Row> rows, MineTunerConfig.StatListConfig list) {
        List<MineTunerConfig.GraphStyle> graphs = new ArrayList<>();
        for (MineTunerConfig.Stat stat : list.getVisibleStats()) {
            var settings = list.getStatSettings(stat);
            if (settings.renderAsGraph) graphs.add(settings.graphStyle);
        }
        if (graphs.isEmpty()) return;
        rows.add(new Row("window", I18n.get("gui.minetuner.panel.window"), new Segmented(
                List.of("10s", "30s", "60s"), graphs.get(0).window.ordinal(),
                i -> graphs.forEach(style -> style.window = MineTunerConfig.GraphWindow.values()[i]))));
    }

    // --- Drawing ---

    void render(GuiGraphicsExtractor g, Font font, int mx, int my, int width, int height) {
        screenW = width;
        screenH = height;
        MineTunerConfig.StatListConfig list = selected();
        boolean right = list == null
                || (list.anchorCorner != MineTunerConfig.Corner.TOP_RIGHT
                && list.anchorCorner != MineTunerConfig.Corner.BOTTOM_RIGHT);
        if (right != onRight) {
            onRight = right;
            shownAt = System.nanoTime();
        }

        var pose = g.pose();
        pose.pushMatrix();
        slide = Math.round((onRight ? 24f : -24f) * (1f - Ui.motion(shownAt)));
        pose.translate(slide, 0f);
        Ui.card(g, x(), MARGIN, WIDTH, screenH - MARGIN * 2);
        if (list == null) {
            Ui.button(g, font, I18n.get("gui.minetuner.panel.new"), innerX(), nameY(), innerW(), Ui.CONTROL_H,
                    Ui.isOver(mx, my, innerX(), nameY(), innerW(), Ui.CONTROL_H));
        } else {
            renderHeader(g, font, mx, my, list);
            renderBody(g, font, mx, my, list);
        }
        pose.popMatrix();
    }

    private void renderHeader(GuiGraphicsExtractor g, Font font, int mx, int my,
                              MineTunerConfig.StatListConfig list) {
        int x = innerX();
        Ui.button(g, font, "<", x, nameY(), Ui.CONTROL_H, Ui.CONTROL_H,
                Ui.isOver(mx, my, x, nameY(), Ui.CONTROL_H, Ui.CONTROL_H));
        int nextX = x + innerW() - Ui.CONTROL_H;
        Ui.button(g, font, ">", nextX, nameY(), Ui.CONTROL_H, Ui.CONTROL_H,
                Ui.isOver(mx, my, nextX, nameY(), Ui.CONTROL_H, Ui.CONTROL_H));
        Ui.centered(g, font, list.displayName(), x + innerW() / 2, nameY() + 4,
                innerW() - Ui.CONTROL_H * 2 - GAP * 2, ModernPalette.VALUE);

        if (deleteArmed && System.nanoTime() - deleteArmedAt > CONFIRM_NANOS) deleteArmed = false;
        String[] actions = {"new", "copy", deleteArmed ? "confirm" : "delete"};
        for (int i = 0; i < actions.length; i++) {
            int ax = actionX(x, i);
            Ui.button(g, font, I18n.get("gui.minetuner.panel." + actions[i]), ax, actionsY(), actionW(),
                    Ui.CONTROL_H, Ui.isOver(mx, my, ax, actionsY(), actionW(), Ui.CONTROL_H));
        }
        Ui.segmented(g, font, List.of(I18n.get("gui.minetuner.panel.stats"), I18n.get("gui.minetuner.panel.look"),
                I18n.get("gui.minetuner.panel.stutters")), tab, x, tabsY(), innerW());
    }

    private void renderBody(GuiGraphicsExtractor g, Font font, int mx, int my,
                            MineTunerConfig.StatListConfig list) {
        List<Row> rows = rows(list);
        animateScroll(rows.size());
        int offset = Math.round(scrollShown);
        int top = bodyY();
        int h = bodyH();
        // Nothing hovers outside the clipped area.
        int hoverY = my >= top && my < top + h ? my : -1;

        // While sliding in, part of the panel is off screen; the clip area must not be.
        int[] across = Controls.onScreen(x() + slide, WIDTH, screenW);
        int[] down = Controls.onScreen(top, h, screenH);
        // The text scissor is moved by the pose, so it's given without the slide offset.
        g.enableScissor(across[0] - slide, down[0], across[0] - slide + across[1], down[0] + down[1]);
        // Shapes don't see that scissor, so they're told separately, in screen position.
        HudShapes.clip(across[0], down[0], across[1], down[1]);
        for (int i = offset / ROW_H; i < rows.size() && i * ROW_H - offset < h; i++) {
            renderRow(g, font, mx, hoverY, rows.get(i), top + i * ROW_H - offset);
        }
        HudShapes.unclip();
        g.disableScissor();

        int contentH = rows.size() * ROW_H;
        if (contentH > h) {
            int barH = Math.max(8, h * h / contentH);
            int barY = top + (h - barH) * offset / (contentH - h);
            g.fill(x() + WIDTH - 4, barY, x() + WIDTH - 2, barY + barH, 0x60FFFFFF);
        }
    }

    private void renderRow(GuiGraphicsExtractor g, Font font, int mx, int my, Row row, int y) {
        int x = innerX();
        if (row.control() instanceof Action) {
            Ui.button(g, font, row.label(), x, y, innerW(), Ui.CONTROL_H,
                    Ui.isOver(mx, my, x, y, innerW(), Ui.CONTROL_H));
        } else if (row.control() instanceof Category category) {
            Ui.header(g, font, row.label(), category.open(), x, y, innerW(),
                    Ui.isOver(mx, my, x, y, innerW(), Ui.CONTROL_H));
        } else if (row.control() instanceof Info info) {
            Ui.text(g, font, row.label(), x, y + 4, innerW(),
                    info.strong() ? ModernPalette.VALUE : ModernPalette.LABEL);
        } else if (row.control() instanceof Toggle toggle) {
            boolean chip = toggle.graph() != null;
            Ui.text(g, font, row.label(), x, y + 4,
                    innerW() - Ui.TOGGLE_W - GAP - (chip ? CHIP_W + GAP : 0), ModernPalette.LABEL);
            if (chip) {
                Ui.surface(g, chipX(), y, CHIP_W, Ui.CONTROL_H, toggle.graph().renderAsGraph,
                        Ui.isOver(mx, my, chipX(), y, CHIP_W, Ui.CONTROL_H));
                Ui.centered(g, font, I18n.get("gui.minetuner.panel.graph"), chipX() + CHIP_W / 2, y + 4,
                        CHIP_W - 2, ModernPalette.VALUE);
            }
            Long flipped = flippedAt.get(row.id());
            Ui.toggle(g, x + innerW() - Ui.TOGGLE_W, y + 2, toggle.on(),
                    flipped == null ? 1f : Ui.motion(flipped));
        } else {
            Ui.text(g, font, row.label(), x, y + 4, innerW() - CONTROL_W - GAP, ModernPalette.LABEL);
            if (row.control() instanceof Segmented s) {
                Ui.segmented(g, font, s.labels(), s.selected(), controlX(), y, CONTROL_W);
            } else if (row.control() instanceof Slider s) {
                Ui.slider(g, controlX() + 4, y, CONTROL_W - 8,
                        (s.value() - s.min()) / Math.max(0.0001f, s.max() - s.min()));
            }
        }
    }

    private int chipX() {
        return innerX() + innerW() - Ui.TOGGLE_W - GAP - CHIP_W;
    }

    // --- Input ---

    /** True if the click landed on the panel. */
    boolean click(int mx, int my) {
        if (!contains(mx, my)) return false;
        MineTunerConfig config = MineTunerConfig.getInstance();
        MineTunerConfig.StatListConfig list = selected();
        if (list == null) {
            if (Ui.isOver(mx, my, innerX(), nameY(), innerW(), Ui.CONTROL_H)) create(config);
            return true;
        }
        if (my >= nameY() && my < nameY() + Ui.CONTROL_H) {
            if (mx >= innerX() && mx < innerX() + Ui.CONTROL_H) cycle(-1);
            else if (mx >= innerX() + innerW() - Ui.CONTROL_H && mx < innerX() + innerW()) cycle(1);
            else if (mx >= innerX() && mx < innerX() + innerW()) host.rename(list);
        } else if (my >= actionsY() && my < actionsY() + Ui.CONTROL_H) {
            clickAction(mx, config, list);
        } else if (my >= tabsY() && my < tabsY() + Ui.CONTROL_H) {
            tab = Controls.segmentAt(mx, innerX(), innerW(), 3);
            resetScroll();
        } else {
            clickRow(mx, my, list);
        }
        return true;
    }

    private void clickAction(int mx, MineTunerConfig config, MineTunerConfig.StatListConfig list) {
        if (Ui.isOver(mx, 0, actionX(innerX(), 0), 0, actionW(), 1)) {
            create(config);
        } else if (Ui.isOver(mx, 0, actionX(innerX(), 1), 0, actionW(), 1)) {
            select(config.duplicateList(list.id).id);
            config.save();
        } else if (Ui.isOver(mx, 0, actionX(innerX(), 2), 0, actionW(), 1)) {
            if (!deleteArmed) {
                deleteArmed = true;
                deleteArmedAt = System.nanoTime();
                return;
            }
            config.removeList(list.id);
            config.save();
            deleteArmed = false;
        }
    }

    private void create(MineTunerConfig config) {
        select(config.createList().id);
        config.save();
    }

    private void cycle(int step) {
        var lists = MineTunerConfig.getInstance().lists;
        for (int i = 0; i < lists.size(); i++) {
            if (lists.get(i).id == selectedId) {
                select(lists.get(Math.floorMod(i + step, lists.size())).id);
                return;
            }
        }
    }

    private void clickRow(int mx, int my, MineTunerConfig.StatListConfig list) {
        List<Row> rows = rows(list);
        if (my < bodyY() || my >= bodyY() + bodyH() || mx < innerX() || mx >= innerX() + innerW()) return;
        int index = (my - bodyY() + Math.round(scrollShown)) / ROW_H;
        if (index >= rows.size()) return;
        Row row = rows.get(index);
        if (row.control() instanceof Action action) {
            action.press().run();
            return;
        }
        if (row.control() instanceof Category category) {
            category.flip().run(); // only changes the view: nothing to save
            return;
        }
        if (row.control() instanceof Toggle toggle) {
            if (toggle.graph() != null && mx >= chipX() && mx < chipX() + CHIP_W) {
                toggle.graph().renderAsGraph = !toggle.graph().renderAsGraph;
            } else {
                toggle.flip().run();
                flippedAt.put(row.id(), System.nanoTime());
            }
        } else if (row.control() instanceof Segmented s && mx >= controlX()) {
            s.pick().accept(Controls.segmentAt(mx, controlX(), CONTROL_W, s.labels().size()));
        } else if (row.control() instanceof Slider s && mx >= controlX()) {
            draggingSlider = row.id();
            slide(s, mx);
        } else {
            return;
        }
        MineTunerConfig.getInstance().requestSave();
    }

    private void slide(Slider s, int mx) {
        s.set().accept(Controls.sliderValue(mx, controlX() + 4, CONTROL_W - 8, s.min(), s.max(), s.step()));
    }

    /** True while a slider is being dragged. */
    boolean drag(int mx) {
        MineTunerConfig.StatListConfig list = selected();
        if (draggingSlider == null || list == null) return false;
        for (Row row : rows(list)) {
            if (row.id().equals(draggingSlider) && row.control() instanceof Slider s) {
                slide(s, mx);
                MineTunerConfig.getInstance().requestSave();
            }
        }
        return true;
    }

    boolean release() {
        boolean was = draggingSlider != null;
        draggingSlider = null;
        return was;
    }

    boolean scroll(double mx, double my, double amount) {
        if (!contains((int) mx, (int) my)) return false;
        scrollTarget = Math.max(0, scrollTarget - (int) Math.round(amount * ROW_H * 2));
        return true;
    }
}
