package bottled.minetuner.hud;

import bottled.minetuner.config.MineTunerConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Menu text in Inter, or Minecraft's font if the player prefers it. Positions and widths are
 * in GUI pixels and match Minecraft's text origin, so the two fonts are interchangeable.
 */
public final class HudText {

    /** Largest GUI scale with its own font size; beyond it Inter is stretched. */
    private static final int MAX_FONT_SCALE = 6;
    private static final Map<String, Style> FONTS = new HashMap<>();

    private HudText() {
    }

    /** Real pixels per GUI pixel. */
    static int guiScale() {
        var window = Minecraft.getInstance().getWindow();
        return Math.max(1, Math.round(window.getWidth() / (float) Math.max(1, window.getGuiScaledWidth())));
    }

    private static Component inter(String content, boolean bold, int scale) {
        String id = (bold ? "inter_semibold_" : "inter_regular_") + 9 * scale;
        Style style = FONTS.computeIfAbsent(id, key -> Style.EMPTY.withFont(
                new FontDescription.Resource(Identifier.fromNamespaceAndPath("minetuner", key))));
        return Component.literal(content).withStyle(style);
    }

    public static int width(Font font, String content) {
        if (MineTunerConfig.getInstance().vanillaFont) return font.width(content);
        int scale = Math.min(MAX_FONT_SCALE, guiScale());
        return (font.width(inter(content, false, scale)) + scale - 1) / scale;
    }

    public static void draw(GuiGraphicsExtractor graphics, Font font, String content, int x, int y,
                            int color, boolean bold) {
        color = HudShapes.faded(color);
        if (color >>> 24 < 8) return; // all but invisible
        if (MineTunerConfig.getInstance().vanillaFont) {
            graphics.text(font, bold ? "§l" + content : content, x, y, color, false);
            return;
        }
        int scale = Math.min(MAX_FONT_SCALE, guiScale());
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(1f / scale, 1f / scale);
        graphics.text(font, inter(content, bold, scale), x * scale, (y + 7) * scale - 7, color, false);
        pose.popMatrix();
    }
}
