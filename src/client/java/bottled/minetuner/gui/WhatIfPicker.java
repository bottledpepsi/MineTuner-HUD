package bottled.minetuner.gui;

import bottled.minetuner.core.EditBuffer;
import bottled.minetuner.core.Keys;
import bottled.minetuner.core.ModernPalette;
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

    private static final int MAX_W = 320, ROW = 18, SIDE = 40, TOP = 46;

    private final Screen back;
    private final Supplier<List<Item>> items;
    /** A row made from what was typed, or null. */
    private final Function<String, Item> typed;
    private final EditBuffer text = new EditBuffer(64);
    private Consumer<String> renaming;
    private int first;

    WhatIfPicker(Screen back, String title, Supplier<List<Item>> items, Function<String, Item> typed) {
        super(Component.literal(title));
        this.back = back;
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

    private int rows() {
        return Math.max(1, (height - TOP - 16) / ROW);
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
        Ui.card(g, x() - Ui.PADDING, 8, cardW(), height - 16);
        Ui.text(g, font, getTitle().getString(), x(), 14, w() - 44, ModernPalette.VALUE);
        Ui.button(g, font, I18n.get("gui.minetuner.preset.done"), x() + w() - 40, 12, 40, Ui.CONTROL_H,
                Ui.isOver(mx, my, x() + w() - 40, 12, 40, Ui.CONTROL_H));
        Ui.field(g, font, text, true, I18n.get("gui.minetuner.whatif.search"), x(), 28, w());
        List<Item> list = shown();
        first = Math.max(0, Math.min(first, list.size() - rows()));
        if (renaming != null) {
            Ui.text(g, font, I18n.get("gui.minetuner.whatif.rename_hint"), x(), TOP + 4, w(), ModernPalette.LABEL);
        } else if (list.isEmpty()) {
            Ui.text(g, font, I18n.get("gui.minetuner.whatif.no_match"), x(), TOP + 4, w(), ModernPalette.LABEL);
        }
        for (int i = first; i < Math.min(list.size(), first + rows()); i++) {
            Item item = list.get(i);
            int y = TOP + (i - first) * ROW, nameW = w() - (item.delete() == null ? 0 : SIDE * 2);
            Ui.surface(g, x(), y, nameW - 2, Ui.CONTROL_H, item.selected(),
                    Ui.isOver(mx, my, x(), y, nameW - 2, Ui.CONTROL_H));
            Ui.text(g, font, item.label(), x() + 4, y + 4, nameW - 10, ModernPalette.VALUE);
            if (item.delete() == null) continue;
            Ui.button(g, font, I18n.get("gui.minetuner.whatif.rename"), x() + nameW, y, SIDE - 2, Ui.CONTROL_H,
                    Ui.isOver(mx, my, x() + nameW, y, SIDE - 2, Ui.CONTROL_H));
            Ui.button(g, font, I18n.get("gui.minetuner.whatif.delete"), x() + nameW + SIDE, y, SIDE, Ui.CONTROL_H,
                    Ui.isOver(mx, my, x() + nameW + SIDE, y, SIDE, Ui.CONTROL_H));
        }
        super.extractRenderState(g);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        int mx = (int) event.x(), my = (int) event.y();
        if (Ui.isOver(mx, my, x() + w() - 40, 12, 40, Ui.CONTROL_H)) {
            onClose();
            return true;
        }
        List<Item> list = shown();
        for (int i = first; i < Math.min(list.size(), first + rows()); i++) {
            Item item = list.get(i);
            int y = TOP + (i - first) * ROW, nameW = w() - (item.delete() == null ? 0 : SIDE * 2);
            if (Ui.isOver(mx, my, x(), y, nameW - 2, Ui.CONTROL_H)) {
                item.pick().run();
                if (item.closes()) onClose();
                return true;
            }
            if (item.delete() != null && Ui.isOver(mx, my, x() + nameW, y, SIDE - 2, Ui.CONTROL_H)) {
                renaming = item.rename();
                text.clear();
                text.paste(item.label());
                return true;
            }
            if (item.delete() != null && Ui.isOver(mx, my, x() + nameW + SIDE, y, SIDE, Ui.CONTROL_H)) {
                item.delete().run();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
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
        } else {
            TextKeys.handle(text, event, this);
        }
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        text.appendCodePoint(event.codepoint());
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
