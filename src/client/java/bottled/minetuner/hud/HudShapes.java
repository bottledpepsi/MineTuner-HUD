package bottled.minetuner.hud;

import bottled.minetuner.core.ShapeMesh;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/** Rounded rectangles for menus, in GUI pixels, anti-aliased at screen resolution. */
public final class HudShapes {

    private static ScreenRectangle clip;
    private static float opacity = 1f;

    private HudShapes() {
    }

    /** Fades later shapes and menu text, from 0 to 1. Set it back to 1 afterwards. */
    public static void opacity(float value) {
        opacity = Math.max(0f, Math.min(1f, value));
    }

    static int faded(int color) {
        return (color & 0x00FFFFFF) | Math.round((color >>> 24) * opacity) << 24;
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

    /**
     * A line graph of {@code values} from 0 to {@code top}, evenly spaced across the box.
     * {@code NaN} leaves a gap.
     */
    public static void plot(GuiGraphicsExtractor graphics, float[] values, float top,
                            int x, int y, int w, int h, int color) {
        float scale = HudText.guiScale();
        ShapeMesh mesh = new ShapeMesh(values.length * 12);
        float step = w * scale / Math.max(1, values.length);
        float base = (y + h) * scale;
        float lastY = Float.NaN;
        color = faded(color);
        for (int i = 0; i < values.length; i++) {
            float py = base - Math.min(1f, values[i] / top) * h * scale;
            float px = x * scale + (i + 0.5f) * step;
            if (!Float.isNaN(py) && !Float.isNaN(lastY)) mesh.line(px - step, lastY, px, py, 2f, color);
            lastY = py;
        }
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(1f / scale, 1f / scale);
        ShapeElement.submit(graphics, mesh, clip);
        pose.popMatrix();
    }

    public static void roundedRect(GuiGraphicsExtractor graphics, int x, int y, int w, int h,
                                   int radius, int color) {
        float scale = HudText.guiScale();
        ShapeMesh mesh = new ShapeMesh();
        mesh.roundedRect(x * scale, y * scale, w * scale, h * scale, radius * scale, faded(color));
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(1f / scale, 1f / scale);
        ShapeElement.submit(graphics, mesh, clip);
        pose.popMatrix();
    }
}
