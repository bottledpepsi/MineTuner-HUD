package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.EditBuffer;
import bottled.minetuner.core.Keys;
import bottled.minetuner.gui.panel.*;
import bottled.minetuner.gui.render.ListPreviewRenderer;
import bottled.minetuner.gui.render.PanelChrome;
import bottled.minetuner.gui.render.PanelTransition;
import bottled.minetuner.hud.LineCache;
import bottled.minetuner.hud.ListPositioner;
import bottled.minetuner.hud.TemplateEngine;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.List;


public class MineTunerGuiScreen extends Screen {

    /**
     * Max length of a list/theme name, in code points.
     */
    private static final int RENAME_MAX_CODE_POINTS = 32;
    /**
     * Max length of a template line, in code points (higher: lines mix text and tokens).
     */
    private static final int TEMPLATE_LINE_MAX_CODE_POINTS = 200;
    /**
     * Category-expansion/scroll state for the redesigned {@link ReorderPanel}.
     */
    private final ReorderPanel.UiState reorderUiState = new ReorderPanel.UiState();
    /**
     * Render-only transition state for popup and nested-panel navigation.
     */
    private final PanelTransition panelTransition = new PanelTransition();
    private boolean dragging = false;
    private int draggingListId = -1;
    private int dragOffsetX, dragOffsetY;
    private int dragLiveX, dragLiveY;
    private int dragBoxW, dragBoxH;
    private MineTunerConfig.SnapX dragSnapX = MineTunerConfig.SnapX.NONE;
    private MineTunerConfig.SnapY dragSnapY = MineTunerConfig.SnapY.NONE;
    private MenuKind menuKind = MenuKind.NONE;
    private int menuListId = -1;
    private int menuX, menuY;
    private boolean reorderOpen = false;
    /**
     * Which stat's settings panel is open (null = reorder panel showing).
     */
    private MineTunerConfig.Stat statSettingsStat = null;
    private EditBuffer renameBuffer = new EditBuffer(RENAME_MAX_CODE_POINTS);
    /**
     * Inline error shown inside the rename box (e.g. a rejected theme name);
     * null = no error. Cleared whenever the box is opened or successfully closed.
     */
    private String renameErrorHint = null;
    /**
     * True when the rename box was opened from the Appearance panel, so closing it
     * returns THERE instead of dropping the user on the raw canvas — matching how
     * theme naming already returns to the Theme panel.
     */
    private boolean renameFromAppearance = false;
    /**
     * Set on the first outside click while the rename/template buffer holds
     * uncommitted text; the NEXT outside click actually discards. A single stray
     * click used to vaporize a (possibly 200-codepoint) template line instantly.
     */
    private boolean renameConfirmDiscard = false;
    private boolean templateConfirmDiscard = false;
    private String renameOriginal = "";
    private String templateOriginal = "";
    /**
     * Whether the template line list (one row per templateLines entry, plus an
     * "add new line" row and a "back" row) is the currently open menu panel.
     */
    private boolean templateListOpen = false;
    /**
     * Index into templateLines being text-edited, or -1 when the line list itself
     * (not a specific line) is what's open, or when nothing template-related is open.
     */
    private int templateEditIndex = -1;
    private EditBuffer templateEditBuffer = new EditBuffer(TEMPLATE_LINE_MAX_CODE_POINTS);
    /**
     * True when the Appearance sub-panel (rename, background, shadow, color/scale,
     * snap settings) is the currently open menu panel.
     */
    private boolean appearanceOpen = false;
    private boolean colorScaleOpen = false;
    private boolean themeOpen = false;
    /**
     * True when the rename-style text box currently open is prompting for a NEW
     * theme name (Theme panel's "+ Save as new theme" row) rather than a list
     * rename — same MenuKind.RENAME / renameBuffer machinery, just a different
     * confirm action in keyPressed().
     */
    private boolean namingNewTheme = false;
    /**
     * Whether the per-stat custom-threshold sub-panel is open (opened from the
     * ⚙ cog on a stat's settings panel via StatSettingsPanel.ClickResult.OPEN_THRESHOLDS).
     */
    private boolean thresholdPanelOpen = false;
    /**
     * Confirm deletion panel
     */
    private boolean deletePanelOpen = false;

