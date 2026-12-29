package bottled.minetuner.stat;

import net.minecraft.client.resources.language.I18n;

/** A stat value kept as a translation key, so it is put into words only when shown. */
public record Translated(String key) {

    @Override
    public String toString() {
        return I18n.get(key);
    }
}
