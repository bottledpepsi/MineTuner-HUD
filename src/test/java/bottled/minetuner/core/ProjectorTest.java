package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectorTest {

    static float[] frames(int n, float ms) {
        float[] frames = new float[n];
        Arrays.fill(frames, ms);
        return frames;
    }

    static RunContext context(int count, float frameMs, float gpu, float thread, int cap, int gcPauseMs) {
        List<RunContext.Second> seconds = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            seconds.add(new RunContext.Second(i * 1000.0, gpu, thread, 0, gcPauseMs > 0 ? 1 : 0, gcPauseMs,
                    100, 100, 12, 8, 1920, 1080, 0, Float.NaN));
        }
        return new RunContext(seconds, new RunContext.Meta("card", "", 4096, cap, false));
    }

    private static Scenario gpu(float speed) {
        return new Scenario("", speed, 0, 0, 0, 0, 0, List.of());
    }

    @Test
    void noChangeReturnsTheSameFrames() {
        float[] in = {5, 20, 16, 7};
        assertArrayEquals(in, Projector.project(in, context(1, 10, .9f, .5f, 60, 0), Scenario.NONE).frames());
        assertArrayEquals(in, Projector.project(in, RunContext.EMPTY, Scenario.NONE).frames());
    }

    @Test
    void theCpuBecomesTheLimitWhenTheGpuGetsFaster() {
        var result = Projector.project(frames(3000, 10), context(30, 10, .95f, .55f, 0, 0), gpu(2));
        assertEquals(10 * .55f / .95f, result.frames()[0], 1e-4);
        assertEquals(Projector.Quality.ROUGH, result.quality());
        assertEquals(.55f, result.load()[0], 1e-4);
        assertEquals(.95f, result.estimatedLoad()[0], 1e-4);
    }

    private static Scenario tweak(int... values) {
        return new Scenario("", 0, 0, 0, 0, 0, 0, List.of(), Tweaks.of(values));
    }

    @Test
    void settingsMoveTheSideTheyCostAndAreRough() {
        var cpuBound = context(2, 10, .5f, 1, 0, 0);
        // A smaller render scale can't speed up a run the CPU holds back.
        var scaled = Projector.project(frames(100, 10), cpuBound, tweak(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 50));
        assertEquals(10, scaled.frames()[0], 1e-4);
        var fov = Projector.project(frames(100, 10), cpuBound, tweak(0, 0, 0, 0, 0, 0, 30));
        assertTrue(fov.frames()[0] < 10);
        assertEquals(Projector.Quality.ROUGH, fov.quality());
        assertEquals("assumed", fov.reason());
    }

    @Test
    void oneKindOfEntityCountsOnlyItsOwnShare() {
        // 1000 entities, a fifth of them hostile.
        var extra = RunContext.Extra.of(new float[]{1, 1, 1, 1, 1, 1, 0, 200, 800, 0});
        var context = new RunContext(List.of(new RunContext.Second(1000, .5f, 1, 0, 0, 0, 1000, 0, 12, 8, 1920, 1080,
                0, 0, extra)), new RunContext.Meta("card", "", 4096, 0, false));
        var hostile = Projector.project(frames(100, 10), context, tweak(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 50));
        assertEquals(10 * (1 - .5 * .2 * .5), hostile.frames()[0], 1e-4);
    }

    @Test
    void vsyncHoldsFramesAtTheDisplayRate() {
        var result = Projector.project(frames(100, 10), context(2, 10, .5f, .5f, 0, 0),
                tweak(0, 0, 0, 0, 0, 0, 0, 0, 50));
        assertEquals(20, result.frames()[0], 1e-4);
    }

    @Test
    void percentilesAreNearestRank() {
        float[] frames = new float[100];
        for (int i = 0; i < 100; i++) frames[i] = 100 - i;
        float[] result = Projector.percentiles(frames);
        assertEquals(50, result[0]);
        assertEquals(95, result[1]);
        assertEquals(99, result[2]);
        assertEquals(100, result[3]);
    }

    @Test
    void aShorterViewShrinksSpikesWhileChunksArrive() {
        var extra = RunContext.Extra.of(new float[]{1, 1, 1, 1, 1, 1, 100});
        var context = new RunContext(List.of(new RunContext.Second(2000, 0, 1, 0, 0, 0, 0, 0, 12, 8, 1920, 1080,
                0, 0, extra)), new RunContext.Meta("card", "", 4096, 0, false));
        float[] frames = frames(100, 10);
        frames[50] = 90;
        var result = Projector.project(frames, context, tweak(0, 6));
        // Every frame gets the CPU factor for half the distance; the spike's excess also drops to a quarter.
        double factor = .5 + .5 * .25;
        assertEquals(10 * factor, result.frames()[0], 1e-4);
        assertEquals(90 * factor * (10 + 80 * .25) / 90, result.frames()[50], 1e-4);
    }

    @Test
    void namesChunkLoading() {
        var extra = RunContext.Extra.of(new float[]{1, 1, 1, 1, 1, 1, 100});
        var context = new RunContext(List.of(new RunContext.Second(1000, .9f, .5f, 0, 0, 0, 0, 0, 12, 8, 1920, 1080,
                0, 0, extra)), new RunContext.Meta("card", "", 4096, 0, false));
        assertEquals(Projector.Side.CHUNKS,
                Projector.project(frames(100, 10), context, Scenario.NONE).now().side());
    }

    @Test
    void namesWhatHoldsTheRunBack() {
        var result = Projector.project(frames(100, 10), context(2, 10, .95f, .65f, 0, 0), gpu(2));
        assertEquals(new Projector.Bottleneck(Projector.Side.GPU, 100), result.now());
        assertEquals(new Projector.Bottleneck(Projector.Side.CPU, 100), result.then());
        assertEquals(Projector.Side.LIMIT,
                Projector.project(frames(100, 20), context(2, 20, .25f, .5f, 50, 0), Scenario.NONE).now().side());
        assertEquals(Projector.Side.OTHER,
                Projector.project(frames(100, 10), context(1, 10, .2f, .3f, 0, 0), Scenario.NONE).now().side());
        assertEquals(Projector.Side.UNKNOWN,
                Projector.project(frames(10, 10), RunContext.EMPTY, Scenario.NONE).now().side());
    }

    @Test
    void withoutSignalsNothingIsInvented() {
        var result = Projector.project(frames(10, 10), RunContext.EMPTY, gpu(2));
        assertEquals(10, result.frames()[0]);
        assertEquals(Projector.Quality.NONE, result.quality());
    }

    @Test
    void liftingACapUsesTheMeasuredWork() {
        Scenario uncapped = new Scenario("", 0, 0, 0, 0, -1, 0, List.of());
        var result = Projector.project(frames(100, 20), context(2, 20, .25f, .5f, 50, 0), uncapped);
        assertEquals(10, result.frames()[0], 1e-4);
        Scenario capped = new Scenario("", 0, 0, 0, 0, 25, 0, List.of());
        assertEquals(40, Projector.project(frames(100, 20), context(2, 20, .9f, .5f, 0, 0), capped).frames()[0]);
    }

    @Test
    void moreHeapShortensStuttersThatHadAPause() {
        float[] in = frames(400, 10);
        in[300] = 100;
        Scenario heap = new Scenario("", 0, 0, 0, 0, 0, 8192, List.of());
        var result = Projector.project(in, context(5, 10, .5f, .5f, 0, 60), heap);
        assertEquals(40, result.frames()[300], 1e-4);
        assertEquals(0, result.mid().stutters());
    }

    @Test
    void aMeasurementFromAnotherCardIsNotApplied() {
        Scenario s = new Scenario("", 0, 0, 0, 0, 0, 0, List.of(new Scenario.Measured("x", .5f, .5f, "other")));
        var result = Projector.project(frames(10, 10), context(1, 10, .9f, .5f, 0, 0), s);
        assertEquals(10, result.frames()[0]);
        assertEquals(Projector.Quality.NONE, result.quality());
    }
}
