package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TimedSeriesTest {

    private static final long MS = 1_000_000L;
    private static final long SEC = 1_000L * MS;

    /** Columns over a window ending just before {@code now}. */
    private static float[][] columns(TimedSeries s, long now, long window, int n, long gap, boolean back) {
        float[] min = new float[n], max = new float[n];
        s.columns(now, window, n, gap, back, min, max);
        return new float[][]{min, max};
    }

    @Test
    void smallCapacityKeepsTheNewestSamples() {
        TimedSeries s = new TimedSeries(3);
        for (int i = 1; i <= 5; i++) s.push(i, i * TimedSeries.SLOT_NANOS);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[]{3, 4, 5}, s.snapshot());
    }

    @Test
    void oneSpikeSurvivesDownsampling() {
        TimedSeries s = new TimedSeries();
        for (int i = 0; i < 6000; i++) s.push(i == 3000 ? 250f : 5f, i * 10 * MS);
        float[][] c = columns(s, 60 * SEC - 1, 60 * SEC, 80, SEC, true);
        int spikes = 0;
        for (int i = 0; i < 80; i++) {
            if (c[1][i] == 250f) {
                spikes++;
                assertEquals(5f, c[0][i]);
            }
        }
        assertEquals(1, spikes);
    }

    @Test
    void samplesInOneSlotKeepBothExtremes() {
        TimedSeries s = new TimedSeries();
        s.push(5f, 0);
        s.push(90f, MS);
        s.push(2f, 2 * MS);
        float[][] c = columns(s, 10 * MS, 20 * MS, 1, SEC, false);
        assertEquals(1, s.size());
        assertEquals(2f, c[0][0]);
        assertEquals(90f, c[1][0]);
    }

    @Test
    void longFrameCoversTheTimeItTook() {
        TimedSeries s = new TimedSeries();
        s.push(10f, 100 * MS);
        s.push(400f, 500 * MS); // a 400 ms frame ends at 500 ms
        float[][] c = columns(s, 999 * MS, SEC, 10, 10 * SEC, true);
        assertEquals(10f, c[1][1]);
        for (int i = 2; i <= 5; i++) assertEquals(400f, c[1][i], "column " + i);
        assertTrue(Float.isNaN(c[1][6]));
    }

    @Test
    void gaugeHoldsForwardButNotAcrossALongGap() {
        TimedSeries s = new TimedSeries();
        s.push(1f, 0);
        s.push(2f, 300 * MS);
        s.push(3f, 3 * SEC);
        float[][] c = columns(s, 4 * SEC - 1, 4 * SEC, 40, SEC, false);
        assertEquals(1f, c[1][2]);
        assertTrue(Float.isNaN(c[1][20]));
        assertEquals(3f, c[1][35]);
    }

    @Test
    void valueKeepsItsColumnNeighboursWhileScrolling() {
        TimedSeries s = new TimedSeries();
        for (int i = 0; i < 300; i++) s.push(i % 37, i * 10 * MS);
        float[][] a = columns(s, 3000 * MS, 2000 * MS, 20, SEC, false);
        float[][] b = columns(s, 3100 * MS, 2000 * MS, 20, SEC, false);
        for (int i = 1; i < 19; i++) assertEquals(a[1][i + 1], b[1][i], "column " + i);
    }

    @Test
    void keepsSixtySecondsAndClears() {
        TimedSeries s = new TimedSeries();
        for (int i = 0; i < 20_000; i++) s.push(1f, i * 10 * MS);
        assertTrue(s.size() * TimedSeries.SLOT_NANOS >= 60 * SEC);
        long v = s.version();
        s.clear();
        assertEquals(0, s.size());
        assertNotEquals(v, s.version());
    }
}
