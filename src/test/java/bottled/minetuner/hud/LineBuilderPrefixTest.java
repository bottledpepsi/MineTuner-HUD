package bottled.minetuner.hud;

import bottled.minetuner.stat.Stat;
import bottled.minetuner.stat.StatRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LineBuilderPrefixTest {

    @Test
    void stripsUpToTheFirstColonWhenTheLabelDoesNotMatch() {
        var def = StatRegistry.get(Stat.FPS);
        assertEquals("144", LineBuilder.stripLabelPrefix(def, "Something else: 144"));
        assertEquals("144", LineBuilder.stripLabelPrefix(def, "144"));
    }
}
