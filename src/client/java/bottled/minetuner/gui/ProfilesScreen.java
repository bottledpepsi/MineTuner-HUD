package bottled.minetuner.gui;

import bottled.minetuner.hud.HudText;
import bottled.minetuner.config.MineTunerConfig;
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

/**
 * The profiles, one per row. A click switches; a click on the current one's name renames it.
 * The HUD behind the screen shows what was picked at once.
 */
public class ProfilesScreen extends Screen implements TextKeys.Clipboard {

    private static final int MARGIN = 8, PADDING = Ui.PADDING, MAX_W = 260, ROW_H = 20, GAP = 4;
    private static final int COPY_W = 40, DELETE_W = Ui.CONTROL_H, TITLE_H = 16, BUTTON_W = 96;
    private static final long CONFIRM_NANOS = 3_000_000_000L;

    private final Screen parent;
    private final long openedAt = System.nanoTime();
    private int scroll;
    /** The row being renamed, or -1. */
    private int editing = -1;
    private EditBuffer edit;
    /** The row whose delete button has been pressed once, or -1. */
    private int armed = -1;
    private long armedAt;

    public ProfilesScreen(Screen parent) {
        super(Component.translatable("gui.minetuner.profiles.title"));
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
        return I18n.get("gui.minetuner.profiles." + key);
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

    private static int count() {
        return MineTunerConfig.getInstance().profiles.size();
    }

    /** Title, hint, rows and the buttons, with padding around. */
    private int bodyH() {
        int room = height - MARGIN * 2 - PADDING * 2 - TITLE_H * 2 - Ui.CONTROL_H - GAP * 2;
        return Math.min(count() * ROW_H, Math.max(ROW_H, room));
    }

    private int cardH() {
        return PADDING * 2 + TITLE_H * 2 + bodyH() + GAP * 2 + Ui.CONTROL_H;
    }

    private int cardY() {
        return (height - cardH()) / 2;
    }

    private int bodyY() {
        return cardY() + PADDING + TITLE_H * 2;
    }

    private int buttonsY() {
        return bodyY() + bodyH() + GAP * 2;
    }

    private int buttonX(int i) {
        return width / 2 + (i == 0 ? -BUTTON_W - GAP / 2 : GAP / 2);
    }

    private int deleteX() {
        return innerX() + innerW() - DELETE_W;
    }

    private int copyX() {
        return deleteX() - GAP - COPY_W;
    }

    private int nameW() {
        return copyX() - GAP - innerX();
    }

    // --- Drawing ---

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        float in = Ui.motion(openedAt);
        g.fill(0, 0, width, height, Math.round(0x80 * in) << 24);

        Ui.enter(g, openedAt);
        Ui.card(g, innerX() - PADDING, cardY(), cardW(), cardH());
        Ui.text(g, font, text("title"), innerX(), cardY() + PADDING, innerW(), ModernPalette.VALUE);
        Ui.text(g, font, text("hint"), innerX(), cardY() + PADDING + TITLE_H, innerW(), ModernPalette.LABEL);

        if (armed >= 0 && System.nanoTime() - armedAt > CONFIRM_NANOS) armed = -1;
        int top = bodyY(), h = bodyH();
        scroll = Math.max(0, Math.min(scroll, count() * ROW_H - h));
        g.enableScissor(innerX(), top, innerX() + innerW(), top + h);
        HudShapes.clip(innerX(), top, innerW(), h);
        int hoverY = my >= top && my < top + h ? my : -1;
        for (int i = 0; i < count(); i++) drawRow(g, mx, hoverY, i, top + i * ROW_H - scroll);
        HudShapes.unclip();
        g.disableScissor();
        drawScrollbar(g, top, h);

        String[] buttons = {text("new"), I18n.get("gui.minetuner.preset.done")};
        for (int i = 0; i < buttons.length; i++) {
            Ui.button(g, font, buttons[i], buttonX(i), buttonsY(), BUTTON_W, Ui.CONTROL_H,
                    Ui.isOver(mx, my, buttonX(i), buttonsY(), BUTTON_W, Ui.CONTROL_H));
        }
        Ui.entered(g);
        super.extractRenderState(g);
    }

    /** A slim thumb in the card's padding, only when there are more rows than fit. */
    private void drawScrollbar(GuiGraphicsExtractor g, int top, int h) {
        int all = count() * ROW_H;
        if (all <= h) return;
        int thumb = Math.max(8, h * h / all);
        int y = top + (h - thumb) * scroll / (all - h);
        HudShapes.roundedRect(g, innerX() + innerW() + 2, y, 2, thumb, 1, 0x50FFFFFF);
    }

