package bottled.minetuner.hud;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;

/** The bundled Inter fonts as text styles, one per weight and pixel size, made when first used. */
final class HudFonts {

    /** Largest size that is kept; anything bigger is made each time. */
    private static final int KEPT_SIZES = 128;
    private static final Style[][] STYLES = new Style[2][KEPT_SIZES];

    /** Recently used text, so the same words aren't wrapped in a new component every frame. */
    private static final int KEPT_TEXTS = 512;
    private static final Map<Key, Component> TEXTS = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Component> eldest) {
            return size() > KEPT_TEXTS;
        }
    };

    private record Key(String content, boolean bold, int size) {
    }

    private HudFonts() {
    }

    static Style inter(boolean bold, int size) {
        if (size < 0 || size >= KEPT_SIZES) return make(bold, size);
        Style[] weight = STYLES[bold ? 1 : 0];
        if (weight[size] == null) weight[size] = make(bold, size);
        return weight[size];
    }

    /** {@code content} in Inter. The component is shared, so don't change it. Render thread only. */
    static Component text(boolean bold, int size, String content) {
        return TEXTS.computeIfAbsent(new Key(content, bold, size),
                key -> Component.literal(content).withStyle(inter(bold, size)));
    }

    private static Style make(boolean bold, int size) {
        String id = (bold ? "inter_semibold_" : "inter_regular_") + size;
        return Style.EMPTY.withFont(
                new FontDescription.Resource(Identifier.fromNamespaceAndPath("minetuner", id)));
    }
}
