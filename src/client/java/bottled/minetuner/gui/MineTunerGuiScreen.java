package bottled.minetuner.gui;

import java.util.Map;
import java.util.HashMap;
import bottled.minetuner.hud.ListFade;
import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.Fade;
import bottled.minetuner.hud.SmartLists;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.gui.render.ListPreviewRenderer;
import bottled.minetuner.hud.LineCache;
import bottled.minetuner.hud.ListPositioner;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The editor: every list, draggable, a bar at the bottom, and a side
 * panel once a list is clicked.
 */
public class MineTunerGuiScreen extends Screen implements TextKeys.Clipboard {

    private final SidePanel sidePanel = new SidePanel(this);
    private final BottomBar bar = new BottomBar(List.of(
            new BottomBar.Button("bar.new_list", this::createList),
            new BottomBar.Button("bar.profiles", () -> go(new ProfilesScreen(new MineTunerGuiScreen()))),
            new BottomBar.Button("bar.stutters", () -> go(new StutterScreen())),
            new BottomBar.Button("bar.benchmarks", () -> go(new BenchmarkGuiScreen())),
            new BottomBar.Button("bar.more", () -> go(new SettingsScreen(new MineTunerGuiScreen())))));
    /** How solid a list the HUD leaves out is drawn here. */
    private static final float GHOST = 0.45f;
    /** Eases each list between solid and ghosted, by list id. */
    private final Map<Integer, Fade> solid = new HashMap<>();

    private boolean dragging = false;
    private boolean dragMoved = false;
    private int draggingListId = -1;
    private int dragOffsetX, dragOffsetY;
    private int dragLiveX, dragLiveY;
    private int dragBoxW, dragBoxH;
    private MineTunerConfig.SnapX dragSnapX = MineTunerConfig.SnapX.NONE;
    private MineTunerConfig.SnapY dragSnapY = MineTunerConfig.SnapY.NONE;

