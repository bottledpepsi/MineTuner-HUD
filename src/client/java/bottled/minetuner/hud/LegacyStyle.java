package bottled.minetuner.hud;

import bottled.minetuner.config.MineTunerConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The 1.x look: Minecraft's font on a flat, themed panel, scaled with the GUI. */
final class LegacyStyle implements HudStyle {

    static final LegacyStyle INSTANCE = new LegacyStyle();

    /** What size() worked out, for the draw() that follows it in the same frame. */
    private LineCache measuredCache;
    private int[] lastSize;

    private static float scaleOf(MineTunerConfig.StatListConfig cfg) {
        return cfg.textScale <= 0f ? 1f : cfg.textScale;
    }

    @Override
    public int[] size(Font font, LineCache cache, MineTunerConfig.StatListConfig cfg) {
        int[] size = measure(font, cache, cfg);
        measuredCache = cache;
        lastSize = size;
        return size;
    }

    private static int[] measure(Font font, LineCache cache, MineTunerConfig.StatListConfig cfg) {
        float scale = scaleOf(cfg);
        return new int[]{
                Math.round(cache.boxW(font, cfg.paddingX) * scale),
                Math.round(cache.boxH(font, cfg.paddingY) * scale)};
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, Font font, LineCache cache,
                     MineTunerConfig.StatListConfig cfg, int x, int y, boolean animate) {
        // Used once: a later frame or a changed setting is measured afresh.
        int[] measured = cache == measuredCache ? lastSize : null;
        measuredCache = null;
        lastSize = null;
        if (cfg.showBackground) {
            int[] size = measured != null ? measured : measure(font, cache, cfg);
            HudPanelChrome.drawPanel(graphics, x, y, size[0], size[1],
                    cfg.overrideFillColor, cfg.overrideOutlineColor);
        }
        float scale = scaleOf(cfg);
        if (scale == 1f) {
            MineTunerRenderer.drawRows(graphics, font, cache, x, y, cfg.textShadow,
                    cfg.shadowColor, cfg.id, animate, cfg.paddingX, cfg.paddingY);
            return;
        }
        var matrices = graphics.pose();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(scale, scale);
        MineTunerRenderer.drawRows(graphics, font, cache, 0, 0, cfg.textShadow,
                cfg.shadowColor, cfg.id, animate, cfg.paddingX, cfg.paddingY);
        matrices.popMatrix();
    }
}
