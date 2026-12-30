package bottled.minetuner.gui;

import bottled.minetuner.core.EditBuffer;
import bottled.minetuner.core.Keys;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.hud.HudShapes;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** A searchable list over the What-If screen: parts, measured changes, saved scenarios and presets. */
final class WhatIfPicker extends Screen implements TextKeys.Clipboard {

    /**
     * One row. {@code delete} and {@code rename} may be null; {@code closes} is false for rows that toggle.
     */
    record Item(String label, boolean selected, boolean closes, Runnable pick, Runnable delete,
                Consumer<String> rename) {

        Item(String label, boolean selected, Runnable pick) {
            this(label, selected, true, pick, null, null);
        }
    }

    private static final int MAX_W = 320, ROW = 18, SIDE = 46, DONE_W = 40, MARGIN = 8;
    /** A list this long gets a search field even if nothing can be typed into it. */
    private static final int SEARCHABLE = 8;

    private final Screen back;
    private final Supplier<List<Item>> items;
    /** A row made from what was typed, or null. */
    private final Function<String, Item> typed;
    /** Shown in the empty field. */
    private final String hint;
    private final long openedAt = System.nanoTime();
    private final EditBuffer text = new EditBuffer(64);
    /** The row whose Delete was pressed once, or -1. */
    private int armed = -1;
    private Consumer<String> renaming;
    private int first;

    WhatIfPicker(Screen back, String title, String hint, Supplier<List<Item>> items,
                 Function<String, Item> typed) {
        super(Component.literal(title));
        this.back = back;
        this.hint = hint;
        this.items = items;
        this.typed = typed;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(back);
    }

    private int cardW() {
        return Math.min(MAX_W, width - 16);
    }

    private int x() {
        return (width - cardW()) / 2 + Ui.PADDING;
    }

    private int w() {
        return cardW() - Ui.PADDING * 2;
    }

    private boolean hasField() {
        return renaming != null || typed != null || items.get().size() > SEARCHABLE;
    }

    /** Rows that fit under the title and field. */
    private int rows() {
        return Math.max(1, (height - MARGIN * 2 - head() - Ui.PADDING) / ROW);
    }

    private int head() {
        return hasField() ? 46 : 28;
    }

    // Sized to what it holds, not to what the search has left, so it doesn't jump while typing.
    private int cardH() {
        return head() + Math.max(1, Math.min(rows(), items.get().size())) * ROW + Ui.PADDING - 2;
    }

    private int top() {
        return Math.max(MARGIN, (height - cardH()) / 2);
    }

    private int listY() {
        return top() + head();
    }

    private int doneX() {
        return x() + w() - DONE_W;
    }

    private int doneY() {
        return top() + 5;
    }

