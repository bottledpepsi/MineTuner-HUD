package bottled.minetuner.sample.sources;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig.Stat;
import bottled.minetuner.sample.Cadence;
import bottled.minetuner.sample.SamplingContext;
import bottled.minetuner.sample.StatSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.resources.language.I18n;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** Settings, window, versions and installed mods. */
public final class EnvironmentInfoSource implements StatSource {

    private static final Set<Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            Stat.RENDER_DIST, Stat.SIM_DIST, Stat.SERVER_VIEW, Stat.RESOLUTION, Stat.SHADERS, Stat.MODS,
            Stat.MC_VERSION, Stat.LOADER, Stat.JAVA, Stat.OS));

    private Integer modCount;

    @Override
    public String id() {
        return "environment_info";
    }

    @Override
    public Set<Stat> feeds() {
        return FEEDS;
    }

    @Override
    public Cadence cadence() {
        return Cadence.THROTTLED;
    }

    @Override
    public void sample(SamplingContext ctx) {
        var mc = ctx.mc();
        put(Stat.RENDER_DIST, mc.options.renderDistance().get());
        // The integrated server follows the client's own option; a remote one tells us.
        put(Stat.SIM_DIST, mc.hasSingleplayerServer() ? mc.options.simulationDistance().get()
                : positive(MineTunerDataHolder.serverSimDistance));
        put(Stat.SERVER_VIEW, positive(MineTunerDataHolder.serverViewDistance));
        put(Stat.RESOLUTION, mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
        put(Stat.SHADERS, shaders());
        if (modCount == null) modCount = countMods();
        put(Stat.MODS, modCount);
        put(Stat.MC_VERSION, version("minecraft"));
        put(Stat.LOADER, version("fabricloader"));
        put(Stat.JAVA, System.getProperty("java.version"));
        put(Stat.OS, System.getProperty("os.name"));
    }

    private static void put(Stat stat, Object value) {
        MineTunerDataHolder.put(stat, value);
    }

    private static Integer positive(int value) {
        return value > 0 ? value : null;
    }

    private static String version(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse(null);
    }

    /** Mods the player installed: no built-ins, and no jars bundled inside another mod. */
    private static int countMods() {
        return (int) FabricLoader.getInstance().getAllMods().stream()
                .filter(m -> m.getContainingMod().isEmpty() && !m.getMetadata().getType().equals("builtin"))
                .count();
    }

    /** Null without Iris. Reflection keeps Iris from becoming a dependency. */
    private static String shaders() {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return null;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            boolean on = (boolean) api.getMethod("isShaderPackInUse").invoke(iris);
            return I18n.get(on ? "gui.minetuner.menu.on" : "gui.minetuner.menu.off");
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
