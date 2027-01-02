package bottled.minetuner.hud;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.stat.StatRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LineBuilderPrefixTest {

    @Test
    void stripsUpToTheFirstColonWhenTheLabelDoesNotMatch() {
        var def = StatRegistry.get(MineTunerConfig.Stat.FPS);
        assertEquals("144", LineBuilder.stripLabelPrefix(def, "Something else: 144"));
        assertEquals("144", LineBuilder.stripLabelPrefix(def, "144"));
    }
}
