package bottled.minetuner.hud;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.Fade;

import java.util.HashMap;
import java.util.Map;

/**
 * Fades HUD lists out and back in as they're switched or hidden by their conditions. Every
 * color a list draws goes through {@link #color}. All of it is on the render thread.
 */
public final class ListFade {

    /** Below this a list is left out: Minecraft draws nearly clear text as solid. */
    private static final float UNSEEN = 0.05f;

    private static final Map<Integer, Fade> FADES = new HashMap<>();
    private static float alpha = 1f;

    private ListFade() {
    }

    /** Sets up the next list's colors. False if there is nothing to draw. Call end() after. */
    static boolean begin(MineTunerConfig.StatListConfig list, boolean shown) {
        alpha = FADES.computeIfAbsent(list.id, id -> new Fade()).step(shown,
                System.nanoTime() / 1_000_000, MineTunerConfig.getInstance().reduceMotion);
        return alpha >= UNSEEN;
    }

    /** Forgets a deleted list; ids are never reused. */
    public static void clear(int id) {
        FADES.remove(id);
    }

    /** Draws what follows, up to end(), see-through: the editor's look for a list the HUD leaves out. */
    public static void ghost(float amount) {
        alpha = amount;
    }

    public static void end() {
        alpha = 1f;
    }

    static float alpha() {
        return alpha;
    }

    public static int color(int argb) {
        return Fade.apply(argb, alpha);
    }
}
