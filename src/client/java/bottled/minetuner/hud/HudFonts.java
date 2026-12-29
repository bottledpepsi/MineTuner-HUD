package bottled.minetuner.hud;

import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** The bundled Inter fonts as text styles, one per weight and pixel size, made when first used. */
final class HudFonts {

    /** Largest size that is kept; anything bigger is made each time. */
    private static final int KEPT_SIZES = 128;
    private static final Style[][] STYLES = new Style[2][KEPT_SIZES];

    private HudFonts() {
    }

    static Style inter(boolean bold, int size) {
        if (size < 0 || size >= KEPT_SIZES) return make(bold, size);
        Style[] weight = STYLES[bold ? 1 : 0];
        if (weight[size] == null) weight[size] = make(bold, size);
        return weight[size];
    }

    private static Style make(boolean bold, int size) {
        String id = (bold ? "inter_semibold_" : "inter_regular_") + size;
        return Style.EMPTY.withFont(
                new FontDescription.Resource(Identifier.fromNamespaceAndPath("minetuner", id)));
    }
}