    public MineTunerGuiScreen() {
        super(Component.translatable("gui.minetuner.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Saves at once, so a crash right after editing can't lose the last tweak. */
    @Override
    public void onClose() {
        sidePanel.finishEditing();
        MineTunerConfig.getInstance().flushSave();
        super.onClose();
    }

    private void createList() {
        MineTunerConfig config = MineTunerConfig.getInstance();
        config.overlayEnabled = true; // a new list should be seen
        sidePanel.select(config.createList().id);
        config.save();
    }

    private void go(Screen next) {
        sidePanel.finishEditing();
        MineTunerConfig.getInstance().flushSave();
        minecraft.gui.setScreen(next);
    }

    /** Lists, unless they're all hidden. */
    private static List<MineTunerConfig.StatListConfig> visibleLists() {
        MineTunerConfig config = MineTunerConfig.getInstance();
        return config.overlayEnabled ? config.lists : List.of();
    }

    /** The key of the tag for a list the HUD is leaving out, or null if it shows. */
    private static String whyHidden(MineTunerConfig.StatListConfig list) {
        if (!list.visible) return "gui.minetuner.list.off";
        return SmartLists.hides(list) ? "gui.minetuner.list.hidden" : null;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        g.fill(0, 0, width, height, 0x40000000);

        LineCache.tickCache();

        if (dragging) {
            ListPreviewRenderer.drawSnapLines(g, width, height, dragSnapX, dragSnapY,
                    dragLiveX, dragLiveY, dragBoxW, dragBoxH);
        }
        bar.render(g, font, mx, my, width, height);
        for (MineTunerConfig.StatListConfig lc : visibleLists()) {
            boolean isBeingDragged = dragging && lc.id == draggingListId;
            String why = whyHidden(lc);
            float shown = solid.computeIfAbsent(lc.id, id -> new Fade()).step(why == null,
                    System.nanoTime() / 1_000_000, MineTunerConfig.getInstance().reduceMotion);
            ListFade.ghost(GHOST + (1f - GHOST) * shown);
            ListPreviewRenderer.drawList(g, font, lc, mx, my, isBeingDragged, dragLiveX, dragLiveY,
                    width, height);
            ListFade.end();
            if (why != null) {
                int[] b = getListBounds(lc);
                int bx = isBeingDragged ? dragLiveX : b[0], by = isBeingDragged ? dragLiveY : b[1];
                // Grey for switched off; blue for waiting on its conditions.
                int dot = lc.visible ? ModernPalette.ACCENT : ModernPalette.LABEL;
                Ui.badge(g, font, I18n.get(why), dot, bx, by, b[2], b[3], width);
            }
        }
        // Out of the way while a list is being moved.
        sidePanel.render(g, font, mx, my, width, height, dragging && dragMoved);

        super.extractRenderState(g);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int mx = (int) event.x();
        int my = (int) event.y();
        int btn = event.button();
        // Nothing else reacts until the list being moved is dropped.
        if (dragging) return true;
        if (btn == InputConstants.MOUSE_BUTTON_LEFT && sidePanel.click(mx, my)) return true;
        // The panel is on top: a right-click on it must not pick a list underneath.
        if (sidePanel.contains(mx, my)) return true;
        sidePanel.finishEditing();
        // Lists sit above the bar, so one parked under it can still be picked up and moved.
        if (pressList(mx, my, btn)) return true;
        if (btn == InputConstants.MOUSE_BUTTON_LEFT && bar.click(mx, my, width, height)) return true;
        sidePanel.select(-1); // a click on nothing puts the panel away
        return super.mouseClicked(event, doubleClick);
    }

    /**
     * Topmost first. A right press selects the list; a left press selects it on release,
     * unless it was dragged.
     */
    private boolean pressList(int mx, int my, int btn) {
        List<MineTunerConfig.StatListConfig> lists = visibleLists();
        for (int i = lists.size() - 1; i >= 0; i--) {
            MineTunerConfig.StatListConfig lc = lists.get(i);
            int[] b = getListBounds(lc);
            if (!Ui.isOver(mx, my, b[0], b[1], b[2], b[3])) continue;
            if (btn != InputConstants.MOUSE_BUTTON_LEFT) {
                sidePanel.select(lc.id);
            } else {
                dragging = true;
                dragMoved = false;
                draggingListId = lc.id;
                dragOffsetX = mx - b[0];
                dragOffsetY = my - b[1];
                dragLiveX = b[0];
                dragLiveY = b[1];
                dragBoxW = b[2];
                dragBoxH = b[3];
                dragSnapX = MineTunerConfig.SnapX.NONE;
                dragSnapY = MineTunerConfig.SnapY.NONE;
            }
            return true;
        }
        return false;
    }

    /** Ids of the lists under the cursor, topmost first. */
    private List<Integer> listsUnder(int mx, int my) {
        List<Integer> under = new java.util.ArrayList<>();
        for (MineTunerConfig.StatListConfig lc : visibleLists()) {
            int[] b = getListBounds(lc);
            if (Ui.isOver(mx, my, b[0], b[1], b[2], b[3])) under.add(0, lc.id);
        }
        return under;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (sidePanel.drag((int) event.x(), (int) event.y())) return true;
        if (dragging && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int mx = (int) event.x();
            int my = (int) event.y();
            dragMoved = true;
            // Stats tick while dragging, so the box's size can change under the cursor.
            MineTunerConfig.StatListConfig dragged = getListById(draggingListId);
            if (dragged != null) {
                int[] b = getListBounds(dragged);
                dragBoxW = b[2];
                dragBoxH = b[3];
            }
            int rawX = Math.max(0, Math.min(width - dragBoxW, mx - dragOffsetX));
            int rawY = Math.max(0, Math.min(height - dragBoxH, my - dragOffsetY));
            int[] snapped = applySnap(rawX, rawY, dragBoxW, dragBoxH);
            dragLiveX = snapped[0];
            dragLiveY = snapped[1];
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (sidePanel.scroll(mouseX, mouseY, verticalAmount)) return true;
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (sidePanel.release()) return true;
        if (dragging && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            MineTunerConfig.StatListConfig lc = getListById(draggingListId);
            if (lc != null && !dragMoved) {
                sidePanel.select(SelectionCycle.next(listsUnder((int) event.x(), (int) event.y()),
                        sidePanel.selectedId(), lc.id));
            }
            if (lc != null && dragMoved) { // a click that only selects must not re-snap the list
                lc.snapX = dragSnapX;
                lc.snapY = dragSnapY;
                snapToNearestCorner(lc, dragLiveX, dragLiveY, dragBoxW, dragBoxH);
            }
            dragging = false;
            draggingListId = -1;
            dragSnapX = MineTunerConfig.SnapX.NONE;
            dragSnapY = MineTunerConfig.SnapY.NONE;
            MineTunerConfig.getInstance().requestSave();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (sidePanel.keyPressed(event)) return true;
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (sidePanel.charTyped(event)) return true;
        return super.charTyped(event);
    }

    @Override
    public String readClipboard() {
        return minecraft.keyboardHandler.getClipboard();
    }

    @Override
    public void writeClipboard(String text) {
        minecraft.keyboardHandler.setClipboard(text);
    }

    private int[] applySnap(int bx, int by, int bw, int bh) {
        int cx = width / 2, cy = height / 2, snapThreshold = MineTunerConfig.DRAG_SNAP_PX;

        int snappedX = bx;
        dragSnapX = MineTunerConfig.SnapX.NONE;
        int bestDx = snapThreshold + 1;
        int d = Math.abs(bx - cx);
        if (d <= snapThreshold && d < bestDx) {
            bestDx = d;
            snappedX = cx;
            dragSnapX = MineTunerConfig.SnapX.LEFT_ON_CENTER;
        }
        d = Math.abs((bx + bw / 2) - cx);
        if (d <= snapThreshold && d < bestDx) {
            bestDx = d;
            snappedX = cx - bw / 2;
            dragSnapX = MineTunerConfig.SnapX.CENTER_ON_CENTER;
        }
        d = Math.abs((bx + bw) - cx);
        if (d <= snapThreshold && d < bestDx) {
            snappedX = cx - bw;
            dragSnapX = MineTunerConfig.SnapX.RIGHT_ON_CENTER;
        }

        int snappedY = by;
        dragSnapY = MineTunerConfig.SnapY.NONE;
        int bestDy = snapThreshold + 1;
        d = Math.abs(by - cy);
        if (d <= snapThreshold && d < bestDy) {
            bestDy = d;
            snappedY = cy;
            dragSnapY = MineTunerConfig.SnapY.TOP_ON_CENTER;
        }
        d = Math.abs((by + bh / 2) - cy);
        if (d <= snapThreshold && d < bestDy) {
            bestDy = d;
            snappedY = cy - bh / 2;
            dragSnapY = MineTunerConfig.SnapY.CENTER_ON_CENTER;
        }
        d = Math.abs((by + bh) - cy);
        if (d <= snapThreshold && d < bestDy) {
            snappedY = cy - bh;
            dragSnapY = MineTunerConfig.SnapY.BOTTOM_ON_CENTER;
        }

        return new int[]{snappedX, snappedY};
    }

    /**
     * Picks the nearest corner for (bx, by) and stores the offset from it as a
     * normalized fraction of screen size (anchorFracX/Y), the same representation
     * {@link MineTunerConfig.StatListConfig#anchorFracX} uses everywhere else.
     */
    private void snapToNearestCorner(MineTunerConfig.StatListConfig lc,
                                     int bx, int by, int boxW, int boxH) {
        boolean nearRight = (bx + boxW / 2) > width / 2;
        boolean nearBottom = (by + boxH / 2) > height / 2;
        int pixelDx, pixelDy;
        if (!nearRight && !nearBottom) {
            lc.anchorCorner = MineTunerConfig.Corner.TOP_LEFT;
            pixelDx = bx;
            pixelDy = by;
        } else if (nearRight && !nearBottom) {
            lc.anchorCorner = MineTunerConfig.Corner.TOP_RIGHT;
            pixelDx = width - (bx + boxW);
            pixelDy = by;
        } else if (!nearRight) {
            lc.anchorCorner = MineTunerConfig.Corner.BOTTOM_LEFT;
            pixelDx = bx;
            pixelDy = height - (by + boxH);
        } else {
            lc.anchorCorner = MineTunerConfig.Corner.BOTTOM_RIGHT;
            pixelDx = width - (bx + boxW);
            pixelDy = height - (by + boxH);
        }
        // width/height are never 0 for an open Screen, so no guard needed.
        lc.anchorFracX = pixelDx / (double) width;
        lc.anchorFracY = pixelDy / (double) height;
    }

    private int[] getListBounds(MineTunerConfig.StatListConfig lc) {
        int[] size = ListPreviewRenderer.computeBoxSize(font, lc);
        int[] pos = ListPositioner.getPosition(lc, width, height, size[0], size[1]);
        return new int[]{pos[0], pos[1], size[0], size[1]};
    }

    private MineTunerConfig.StatListConfig getListById(int id) {
        for (MineTunerConfig.StatListConfig lc : MineTunerConfig.getInstance().lists)
            if (lc.id == id) return lc;
        return null;
    }
}