    public MineTunerGuiScreen() {
        super(Component.translatable("gui.minetuner.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /**
     * Force-save on close as a safety net (flushing any debounced change early),
     * so a crash right after editing can't lose the last second of tweaks.
     */
    @Override
    public void onClose() {
        MineTunerConfig.getInstance().flushSave();
        super.onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX();
        int my = g.mouseY();
        g.fill(0, 0, width, height, 0x80000000);

        LineCache.tickCache();

        MineTunerConfig root = MineTunerConfig.getInstance();
        var font = this.font;

        if (root.lists.isEmpty()) {
            g.centeredText(font, "§7" + I18n.get("gui.minetuner.no_lists"),
                    width / 2, height / 2 - 6, 0xFFAAAAAA);
        }

        if (dragging) {
            ListPreviewRenderer.drawSnapLines(g, width, height, dragSnapX, dragSnapY,
                    dragLiveX, dragLiveY, dragBoxW, dragBoxH);
        }

        for (MineTunerConfig.StatListConfig lc : root.lists) {
            boolean isBeingDragged = dragging && lc.id == draggingListId;
            ListPreviewRenderer.drawList(g, font, lc, mx, my, isBeingDragged, dragLiveX, dragLiveY,
                    width, height);
        }

        g.centeredText(font, "§7" + I18n.get("gui.minetuner.hint"),
                width / 2, height - 14, 0xFFAAAAAA);

        PanelRoute route = activePanelRoute();
        panelTransition.updateRoute(route.signature(statSettingsStat));
        if (route != PanelRoute.NONE) panelTransition.push(g, menuX, menuY);

        if (menuKind == MenuKind.LIST_CONTEXT) {
            MineTunerConfig.StatListConfig lc = getListById(menuListId);
            if (lc == null) menuKind = MenuKind.NONE;
            else ListContextMenuPanel.render(g, font, mx, my, menuX, menuY, width, height, lc,
                    panelTransition.progress());
        } else if (menuKind == MenuKind.EMPTY_SPACE) {
            EmptySpaceMenuPanel.render(g, font, mx, my, menuX, menuY, width, height);
        } else if (menuKind == MenuKind.RENAME) {
            RenameBoxPanel.render(g, font, menuX, menuY, width, height, renameBuffer, renameErrorHint);
        } else if (menuKind == MenuKind.TEMPLATE_EDIT) {
            TemplateListPanel.renderEditBox(g, font, menuX, menuY, width, height,
                    templateEditIndex, templateEditBuffer);
        } else if (deletePanelOpen) {
            MineTunerConfig.StatListConfig lc = getListById(menuListId);
            if (lc == null) {
                deletePanelOpen = false;
                menuKind = MenuKind.NONE;
            } else {
                DeletePanel.render(g, font, mx, my, menuX, menuY, width, height, lc);
            }
        } else if (colorScaleOpen) {
            MineTunerConfig.StatListConfig lc = getListById(menuListId);
            if (lc == null) colorScaleOpen = false;
            else ColorScalePanel.render(g, font, mx, my, menuX, menuY, width, height, lc);
        } else if (themeOpen) {
            MineTunerConfig.StatListConfig lc = getListById(menuListId);
            if (lc == null) themeOpen = false;
            else ThemePanel.render(g, font, mx, my, menuX, menuY, width, height, root, lc);
        } else if (appearanceOpen) {
            MineTunerConfig.StatListConfig lc = getListById(menuListId);
            if (lc == null) appearanceOpen = false;
            else AppearancePanel.render(g, font, mx, my, menuX, menuY, width, height, lc);
        } else if (reorderOpen && statSettingsStat != null && thresholdPanelOpen) {
            MineTunerConfig.StatListConfig lc = getListById(menuListId);
            if (lc == null) {
                thresholdPanelOpen = false;
            } else {
                MineTunerConfig.ThresholdSettings ts = lc.getThreshold(statSettingsStat);
                if (ts == null) thresholdPanelOpen = false;
                else ThresholdPanel.render(g, font, mx, my, menuX, menuY, width, height, lc, statSettingsStat, ts);
            }
        } else if (reorderOpen && statSettingsStat != null) {
            MineTunerConfig.StatListConfig lc = getListById(menuListId);
            if (lc == null) statSettingsStat = null;
            else StatSettingsPanel.render(g, font, mx, my, menuX, menuY, width, height, lc, statSettingsStat);
        } else if (reorderOpen) {
            MineTunerConfig.StatListConfig lc = getListById(menuListId);
            if (lc == null) reorderOpen = false;
            else ReorderPanel.render(g, font, mx, my, menuX, menuY, width, height, lc, reorderUiState);
        } else if (templateListOpen) {
            MineTunerConfig.StatListConfig lc = getListById(menuListId);
            if (lc == null) templateListOpen = false;
            else TemplateListPanel.render(g, font, mx, my, menuX, menuY, width, height, lc);
        }

        if (route != PanelRoute.NONE) panelTransition.pop(g);

        super.extractRenderState(g);
    }

    // --- Rendering ---

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int mx = (int) event.x();
        int my = (int) event.y();
        int btn = event.button();

        // A list drag is in progress: swallow every press (including a stray
        // right-click) until mouseReleased resolves the move. Previously a
        // right-click here opened a context menu mid-drag, leaving the drag
        // ghost + snap lines alive under the open menu and the pending release
        // still snapping+saving the move underneath it.
        if (dragging) return true;

        MineTunerConfig root = MineTunerConfig.getInstance();

        // Dispatch on the SAME route the render pass and transition tracker use —
        // one source of truth for which panel is open and its priority. The old
        // hand-maintained if-chain here had a DIFFERENT priority order than
        // rendering (e.g. TEMPLATE_LIST before COLOR_SCALE), a silent divergence.
        if (handleActivePanelRouteClick(mx, my, root)) return true;

        if (handleListAreaPress(mx, my, btn, root)) return true;

        if (btn == InputConstants.MOUSE_BUTTON_RIGHT) {
            menuKind = MenuKind.EMPTY_SPACE;
            menuX = mx;
            menuY = my;
            return true;
        }

        return super.mouseClicked(event, doubleClick);
    }

    /**
     * Handles a click while any editor popup is open, one handler per panel
     * route. Returns true when the click was consumed — popups swallow every
     * press, inside or outside them; false when no popup is open and the
     * caller should fall through to list/empty-space hit testing.
     */
    private boolean handleActivePanelRouteClick(int mx, int my, MineTunerConfig root) {
        return switch (activePanelRoute()) {
            case RENAME -> handleRenameRouteClick(mx, my);
            case TEMPLATE_EDIT -> handleTemplateEditRouteClick(mx, my);
            case LIST_CONTEXT -> handleListContextRouteClick(mx, my);
            case EMPTY_SPACE -> handleEmptySpaceRouteClick(mx, my, root);
            case DELETE -> handleDeleteRouteClick(mx, my);
            case TEMPLATE_LIST -> handleTemplateListRouteClick(mx, my);
            case COLOR_SCALE -> handleColorScaleRouteClick(mx, my, root);
            case THEME -> handleThemeRouteClick(mx, my, root);
            case APPEARANCE -> handleAppearanceRouteClick(mx, my);
            case THRESHOLDS -> handleThresholdsRouteClick(mx, my);
            case STAT_SETTINGS -> handleStatSettingsRouteClick(mx, my);
            case REORDER -> handleReorderRouteClick(mx, my);
            case NONE -> false; // no popup open: fall through to list/empty-space hit testing.
        };
    }

    private boolean handleRenameRouteClick(int mx, int my) {
        if (isInsideRenameBox(mx, my)) return true; // clicks inside the box keep focus
        if (!renameConfirmDiscard && hasUncommittedRenameText()) {
            // First outside click with uncommitted text: warn, stay open.
            renameConfirmDiscard = true;
            renameErrorHint = I18n.get("gui.minetuner.rename.discard");
            return true;
        }
        closeRename(false);
        return true;
    }

    private boolean handleTemplateEditRouteClick(int mx, int my) {
        if (isInsideTemplateEditBox(mx, my)) return true;
        if (!templateConfirmDiscard && hasUncommittedTemplateText()) {
            templateConfirmDiscard = true;
            return true;
        }
        closeTemplateEdit(false);
        return true;
    }

    private boolean handleListContextRouteClick(int mx, int my) {
        MineTunerConfig.StatListConfig lc = getListById(menuListId);
        if (lc != null && ListContextMenuPanel.isInside(mx, my, menuX, menuY, width, height))
            handleListContextMenuClick(mx, my, lc);
        else menuKind = MenuKind.NONE;
        return true;
    }

    private boolean handleEmptySpaceRouteClick(int mx, int my, MineTunerConfig root) {
        if (EmptySpaceMenuPanel.isInside(mx, my, menuX, menuY, width, height))
            handleEmptySpaceMenuClick(mx, my, root);
        else menuKind = MenuKind.NONE;
        return true;
    }

    private boolean handleDeleteRouteClick(int mx, int my) {
        MineTunerConfig.StatListConfig lc = getListById(menuListId);
        if (lc != null && DeletePanel.isInside(mx, my, menuX, menuY, width, height))
            handleDeletePanelClick(mx, my, lc);
        else deletePanelOpen = false;
        return true;
    }

    private boolean handleTemplateListRouteClick(int mx, int my) {
        MineTunerConfig.StatListConfig lc = getListById(menuListId);
        if (lc != null && TemplateListPanel.isInside(mx, my, menuX, menuY, width, height, lc))
            handleTemplateListPanelClick(mx, my, lc);
        else templateListOpen = false;
        return true;
    }

    private boolean handleColorScaleRouteClick(int mx, int my, MineTunerConfig root) {
        MineTunerConfig.StatListConfig lc = getListById(menuListId);
        if (lc != null && ColorScalePanel.isInside(mx, my, menuX, menuY, width, height)) {
            boolean back = ColorScalePanel.handleClick(mx, my, menuX, menuY, width, height, lc, root);
            if (back) {
                colorScaleOpen = false;
                appearanceOpen = true;
            }
        } else {
            colorScaleOpen = false;
            appearanceOpen = true; // click outside -> back to Appearance, since Color/Scale nests inside it.
        }
        return true;
    }

    private boolean handleThemeRouteClick(int mx, int my, MineTunerConfig root) {
        MineTunerConfig.StatListConfig lc = getListById(menuListId);
        if (lc != null && ThemePanel.isInside(mx, my, menuX, menuY, width, height, root)) {
            handleThemePanelClick(mx, my, root, lc);
        } else {
            themeOpen = false;
            appearanceOpen = true; // click outside -> back to Appearance, since Theme nests inside it.
        }
        return true;
    }

    private boolean handleAppearanceRouteClick(int mx, int my) {
        MineTunerConfig.StatListConfig lc = getListById(menuListId);
        if (lc != null && AppearancePanel.isInside(mx, my, menuX, menuY, width, height))
            handleAppearancePanelClick(mx, my, lc);
        else appearanceOpen = false;
        return true;
    }

    private boolean handleThresholdsRouteClick(int mx, int my) {
        MineTunerConfig.StatListConfig lc = getListById(menuListId);
        if (lc != null) {
            if (ThresholdPanel.isInside(mx, my, menuX, menuY, width, height, font)) {
                handleThresholdPanelClick(mx, my, lc);
            } else {
                thresholdPanelOpen = false; // click outside -> back to stat settings.
            }
        }
        return true;
    }

    private boolean handleStatSettingsRouteClick(int mx, int my) {
        MineTunerConfig.StatListConfig lc = getListById(menuListId);
        if (lc != null) {
            if (StatSettingsPanel.isInside(mx, my, menuX, menuY, width, height, statSettingsStat)) {
                handleStatSettingsPanelClick(mx, my, lc);
            } else {
                statSettingsStat = null; // click outside -> back to reorder.
            }
        }
        return true;
    }

    private boolean handleReorderRouteClick(int mx, int my) {
        MineTunerConfig.StatListConfig lc = getListById(menuListId);
        if (lc != null && ReorderPanel.isInside(mx, my, menuX, menuY, width, height, lc, reorderUiState)) {
            handleReorderPanelClick(mx, my, lc);
        } else {
            reorderOpen = false;
            statSettingsStat = null;
        }
        return true;
    }

    /**
     * Topmost-first hit test over the rendered lists: a left-press starts a
     * drag, a right-press opens the list context menu. Returns false when no
     * list was under the cursor so the caller can handle empty-space clicks.
     */
    private boolean handleListAreaPress(int mx, int my, int btn, MineTunerConfig root) {
        List<MineTunerConfig.StatListConfig> lists = root.lists;
        for (int i = lists.size() - 1; i >= 0; i--) {
            MineTunerConfig.StatListConfig lc = lists.get(i);
            int[] b = getListBounds(lc);
            if (!PanelChrome.isHoveringBox(mx, my, b[0], b[1], b[2], b[3])) continue;
            if (btn == InputConstants.MOUSE_BUTTON_LEFT) {
                dragging = true;
                draggingListId = lc.id;
                dragOffsetX = mx - b[0];
                dragOffsetY = my - b[1];
                dragLiveX = b[0];
                dragLiveY = b[1];
                dragBoxW = b[2];
                dragBoxH = b[3];
                dragSnapX = MineTunerConfig.SnapX.NONE;
                dragSnapY = MineTunerConfig.SnapY.NONE;
                return true;
            } else if (btn == InputConstants.MOUSE_BUTTON_RIGHT) {
                menuKind = MenuKind.LIST_CONTEXT;
                menuListId = lc.id;
                menuX = mx;
                menuY = my;
                return true;
            }
        }
        return false;
    }

    // --- Mouse events ---

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int mx = (int) event.x();
            int my = (int) event.y();
            // Keep the drag box size live: stats tick while dragging, so a list's
            // width/height changes mid-drag and clamping/snap lines must follow.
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
        if (reorderOpen && statSettingsStat == null) {
            MineTunerConfig.StatListConfig lc = getListById(menuListId);
            if (lc != null && ReorderPanel.scrollBy(mouseX, mouseY, verticalAmount,
                    menuX, menuY, width, height, lc, reorderUiState)) {
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            MineTunerConfig.StatListConfig lc = getListById(draggingListId);
            if (lc != null) {
                lc.snapX = dragSnapX;
                lc.snapY = dragSnapY;
                snapToNearestCorner(lc, dragLiveX, dragLiveY, dragBoxW, dragBoxH);
            }
            dragging = false;
            draggingListId = -1;
            dragSnapX = MineTunerConfig.SnapX.NONE;
            dragSnapY = MineTunerConfig.SnapY.NONE;
            MineTunerConfig.getInstance().requestSave(); // debounced: drags can fire in quick succession

            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        if (menuKind == MenuKind.RENAME) {
            if (keyCode == Keys.ESCAPE) {
                closeRename(false);
                return true;
            }
            if (Keys.isEnter(keyCode)) {
                if (namingNewTheme) {
                    String trimmed = renameBuffer.toString().trim();
                    boolean saved = !trimmed.isEmpty()
                            && MineTunerConfig.getInstance().saveTheme(trimmed, getListById(menuListId));
                    if (saved) {
                        MineTunerConfig.getInstance().requestSave();
                        closeRename(true);
                    } else {
                        // Stay in the box and show WHY the name was rejected,
                        // instead of closing silently as if it had worked.
                        renameErrorHint = I18n.get(trimmed.isEmpty()
                                ? "gui.minetuner.rename.empty"
                                : "gui.minetuner.theme.save_name_taken", trimmed);
                    }
                } else {
                    closeRename(true);
                }
                return true;
            }
            if (keyCode == Keys.BACKSPACE) {
                renameBuffer.backspace();
                return true;
            }
            return handleTextEditKeys(renameBuffer, event) || true;
        }
        if (menuKind == MenuKind.TEMPLATE_EDIT) {
            if (keyCode == Keys.ESCAPE) {
                closeTemplateEdit(false);
                return true;
            }
            if (Keys.isEnter(keyCode)) {
                closeTemplateEdit(true);
                return true;
            }
            if (keyCode == Keys.BACKSPACE) {
                templateEditBuffer.backspace();
                return true;
            }
            return handleTextEditKeys(templateEditBuffer, event) || true;
        }
        if (reorderOpen && statSettingsStat == null && reorderUiState.isSearchFocused()) {
            // The search field lives inside ReorderPanel's own row layout rather
            // than a MenuKind case (see ReorderPanel.UiState's doc). Same
            // Escape-to-unfocus / Enter-to-confirm / Backspace pattern as
            // RENAME and TEMPLATE_EDIT above, just against reorderUiState
            // instead of a local StringBuilder field.
            if (keyCode == Keys.ESCAPE || Keys.isEnter(keyCode)) {
                reorderUiState.toggleSearchFocus();
                return true;
            }
            if (keyCode == Keys.BACKSPACE) {
                reorderUiState.backspaceSearch();
                return true;
            }
            if (handleTextEditKeys(reorderUiState.searchBuffer(), event)) return true;
            return true;
        }
        if (keyCode == Keys.ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        int codepoint = event.codepoint();
        // EditBuffer appends whole code points (so emoji are never split into a lone
        // surrogate) and enforces its cap in code points; control characters are ignored.
        if (menuKind == MenuKind.RENAME) {
            renameBuffer.appendCodePoint(codepoint);
            return true;
        }
        if (menuKind == MenuKind.TEMPLATE_EDIT) {
            templateEditBuffer.appendCodePoint(codepoint);
            return true;
        }
        if (reorderOpen && statSettingsStat == null && reorderUiState.isSearchFocused()) {
            reorderUiState.appendSearch(codepoint);
            return true;
        }
        return super.charTyped(event);
    }

    private void handleListContextMenuClick(int mx, int my, MineTunerConfig.StatListConfig lc) {
        int idx = ListContextMenuPanel.rowAt(mx, my, menuX, menuY, width, height);
        if (idx < 0) return;

        MineTunerConfig root = MineTunerConfig.getInstance();
        menuKind = MenuKind.NONE;

        switch (idx) {
            case ListContextMenuPanel.LM_STATS -> {
                if (lc.useTemplate) {
                    templateListOpen = true;
                    templateEditIndex = -1;
                    TemplateListPanel.clear(lc.id); // never reopen with a delete already armed
                } else {
                    reorderOpen = true;
                    reorderUiState.reset();
                }
            }
            case ListContextMenuPanel.LM_APPEARANCE -> appearanceOpen = true;
            case ListContextMenuPanel.LM_DUPLICATE -> {
                root.duplicateList(lc.id);
                root.save();
            }
            case ListContextMenuPanel.LM_DELETE -> {
                deletePanelOpen = true;
                reorderOpen = false;
                statSettingsStat = null;
                thresholdPanelOpen = false;
                templateListOpen = false;
                appearanceOpen = false;
                colorScaleOpen = false;
                themeOpen = false;
                namingNewTheme = false;
            }
        }
    }

    private void handleEmptySpaceMenuClick(int mx, int my, MineTunerConfig root) {
        int row = EmptySpaceMenuPanel.rowAt(mx, my, menuX, menuY, width, height);
        if (row == EmptySpaceMenuPanel.ROW_CREATE_LIST) {
            MineTunerConfig.StatListConfig nl = root.createList();
            // "Here" means the ORIGINAL right-click point (menuX/menuY), not the
            // confirm click on the menu row. Anchored top-left at that point — the
            // old snapToNearestCorner(..., 0, 0) call selected a corner from a
            // zero-sized box and clobbered createList's diagonal stagger anchors.
            nl.anchorCorner = MineTunerConfig.Corner.TOP_LEFT;
            nl.anchorFracX = Math.max(0.0, Math.min(1.0, (double) menuX / width));
            nl.anchorFracY = Math.max(0.0, Math.min(1.0, (double) menuY / height));
            nl.snapX = MineTunerConfig.SnapX.NONE;
            nl.snapY = MineTunerConfig.SnapY.NONE;
            root.save();
        }
        menuKind = MenuKind.NONE;
    }

    private void handleAppearancePanelClick(int mx, int my, MineTunerConfig.StatListConfig lc) {
        int idx = AppearancePanel.rowAt(mx, my, menuX, menuY, width, height);
        if (idx < 0) return;

        MineTunerConfig root = MineTunerConfig.getInstance();

        switch (idx) {
            case AppearancePanel.AP_RENAME -> {
                appearanceOpen = false;
                menuKind = MenuKind.RENAME;
                renameFromAppearance = true; // closing returns here, not to the canvas
                renameConfirmDiscard = false;
                renameOriginal = lc.displayName();
                renameErrorHint = null;
                renameBuffer = new EditBuffer(RENAME_MAX_CODE_POINTS, lc.displayName());
            }
            case AppearancePanel.AP_BG -> {
                lc.showBackground = !lc.showBackground;
                root.requestSave();
            }
            case AppearancePanel.AP_SHADOW -> {
                lc.textShadow = !lc.textShadow;
                root.requestSave();
            }
            case AppearancePanel.AP_COLOR_SCALE -> {
                appearanceOpen = false;
                colorScaleOpen = true;
            }
            case AppearancePanel.AP_THEME -> {
                appearanceOpen = false;
                themeOpen = true;
            }
            case AppearancePanel.AP_TEMPLATE_MODE -> {
                lc.useTemplate = !lc.useTemplate;
                root.requestSave();
            }
            case AppearancePanel.AP_BACK -> {
                appearanceOpen = false;
                menuKind = MenuKind.LIST_CONTEXT;
            }
        }
    }

    private void handleThemePanelClick(int mx, int my, MineTunerConfig root, MineTunerConfig.StatListConfig lc) {
        ThemePanel.ClickResult result = ThemePanel.handleClick(mx, my, menuX, menuY, width, height, root, lc);
        switch (result.kind()) {
            case BACK -> {
                themeOpen = false;
                appearanceOpen = true; // Theme nests inside Appearance, so Back returns there.
            }
            case PROMPT_SAVE -> {
                themeOpen = false;
                namingNewTheme = true;
                menuKind = MenuKind.RENAME;
                renameFromAppearance = false;
                renameConfirmDiscard = false;
                renameOriginal = "";
                renameErrorHint = null;
                renameBuffer = new EditBuffer(RENAME_MAX_CODE_POINTS);
            }
            case NONE -> { /** apply/delete already applied inside handleClick. */}
        }
    }

    // --- Rename / template-edit lifecycle helpers ---

    private boolean isInsideRenameBox(int mx, int my) {
        return RenameBoxPanel.isInside(mx, my, menuX, menuY, width, height, renameErrorHint);
    }

    private boolean isInsideTemplateEditBox(int mx, int my) {
        return TemplateListPanel.isInsideEditBox(mx, my, menuX, menuY, width, height);
    }

    private boolean hasUncommittedRenameText() {
        return !renameBuffer.toString().equals(renameOriginal);
    }

    private boolean hasUncommittedTemplateText() {
        if (templateEditIndex < 0) return false;
        MineTunerConfig.StatListConfig lc = getListById(menuListId);
        if (lc == null || templateEditIndex >= lc.templateLines.size()) return false;
        return !templateEditBuffer.toString().equals(templateOriginal);
    }

    /**
     * Closes the rename box. {@code commit} is false for Esc/click-outside discards.
     * Returns to the panel it was opened from (Appearance for list renames, Theme for
     * new-theme naming) instead of dropping the user on the raw canvas.
     */
    private void closeRename(boolean commit) {
        if (commit && !namingNewTheme) {
            MineTunerConfig.StatListConfig lc = getListById(menuListId);
            // An empty name keeps the current one rather than silently resetting it
            // to "List N" — an accidental Enter with an empty box is not destructive.
            String trimmed = renameBuffer.toString().trim();
            if (lc != null && !trimmed.isEmpty()) lc.name = trimmed;
            MineTunerConfig.getInstance().requestSave();
        }
        boolean wasThemeNaming = namingNewTheme;
        boolean wasFromAppearance = renameFromAppearance;
        namingNewTheme = false;
        renameFromAppearance = false;
        renameConfirmDiscard = false;
        renameErrorHint = null;
        menuKind = MenuKind.NONE;
        if (wasThemeNaming) themeOpen = true; // return to the Theme panel to see the (new) entry.
        else if (wasFromAppearance) appearanceOpen = true;
    }

    /**
     * Closes the template line editor; commit=false discards the buffer.
     */
    private void closeTemplateEdit(boolean commit) {
        if (commit) {
            MineTunerConfig.StatListConfig lc = getListById(menuListId);
            if (lc != null && templateEditIndex >= 0 && templateEditIndex < lc.templateLines.size()) {
                lc.templateLines.set(templateEditIndex, templateEditBuffer.toString());
                MineTunerConfig.getInstance().requestSave();
                TemplateEngine.invalidate(lc.id);
            }
        }
        templateEditIndex = -1;
        templateConfirmDiscard = false;
        templateOriginal = "";
        menuKind = MenuKind.NONE;
        templateListOpen = true; // return to the line list to keep editing other lines.
    }

    /**
     * Closes every panel at once — the single copy of what used to be an 8-field
     * reset pasted at every "everything goes away" site.
     */
    private void closeAllPanels() {
        reorderOpen = false;
        statSettingsStat = null;
        thresholdPanelOpen = false;
        templateListOpen = false;
        appearanceOpen = false;
        colorScaleOpen = false;
        themeOpen = false;
        namingNewTheme = false;
        renameFromAppearance = false;
        renameConfirmDiscard = false;
        templateConfirmDiscard = false;
        deletePanelOpen = false;
        menuKind = MenuKind.NONE;
        renameErrorHint = null;
    }

    /**
     * Shared caret/clipboard key handling for every EditBuffer-backed text field
     * (rename box, template line editor, reorder search): arrows, Home/End,
     * forward-delete and Ctrl+A/C/V/X. Returns false when the key isn't one of
     * these, letting each caller fall through to its own Enter/Escape handling.
     */
    private boolean handleTextEditKeys(EditBuffer buffer, KeyEvent event) {
        int keyCode = event.key();
        int modifiers = event.modifiers();
        boolean shift = (modifiers & Keys.MOD_SHIFT) != 0;
        if ((modifiers & Keys.MOD_CONTROL) != 0) {
            switch (keyCode) {
                case Keys.A -> buffer.selectAll();
                case Keys.C -> setClipboard(buffer.copy());
                case Keys.X -> setClipboard(buffer.cut());
                case Keys.V -> buffer.paste(getClipboard());
                default -> {
                    return false;
                }
            }
            return true;
        }
        switch (keyCode) {
            case Keys.LEFT -> buffer.moveCursor(-1, shift);
            case Keys.RIGHT -> buffer.moveCursor(1, shift);
            case Keys.HOME -> {
                if (shift) buffer.moveCursor(-buffer.cursor(), true);
                else buffer.home();
            }
            case Keys.END -> {
                if (shift) buffer.moveCursor(buffer.length() - buffer.cursor(), true);
                else buffer.end();
            }
            case Keys.DELETE -> buffer.deleteForward();
            default -> {
                return false;
            }
        }
        return true;
    }

    private String getClipboard() {
        return minecraft.keyboardHandler.getClipboard();
    }

    private void setClipboard(String value) {
        minecraft.keyboardHandler.setClipboard(value);
    }

    private void handleReorderPanelClick(int mx, int my, MineTunerConfig.StatListConfig lc) {
        MineTunerConfig.Stat clickedCog = ReorderPanel.handleClick(mx, my, menuX, menuY, width, height, lc, reorderUiState,
                () -> {
                    reorderOpen = false;
                    statSettingsStat = null;
                    thresholdPanelOpen = false;
                    menuKind = MenuKind.LIST_CONTEXT;
                });
        if (clickedCog != null) {
            statSettingsStat = clickedCog;
        }
    }

    private void handleStatSettingsPanelClick(int mx, int my, MineTunerConfig.StatListConfig lc) {
        if (statSettingsStat == null) return;
        StatSettingsPanel.ClickResult result =
                StatSettingsPanel.handleClick(mx, my, menuX, menuY, width, height, lc, statSettingsStat);
        switch (result) {
            case OPEN_THRESHOLDS -> thresholdPanelOpen = true;
            case BACK -> statSettingsStat = null; // back to reorder panel.
            case HANDLED, NONE -> { /** no state transition. */}
        }
    }

    private void handleThresholdPanelClick(int mx, int my, MineTunerConfig.StatListConfig lc) {
        if (statSettingsStat == null) return;
        MineTunerConfig.ThresholdSettings ts = lc.getThreshold(statSettingsStat);
        if (ts == null) {
            thresholdPanelOpen = false;
            return;
        }

        boolean back = ThresholdPanel.handleClick(mx, my, menuX, menuY, width, height, font,
                statSettingsStat, ts, MineTunerConfig.getInstance());
        if (back) thresholdPanelOpen = false;
    }

    private void handleTemplateListPanelClick(int mx, int my, MineTunerConfig.StatListConfig lc) {
        TemplateListPanel.ClickResult result =
                TemplateListPanel.handleClick(mx, my, menuX, menuY, width, height, lc);
        switch (result.kind()) {
            case CLOSED -> templateListOpen = false;
            case EDIT_LINE -> {
                templateEditIndex = result.editIndex();
                templateOriginal = lc.templateLines.get(result.editIndex());
                templateConfirmDiscard = false;
                templateEditBuffer = new EditBuffer(TEMPLATE_LINE_MAX_CODE_POINTS, lc.templateLines.get(result.editIndex()));
                menuKind = MenuKind.TEMPLATE_EDIT;
            }
            case NONE -> { /** add/remove already applied inside handleClick. */}
        }
    }

    private void handleDeletePanelClick(int mx, int my, MineTunerConfig.StatListConfig lc) {
        int idx = DeletePanel.rowAt(mx, my, menuX, menuY, width, height);
        if (idx < 0) return;

        MineTunerConfig root = MineTunerConfig.getInstance();

        switch (idx) {
            case DeletePanel.LM_CANCELBUTTON -> {
                deletePanelOpen = false;
                menuKind = MenuKind.LIST_CONTEXT;
            }

            case DeletePanel.LM_DELETEBUTTON -> {
                root.removeList(lc.id);
                root.save();
                closeAllPanels();
            }
        }
    }

    private int[] applySnap(int bx, int by, int bw, int bh) {
        int cx = width / 2, cy = height / 2, snapThreshold = MineTunerConfig.getInstance().dragSnapThresholdPx;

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

    // --- Snap helpers ---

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

    // --- Utility ---

    private MineTunerConfig.StatListConfig getListById(int id) {
        for (MineTunerConfig.StatListConfig lc : MineTunerConfig.getInstance().lists)
            if (lc.id == id) return lc;
        return null;
    }

    /**
     * The single panel currently visible in the editor's mutually-exclusive popup stack.
     */
    private PanelRoute activePanelRoute() {
        if (menuKind == MenuKind.LIST_CONTEXT) return PanelRoute.LIST_CONTEXT;
        if (menuKind == MenuKind.EMPTY_SPACE) return PanelRoute.EMPTY_SPACE;
        if (menuKind == MenuKind.RENAME) return PanelRoute.RENAME;
        if (menuKind == MenuKind.TEMPLATE_EDIT) return PanelRoute.TEMPLATE_EDIT;
        if (deletePanelOpen) return PanelRoute.DELETE;
        if (colorScaleOpen) return PanelRoute.COLOR_SCALE;
        if (themeOpen) return PanelRoute.THEME;
        if (appearanceOpen) return PanelRoute.APPEARANCE;
        if (reorderOpen && statSettingsStat != null && thresholdPanelOpen) return PanelRoute.THRESHOLDS;
        if (reorderOpen && statSettingsStat != null) return PanelRoute.STAT_SETTINGS;
        if (reorderOpen) return PanelRoute.REORDER;
        if (templateListOpen) return PanelRoute.TEMPLATE_LIST;
        return PanelRoute.NONE;
    }

    /**
     * Which top-level popup (if any) is open.
     */
    private enum MenuKind {NONE, LIST_CONTEXT, EMPTY_SPACE, RENAME, TEMPLATE_EDIT}

    private enum PanelRoute {
        NONE, LIST_CONTEXT, EMPTY_SPACE, RENAME, TEMPLATE_EDIT, COLOR_SCALE, THEME,
        APPEARANCE, THRESHOLDS, STAT_SETTINGS, REORDER, TEMPLATE_LIST, DELETE;

        int signature(MineTunerConfig.Stat stat) {
            return ordinal() * 97 + (stat == null ? 0 : stat.ordinal() + 1);
        }
    }
}
