package bottled.minetuner.gui.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;


public final class PanelChrome {

    private static final int PANEL_BG = 0xEE111111;
    private static final int PANEL_BORDER = 0xFFFFAA00;
    private static final int ROW_HOVER_COL = 0x44FFFFFF;
    /**
     * ROW_H / PANEL_W / PANEL_PAD / WIDE_PANEL_W were originally `static final`.
     */
    public static int ROW_H = 13;
    public static int PANEL_W = 160;
    public static int PANEL_PAD = 4;
    /**
     * Wider panel width used by the stat toggle/reorder panel.
     */
    public static int WIDE_PANEL_W = 216;

    private PanelChrome() {
    }

    /**
     * Re-reads ROW_H/PANEL_W/PANEL_PAD/WIDE_PANEL_W from the given config's
     * GUI-tuning fields (see MineTunerConfig#clampGuiTuning, which calls this on
     * every save/load so Cloth edits take effect without a restart).
     */
    public static void syncFromConfig(bottled.minetuner.config.MineTunerConfig cfg) {
        ROW_H = cfg.panelRowHeight;
        PANEL_W = cfg.panelWidth;
        PANEL_PAD = cfg.panelPadding;
        WIDE_PANEL_W = cfg.widePanelWidth;
    }

    /**
     * Draws a panel's background fill + border outline at (px, py).
     */
    public static void drawBackground(GuiGraphicsExtractor g, int px, int py, int panelW, int panelH) {
        g.fill(px, py, px + panelW, py + panelH, PANEL_BG);
        g.outline(px, py, panelW, panelH, PANEL_BORDER);
    }

    /**
     * Draws the hover highlight for one row if (mx, my) falls inside it.
     */
    public static void drawRowHoverIfNeeded(GuiGraphicsExtractor g, int mx, int my,
                                            int px, int ry, int rowW, int rowH) {
        if (isHoveringRow(mx, my, px, ry, rowW, rowH)) {
            g.fill(px + 1, ry, px + rowW - 1, ry + rowH, ROW_HOVER_COL);
        }
    }

    /**
     * Draws a simple top-to-bottom list of labeled rows inside a fresh bordered panel.
     */
    public static void drawLabelPanel(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font,
                                      String[] labels, int mx, int my, int panelX, int panelY, int panelW) {
        int panelH = PANEL_PAD * 2 + ROW_H * labels.length;
        drawBackground(g, panelX, panelY, panelW, panelH);
        for (int i = 0; i < labels.length; i++) {
            int ry = panelY + PANEL_PAD + i * ROW_H;
            drawRowHoverIfNeeded(g, mx, my, panelX, ry, panelW, ROW_H);
            g.text(font, labels[i], panelX + PANEL_PAD, ry + 2, 0xFFFFFFFF, false);
        }
    }

    public static boolean isHoveringRow(int mx, int my, int px, int ry, int pw, int rh) {
        return mx >= px && mx <= px + pw && my >= ry && my < ry + rh;
    }

    public static boolean isHoveringBox(int mx, int my, int bx, int by, int bw, int bh) {
        return mx >= bx - 1 && mx <= bx + bw + 1 && my >= by - 1 && my <= by + bh + 1;
    }

    public static boolean isInsidePanel(int mx, int my, int px, int py, int panelW, int panelH) {
        return mx >= px && mx <= px + panelW && my >= py && my <= py + panelH;
    }

    /**
     * Clamps a panel's left edge so it stays fully on-screen given screen width.
     */
    public static int clampX(int x, int w, int screenWidth) {
        return Math.max(0, Math.min(screenWidth - w - 4, x));
    }

    /**
     * Clamps a panel's top edge so it stays fully on-screen given screen height.
     */
    public static int clampY(int y, int h, int screenHeight) {
        return Math.max(0, Math.min(screenHeight - h - 4, y));
    }

    /**
     * Truncates with an ellipsis so long text never escapes a panel row: picks the
     * longest prefix (binary search on rendered width) that still fits maxWidth once
     * the ellipsis is appended. Replaces the four per-panel copies of this.
     */
    public static String truncateText(net.minecraft.client.gui.Font font, String s, int maxWidth) {
        if (font.width(s) <= maxWidth) return s;
        String ellipsis = "...";
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (font.width(s.substring(0, mid) + ellipsis) <= maxWidth) lo = mid;
            else hi = mid - 1;
        }
        return s.substring(0, lo) + ellipsis;
    }
}
