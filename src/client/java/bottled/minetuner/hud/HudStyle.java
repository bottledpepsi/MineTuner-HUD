package bottled.minetuner.hud;

import bottled.minetuner.config.MineTunerConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * One look of a HUD list: how big it is and how it is drawn. The live HUD and the layout
 * editor both go through this, so previews and hit boxes can't drift apart. Sizes and
 * positions are in GUI pixels.
 */
public interface HudStyle {

    /** {width, height} of the list's panel. */
    int[] size(Font font, LineCache cache, MineTunerConfig.StatListConfig cfg);

    void draw(GuiGraphicsExtractor graphics, Font font, LineCache cache,
              MineTunerConfig.StatListConfig cfg, int x, int y, boolean animate);

    static HudStyle of(MineTunerConfig.StatListConfig cfg) {
        return cfg.style == MineTunerConfig.ListStyle.MODERN ? ModernStyle.INSTANCE : LegacyStyle.INSTANCE;
    }
}
