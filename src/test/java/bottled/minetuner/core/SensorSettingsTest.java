package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SensorSettingsTest {

    @Test
    void urlsNeedHttpAndAHost() {
        assertTrue(SensorSettings.isHttpUrl(" http://localhost:8085 "));
        assertTrue(SensorSettings.isHttpUrl("https://pc.local"));
        assertFalse(SensorSettings.isHttpUrl("localhost:8085"));
        assertFalse(SensorSettings.isHttpUrl("ftp://pc"));
        assertFalse(SensorSettings.isHttpUrl("http://"));
    }

    @Test
    void timesOutsideTheLimitsAreRefused() {
        assertEquals(100, SensorSettings.millis("100", 100, 60_000).orElse(-1));
        assertTrue(SensorSettings.millis("99", 100, 60_000).isEmpty());
        assertTrue(SensorSettings.millis("fast", 100, 60_000).isEmpty());
    }
}
