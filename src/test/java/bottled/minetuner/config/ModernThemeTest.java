package bottled.minetuner.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ModernThemeTest {

    @Test
    void builtinsStyleModernListsWithoutForcingTheLegacyYellow() {
        MineTunerConfig config = new MineTunerConfig();
        config.backFillThemes();
        var list = new MineTunerConfig.StatListConfig(1);

        config.themes.get("High Contrast").applyTo(list);
        assertEquals(MineTunerConfig.ModernTheme.HIGH_CONTRAST, list.modernTheme);
        assertFalse(list.useCustomColor);

        config.saveTheme("Mine", list);
        config.themes.get("Minimal").applyTo(list);
        assertEquals(MineTunerConfig.ModernTheme.MINIMAL, list.modernTheme);

        config.themes.get("Mine").applyTo(list);
        assertEquals(MineTunerConfig.ModernTheme.HIGH_CONTRAST, list.modernTheme);
    }
}
