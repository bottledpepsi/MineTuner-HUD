package bottled.minetuner.core;

/**
 * Game settings to try on a run. Zero means unchanged. What each one costs is <b>assumed</b>, not measured: the
 * constants in {@link #factors} are the whole model, and a change timed with {@link Calibration} beats them.
 *
 * @param entities       percentage of the recorded entity count
 * @param particles      particle setting plus one: 1 all, 2 decreased, 3 minimal
 * @param weather        1 clear, 2 rain, 3 thunder
 * @param entityDistance percentage
 * @param vsync          -1 off, otherwise the display's refresh rate
 * @param shaders        1 off, 2 on
 * @param shaderLoad     percentage of the recorded shader pack's GPU cost, for a lighter or heavier one
 * @param renderScale    percentage of the resolution per axis the world is drawn at
 * @param hostiles       percentage of the recorded hostile mobs; likewise {@code passives} and {@code items}
 */
public record Tweaks(int entities, int renderDist, int simDist, int particles, int weather, int entityDistance,
                     int fov, int guiScale, int vsync, int shaders, int shaderLoad, int renderScale,
                     int systemRamGb, int hostiles, int passives, int items) {

    public static final Tweaks NONE = of(new int[0]);

    public Tweaks {
        entities = within(entities, 1, 400);
        renderDist = within(renderDist, 2, 64);
        simDist = within(simDist, 2, 32);
        particles = within(particles, 1, 3);
        weather = within(weather, 1, 3);
        entityDistance = within(entityDistance, 25, 500);
        fov = within(fov, 30, 110);
        guiScale = within(guiScale, 1, 8);
        vsync = vsync == -1 ? -1 : within(vsync, 30, 1000);
        shaders = within(shaders, 1, 2);
        shaderLoad = within(shaderLoad, 10, 400);
        renderScale = within(renderScale, 25, 200);
        systemRamGb = within(systemRamGb, 2, 1024);
        hostiles = within(hostiles, 1, 400);
        passives = within(passives, 1, 400);
        items = within(items, 1, 400);
    }

    /** Values in declaration order; missing ones are unchanged. Codes and the screen rely on the order. */
    public static Tweaks of(int[] v) {
        int[] a = java.util.Arrays.copyOf(v, 16);
        return new Tweaks(a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7], a[8], a[9], a[10], a[11], a[12], a[13], a[14], a[15]);
    }

    public int[] values() {
        return new int[]{entities, renderDist, simDist, particles, weather, entityDistance, fov, guiScale, vsync,
                shaders, shaderLoad, renderScale, systemRamGb,
                hostiles, passives, items};
    }

    /** True if something here rests on an assumed cost. VSync, render scale and RAM follow other rules. */
    public boolean assumed() {
        return entities > 0 || renderDist > 0 || simDist > 0 || particles > 0 || weather > 0 || entityDistance > 0
                || fov > 0 || shaders > 0 || shaderLoad > 0 || hostiles > 0 || passives > 0 || items > 0;
    }

    /** What the CPU and GPU work of one recorded second is multiplied by. */
    double[] factors(RunContext.Second s) {
        double cpu = 1, gpu = 1;
        RunContext.Extra x = s.extra();
        if (renderDist > 0 && s.renderDist() > 0) {
            // Half of the CPU work and most of a third of the GPU work grow with the area of the view.
            double area = Math.pow((double) renderDist / s.renderDist(), 2);
            cpu *= 0.5 + 0.5 * area;
            gpu *= 0.7 + 0.3 * area;
        }
        if (simDist > 0 && s.simDist() > 0) cpu *= 0.85 + 0.15 * Math.pow((double) simDist / s.simDist(), 2);
        // A thousand entities are taken to be half a busy CPU frame and a quarter of a GPU one.
        double crowd = Math.min(0.6, Math.max(0, s.entities()) / 2000.0);
        if (entities > 0) {
            cpu *= share(crowd, entities / 100.0);
            gpu *= share(crowd / 2, entities / 100.0);
        }
        // One kind of entity is its part of the crowd. Mobs think on the CPU; dropped items mostly just draw.
        cpu *= kind(crowd, s.entities(), x.hostiles(), hostiles) * kind(crowd, s.entities(), x.passives(), passives)
                * kind(crowd / 2, s.entities(), x.items(), items);
        gpu *= kind(crowd / 2, s.entities(), x.hostiles(), hostiles)
                * kind(crowd / 2, s.entities(), x.passives(), passives)
                * kind(crowd / 2, s.entities(), x.items(), items);
        if (entityDistance > 0) {
            double was = Float.isNaN(x.entityDistance()) ? 1 : x.entityDistance();
            double drawn = Math.min(4, entityDistance / 100.0 / was);
            cpu *= share(crowd / 2, drawn);
            gpu *= share(crowd / 4, drawn);
        }
        if (particles > 0) {
            double[] spawned = {1, 0.5, 0.2};
            double was = spawned[Float.isNaN(x.particleSetting()) ? 0 : Math.clamp((int) x.particleSetting(), 0, 2)];
            double load = Float.isNaN(x.particles()) ? 0.05 : Math.min(0.4, x.particles() / 20_000.0);
            double factor = share(load, spawned[particles - 1] / was);
            cpu *= factor;
            gpu *= factor;
        }
        if (weather > 0 && !Float.isNaN(x.weather())) {
            int wet = (weather > 1 ? 1 : 0) - (x.weather() > 0 ? 1 : 0);
            cpu *= 1 + 0.05 * wet;
            gpu *= 1 + 0.08 * wet;
        }
        if (fov > 0) {
            double was = Float.isNaN(x.fov()) ? 70 : x.fov();
            double seen = Math.tan(Math.toRadians(fov) / 2) / Math.tan(Math.toRadians(was) / 2);
            cpu *= share(0.2, seen);
            gpu *= share(0.15, seen);
        }
        boolean wasOn = s.shaders() == 1;
        if (shaders == 1 && wasOn) {
            cpu *= 0.8;
            gpu *= 0.45;
        } else if (shaders == 2 && s.shaders() == 0) {
            cpu *= 1.25;
            gpu *= 2.2;
        }
        // The pack is taken to be most of the GPU's work while shaders are on.
        if (shaderLoad > 0 && (shaders == 2 || shaders == 0 && wasOn)) gpu *= share(0.7, shaderLoad / 100.0);
        return new double[]{cpu, gpu};
    }

    private static double kind(double crowd, int all, float count, int percent) {
        if (percent == 0 || all <= 0 || Float.isNaN(count)) return 1;
        return share(crowd * Math.min(1, count / all), percent / 100.0);
    }

    /** The factor on a whole when {@code part} of it is scaled. */
    private static double share(double part, double scale) {
        return 1 - part + part * scale;
    }

    private static int within(int v, int low, int high) {
        return v >= low && v <= high ? v : 0;
    }
}