    private void drawRow(GuiGraphicsExtractor g, int mx, int my, int i, int y) {
        MineTunerConfig config = MineTunerConfig.getInstance();
        boolean active = i == config.activeProfile;
        int x = innerX();
        boolean deleting = i == armed;
        int w = nameW();
        if (i == editing) {
            Ui.field(g, font, edit, true, "", x, y, w);
        } else {
            Ui.surface(g, x, y, w, Ui.CONTROL_H, active, Ui.isOver(mx, my, x, y, w, Ui.CONTROL_H));
            int lists = active ? config.lists.size() : config.profiles.get(i).lists.size();
            String info = lists == 1 ? text("one_list") : I18n.get("gui.minetuner.profiles.lists", lists);
            int infoW = HudText.width(font, info);
            Ui.text(g, font, config.profiles.get(i).name, x + 4, y + 4, w - 12 - infoW, ModernPalette.VALUE);
            // Grey all but disappears on the blue of the current profile.
            HudText.draw(g, font, info, x + w - 4 - infoW, y + 4, active ? 0xC0FFFFFF : ModernPalette.LABEL, false);
        }
        if (deleting) {
            int bw = COPY_W + GAP + DELETE_W;
            Ui.danger(g, copyX(), y, bw, Ui.CONTROL_H);
            Ui.centered(g, font, I18n.get("gui.minetuner.panel.delete"), copyX() + bw / 2, y + 4, bw - 4,
                    ModernPalette.VALUE);
            return;
        }
        Ui.button(g, font, text("copy"), copyX(), y, COPY_W, Ui.CONTROL_H,
                Ui.isOver(mx, my, copyX(), y, COPY_W, Ui.CONTROL_H));
        if (count() > 1) {
            Ui.button(g, font, "\u00d7", deleteX(), y, DELETE_W, Ui.CONTROL_H,
                    Ui.isOver(mx, my, deleteX(), y, DELETE_W, Ui.CONTROL_H));
        }
    }

    // --- Input ---

    private void startEditing(int row) {
        editing = row;
        edit = new EditBuffer(MineTunerConfig.PROFILE_NAME_MAX,
                MineTunerConfig.getInstance().profiles.get(row).name);
        edit.selectAll();
    }

    private void finishEditing() {
        if (editing < 0) return;
        MineTunerConfig config = MineTunerConfig.getInstance();
        config.renameProfile(editing, edit.toString());
        editing = -1;
        config.requestSave();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        int mx = (int) event.x();
        int my = (int) event.y();
        boolean inRows = Ui.isOver(mx, my, innerX(), bodyY(), innerW(), bodyH());
        int row = inRows ? (my - bodyY() + scroll) / ROW_H : -1;
        if (row >= count()) row = -1;
        if (editing >= 0 && row == editing && mx < innerX() + nameW()) return true;
        finishEditing();

        MineTunerConfig config = MineTunerConfig.getInstance();
        if (row >= 0) {
            clickRow(config, mx, row);
        } else {
            armed = -1;
            if (Ui.isOver(mx, my, buttonX(0), buttonsY(), BUTTON_W, Ui.CONTROL_H)) {
                int added = config.createProfile(text("default_name"));
                config.save();
                scroll = count() * ROW_H; // clamped when drawn: brings the new row into view
                startEditing(added);
            } else if (Ui.isOver(mx, my, buttonX(1), buttonsY(), BUTTON_W, Ui.CONTROL_H)) {
                onClose();
            }
        }
        return true;
    }

    private void clickRow(MineTunerConfig config, int mx, int row) {
        boolean confirming = row == armed;
        armed = -1;
        if (mx >= copyX()) {
            if (confirming) {
                config.deleteProfile(row);
                config.save();
            } else if (mx < copyX() + COPY_W) {
                config.duplicateProfile(row);
                config.save();
            } else if (mx >= deleteX() && count() > 1) {
                armed = row;
                armedAt = System.nanoTime();
            }
        } else if (mx < innerX() + nameW()) {
            if (row == config.activeProfile) {
                startEditing(row);
            } else {
                config.switchProfile(row);
                config.save();
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        finishEditing();
        armed = -1;
        scroll = Math.max(0, scroll - (int) Math.round(verticalAmount * ROW_H));
        return true;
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
        else if (Keys.isEnter(event.key())) finishEditing();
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
}
