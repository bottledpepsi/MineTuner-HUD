package bottled.minetuner.hud;

import bottled.minetuner.core.ShapeMesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Rounded rectangles for menus, in GUI pixels, anti-aliased at screen resolution. */
public final class HudShapes {

    private HudShapes() {
    }

    public static void roundedRect(GuiGraphicsExtractor graphics, int x, int y, int w, int h,
                                   int radius, int color) {
        var window = Minecraft.getInstance().getWindow();
        float scale = Math.max(1, Math.round(window.getWidth() / (float) Math.max(1, window.getGuiScaledWidth())));
        ShapeMesh mesh = new ShapeMesh();
        mesh.roundedRect(x * scale, y * scale, w * scale, h * scale, radius * scale, color);
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(1f / scale, 1f / scale);
        ShapeElement.submit(graphics, mesh);
        pose.popMatrix();
    }
}
