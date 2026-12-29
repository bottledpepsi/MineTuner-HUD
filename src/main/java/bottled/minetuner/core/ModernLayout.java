package bottled.minetuner.core;

import java.util.List;

/**
 * Geometry of a Modern card, in screen pixels on a 4 px grid (at 100% size). Text is
 * measured by the caller; this only places it.
 */
public final class ModernLayout {

    /** HUD size steps. Each has its own font definitions so glyphs are never rescaled. */
    private static final float[] STEPS = {0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f};
    private static final int[] LABEL_PX = {12, 16, 20, 24, 28, 32};
    private static final int[] VALUE_PX = {17, 22, 28, 33, 39, 44};

    private static final ModernLayout[][] MADE = new ModernLayout[2][STEPS.length];

    public final float scale;
    public final int labelPx;
    public final int valuePx;
    public final int padding;
    public final int radius;
    public final int innerRadius;

    private ModernLayout(int step, boolean compact) {
        scale = STEPS[step];
        labelPx = LABEL_PX[step];
        valuePx = VALUE_PX[step];
        padding = px(compact ? 8 : 12);
        radius = px(compact ? 6 : 16);
        innerRadius = px(compact ? 3 : 4);
    }

    public static ModernLayout of(float requestedScale) {
        return of(requestedScale, false);
    }

    /** {@code compact} is the Minimal theme: less padding and tighter corners. */
    public static ModernLayout of(float requestedScale, boolean compact) {
        int best = 1;
        if (Float.isFinite(requestedScale)) {
            for (int i = 0; i < STEPS.length; i++) {
                if (Math.abs(STEPS[i] - requestedScale) < Math.abs(STEPS[best] - requestedScale)) best = i;
            }
        }
        // Six sizes in two paddings, none of which ever change.
        ModernLayout[] made = MADE[compact ? 1 : 0];
        if (made[best] == null) made[best] = new ModernLayout(best, compact);
        return made[best];
    }

    public int px(float atFullSize) {
        return Math.round(atFullSize * scale);
    }

    /**
     * A text row has one width per run; {@code columns} pushes the last run to the right
     * edge (label left, value right). A graph row has no runs and a positive height.
     */
    public record Row(int[] runWidths, boolean columns, int graphWidth, int graphHeight) {
        public static Row text(int[] runWidths, boolean columns) {
            return new Row(runWidths, columns, 0, 0);
        }

        public static Row graph(int width, int height) {
            return new Row(new int[0], false, width, height);
        }

        boolean isGraph() {
            return graphHeight > 0;
        }
    }

    public record Card(int width, int height, int contentWidth, int[] rowTop, int[] rowHeight, int[][] runX) {
    }

    /** Whole-number scale for Minecraft's own font (7 px capitals), so its pixels stay square. */
    public int vanillaScale(boolean value) {
        int label = Math.max(1, Math.round(labelPx * 0.727f / 7f));
        return value ? Math.max(label + 1, Math.round(valuePx * 0.727f / 7f)) : label;
    }

    public Card place(List<Row> rows) {
        int columnGap = px(16);
        int content = 0;
        for (Row row : rows) {
            if (row.isGraph()) {
                content = Math.max(content, row.graphWidth());
                continue;
            }
            int w = 0;
            for (int runWidth : row.runWidths()) w += runWidth;
            if (row.columns() && row.runWidths().length > 1) w += columnGap;
            content = Math.max(content, w);
        }

        int[] top = new int[rows.size()];
        int[] height = new int[rows.size()];
        int[][] runX = new int[rows.size()][];
        int y = padding;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (i > 0) y += row.isGraph() || rows.get(i - 1).isGraph() ? px(8) : px(4);
            top[i] = y;
            height[i] = row.isGraph() ? row.graphHeight() : px(28);
            y += height[i];

            int[] widths = row.runWidths();
            runX[i] = new int[widths.length];
            int x = padding;
            for (int r = 0; r < widths.length; r++) {
                boolean rightAligned = row.columns() && r == widths.length - 1 && r > 0;
                runX[i][r] = rightAligned ? padding + content - widths[r] : x;
                x += widths[r];
            }
        }
        return new Card(content + padding * 2, y + padding, content, top, height, runX);
    }

    /** Baseline that optically centres the value's capitals and digits in a row. */
    public int baseline(int rowTop, int rowHeight) {
        int capHeight = Math.round(valuePx * 0.727f); // Inter's cap height per em
        return rowTop + (rowHeight + capHeight) / 2;
    }
}
