package bottled.minetuner.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.ToDoubleFunction;

/** Times a settings change from a run recorded before it and one recorded after it, on the same spot. */
public final class Calibration {

    private static final int MIN_SECONDS = 10;

    /** CPU and GPU milliseconds per frame in one second. */
    private record Work(double cpu, double gpu, RunContext.Second at) {
    }

    private Calibration() {
    }

    /** Throws IllegalArgumentException, its message naming why the two runs can't be compared. */
    public static Scenario.Measured measure(float[] before, RunContext beforeContext,
                                            float[] after, RunContext afterContext) {
        List<Work> a = work(before, beforeContext), b = work(after, afterContext);
        if (a.size() < MIN_SECONDS || b.size() < MIN_SECONDS) throw new IllegalArgumentException("too_short");
        var first = a.get(0).at();
        var second = b.get(0).at();
        if (beforeContext.meta() == null || afterContext.meta() == null
                || !beforeContext.meta().gpu().equals(afterContext.meta().gpu())
                || first.width() != second.width() || first.height() != second.height()) {
            throw new IllegalArgumentException("different_setup");
        }
        float cpu = (float) (median(b, Work::cpu) / median(a, Work::cpu));
        float gpu = (float) (median(b, Work::gpu) / median(a, Work::gpu));
        return new Scenario.Measured(label(a, b, beforeContext.meta().shaderPack(), afterContext.meta().shaderPack()), cpu, gpu, beforeContext.meta().gpu());
    }

    /** What the assumed costs said the second run would average, beside what it did. */
    public record Check(float predictedFps, float actualFps) {
    }

    /**
     * Applies the settings that differ between two runs to the first and compares with the second, so the
     * assumed costs can be judged on the player's own machine. Empty if nothing the estimate models differs.
     */
    public static Optional<Check> check(float[] before, RunContext beforeContext,
                                        float[] after, RunContext afterContext) {
        List<Work> a = work(before, beforeContext), b = work(after, afterContext);
        if (a.isEmpty() || b.isEmpty()) return Optional.empty();
        int renderDist = differs(a, b, w -> w.at().renderDist());
        int simDist = differs(a, b, w -> w.at().simDist());
        int shaders = differs(a, b, w -> w.at().shaders());
        double was = median(a, w -> w.at().entities()), is = median(b, w -> w.at().entities());
        int entities = was > 0 && Math.abs(is - was) > Math.max(5, was / 10) ? (int) Math.round(100 * is / was) : 0;
        int particles = differs(a, b, w -> w.at().extra().particleSetting());
        int weather = differs(a, b, w -> w.at().extra().weather());
        Tweaks tweaks = Tweaks.of(new int[]{entities, Math.max(0, renderDist), Math.max(0, simDist),
                particles < 0 ? 0 : particles + 1, weather < 0 ? 0 : weather + 1,
                differs(a, b, w -> 100 * w.at().extra().entityDistance()) > 0
                        ? (int) Math.round(median(b, w -> 100 * w.at().extra().entityDistance())) : 0,
                Math.max(0, differs(a, b, w -> w.at().extra().fov())), 0, 0, shaders < 0 ? 0 : shaders + 1});
        if (!tweaks.assumed()) return Optional.empty();
        var scenario = new Scenario("", 0, 0, 0, 0, 0, 0, List.of(), tweaks);
        return Optional.of(new Check(Projector.project(before, beforeContext, scenario).mid().avgFps(),
                FpsMath.averageFps(after)));
    }

    /** The second run's value where it differs from the first's, otherwise -1. Also -1 where unknown. */
    private static int differs(List<Work> a, List<Work> b, ToDoubleFunction<Work> value) {
        double was = median(a, value), is = median(b, value);
        if (Double.isNaN(was) || Double.isNaN(is) || Math.round(was) == Math.round(is)) return -1;
        return (int) Math.round(is);
    }

    private static List<Work> work(float[] frames, RunContext context) {
        List<Work> out = new ArrayList<>();
        double time = 0, sum = 0;
        int i = 0;
        for (RunContext.Second s : context.seconds()) {
            sum = 0;
            int n = 0;
            while (i < frames.length && time + frames[i] <= s.atMs() + 0.5) {
                time += frames[i];
                sum += frames[i++];
                n++;
            }
            if (n > 0 && s.thread() > 0 && s.gpu() > 0) {
                out.add(new Work(s.thread() * sum / n, s.gpu() * sum / n, s));
            }
        }
        return out;
    }

    private static double median(List<Work> work, ToDoubleFunction<Work> value) {
        double[] values = work.stream().mapToDouble(value).toArray();
        Arrays.sort(values);
        return values[values.length / 2];
    }

    private static String label(List<Work> a, List<Work> b, String wasPack, String isPack) {
        List<String> changes = new ArrayList<>();
        change(changes, "render distance", a, b, w -> w.at().renderDist());
        change(changes, "simulation distance", a, b, w -> w.at().simDist());
        change(changes, "shaders", a, b, w -> w.at().shaders());
        long was = Math.round(median(a, w -> w.at().entities())), is = Math.round(median(b, w -> w.at().entities()));
        if (Math.abs(is - was) > Math.max(5, was / 10)) changes.add("entities " + was + " to " + is);
        change(changes, "particle setting", a, b, w -> w.at().extra().particleSetting());
        change(changes, "weather", a, b, w -> w.at().extra().weather());
        change(changes, "entity distance %", a, b, w -> 100 * w.at().extra().entityDistance());
        change(changes, "FOV", a, b, w -> w.at().extra().fov());
        change(changes, "GUI scale", a, b, w -> w.at().extra().guiScale());
        if (!wasPack.equals(isPack)) {
            changes.add("shader pack " + (wasPack.isEmpty() ? "none" : wasPack) + " to "
                    + (isPack.isEmpty() ? "none" : isPack));
        }
        String text = changes.isEmpty() ? "measured change" : String.join(", ", changes);
        return text.replace("shaders 0 to 1", "shaders on").replace("shaders 1 to 0", "shaders off");
    }

    private static void change(List<String> changes, String name, List<Work> a, List<Work> b,
                               ToDoubleFunction<Work> value) {
        double before = median(a, value), after = median(b, value);
        // Runs saved without this reading can't say whether it changed.
        if (Double.isNaN(before) || Double.isNaN(after)) return;
        long was = Math.round(before), is = Math.round(after);
        if (was != is) changes.add(name + " " + was + " to " + is);
    }
}
