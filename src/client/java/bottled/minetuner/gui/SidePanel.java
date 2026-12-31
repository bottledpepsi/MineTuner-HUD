package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.Controls;
import bottled.minetuner.core.EditBuffer;
import bottled.minetuner.core.Keys;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.hud.HudShapes;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The editor's side panel for the selected list. Every change applies at once. It sits on
 * the right, or on the left while the selected list is anchored to the right.
 */
final class SidePanel {

    private static final int WIDTH = 176, MARGIN = 8, ROW_H = 20, GAP = 4, CONTROL_W = 84, CHIP_W = 32;
    private static final long CONFIRM_NANOS = 3_000_000_000L;
    private static final int STEPPER_W = 60, NUMBER_MAX = 10;

    private static final int SAMPLE_W = 24;
    private static final int VALUE_W = 34, GRIP_W = 12, AUTO_SCROLL_EDGE = 16, AUTO_SCROLL_PER_SECOND = 200;

    private static final int STATS = 0, LOOK = 1, SMART = 2;

    private final TextKeys.Clipboard host;
    private final Map<String, Long> flippedAt = new HashMap<>();
    private int selectedId = -1;
    /** The list on screen: the selected one, or the last one while the panel fades out. */
    private MineTunerConfig.StatListConfig shown;
    private boolean open;
    /** The entrance or exit under way: 0 is gone, 1 is in place. */
    private float from;
    private long movedAt;
    private int bottom;
    private int tab = STATS;
    private long tabbedAt;
    /** Scroll position in pixels: where the wheel put it, and what is on screen on its way there. */
    private int scrollTarget;
    private float scrollShown;
    private long scrolledAt;
    private final StatList stats = new StatList();
    private final LookRows look = new LookRows();
    private final TemplateRows templates = new TemplateRows();
    private final EditBuffer search = new EditBuffer(24);
    private boolean searching;
    /** The text being edited in place, if any: which one, what's typed and where it goes. */
    private String editId;
    private EditBuffer edit;
    private Consumer<String> commit;
    private static final String NAME = "name";
    private static final int NAME_MAX = 32;
    /** Where each row is drawn while a stat is dragged, in pixels from the top of the list. */
    private final Map<String, Float> shownY = new HashMap<>();
    private int dragY, dragGrab;
    /** A press on the handle alone must not move anything. */
    private boolean dragMoved;
    private long deleteArmedAt;
    private boolean deleteArmed;
    private String messageRow = "";
    private String message = "";
    private long messageAt;
    private String draggingSlider;
    private boolean onRight = true;
    private int slide;
    private int screenW, screenH;

    SidePanel(TextKeys.Clipboard host) {
        this.host = host;
    }

    int selectedId() {
        return selectedId;
    }

    /** Selects a list, or nothing with -1. */
    void select(int listId) {
        if (listId == selectedId) return;
        finishEditing();
        selectedId = listId;
        var found = find(listId);
        searching = false;
        if (found == null) return; // whatever is on screen stays while it leaves
        shown = found;
        flippedAt.remove("list.visible");
        look.reset();
        templates.reset();
        closeStats();
        resetScroll();
        deleteArmed = false;
    }

    private static MineTunerConfig.StatListConfig find(int id) {
        for (MineTunerConfig.StatListConfig list : MineTunerConfig.getInstance().lists) {
            if (list.id == id) return list;
        }
        return null;
    }

    /** The list the panel shows; null before the first selection. */
    private MineTunerConfig.StatListConfig selected() {
        return shown;
    }

    private float progress() {
        float to = open ? 1f : 0f;
        return from + (to - from) * Ui.motion(movedAt);
    }

    private void startEditing(String id, String text, int maxLength, Consumer<String> then) {
        editId = id;
        edit = new EditBuffer(maxLength, text);
        edit.selectAll();
        commit = then;
    }

    /** Saves what's being typed, if anything. Called on Enter, a click elsewhere and close. */
    void finishEditing() {
        if (editId == null) return;
        editId = null;
        commit.accept(edit.toString());
        MineTunerConfig.getInstance().requestSave();
    }

