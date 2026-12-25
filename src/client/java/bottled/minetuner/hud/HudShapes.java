package bottled.minetuner.hud;

import bottled.minetuner.core.ShapeMesh;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/** Rounded rectangles for menus, in GUI pixels, anti-aliased at screen resolution. */
public final class HudShapes {

    private static ScreenRectangle clip;

    private HudShapes() {
    }

    /**
     * Clips later shapes to this area until {@link #unclip}. Text needs the graphics'
     * own scissor as well.
     */
    public static void clip(int x, int y, int w, int h) {
        clip = new ScreenRectangle(x, y, w, h);
    }

    public static void unclip() {
        clip = null;
    }

    public static void roundedRect(GuiGraphicsExtractor graphics, int x, int y, int w, int h,
                                   int radius, int color) {
        float scale = HudText.guiScale();
        ShapeMesh mesh = new ShapeMesh();
        mesh.roundedRect(x * scale, y * scale, w * scale, h * scale, radius * scale, color);
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(1f / scale, 1f / scale);
        ShapeElement.submit(graphics, mesh, clip);
        pose.popMatrix();
    }
}
