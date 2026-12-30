package bottled.minetuner.sample.sources;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig.Stat;
import bottled.minetuner.sample.Cadence;
import bottled.minetuner.sample.SamplingContext;
import bottled.minetuner.sample.StatSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.resources.language.I18n;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** Settings, window, versions and installed mods. */
public final class EnvironmentInfoSource implements StatSource {

    private static final Set<Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            Stat.RENDER_DIST, Stat.SIM_DIST, Stat.SERVER_VIEW, Stat.RESOLUTION, Stat.SHADERS, Stat.MODS,
            Stat.MC_VERSION, Stat.LOADER, Stat.JAVA, Stat.OS));

    private static final String JAVA_VERSION = System.getProperty("java.version");
    private static final String OS_NAME = System.getProperty("os.name");

    private Integer modCount;
    private boolean fixedRead;
    private String minecraftVersion;
    private String loaderVersion;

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
        if (!fixedRead) { // none of these change while the game runs
            fixedRead = true;
            minecraftVersion = version("minecraft");
            loaderVersion = version("fabricloader");
        }
        put(Stat.MC_VERSION, minecraftVersion);
        put(Stat.LOADER, loaderVersion);
        put(Stat.JAVA, JAVA_VERSION);
        put(Stat.OS, OS_NAME);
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

    private String shaders() {
        Boolean on = shadersInUse();
        return on == null ? null : I18n.get(on ? "gui.minetuner.menu.on" : "gui.minetuner.menu.off");
    }

    private static boolean irisLookedUp;
    private static Object iris;
    private static Method shaderPackInUse;

    /** Null without Iris. Reflection keeps Iris from becoming a dependency. */
    public static Boolean shadersInUse() {
        if (!irisLookedUp) {
            irisLookedUp = true;
            findIris();
        }
        if (shaderPackInUse == null) return null;
        try {
            return (boolean) shaderPackInUse.invoke(iris);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /**
     * The active shader pack's name, or empty. Iris's public API doesn't give it, so this reads an internal
     * method and reads as empty if that moves.
     */
    public static String shaderPackName() {
        if (!Boolean.TRUE.equals(shadersInUse())) return "";
        try {
            Object name = Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPackName").invoke(null);
            return name == null ? "" : name.toString();
        } catch (ReflectiveOperationException e) {
            return "";
        }
    }

    private static void findIris() {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            iris = api.getMethod("getInstance").invoke(null);
            shaderPackInUse = api.getMethod("isShaderPackInUse");
        } catch (ReflectiveOperationException e) {
            shaderPackInUse = null;
        }
    }
}