    private List<Item> shown() {
        if (renaming != null) return List.of();
        String find = text.text().toLowerCase(Locale.ROOT).trim();
        List<Item> out = new java.util.ArrayList<>(items.get().stream()
                .filter(i -> i.label().toLowerCase(Locale.ROOT).contains(find)).toList());
        Item extra = typed == null || find.isEmpty() ? null : typed.apply(find);
        if (extra != null) out.add(0, extra);
        return out;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        g.fill(0, 0, width, height, 0x80000000);
        List<Item> list = shown();
        first = Math.max(0, Math.min(first, list.size() - rows()));
        Ui.enter(g, openedAt);
        Ui.card(g, x() - Ui.PADDING, top(), cardW(), cardH());
        Ui.text(g, font, getTitle().getString(), x(), top() + 9, w() - DONE_W - 4, ModernPalette.VALUE);
        Ui.button(g, font, I18n.get("gui.minetuner.preset.done"), doneX(), doneY(), DONE_W, Ui.CONTROL_H,
                Ui.isOver(mx, my, doneX(), doneY(), DONE_W, Ui.CONTROL_H));
        if (hasField()) {
            Ui.field(g, font, text, !text.isEmpty(), hint, x(), top() + 26, w());
        }
        int listY = listY();
        if (renaming != null) {
            Ui.text(g, font, I18n.get("gui.minetuner.whatif.rename_hint"), x(), listY + 4, w(), ModernPalette.LABEL);
        } else if (list.isEmpty()) {
            Ui.text(g, font, I18n.get("gui.minetuner.whatif.no_match"), x(), listY + 4, w(), ModernPalette.LABEL);
        }
        for (int i = first; i < Math.min(list.size(), first + rows()); i++) {
            Item item = list.get(i);
            int y = listY + (i - first) * ROW, nameW = nameW(item);
            int rowW = item.delete() == null ? nameW : nameW - 2; // a gap before Rename
            Ui.surface(g, x(), y, rowW, Ui.CONTROL_H, item.selected(), Ui.isOver(mx, my, x(), y, rowW, Ui.CONTROL_H));
            Ui.text(g, font, item.label(), x() + 4, y + 4, nameW - 10, ModernPalette.VALUE);
            if (item.delete() == null) continue;
            Ui.button(g, font, I18n.get("gui.minetuner.whatif.rename"), x() + nameW, y, SIDE - 2, Ui.CONTROL_H,
                    Ui.isOver(mx, my, x() + nameW, y, SIDE - 2, Ui.CONTROL_H));
            int dx = x() + nameW + SIDE;
            if (armed == i) Ui.danger(g, dx, y, SIDE, Ui.CONTROL_H);
            else Ui.surface(g, dx, y, SIDE, Ui.CONTROL_H, false, Ui.isOver(mx, my, dx, y, SIDE, Ui.CONTROL_H));
            Ui.centered(g, font, I18n.get("gui.minetuner.whatif.delete"), dx + SIDE / 2, y + 4, SIDE - 4,
                    ModernPalette.VALUE);
        }
        if (list.size() > rows()) {
            int track = rows() * ROW - 2, thumb = Math.max(8, track * rows() / list.size());
            HudShapes.roundedRect(g, x() + w() + 2, listY + (track - thumb) * first / (list.size() - rows()), 2,
                    thumb, 1, ModernPalette.LABEL);
        }
        Ui.entered(g);
        super.extractRenderState(g);
    }

    private int nameW(Item item) {
        return w() - (item.delete() == null ? 0 : SIDE * 2);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        int mx = (int) event.x(), my = (int) event.y();
        int wasArmed = armed;
        armed = -1;
        if (Ui.isOver(mx, my, doneX(), doneY(), DONE_W, Ui.CONTROL_H)) {
            onClose();
            return true;
        }
        List<Item> list = shown();
        for (int i = first; i < Math.min(list.size(), first + rows()); i++) {
            Item item = list.get(i);
            int y = listY() + (i - first) * ROW, nameW = nameW(item);
            if (Ui.isOver(mx, my, x(), y, item.delete() == null ? nameW : nameW - 2, Ui.CONTROL_H)) {
                // Closed first, so an action that opens something else isn't undone.
                if (item.closes()) onClose();
                item.pick().run();
                return true;
            }
            if (item.delete() != null && Ui.isOver(mx, my, x() + nameW, y, SIDE - 2, Ui.CONTROL_H)) {
                renaming = item.rename();
                text.clear();
                text.paste(item.label());
                return true;
            }
            if (item.delete() != null && Ui.isOver(mx, my, x() + nameW + SIDE, y, SIDE, Ui.CONTROL_H)) {
                if (wasArmed == i) item.delete().run();
                else armed = i;
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        armed = -1;
        first = Math.max(0, first - (int) Math.signum(verticalAmount) * 2);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == Keys.ESCAPE) {
            if (renaming == null) return super.keyPressed(event);
            renaming = null;
            text.clear();
        } else if (Keys.isEnter(event.key())) {
            if (renaming != null) {
                renaming.accept(text.text().trim());
                renaming = null;
                text.clear();
            }
        } else if (hasField()) {
            TextKeys.handle(text, event, this);
        }
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!hasField()) return false;
        text.appendCodePoint(event.codepoint());
        armed = -1;
        first = 0;
        return true;
    }

    @Override
    public String readClipboard() {
        return Minecraft.getInstance().keyboardHandler.getClipboard();
    }

    @Override
    public void writeClipboard(String value) {
        Minecraft.getInstance().keyboardHandler.setClipboard(value);
    }
}
