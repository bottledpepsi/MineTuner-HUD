package bottled.minetuner.config;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GraphWindowUpgradeTest {

    @Test
    void aSavedTenSecondWindowBecomesFifteen() {
        var style = new Gson().fromJson("{\"window\":\"SECONDS_10\"}", MineTunerConfig.GraphStyle.class);
        assertEquals(MineTunerConfig.GraphWindow.SECONDS_15, style.window);
    }
}