    private boolean onName(int mx, int my) {
        return Ui.isOver(mx, my, innerX(), nameY(), nameW(), Ui.CONTROL_H);
    }

    /** The name leaves room for the list's switch on its right. */
    private static int nameW() {
        return innerW() - Ui.TOGGLE_W - GAP;
    }

    private int listToggleX() {
        return innerX() + innerW() - Ui.TOGGLE_W;
    }

    // --- Geometry, shared by drawing and hit testing ---

    int x() {
        return onRight ? screenW - WIDTH - MARGIN : MARGIN;
    }

    boolean contains(int mx, int my) {
        return open && Ui.isOver(mx, my, x(), MARGIN, WIDTH, bottom - MARGIN);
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

    private boolean hasSearch(MineTunerConfig.StatListConfig list) {
        return tab == STATS && !list.useTemplate;
    }

    private static int searchY() {
        return tabsY() + Ui.CONTROL_H + GAP;
    }

    private int bodyY() {
        var list = selected();
        return searchY() + (list != null && hasSearch(list) ? ROW_H : 0);
    }

    private void closeStats() {
        stats.reset();
        search.clear();
        searching = false;
        shownY.clear();
    }

    /** Rows are clipped just inside the card's bottom edge. */
    private int bodyH() {
        return Math.max(ROW_H, bottom - GAP - bodyY());
    }

    private void resetScroll() {
        scrollTarget = 0;
        scrollShown = 0f;
    }

    private float ease(float seconds) {
        return MineTunerConfig.getInstance().reduceMotion ? 1f : 1f - (float) Math.exp(-16f * seconds);
    }

    /** Top of each row from the top of the list, then the height of them all. */
    private int[] tops(List<Row> rows) {
        int[] tops = new int[rows.size() + 1];
        float reveal = 1f; // of the stat that the settings rows below belong to
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).control() instanceof Row.Item item) reveal = stats.reveal(item.stat());
            boolean setting = tab == STATS && rows.get(i).id().startsWith("sub.");
            tops[i + 1] = tops[i] + (setting ? Math.round(ROW_H * reveal) : ROW_H);
        }
        return tops;
    }

    private float animateScroll(int contentH) {
        int max = Math.max(0, contentH - bodyH());
        scrollTarget = Math.max(0, Math.min(scrollTarget, max));
        long now = System.nanoTime();
        float seconds = Math.min(0.1f, (now - scrolledAt) / 1_000_000_000f);
        scrolledAt = now;
        followDrag(seconds);
        scrollTarget = Math.max(0, Math.min(scrollTarget, max));
        scrollShown += (scrollTarget - scrollShown) * ease(seconds);
        if (Math.abs(scrollTarget - scrollShown) < 0.5f) scrollShown = scrollTarget;
        scrollShown = Math.max(0f, Math.min(scrollShown, max));
        return seconds;
    }

    private int controlX() {
        return innerX() + innerW() - CONTROL_W;
    }

    /** Steppers sit against the right edge. */
    private int stepperX() {
        return innerX() + innerW() - STEPPER_W;
    }

    /** A segmented control without a label takes the whole row. */
    private int segmentX(Row row) {
        return row.label().isEmpty() ? innerX() : controlX();
    }

    private static int segmentW(Row row) {
        return row.label().isEmpty() ? innerW() : CONTROL_W;
    }

    private static int sliderW() {
        return CONTROL_W - 8 - VALUE_W;
    }

    private static int actionX(int innerX, int i) {
        return innerX + i * (innerW() + GAP) / 2;
    }

    private static int actionW() {
        return (innerW() + GAP) / 2 - GAP;
    }

    // --- Rows ---

    private List<Row> rows(MineTunerConfig.StatListConfig list) {
        if (tab == LOOK) return lookRows(list);
        if (tab == SMART) return SmartRows.rows(list);
        return list.useTemplate ? templates.rows(list) : stats.rows(list, search.toString());
    }

    private List<Row> lookRows(MineTunerConfig.StatListConfig list) {
        MineTunerConfig config = MineTunerConfig.getInstance();
        List<Row> rows = look.rows(list, why -> say("themeRefused", why));
        if (recent("themeRefused")) rows.add(Row.info("themeRefused", message, false));
        rows.add(Row.info("sharing", I18n.get("gui.minetuner.look.share"), true));
        rows.add(new Row("share", shareLabel("share_one"),
                new Row.Action(() -> copy(config.shareCode(List.of(list)), "share_one"))));
        rows.add(new Row("shareAll", shareLabel("share_all"),
                new Row.Action(() -> copy(config.shareCode(config.lists), "share_all"))));
        rows.add(new Row("paste", shareLabel("paste"), new Row.Action(this::paste)));
        return rows;
    }

    private boolean recent(String row) {
        return row.equals(messageRow) && System.nanoTime() - messageAt < CONFIRM_NANOS;
    }

    /** The button's name, or for a moment what pressing it did. */
    private String shareLabel(String id) {
        return recent(id) ? message : I18n.get("gui.minetuner.share." + id);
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

    // --- Drawing ---

    /**
     * {@code away} hides the panel while a list is being moved. It fades and slides both ways,
     * entering from half off screen.
     */
    void render(GuiGraphicsExtractor g, Font font, int mx, int my, int width, int height, boolean away) {
        screenW = width;
        screenH = height;
        follow(away);
        float p = progress();
        if (shown == null || p <= 0.001f) return;

        var pose = g.pose();
        pose.pushMatrix();
        slide = Math.round((onRight ? 1f : -1f) * (WIDTH / 2 + MARGIN) * (1f - p));
        pose.translate(slide, 0f);
        HudShapes.opacity(p);
        Ui.card(g, x(), MARGIN, WIDTH, bottom - MARGIN);
        renderHeader(g, font, mx, my, shown);
        HudShapes.opacity(p * Ui.motion(tabbedAt));
        renderBody(g, font, mx, my, shown);
        HudShapes.opacity(1f);
        pose.popMatrix();
    }

    /** Catches up with the selection: which side, how tall, and whether to come or go. */
    private void follow(boolean away) {
        var list = find(selectedId);
        boolean wanted = list != null && !away;
        if (list != null) shown = list;
        if (wanted) {
            boolean right = list.anchorCorner != MineTunerConfig.Corner.TOP_RIGHT
                    && list.anchorCorner != MineTunerConfig.Corner.BOTTOM_RIGHT;
            if (right != onRight) {
                onRight = right;
                open = false; // enter again from the new side
                from = 0f;
                movedAt = 0L;
            }
        }
        if (wanted != open) {
            from = progress();
            open = wanted;
            movedAt = System.nanoTime();
        }
        // Stop above the bottom bar on screens too narrow to keep them side by side.
        boolean overBar = x() < BottomBar.x(screenW) + BottomBar.WIDTH && x() + WIDTH > BottomBar.x(screenW);
        bottom = overBar ? BottomBar.y(screenH) - GAP : screenH - MARGIN;
    }

    private void renderHeader(GuiGraphicsExtractor g, Font font, int mx, int my,
                              MineTunerConfig.StatListConfig list) {
        int x = innerX();
        int nameX = x, nameW = nameW();
        if (NAME.equals(editId)) {
            Ui.field(g, font, edit, true, "", nameX, nameY(), nameW);
        } else {
            if (onName(mx, my)) Ui.surface(g, nameX, nameY(), nameW, Ui.CONTROL_H, false, false);
            Ui.text(g, font, list.displayName(), nameX + 4, nameY() + 4, nameW - 8,
                    list.visible ? ModernPalette.VALUE : ModernPalette.LABEL);
        }
        renderToggle(g, "list.visible", listToggleX(), nameY(), list.visible);

        if (deleteArmed && System.nanoTime() - deleteArmedAt > CONFIRM_NANOS) deleteArmed = false;
        String[] actions = {"copy", deleteArmed ? "confirm" : "delete"};
        for (int i = 0; i < actions.length; i++) {
            int ax = actionX(x, i);
            String label = I18n.get("gui.minetuner.panel." + actions[i]);
            if (i == 1 && deleteArmed) {
                Ui.danger(g, ax, actionsY(), actionW(), Ui.CONTROL_H);
                Ui.centered(g, font, label, ax + actionW() / 2, actionsY() + 4, actionW() - 4, ModernPalette.VALUE);
            } else {
                Ui.button(g, font, label, ax, actionsY(), actionW(), Ui.CONTROL_H,
                        Ui.isOver(mx, my, ax, actionsY(), actionW(), Ui.CONTROL_H));
            }
        }
        Ui.segmented(g, font, "panel.tab", List.of(I18n.get("gui.minetuner.panel.stats"),
                I18n.get("gui.minetuner.panel.look"), I18n.get("gui.minetuner.panel.smart")), tab, x, tabsY(), innerW());
        if (hasSearch(list)) {
            Ui.field(g, font, search, searching, I18n.get("gui.minetuner.stats.search"), x, searchY(), innerW());
        }
    }

    private void renderBody(GuiGraphicsExtractor g, Font font, int mx, int my,
                            MineTunerConfig.StatListConfig list) {
        List<Row> rows = rows(list);
        int[] tops = tops(rows);
        float seconds = animateScroll(tops[rows.size()]);
        int offset = Math.round(scrollShown);
        int top = bodyY();
        int h = bodyH();
        // Nothing hovers outside the clipped area.
        int hoverY = my >= top && my < top + h && stats.dragged() == null ? my : -1;

        // While sliding in, part of the panel is off screen; the clip area must not be.
        int[] across = Controls.onScreen(x() + slide, WIDTH, screenW);
        int[] down = Controls.onScreen(top, h, screenH);
        // The text scissor is moved by the pose, so it's given without the slide offset.
        g.enableScissor(across[0] - slide, down[0], across[0] - slide + across[1], down[0] + down[1]);
        // Shapes don't see that scissor, so they're told separately, in screen position.
        HudShapes.clip(across[0], down[0], across[1], down[1]);
        Row held = null;
        float ease = ease(seconds);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (row.id().equals(stats.dragged())) {
                held = row;
                continue;
            }
            float at = tops[i];
            if (stats.dragged() != null) {
                float was = shownY.getOrDefault(row.id(), at);
                at = was + (at - was) * ease;
                shownY.put(row.id(), at);
            }
            int y = top + Math.round(at) - offset;
            int room = tops[i + 1] - tops[i];
            if (y <= top - ROW_H || y >= top + h || room <= 0) continue;
            // An opening color picker fades in.
            boolean picker = row.id().startsWith("sub.color.");
            if (picker) HudShapes.opacity(progress() * (tab == LOOK ? look.pickerFade() : stats.pickerFade()));
            if (room >= ROW_H) {
                renderRow(g, font, mx, hoverY, row, y);
            } else {
                // A row part way out is cut off where the next one starts.
                int[] slot = Controls.onScreen(Math.max(top, y),
                        Math.max(0, Math.min(top + h, y + room) - Math.max(top, y)), screenH);
                if (slot[1] > 0) {
                    g.enableScissor(across[0] - slide, slot[0], across[0] - slide + across[1], slot[0] + slot[1]);
                    HudShapes.clip(across[0], slot[0], across[1], slot[1]);
                    renderRow(g, font, mx, -1, row, y);
                    HudShapes.clip(across[0], down[0], across[1], down[1]);
                    g.disableScissor();
                }
            }
            if (picker) HudShapes.opacity(progress());
        }
        if (held != null) {
            int y = Math.max(top, Math.min(dragY - dragGrab, top + h - Ui.CONTROL_H));
            Ui.card(g, x() + 4, y - 2, WIDTH - 8, Ui.CONTROL_H + 4);
            renderRow(g, font, mx, -1, held, y);
        }
        HudShapes.unclip();
        g.disableScissor();

        int contentH = tops[rows.size()];
        if (contentH > h) {
            int barH = Math.max(8, h * h / contentH);
            int barY = top + (h - barH) * offset / (contentH - h);
            HudShapes.roundedRect(g, x() + WIDTH - 4, barY, 2, barH, 1, 0x60FFFFFF);
        }
    }

    /** Near the top or bottom, a held stat pulls the list along; rows then make way for it. */
    private void followDrag(float seconds) {
        if (stats.dragged() == null || !dragMoved) return;
        int pull = dragY < bodyY() + AUTO_SCROLL_EDGE ? -1
                : dragY > bodyY() + bodyH() - AUTO_SCROLL_EDGE ? 1 : 0;
        scrollTarget += Math.round(pull * AUTO_SCROLL_PER_SECOND * seconds);
        var list = selected();
        if (list == null) return;
        int middle = dragY - dragGrab + ROW_H / 2 - bodyY() + Math.round(scrollShown);
        stats.dragTo(Math.floorDiv(middle, ROW_H), StatList.shown(list, search.toString()).size());
    }

    private void renderRow(GuiGraphicsExtractor g, Font font, int mx, int my, Row row, int y) {
        int x = innerX();
        if (row.control() instanceof Row.Action) {
            Ui.button(g, font, row.label(), x, y, innerW(), Ui.CONTROL_H,
                    Ui.isOver(mx, my, x, y, innerW(), Ui.CONTROL_H));
        } else if (row.control() instanceof Row.Info info) {
            Ui.text(g, font, row.label(), x, y + 4, innerW(),
                    info.strong() ? ModernPalette.VALUE : ModernPalette.LABEL);
        } else if (row.control() instanceof Row.Item item) {
            // The row itself opens the settings; the switch and handle keep their own areas.
            boolean over = Ui.isOver(mx, my, x, y, toggleX() - x - GAP, Ui.CONTROL_H);
            if (over || item.open()) {
                Ui.surface(g, x - GAP, y, toggleX() - x, Ui.CONTROL_H, false, over);
            }
            Ui.text(g, font, row.label(), x, y + 4, toggleX() - x - GAP * 2,
                    item.on() ? ModernPalette.VALUE : ModernPalette.LABEL);
            renderToggle(g, row.id(), toggleX(), y, item.on());
            Ui.grip(g, gripX(), y, Ui.isOver(mx, my, gripX(), y, GRIP_W, Ui.CONTROL_H));
        } else if (row.control() instanceof Row.Swatches s) {
            renderSwatches(g, s, y);
        } else if (row.control() instanceof Row.Color color) {
            Ui.text(g, font, row.label(), x, y + 4, innerW() - SAMPLE_W - GAP, ModernPalette.LABEL);
            int sx = x + innerW() - SAMPLE_W;
            // A light edge and a grey backing keep black and see-through colors visible.
            HudShapes.roundedRect(g, sx, y + 2, SAMPLE_W, 12, 4, 0x60FFFFFF);
            HudShapes.roundedRect(g, sx + 1, y + 3, SAMPLE_W - 2, 10, 3, 0xFF777777);
            HudShapes.roundedRect(g, sx + 1, y + 3, SAMPLE_W - 2, 10, 3, color.argb());
        } else if (row.control() instanceof Row.Pick pick) {
            int w = pick.delete() == null ? innerW() : innerW() - Ui.CONTROL_H - GAP;
            Ui.button(g, font, row.label(), x, y, w, Ui.CONTROL_H, Ui.isOver(mx, my, x, y, w, Ui.CONTROL_H));
            if (pick.delete() != null) renderDelete(g, font, mx, my, y, false);
        } else if (row.control() instanceof Row.Field field) {
            renderField(g, font, mx, my, row.id(), field, y);
        } else {
            renderSetting(g, font, row, y);
        }
    }

    private void renderSwatches(GuiGraphicsExtractor g, Row.Swatches s, int y) {
        for (int i = 0; i < s.colors().length; i++) {
            int sx = innerX() + i * innerW() / s.colors().length;
            if (s.colors()[i] == s.selected()) {
                HudShapes.roundedRect(g, sx, y, 16, 16, 8, ModernPalette.ACCENT);
            }
            HudShapes.roundedRect(g, sx + 2, y + 2, 12, 12, 6, s.colors()[i]);
        }
    }

    private void renderField(GuiGraphicsExtractor g, Font font, int mx, int my, String id, Row.Field field,
                             int y) {
        int w = field.delete() == null ? innerW() : innerW() - Ui.CONTROL_H - GAP;
        if (id.equals(editId)) {
            Ui.field(g, font, edit, true, field.placeholder(), innerX(), y, w);
        } else {
            boolean blank = field.value().isEmpty();
            Ui.surface(g, innerX(), y, w, Ui.CONTROL_H, false, Ui.isOver(mx, my, innerX(), y, w, Ui.CONTROL_H));
            Ui.text(g, font, blank ? field.placeholder() : field.value(), innerX() + 4, y + 4, w - 8,
                    blank ? ModernPalette.LABEL : ModernPalette.VALUE);
        }
        if (field.delete() != null) renderDelete(g, font, mx, my, y, field.armed());
    }

    private void renderDelete(GuiGraphicsExtractor g, Font font, int mx, int my, int y, boolean armed) {
        int x = innerX() + innerW() - Ui.CONTROL_H;
        if (armed) Ui.danger(g, x, y, Ui.CONTROL_H, Ui.CONTROL_H);
        else Ui.surface(g, x, y, Ui.CONTROL_H, Ui.CONTROL_H, false, Ui.isOver(mx, my, x, y, Ui.CONTROL_H, Ui.CONTROL_H));
        Ui.centered(g, font, "\u00d7", x + Ui.CONTROL_H / 2, y + 4, Ui.CONTROL_H,
                ModernPalette.VALUE);
    }

    /** A label on the left and a control on the right; a stat's own settings are indented. */
    private void renderSetting(GuiGraphicsExtractor g, Font font, Row row, int y) {
        int indent = row.id().startsWith("sub.") ? 8 : 0;
        int labelW = controlX() - innerX() - indent - GAP;
        Ui.text(g, font, row.label(), innerX() + indent, y + 4,
                row.control() instanceof Row.Toggle ? innerW() - indent - Ui.TOGGLE_W - GAP : labelW,
                ModernPalette.LABEL);
        if (row.control() instanceof Row.Toggle toggle) {
            renderToggle(g, row.id(), innerX() + innerW() - Ui.TOGGLE_W, y, toggle.on());
        } else if (row.control() instanceof Row.Segmented s) {
            Ui.segmented(g, font, row.id(), s.labels(), s.selected(), segmentX(row), y, segmentW(row));
        } else if (row.control() instanceof Row.Stepper s) {
            // The field below draws the number while it is typed, so the stepper leaves it out.
            Ui.stepper(g, font, row.id().equals(editId) ? "" : s.value(), stepperX(), y, STEPPER_W);
            if (row.id().equals(editId)) {
                Ui.field(g, font, edit, true, "", stepperX() + Ui.CONTROL_H, y, STEPPER_W - Ui.CONTROL_H * 2);
            }
        } else if (row.control() instanceof Row.Slider s) {
            Ui.slider(g, controlX() + 4, y, sliderW(),
                    (s.value() - s.min()) / Math.max(0.0001f, s.max() - s.min()));
            Ui.text(g, font, s.shown() != null ? s.shown() : Math.round(s.value() * 100f) + "%", innerX() + innerW() - VALUE_W + 2, y + 4,
                    VALUE_W - 2, ModernPalette.VALUE);
        }
    }

    private void renderToggle(GuiGraphicsExtractor g, String id, int x, int y, boolean on) {
        Long flipped = flippedAt.get(id);
        Ui.toggle(g, x, y + 2, on, flipped == null ? 1f : Ui.motion(flipped));
    }

    private int gripX() {
        return innerX() + innerW() - GRIP_W;
    }

    private int toggleX() {
        return gripX() - GAP - Ui.TOGGLE_W;
    }

    // --- Input ---

    /** True if the click landed on the panel. */
    boolean click(int mx, int my) {
        searching = false;
        // Built once for this press, and before anything typed is saved.
        List<Row> rows = contains(mx, my) || editId != null && selected() != null ? rows(selected()) : List.of();
        if (onEditedField(mx, my, rows)) return true;
        // Found before saving what was typed, which may add a row above the one clicked.
        int index = contains(mx, my) ? rowAt(mx, my, rows) : -1;
        Row hit = index < 0 ? null : rows.get(index);
        finishEditing();
        if (!contains(mx, my)) return false;
        MineTunerConfig config = MineTunerConfig.getInstance();
        MineTunerConfig.StatListConfig list = selected();
        if (my >= nameY() && my < nameY() + Ui.CONTROL_H) {
            if (onName(mx, my)) {
                // An empty name keeps the old one.
                startEditing(NAME, list.displayName(), NAME_MAX, typed -> {
                    if (!typed.isBlank()) list.name = typed.trim();
                });
            } else if (mx >= listToggleX()) {
                list.visible = !list.visible;
                flippedAt.put("list.visible", System.nanoTime());
                config.requestSave();
            }
        } else if (my >= actionsY() && my < actionsY() + Ui.CONTROL_H) {
            clickAction(mx, config, list);
        } else if (my >= tabsY() && my < tabsY() + Ui.CONTROL_H) {
            tab = Controls.segmentAt(mx, innerX(), innerW(), 3);
            tabbedAt = System.nanoTime();
            closeStats();
            resetScroll();
        } else if (hasSearch(list) && my >= searchY() && my < searchY() + Ui.CONTROL_H) {
            searching = mx >= innerX() && mx < innerX() + innerW();
        } else {
            if (hit != null) clickRow(mx, my, list, hit, index);
        }
        return true;
    }

    private void clickAction(int mx, MineTunerConfig config, MineTunerConfig.StatListConfig list) {
        if (Ui.isOver(mx, 0, actionX(innerX(), 0), 0, actionW(), 1)) {
            select(config.duplicateList(list.id).id);
            config.save();
        } else if (Ui.isOver(mx, 0, actionX(innerX(), 1), 0, actionW(), 1)) {
            if (!deleteArmed) {
                deleteArmed = true;
                deleteArmedAt = System.nanoTime();
                return;
            }
            config.removeList(list.id);
            config.save();
            deleteArmed = false;
            select(-1);
        }
    }

    /** Index of the row under the mouse, or -1. */
    private int rowAt(int mx, int my, List<Row> rows) {
        var list = selected();
        if (list == null || my < bodyY() || my >= bodyY() + bodyH()
                || mx < innerX() || mx >= innerX() + innerW()) return -1;
        int at = my - bodyY() + Math.round(scrollShown);
        int[] tops = tops(rows);
        for (int i = 0; i + 1 < tops.length; i++) {
            if (at >= tops[i] && at < tops[i + 1]) return i;
        }
        return -1;
    }

    private boolean onEditedField(int mx, int my, List<Row> rows) {
        if (editId == null) return false;
        if (NAME.equals(editId)) return onName(mx, my);
        int index = rowAt(mx, my, rows);
        if (index < 0) return false;
        Row row = rows.get(index);
        if (!row.id().equals(editId)) return false;
        if (row.control() instanceof Row.Stepper) {
            return mx >= stepperX() + Ui.CONTROL_H && mx < stepperX() + STEPPER_W - Ui.CONTROL_H;
        }
        return mx < innerX() + innerW() - Ui.CONTROL_H - GAP;
    }

    private boolean onDelete(int mx) {
        return mx >= innerX() + innerW() - Ui.CONTROL_H;
    }

    private void clickRow(int mx, int my, MineTunerConfig.StatListConfig list, Row row, int index) {
        if (row.control() instanceof Row.Action action) {
            action.press().run();
            return;
        }
        if (row.control() instanceof Row.Item item) {
            clickItem(mx, my, list, row.id(), item, index);
        } else if (row.control() instanceof Row.Toggle toggle) {
            toggle.flip().run();
            flippedAt.put(row.id(), System.nanoTime());
        } else if (row.control() instanceof Row.Segmented s && mx >= segmentX(row)) {
            s.pick().accept(Controls.segmentAt(mx, segmentX(row), segmentW(row), s.labels().size()));
        } else if (row.control() instanceof Row.Stepper s && mx >= stepperX()) {
            if (mx < stepperX() + Ui.CONTROL_H) s.by().accept(-1);
            else if (mx >= stepperX() + STEPPER_W - Ui.CONTROL_H) s.by().accept(1);
            else if (s.type() != null) startEditing(row.id(), s.value(), NUMBER_MAX, s.type());
        } else if (row.control() instanceof Row.Slider s && mx >= controlX()) {
            draggingSlider = row.id();
            slide(s, mx);
        } else if (row.control() instanceof Row.Swatches s) {
            s.pick().accept(Controls.segmentAt(mx, innerX(), innerW(), s.colors().length));
        } else if (row.control() instanceof Row.Color color) {
            color.toggle().run();
        } else if (row.control() instanceof Row.Pick pick) {
            if (pick.delete() != null && onDelete(mx)) pick.delete().run();
            else pick.press().run();
        } else if (row.control() instanceof Row.Field field) {
            if (field.delete() != null && onDelete(mx)) field.delete().run();
            else startEditing(row.id(), field.value(), field.maxLength(), field.save());
        } else {
            return;
        }
        MineTunerConfig.getInstance().requestSave();
    }

    private void clickItem(int mx, int my, MineTunerConfig.StatListConfig list, String id, Row.Item item,
                           int index) {
        if (mx >= gripX()) {
            dragMoved = false;
            dragY = my;
            dragGrab = my - (bodyY() + index * ROW_H - Math.round(scrollShown));
            stats.startDrag(item.stat(), StatList.shown(list, search.toString()).indexOf(id));
            shownY.clear();
        } else if (mx >= toggleX() && mx < toggleX() + Ui.TOGGLE_W) {
            item.flip().run();
            flippedAt.put(id, System.nanoTime());
        } else if (mx < toggleX() - GAP) {
            item.settings().run();
        }
    }

    private void slide(Row.Slider s, int mx) {
        s.set().accept(Controls.sliderValue(mx, controlX() + 4, sliderW(), s.min(), s.max(), s.step()));
    }

    /** True while a slider or a stat is being dragged. */
    boolean drag(int mx, int my) {
        MineTunerConfig.StatListConfig list = selected();
        if (list == null) return false;
        if (stats.dragged() != null) {
            dragMoved = true;
            dragY = my;
            return true;
        }
        if (draggingSlider == null) return false;
        for (Row row : rows(list)) {
            if (row.id().equals(draggingSlider) && row.control() instanceof Row.Slider s) {
                slide(s, mx);
                MineTunerConfig.getInstance().requestSave();
            }
        }
        return true;
    }

    boolean release() {
        MineTunerConfig.StatListConfig list = selected();
        if (stats.dragged() != null && list != null) {
            stats.drop(list, search.toString());
            shownY.clear();
            MineTunerConfig.getInstance().requestSave();
            return true;
        }
        boolean was = draggingSlider != null;
        draggingSlider = null;
        return was;
    }

    /** True if a text field took the key. */
    boolean keyPressed(KeyEvent event) {
        if (editId != null) {
            if (event.key() == Keys.ESCAPE) editId = null;
            else if (Keys.isEnter(event.key())) finishEditing();
            else TextKeys.handle(edit, event, host);
            return true;
        }
        if (!searching) return false;
        if (event.key() == Keys.ESCAPE || Keys.isEnter(event.key())) {
            searching = false;
        } else {
            TextKeys.handle(search, event, host);
            resetScroll();
        }
        return true;
    }

    boolean charTyped(CharacterEvent event) {
        if (editId != null) {
            edit.appendCodePoint(event.codepoint());
            return true;
        }
        if (!searching) return false;
        search.appendCodePoint(event.codepoint());
        resetScroll();
        return true;
    }

    boolean scroll(double mx, double my, double amount) {
        if (!contains((int) mx, (int) my)) return false;
        scrollTarget = Math.max(0, scrollTarget - (int) Math.round(amount * ROW_H * 2));
        return true;
    }
}
