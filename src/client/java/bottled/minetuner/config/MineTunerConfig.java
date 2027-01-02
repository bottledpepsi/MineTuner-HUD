package bottled.minetuner.config;

import bottled.minetuner.core.ModernPalette;
import bottled.minetuner.core.Names;
import bottled.minetuner.MineTunerMod;
import bottled.minetuner.core.Preset;
import bottled.minetuner.core.ShareCode;
import bottled.minetuner.core.Sanitize;
import bottled.minetuner.core.ThresholdBands;
import bottled.minetuner.hud.TemplateEngine;
import bottled.minetuner.stat.StatDefinition;
import bottled.minetuner.stat.StatRegistry;
import bottled.minetuner.core.SmartRules;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Supplier;

public class MineTunerConfig {

    /**
     * Stats for which the rolling graph render mode is available.
     */
    public static final Set<Stat> GRAPHABLE_STATS = statsWhere(StatDefinition::supportsGraph);
    /**
     * Same idea as {@link #GRAPHABLE_STATS}, driven by {@code supportsThreshold()}.
     */
    public static final Set<Stat> THRESHOLD_STATS = statsWhere(StatDefinition::supportsThreshold);
    /**
     * Name of the built-in theme matching MineTuner's original, pre-Themes
     * hardcoded default appearance (showBackground=true, textShadow=false,
     * useCustomColor=false, textScale=1.0, default GraphStyle for every stat).
     * Also the permanent fallback for a dangling {@link #defaultThemeName}.
     */
    public static final String BUILTIN_DEFAULT_THEME = "Classic";
    private static final Gson GSON_COMPACT = new Gson();
    private static final Gson GSON =
            new GsonBuilder().setPrettyPrinting().create();
    /**
     * How long a debounced save waits for further changes before hitting disk.
     * Package-visible (mutable) so ConfigSaveDebounceTest can shrink it.
     */
    static long SAVE_DEBOUNCE_MS = 1000;
    /**
     * Resolved lazily (never in a static initializer) so this class can be loaded
     * without a running Fabric loader, e.g. from unit tests.
     */
    private static Supplier<Path> configPathSupplier =
            () -> FabricLoader.getInstance().getConfigDir().resolve("minetuner.json");
    /** Volatile: the sensor poller threads read it. */
    private static volatile MineTunerConfig INSTANCE;
    /** Settings for the whole mod, kept in minetuner-global.json; the rest stays with the lists. */
    private static final List<String> GLOBAL_KEYS = List.of("overlayEnabled", "vanillaFont", "reduceMotion",
            "stutterDetector", "hudScale", "defaultThemeName", "gpuSource", "gpuName",
            "hardwareSensorsEnabled", "hardwareSensorBaseUrl",
            "hardwareSensorPollIntervalMs", "hardwareSensorRequestTimeoutMs", "twelveHourClock",
            "alertGpuTemp", "alertGpuTempC", "alertHeap", "alertHeapPercent", "alertVram", "alertVramPercent",
            "alertSound");
    /** Marks a lists file whose global settings are newer than the global file's. */
    private static final String GLOBAL_NEWER = "globalSettingsNewer";
    public int nextId = 1;
    public List<StatListConfig> lists = new ArrayList<>();
    /** Every profile in the order shown. The one in use keeps its lists in {@link #lists}. */
    public List<Profile> profiles = new ArrayList<>();
    public int activeProfile;
    public static final int PROFILE_NAME_MAX = 32;
    /**
     * Global show/hide switch for the entire overlay.
     */
    public boolean overlayEnabled = true;
    /**
     * True from the first launch without a config file until the player closes the preset
     * picker. Missing from older configs, so existing users are never offered a preset.
     */
    public boolean presetPending = false;
    /** Skips menu animation and value pulses. */
    public boolean reduceMotion = false;
    /** Records hitches for the side panel and the frametime graph. */
    public boolean stutterDetector = true;
    /** Modern lists and menus use Minecraft's font instead of Inter. */
    public boolean vanillaFont = false;
    /**
     * Named, reusable appearance presets (see {@link ListTheme}), keyed by name.
     * Global — server-wide, not per-list — so a theme can be applied to any list.
     * A {@link LinkedHashMap} preserves insertion order for stable GUI display,
     * the same ordering-preservation approach {@code statOrder} uses for stats.
     */
    public Map<String, ListTheme> themes = new LinkedHashMap<>();
    /**
     * Name of the theme (a key into {@link #themes}) applied to every brand-new
     * list created via "Add List". Never affects existing lists. Falls back to
     * {@link #BUILTIN_DEFAULT_THEME} if it ever points at a deleted theme.
     */
    public String defaultThemeName = BUILTIN_DEFAULT_THEME;

    /**
     * Where GPU stats come from. Null only until {@link #clampGuiTuning} fills it in: a config
     * without it (or with an unknown value) gets AUTO if it had LHM on, else OFF.
     */
    public volatile GpuSource gpuSource;
    /** Part of a graphics card's name, to override OSHI's choice; blank picks automatically. */
    public volatile String gpuName = "";
    /** Enables LibreHardwareMonitor, which in AUTO fills what OSHI can't read. */
    public volatile boolean hardwareSensorsEnabled = false;

    /** Hardware warnings, all off until chosen. */
    public boolean alertGpuTemp, alertHeap, alertVram, alertSound;
    public static final int ALERT_TEMP_MIN = 40, ALERT_TEMP_MAX = 120;
    public static final int ALERT_PERCENT_MIN = 50, ALERT_PERCENT_MAX = 99;
    public int alertGpuTempC = 85;
    public int alertHeapPercent = 90;
    public int alertVramPercent = 90;

    /** How the clock stats read. */
    public boolean twelveHourClock = false;

    /** Size of Modern lists, 0.75 to 2; snaps to quarter steps. */
    public float hudScale = 1.0f;
    public String hardwareSensorBaseUrl = "http://localhost:8085";
    /**
     * Volatile: read from HardwareSensorPoller's background thread while written
     * from the render thread (the settings screen) — guarantees the
     * poller sees fresh values instead of relying on incidental synchronization
     * inside java.net.http internals.
     */
    public volatile int hardwareSensorPollIntervalMs = 1500;
    /**
     * Volatile: same cross-thread handoff as {@link #hardwareSensorPollIntervalMs}.
     */
    public volatile int hardwareSensorRequestTimeoutMs = 300;

    /** How close, in pixels, a dragged list has to be to a center line to snap to it. */
    public static final int DRAG_SNAP_PX = 6;
    public static final float TEXT_SCALE_MIN = 0.5f, TEXT_SCALE_MAX = 2.0f;
    private boolean savePending = false;
    private long saveRequestedAtMs = 0L;

    /**
     * Unmodifiable view over an EnumSet, so iteration is always in enum order (a
     * {@code toUnmodifiableSet()} would be randomised per JVM launch and make the saved
     * JSON's key order differ between launches).
     */
    private static Set<Stat> statsWhere(java.util.function.Predicate<StatDefinition> test) {
        EnumSet<Stat> out = EnumSet.noneOf(Stat.class);
        for (StatDefinition def : StatRegistry.all()) {
            if (test.test(def)) out.add(def.key());
        }
        return Collections.unmodifiableSet(out);
    }

    /**
     * Which {@link StatCategory} a stat belongs to in the toggle panel.
     */
    public static StatCategory categoryOf(Stat stat) {
        return switch (stat) {
            case TPS, MSPT, FPS, FRAMETIME, FPS_AVG, FPS_MIN, FPS_MAX, FPS_1PCT_LOW, FPS_01PCT_LOW, PING, MEMORY, CPU,
                 GC_TIME,
                 RENDERED_SECTIONS, PLAYERS_ONLINE,
                 GPU_TEMP, GPU_CLOCK, GPU_USAGE, VRAM_USED -> StatCategory.PERFORMANCE;
            case HEALTH, HUNGER, SATURATION, ARMOR, AIR, XP_LEVEL, XP_PROGRESS, GAME_MODE, SELECTED_SLOT, HELD_ITEM,
                 SPEED, VERTICAL_SPEED, MOVING -> StatCategory.PLAYER;
            case ENTITIES, CHUNKS, BIOME, DIMENSION, WEATHER, DIFFICULTY, LIGHT_LEVEL, SKY_LIGHT, BLOCK_LIGHT,
                 CAN_SEE_SKY, LOOKING_AT, CLOCK, GAME_TIME, DAY, SESSION -> StatCategory.WORLD;
            case COORDS, X, Y, Z, FACING, YAW, PITCH, CHUNK_POS, DISTANCE_FROM_SPAWN -> StatCategory.POSITION;
            case RENDER_DIST, SIM_DIST, SERVER_VIEW, RESOLUTION, SHADERS, MODS,
                 MC_VERSION, LOADER, JAVA, OS -> StatCategory.PERFORMANCE;
            case SPRINTING, SNEAKING, MOVE_STATE, VEHICLE, MOUNT_HP, ATTACK_CD,
                 BREAK_PROGRESS, ABSORPTION, XP_NEXT, XP_TOTAL, EFFECTS, DEATHS_SESSION,
                 DURABILITY, ARMOR_DUR, OFFHAND, STACK_SIZE, EMPTY_SLOTS, COOLDOWNS -> StatCategory.PLAYER;
        };
    }

    /**
     * Built straight from each threshold stat's own defaultGoodMin()/defaultWarnMin().
     */
    private static Map<String, ThresholdSettings> defaultThresholds() {
        Map<String, ThresholdSettings> m = new LinkedHashMap<>();
        for (Stat s : THRESHOLD_STATS) {
            StatDefinition def = StatRegistry.get(s);
            m.put(s.name(), new ThresholdSettings(false, def.defaultGoodMin(), def.defaultWarnMin()));
        }
        return m;
    }

    private static Path configPath() {
        return configPathSupplier.get();
    }

    /**
     * Test hook: redirects where the config file is read from / written to and
     * drops the cached instance so the next {@link #getInstance()} reloads.
     */
    public static void setConfigPathSupplier(Supplier<Path> supplier) {
        configPathSupplier = Objects.requireNonNull(supplier);
        INSTANCE = null;
    }

    public static MineTunerConfig getInstance() {
        if (INSTANCE == null) INSTANCE = load();
        return INSTANCE;
    }

    public static MineTunerConfig load() {
        Path path = configPath();
        boolean firstRun = !Files.exists(path);
        JsonObject global = readGlobal();
        if (!firstRun) {
            try (Reader r = Files.newBufferedReader(path)) {
                JsonObject tree = GSON.fromJson(r, JsonObject.class);
                if (tree != null) {
                    // Until the first save with a global file, the settings are still in the old one.
                    // But not if the global file couldn't be written last time: then this one is newer.
                    boolean newer = tree.has(GLOBAL_NEWER);
                    if (global != null && !newer) overlay(tree, global);
                    MineTunerConfig cfg = GSON.fromJson(tree, MineTunerConfig.class);
                    // Gson only overwrites a field when its key is present, so keys missing
                    // from an old file keep their field-initializer defaults; but it leaves
                    // null for anything it could not map (unknown enum constants, explicit
                    // nulls). normalize() turns every such hole back into a usable value.
                    cfg.normalize();
                    if (global == null || newer) cfg.save(); // moves an existing player's settings across
                    return cfg;
                }
            } catch (IOException | RuntimeException e) {
                // Covers JsonParseException (a RuntimeException) as well as any failure while
                // normalising. A config that cannot be used must never crash startup: keep
                // the broken file aside as a timestamped ".bak" so it is recoverable, then
                // continue on to fresh defaults below.
                MineTunerMod.LOGGER.error("Failed to load config ({}); backing up and starting fresh.", e.toString());
                backupCorrupt(path);
            }
        }
        MineTunerConfig defaults = global == null ? new MineTunerConfig()
                : GSON.fromJson(global, MineTunerConfig.class);
        defaults.presetPending = firstRun;
        defaults.backFillThemes();
        defaults.lists.add(new StatListConfig(0));
        defaults.nextId = 1;
        defaults.normalizeProfiles();
        defaults.save();
        return defaults;
    }

    /**
     * Copies an unparsable config file aside as "<name>.bak-<timestamp>".
     */
    private static void backupCorrupt(Path file) {
        try {
            Path backup = file.resolveSibling(file.getFileName() + ".bak-" + System.currentTimeMillis());
            Files.copy(file, backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            MineTunerMod.LOGGER.error("Backed up unreadable config to {}", backup);
        } catch (IOException copyFailed) {
            MineTunerMod.LOGGER.error("Could not back up unreadable config: {}", copyFailed.getMessage());
        }
    }

    /**
     * Matches MineTuner's original, pre-Themes hardcoded appearance exactly, so
     * every list saved before this feature shipped keeps rendering identically.
     */
    private static ListTheme builtinClassicTheme() {
        ListTheme t = new ListTheme(BUILTIN_DEFAULT_THEME);
        t.builtin = true;
        t.showBackground = true;
        t.textShadow = false;
        t.useCustomColor = false;
        t.overrideColor = 0xFFFFFFFF;
        t.overrideFillColor = 0xB8141820;
        t.overrideOutlineColor = 0x5E9BA9BE;
        t.textScale = 1.0f;
        t.paddingX = 6;
        t.paddingY = 5;
        return t;
    }

    /**
     * No background, no shadow — a lightweight overlay style.
     */
    private static ListTheme builtinMinimalTheme() {
        ListTheme t = new ListTheme("Minimal");
        t.builtin = true;
        t.showBackground = true;
        t.textShadow = false;
        t.useCustomColor = false;
        t.overrideColor = 0xFFFFFFFF;
        t.overrideFillColor = 0xB8141820;
        t.overrideOutlineColor = 0x00000000;
        t.textScale = 1.0f;
        t.paddingX = 3;
        t.paddingY = 3;
        return t;
    }

    /**
     * Bold, easy-to-read style: background on, shadow on, larger text.
     */
    private static ListTheme builtinHighContrastTheme() {
        ListTheme t = new ListTheme("High Contrast");
        t.builtin = true;
        t.showBackground = true;
        t.textShadow = false;
        t.useCustomColor = true;
        t.overrideColor = 0xFFFFFF00;
        t.overrideFillColor = 0xFF000000;
        t.overrideOutlineColor = 0xFFFFFFFF;
        t.textScale = 1.0f;
        t.paddingX = 6;
        t.paddingY = 5;
        return t;
    }

    // --- Themes ---

    /**
     * Brings a freshly deserialised config into a fully usable state: no null collections,
     * elements or enum fields, in-range numerics, unique list ids and a consistent
     * {@link #nextId}. Idempotent.
     */
    void normalize() {
        clampGuiTuning();
        if (lists == null) lists = new ArrayList<>();
        lists.removeIf(Objects::isNull);
        if (themes == null) themes = new LinkedHashMap<>();
        themes.values().removeIf(Objects::isNull);
        if (defaultThemeName == null) defaultThemeName = BUILTIN_DEFAULT_THEME;
        for (ListTheme t : themes.values()) t.normalize(TEXT_SCALE_MIN, TEXT_SCALE_MAX);
        backFillThemes();

        normalizeProfiles();
        for (StatListConfig list : allLists()) repair(list);
        assignUniqueListIds();
    }

    /** Turns every hole or out-of-range value in a parsed list back into a usable one. */
    private void repair(StatListConfig list) {
        if (list.statEnabled == null) list.statEnabled = new LinkedHashMap<>();
        if (list.statOrder == null) list.statOrder = new ArrayList<>();
        if (list.statSettings == null) list.statSettings = new LinkedHashMap<>();
        // Null elements/values (explicit JSON nulls) are dropped; backFill() re-creates
        // the ones a known stat needs.
        list.statOrder.removeIf(Objects::isNull);
        list.statSettings.values().removeIf(Objects::isNull);
        if (list.statThresholds == null) list.statThresholds = new LinkedHashMap<>();
        list.statThresholds.values().removeIf(Objects::isNull);
        if (list.templateLines == null) list.templateLines = new ArrayList<>();
        list.templateLines.removeIf(Objects::isNull);
        list.backFill();
        list.normalize(TEXT_SCALE_MIN, TEXT_SCALE_MAX);
        list.adoptShadowToggle();
    }

    private static final int MAX_SHARED_LISTS = 16;
    private static final List<String> NOT_SHARED =
            List.of("name", "visible", "smart", "anchorCorner", "anchorFracX", "anchorFracY", "snapX", "snapY");

    /** Lists as text for a chat message: each list's differences from a new one. */
    public String shareCode(List<StatListConfig> shared) {
        JsonObject defaults = newListTree();
        JsonArray out = new JsonArray();
        for (StatListConfig list : shared) {
            JsonObject tree = GSON.toJsonTree(list).getAsJsonObject();
            tree.remove("id"); // the receiver assigns its own
            NOT_SHARED.forEach(tree::remove); // naming and placing a list is the receiver's choice
            dropUnseen(tree, defaults);
            out.add(ShareDiff.diff(defaults, tree));
        }
        return ShareCode.encode(GSON_COMPACT.toJson(out));
    }

    /**
     * Resets whatever has no effect on how the list looks to its default, so it costs
     * nothing in a code: for example the order of hidden stats, or a text graph's style.
     */
    static void dropUnseen(JsonObject tree, JsonObject defaults) {
        boolean template = tree.get("useTemplate").getAsBoolean();
        JsonObject enabled = tree.getAsJsonObject("statEnabled");

        // Only the order of shown stats matters: move as few of them as possible from the default.
        List<String> order = new ArrayList<>(), shown = new ArrayList<>();
        defaults.getAsJsonArray("statOrder").forEach(e -> order.add(e.getAsString()));
        for (JsonElement e : tree.getAsJsonArray("statOrder")) {
            String stat = e.getAsString();
            if (!template && isOn(enabled, stat) && order.contains(stat) && !shown.contains(stat)) shown.add(stat);
        }
        Set<String> stay = ShareDiff.longestInOrder(order, shown);
        for (int i = 0; i < shown.size(); i++) {
            if (stay.contains(shown.get(i))) continue;
            order.remove(shown.get(i));
            order.add(i == 0 ? 0 : order.indexOf(shown.get(i - 1)) + 1, shown.get(i));
        }
        JsonArray reordered = new JsonArray();
        order.forEach(reordered::add);
        tree.add("statOrder", reordered);

        if (!template) tree.add("templateLines", defaults.get("templateLines"));
        if (!tree.get("useCustomColor").getAsBoolean()) tree.add("overrideColor", defaults.get("overrideColor"));

        // A template can name hidden stats, so their settings only go when there is none.
        for (String key : List.of("statSettings", "statThresholds")) {
            JsonObject stats = tree.getAsJsonObject(key), fresh = defaults.getAsJsonObject(key);
            for (String stat : List.copyOf(stats.keySet())) {
                if (!template && !isOn(enabled, stat)) {
                    if (fresh.has(stat)) stats.add(stat, fresh.get(stat));
                    else stats.remove(stat);
                }
            }
        }
        JsonObject thresholds = tree.getAsJsonObject("statThresholds");
        for (String stat : List.copyOf(thresholds.keySet())) {
            if (!thresholds.getAsJsonObject(stat).get("enabled").getAsBoolean()) {
                thresholds.add(stat, defaults.getAsJsonObject("statThresholds").get(stat));
            }
        }
        for (var entry : tree.getAsJsonObject("statSettings").entrySet()) {
            JsonObject settings = entry.getValue().getAsJsonObject();
            JsonObject graph = settings.getAsJsonObject("graphStyle");
            JsonObject plain = GSON.toJsonTree(new GraphStyle()).getAsJsonObject();
            if (!settings.get("renderAsGraph").getAsBoolean()) {
                settings.add("graphStyle", plain);
                continue;
            }
            if (!"FIXED_ACCENT".equals(graph.get("colorMode").getAsString())) {
                graph.add("accentColor", plain.get("accentColor"));
            }
            if (graph.get("autoScale").getAsBoolean()) {
                graph.add("fixedMin", plain.get("fixedMin"));
                graph.add("fixedMax", plain.get("fixedMax"));
            }
        }
    }

    private static boolean isOn(JsonObject enabled, String stat) {
        return enabled.has(stat) && enabled.get(stat).getAsBoolean();
    }

    /** What a code's lists are compared against: an untouched list. */
    private static JsonObject newListTree() {
        StatListConfig fresh = new StatListConfig(0);
        fresh.backFill();
        JsonObject tree = GSON.toJsonTree(fresh).getAsJsonObject();
        tree.remove("id");
        return tree;
    }

    /**
     * Adds a share code's lists beside the existing ones and returns how many. Throws
     * IllegalArgumentException, changing nothing, if the code isn't usable. The caller saves.
     */
    public int importLists(String code) {
        List<StatListConfig> added = new ArrayList<>();
        try {
            JsonObject defaults = newListTree();
            for (JsonElement patch : JsonParser.parseString(ShareCode.decode(code)).getAsJsonArray()) {
                if (!patch.isJsonObject() || added.size() == MAX_SHARED_LISTS) continue;
                StatListConfig list = GSON.fromJson(
                        ShareDiff.apply(defaults, patch.getAsJsonObject()), StatListConfig.class);
                repair(list);
                added.add(list);
            }
        } catch (RuntimeException e) { // Gson's parse errors are unchecked
            throw new IllegalArgumentException("unusable share code", e);
        }
        if (added.isEmpty()) throw new IllegalArgumentException("no lists in share code");
        for (StatListConfig list : added) {
            list.id = nextId++;
            list.name = "List " + list.id;
            list.anchorDx = null;
            list.anchorDy = null;
            // Staggered like new lists, so imports don't stack on each other.
            list.anchorFracX = Math.min(1.0, 0.01 + lists.size() * 0.05);
            list.anchorFracY = list.anchorFracX;
            lists.add(list);
        }
        return added.size();
    }

    /**
     * Makes list ids unique (re-ids later duplicates) and keeps {@link #nextId} above every id.
     */
    private void assignUniqueListIds() {
        int maxId = -1;
        List<StatListConfig> all = allLists();
        for (StatListConfig l : all) maxId = Math.max(maxId, l.id);
        nextId = Math.max(nextId, maxId + 1);
        Set<Integer> seen = new HashSet<>();
        for (StatListConfig l : all) {
            if (!seen.add(l.id)) {
                MineTunerMod.LOGGER.warn("Duplicate list id {} in config; assigning a new id.", l.id);
                l.id = nextId++;
                seen.add(l.id);
            }
        }
    }

    // --- Profiles ---

    /** A separate set of lists. */
    public static final class Profile {
        public String name;
        /** Null for the profile in use. */
        public List<StatListConfig> lists;

        Profile() {
        }

        private Profile(String name, List<StatListConfig> lists) {
            this.name = name;
            this.lists = lists;
        }
    }

    /** At least one profile, each with a name of its own. A file from before profiles gets one. */
    private void normalizeProfiles() {
        if (profiles == null) profiles = new ArrayList<>();
        profiles.removeIf(Objects::isNull);
        if (profiles.isEmpty()) profiles.add(new Profile("Main", null));
        activeProfile = Sanitize.clamp(activeProfile, 0, profiles.size() - 1);
        List<String> taken = new ArrayList<>();
        for (int i = 0; i < profiles.size(); i++) {
            Profile profile = profiles.get(i);
            profile.name = Names.unique(profile.name, "Profile", taken, PROFILE_NAME_MAX);
            taken.add(profile.name);
            if (profile.lists != null) profile.lists.removeIf(Objects::isNull);
            if (i == activeProfile) {
                // Never expected, but lists are never thrown away.
                if (profile.lists != null) lists.addAll(profile.lists);
                profile.lists = null;
            } else if (profile.lists == null) {
                profile.lists = new ArrayList<>();
            }
        }
    }

    private List<StatListConfig> listsOf(int profile) {
        return profile == activeProfile ? lists : profiles.get(profile).lists;
    }

    private List<StatListConfig> allLists() {
        List<StatListConfig> all = new ArrayList<>();
        for (int i = 0; i < profiles.size(); i++) all.addAll(listsOf(i));
        return all;
    }

    /**
     * Switches every list in use that has this name, ignoring case, to the opposite of the
     * first one. Returns whether they are now on, or null if none has the name. The caller saves.
     */
    public Boolean toggleListsNamed(String name) {
        Boolean on = null;
        for (StatListConfig list : lists) {
            if (!list.displayName().equalsIgnoreCase(name.strip())) continue;
            if (on == null) on = !list.visible;
            list.visible = on;
        }
        return on;
    }

    public List<String> profileNames() {
        return profiles.stream().map(p -> p.name).toList();
    }

    /** The position of the profile with this name, ignoring case, or -1. */
    public int findProfile(String name) {
        for (int i = 0; i < profiles.size(); i++) {
            if (profiles.get(i).name.equalsIgnoreCase(name.strip())) return i;
        }
        return -1;
    }

    /** Puts another profile's lists on screen. The caller saves. */
    public void switchProfile(int to) {
        if (to < 0 || to >= profiles.size() || to == activeProfile) return;
        profiles.get(activeProfile).lists = lists;
        lists = profiles.get(to).lists;
        profiles.get(to).lists = null;
        activeProfile = to;
    }

    /** Adds a profile with one new list and switches to it. */
    public int createProfile(String name) {
        String unique = Names.unique(name, "Profile", profileNames(), PROFILE_NAME_MAX);
        profiles.add(new Profile(unique, new ArrayList<>()));
        switchProfile(profiles.size() - 1);
        createList();
        return activeProfile;
    }

    /** Adds a copy of a profile, lists where they are, without switching to it. */
    public int duplicateProfile(int from) {
        List<StatListConfig> copies = new ArrayList<>();
        for (StatListConfig list : listsOf(from)) {
            StatListConfig copy = GSON.fromJson(GSON.toJson(list), StatListConfig.class);
            copy.id = nextId++;
            copies.add(copy);
        }
        String name = Names.unique(profiles.get(from).name + " copy", "Profile", profileNames(), PROFILE_NAME_MAX);
        profiles.add(new Profile(name, copies));
        return profiles.size() - 1;
    }

    /** A blank name keeps the old one. */
    public void renameProfile(int index, String name) {
        if (name == null || name.isBlank()) return;
        List<String> others = new ArrayList<>(profileNames());
        others.remove(index);
        profiles.get(index).name = Names.unique(name, "Profile", others, PROFILE_NAME_MAX);
    }

    /** Removes a profile and its lists. The last one stays. */
    public void deleteProfile(int index) {
        if (profiles.size() < 2 || index < 0 || index >= profiles.size()) return;
        if (index == activeProfile) switchProfile(index == 0 ? 1 : index - 1);
        for (StatListConfig list : profiles.get(index).lists) {
            TemplateEngine.invalidate(list.id);
            bottled.minetuner.hud.HudMotion.clear(list.id);
            bottled.minetuner.hud.ListFade.clear(list.id);
        }
        profiles.remove(index);
        if (activeProfile > index) activeProfile--;
    }

    /**
     * Clamps the HUD size and sensor settings (migrating {@link #gpuSource}), so a hand-edited or corrupted config
     * value can't produce a broken layout or a runaway polling loop.
     */
    public void clampGuiTuning() {
        hudScale = Sanitize.clamp(hudScale, 0.75f, 2.0f, 1.0f);
        hardwareSensorPollIntervalMs = Math.max(100, hardwareSensorPollIntervalMs);
        alertGpuTempC = Sanitize.clamp(alertGpuTempC, ALERT_TEMP_MIN, ALERT_TEMP_MAX);
        alertHeapPercent = Sanitize.clamp(alertHeapPercent, ALERT_PERCENT_MIN, ALERT_PERCENT_MAX);
        alertVramPercent = Sanitize.clamp(alertVramPercent, ALERT_PERCENT_MIN, ALERT_PERCENT_MAX);
        hardwareSensorRequestTimeoutMs = Math.max(50, hardwareSensorRequestTimeoutMs);
        if (gpuSource == null) gpuSource = hardwareSensorsEnabled ? GpuSource.AUTO : GpuSource.OFF;
        if (gpuName == null) gpuName = "";
    }

    public boolean usesOshi() {
        return gpuSource == GpuSource.AUTO || gpuSource == GpuSource.OSHI;
    }

    /** Whether an alert needs the GPU sensors. It never chooses a source by itself. */
    public boolean alertsWantGpu() {
        return (alertGpuTemp || alertVram) && gpuSource != GpuSource.OFF;
    }

    public boolean usesLhm() {
        return gpuSource == GpuSource.LHM || (gpuSource == GpuSource.AUTO && hardwareSensorsEnabled);
    }

    /**
     * Creates a brand-new, empty-starting-point list and applies the configured
     * {@link #defaultThemeName} theme to it, so a freshly-created list immediately
     * reflects the user's chosen default appearance instead of MineTuner's
     * originally-hardcoded appearance defaults. This is the ONLY list-construction
     * path that applies the default theme — {@link #duplicateList(int)} below
     * intentionally does not, since duplicating must keep copying the source
     * list's actual current appearance regardless of defaultThemeName.
     */
    public StatListConfig createList() {
        StatListConfig cfg = new StatListConfig(nextId++);
        // Stagger new lists diagonally so they don't stack on top of each
        // other — same idea as before but expressed as a screen fraction so
        // the stagger looks the same regardless of GUI scale.
        cfg.anchorFracX = 0.01 + lists.size() * 0.05;
        cfg.anchorFracY = 0.01 + lists.size() * 0.05;
        resolveDefaultTheme().applyTo(cfg);
        lists.add(cfg);
        return cfg;
    }

    /**
     * Replaces the starter list with a preset. Does nothing once the first-run choice is
     * over, so it can never overwrite lists a player has set up. The caller saves.
     */
    public void applyPreset(Preset preset) {
        if (!presetPending) return;
        StatListConfig list = new StatListConfig(nextId++);
        for (Stat s : Stat.values()) list.setEnabled(s, false);
        list.statOrder.removeAll(preset.stats);
        list.statOrder.addAll(0, preset.stats);
        for (String name : preset.stats) list.setEnabled(Stat.valueOf(name), true);
        list.backFill();
        for (String name : preset.graphs) list.getStatSettings(Stat.valueOf(name)).renderAsGraph = true;
        lists.clear();
        lists.add(list);
    }

    public void removeList(int id) {
        lists.removeIf(l -> l.id == id);
        TemplateEngine.invalidate(id); // drop any cached template parse/warn state for the deleted list.
        bottled.minetuner.hud.HudMotion.clear(id); // evict pulse state — ids are never reused, so it would leak otherwise.
        bottled.minetuner.hud.ListFade.clear(id);
    }

    /**
     * Duplicates the given list (by id) and appends the copy. Deliberately does NOT
     * touch themes/defaultThemeName — a duplicate always copies its source list's
     * actual current appearance, exactly as before this feature existed.
     */
    public StatListConfig duplicateList(int id) {
        for (StatListConfig lc : lists) {
            if (lc.id == id) {
                StatListConfig copy = lc.duplicate(nextId++);
                lists.add(copy);
                return copy;
            }
        }
        return null;
    }

    /**
     * Populates the built-in themes on first run and after loading an old config
     * that predates this feature. Built-ins are looked up by name and only added
     * if missing, so this is safe to call on every load without clobbering a
     * user's own edits to a same-named... well, users can't rename/overwrite
     * built-ins in the first place (see {@link #saveTheme}/{@link #deleteTheme}),
     * so built-in entries here are always exactly these hardcoded presets. Also
     * guarantees defaultThemeName always resolves to a real entry.
     */
    public void backFillThemes() {
        if (themes == null) themes = new LinkedHashMap<>();

        themes.putIfAbsent(BUILTIN_DEFAULT_THEME, builtinClassicTheme());
        themes.putIfAbsent("Minimal", builtinMinimalTheme());
        themes.putIfAbsent("High Contrast", builtinHighContrastTheme());

        if (defaultThemeName == null || !themes.containsKey(defaultThemeName)) {
            defaultThemeName = BUILTIN_DEFAULT_THEME;
        }
    }

    /**
     * The theme {@link #defaultThemeName} refers to, or the built-in default if
     * it's ever dangling (defensive — {@link #deleteTheme} already resets
     * defaultThemeName at delete-time, but this guards any other stale case).
     */
    public ListTheme resolveDefaultTheme() {
        ListTheme t = themes.get(defaultThemeName);
        if (t != null) return t;
        ListTheme fallback = themes.get(BUILTIN_DEFAULT_THEME);
        return fallback != null ? fallback : builtinClassicTheme();
    }

    /**
     * Saves {@code lc}'s current appearance as a theme under {@code name}: creates
     * a new theme, or re-captures an existing user-created one in place. Returns
     * false (no-op) if {@code name} already names a built-in theme, since
     * built-ins can't be overwritten by "save/re-save" — callers should keep the
     * Theme panel from offering this in the first place rather than relying on
     * this false return to surface the failure.
     *
     * <p>Typing an EXISTING user-created theme's name into the Theme panel's
     * "+ Save as new theme" prompt re-captures that theme in place rather than
     * erroring or creating a duplicate — this is how "update an existing
     * theme" is supported without a separate re-save control/interaction in
     * the panel itself (see item 6 in the feature spec, which allows deferring
     * a dedicated update action if it would complicate the panel).
     */
    public boolean saveTheme(String name, StatListConfig lc) {
        if (name == null || name.isBlank()) return false;
        ListTheme existing = themes.get(name);
        if (existing != null && existing.builtin) return false;
        if (existing != null) {
            existing.recaptureFrom(lc);
        } else {
            themes.put(name, ListTheme.captureFrom(name, lc));
        }
        return true;
    }

    /**
     * Deletes a user-created theme by name. No-op (returns false) for built-ins
     * or unknown names. If defaultThemeName pointed at the deleted theme, resets
     * it back to the built-in default here at delete-time — the single place this
     * needs handling, rather than a fallback check scattered across every read
     * site (resolveDefaultTheme() above still guards defensively either way).
     */
    public boolean deleteTheme(String name) {
        ListTheme t = themes.get(name);
        if (t == null || t.builtin) return false;
        themes.remove(name);
        if (name.equals(defaultThemeName)) defaultThemeName = BUILTIN_DEFAULT_THEME;
        return true;
    }

    /**
     * Marks the config dirty and schedules a debounced write instead of serializing
     * + writing the whole file synchronously on the render thread. Editor panels call
     * this for every toggle/stepper/drag-release; the actual write happens in
     * {@link #tickSave()} once the debounce window elapses with no further changes.
     * Rapid interactions (holding a +/- stepper, dragging) coalesce into one write.
     */
    public void requestSave() {
        bottled.minetuner.hud.HudMotion.resetWidths();
        savePending = true;
        if (saveRequestedAtMs == 0L) saveRequestedAtMs = System.currentTimeMillis();
    }

    /**
     * Flushes a pending debounced save once the debounce window has elapsed. Called
     * once per client tick from MineTunerClient's tick hook — never on the render
     * loop between frames, so the disk write cost lands at most once per second of
     * active editing instead of once per click.
     */
    public void tickSave() {
        if (!savePending) return;
        if (System.currentTimeMillis() - saveRequestedAtMs < SAVE_DEBOUNCE_MS) return;
        savePending = false;
        saveRequestedAtMs = 0L;
        save();
    }

    /**
     * Writes a pending debounced change to disk immediately (screen close, world
     * disconnect, client shutdown) so a crash right after an edit can't lose it.
     */
    public void flushSave() {
        if (!savePending) return;
        savePending = false;
        saveRequestedAtMs = 0L;
        save();
    }

    /**
     * Writes the config atomically.
     */
    public void save() {
        // Whatever was waiting for the debounce is about to be written.
        savePending = false;
        saveRequestedAtMs = 0L;
        bottled.minetuner.hud.HudMotion.resetWidths();
        clampGuiTuning();
        JsonObject tree = GSON.toJsonTree(this).getAsJsonObject();
        JsonObject global = new JsonObject();
        for (String key : GLOBAL_KEYS) {
            if (tree.has(key)) global.add(key, tree.get(key));
        }
        // Global settings leave the lists file only once they are safely in their own.
        if (write(globalPath(), global)) GLOBAL_KEYS.forEach(tree::remove);
        else tree.addProperty(GLOBAL_NEWER, true);
        write(configPath(), tree);
    }

    private static Path globalPath() {
        return configPath().resolveSibling("minetuner-global.json");
    }

    /** The global settings on disk, or null if there are none that can be read. */
    private static JsonObject readGlobal() {
        Path path = globalPath();
        if (!Files.exists(path)) return null;
        try (Reader r = Files.newBufferedReader(path)) {
            JsonObject global = GSON.fromJson(r, JsonObject.class);
            if (global != null) GSON.fromJson(global, MineTunerConfig.class); // rejects wrong types
            return global;
        } catch (IOException | RuntimeException e) {
            MineTunerMod.LOGGER.error("Failed to load global settings ({}); backing up.", e.toString());
            backupCorrupt(path);
            return null;
        }
    }

    private static void overlay(JsonObject tree, JsonObject global) {
        for (String key : GLOBAL_KEYS) {
            if (global.has(key)) tree.add(key, global.get(key));
        }
    }

    private static boolean holds(Path file, String content) {
        try {
            return Files.isRegularFile(file) && Files.readString(file).equals(content);
        } catch (IOException e) {
            return false; // unreadable or not text: write it again
        }
    }

    private static boolean write(Path file, JsonObject tree) {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        String json = GSON.toJson(tree);
        if (holds(file, json)) return true;
        try {
            Files.writeString(tmp, json);
            try {
                Files.move(tmp, file,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            MineTunerMod.LOGGER.error("Failed to save {}: {}", file.getFileName(), e.getMessage());
            // Best-effort cleanup so a failed save doesn't leave a stray .tmp
            // file behind to confuse the next save attempt.
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
            }
            return false;
        }
    }

    /**
     * Which screen corner a list is anchored to.
     */
    public enum Corner {
        TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
    }

    /**
     * How this list snaps to the vertical centre line (x-axis).
     */
    public enum SnapX {
        NONE,
        LEFT_ON_CENTER,    // left edge on the centre line.
        CENTER_ON_CENTER,  // centre on the centre line.
        RIGHT_ON_CENTER    // right edge on the centre line.
    }

    /**
     * How this list snaps to the horizontal centre line (y-axis).
     */
    public enum SnapY {
        NONE,
        TOP_ON_CENTER,     // top edge on the centre line.
        CENTER_ON_CENTER,  // centre on the centre line.
        BOTTOM_ON_CENTER   // bottom edge on the centre line.
    }

    public enum Stat {
        // --- Performance ---
        TPS, MSPT, FPS, FRAMETIME, FPS_AVG, FPS_MIN, FPS_MAX, FPS_1PCT_LOW, FPS_01PCT_LOW, PING, MEMORY, CPU,
        ENTITIES, CHUNKS, RENDERED_SECTIONS,
        COORDS, X, Y, Z, FACING, YAW, PITCH, SPEED, GC_TIME,
        BIOME, LIGHT_LEVEL, DIMENSION,
        // --- Player vitals ---
        HEALTH, HUNGER, SATURATION, ARMOR, AIR,
        XP_LEVEL, XP_PROGRESS, GAME_MODE, SELECTED_SLOT, HELD_ITEM,
        // --- World state ---
        WEATHER, DIFFICULTY,
        SKY_LIGHT, BLOCK_LIGHT, CAN_SEE_SKY,
        // --- Misc world/player ---
        PLAYERS_ONLINE, DISTANCE_FROM_SPAWN, CHUNK_POS, VERTICAL_SPEED,
        // --- Targeting ---
        LOOKING_AT, MOVING,
        // --- Hardware sensors ---
        GPU_TEMP, GPU_CLOCK, GPU_USAGE, VRAM_USED,
        // --- Settings and environment, movement, player, items ---
        RENDER_DIST, SIM_DIST, SERVER_VIEW, RESOLUTION, SHADERS, MODS,
        MC_VERSION, LOADER, JAVA, OS, SPRINTING, SNEAKING,
        MOVE_STATE, VEHICLE, MOUNT_HP, ATTACK_CD, BREAK_PROGRESS, ABSORPTION,
        XP_NEXT, XP_TOTAL, EFFECTS, DEATHS_SESSION, DURABILITY, ARMOR_DUR,
        OFFHAND, STACK_SIZE, EMPTY_SLOTS, COOLDOWNS,
        CLOCK, GAME_TIME, DAY, SESSION;

        private static final Map<String, Stat> BY_NAME = new HashMap<>();

        static {
            for (Stat s : values()) BY_NAME.put(s.name(), s);
        }

        /**
         * The stat whose constant name equals {@code name} (case-insensitively, locale
         * independent), or null. Never throws.
         */
        public static Stat byName(String name) {
            if (name == null) return null;
            Stat stat = BY_NAME.get(name); // saved names are already upper case
            return stat != null ? stat : BY_NAME.get(name.toUpperCase(Locale.ROOT));
        }
    }

    /**
     * Groups {@link Stat} constants for the redesigned toggle/reorder panel — see
     * {@link #categoryOf(Stat)} for the stat-to-category mapping.
     */
    public enum StatCategory {
        PERFORMANCE, PLAYER, WORLD, POSITION
    }

    public enum GpuSource {AUTO, OSHI, LHM, OFF}

    public enum ModernTheme {CLASSIC, MINIMAL, HIGH_CONTRAST}

    /**
     * How much of the graph's current/min/max value readout is drawn.
     */
    public enum ListStyle {LEGACY, MODERN}

    public enum GraphWindow {
        // Graphs saved with the old 10 s window move to 15 s.
        @com.google.gson.annotations.SerializedName(value = "SECONDS_15", alternate = "SECONDS_10")
        SECONDS_15(15), SECONDS_30(30), SECONDS_60(60);

        private final int seconds;

        GraphWindow(int seconds) {
            this.seconds = seconds;
        }

        public long nanos() {
            return seconds * 1_000_000_000L;
        }
    }

    public enum GraphValueDisplay {
        NONE, CURRENT, MIN_CURRENT_MAX
    }

    /**
     * How a graph's plot is colored.
     */
    public enum GraphColorMode {
        /**
         * Whole graph tinted by the current value's threshold color.
         */
        CURRENT_THRESHOLD,
        /**
         * Each historical sample colored by its own value at the time it was recorded.
         */
        PER_SEGMENT_THRESHOLD,
        /**
         * A single user-chosen accent color for the whole graph.
         */
        FIXED_ACCENT,
        /**
         * Smooth color interpolation across the visible range (blue→green→yellow→red).
         */
        GRADIENT
    }

    public static class StatSettings {
        /**
         * Show the label prefix (e.g. "TPS: " before "20.0") in classic text mode.
         */
        public boolean showPrefix = true;
        /**
         * Decimal places for stats that support it (TPS, MSPT, CPU, Speed).
         */
        public int decimals = 1;
        /**
         * Render as a graph instead of text.
         */
        public boolean renderAsGraph = false;
        /**
         * Graph visuals, used only when renderAsGraph is true.
         */
        public GraphStyle graphStyle = new GraphStyle();

        /**
         * Repairs a null graph style and clamps decimals into the supported 0-6 range.
         */
        void normalize() {
            if (graphStyle == null) graphStyle = new GraphStyle();
            decimals = Sanitize.clamp(decimals, 0, 6);
            graphStyle.normalize();
        }

        public StatSettings copy() {
            StatSettings c = new StatSettings();
            c.showPrefix = showPrefix;
            c.decimals = decimals;
            c.renderAsGraph = renderAsGraph;
            c.graphStyle = (graphStyle != null ? graphStyle : new GraphStyle()).copy();
            return c;
        }
    }

    /**
     * Per-graph visual settings.
     */
    public static class GraphStyle {
        public boolean showPanelBackground = true;
        public boolean showGridlines = true;
        public boolean showPeakMarkers = true;
        public GraphValueDisplay valueDisplay = GraphValueDisplay.CURRENT; // NONE, CURRENT, MIN_CURRENT_MAX.
        public int smoothing = 0; // 0 = off, else moving-average window size (2/3/4).
        public boolean autoScale = true;
        public float fixedMin = 0f;
        public float fixedMax = 100f;
        public int width = 80;   // px.
        public int height = 28;  // px.
        public GraphWindow window = GraphWindow.SECONDS_30;
        public GraphColorMode colorMode = GraphColorMode.CURRENT_THRESHOLD; // CURRENT_THRESHOLD, PER_SEGMENT_THRESHOLD, FIXED_ACCENT, GRADIENT.
        public int accentColor = ModernPalette.BAND_GOOD; // used when colorMode == FIXED_ACCENT.

        public GraphStyle() {
        }

        /**
         * Repairs null enum fields and clamps numerics into the ranges the editors offer.
         */
        void normalize() {
            if (valueDisplay == null) valueDisplay = GraphValueDisplay.CURRENT;
            if (window == null) window = GraphWindow.SECONDS_30;
            if (colorMode == null) colorMode = GraphColorMode.CURRENT_THRESHOLD;
            width = Sanitize.clamp(width, 20, 400);
            height = Sanitize.clamp(height, 10, 200);
            smoothing = Sanitize.clamp(smoothing, 0, 4);
            fixedMin = Sanitize.clamp(fixedMin, -1.0e9f, 1.0e9f, 0f);
            fixedMax = Sanitize.clamp(fixedMax, -1.0e9f, 1.0e9f, 100f);
        }

        /**
         * Field-by-field copy.
         */
        public GraphStyle copy() {
            GraphStyle c = new GraphStyle();
            c.showPanelBackground = showPanelBackground;
            c.showGridlines = showGridlines;
            c.showPeakMarkers = showPeakMarkers;
            c.valueDisplay = valueDisplay;
            c.smoothing = smoothing;
            c.autoScale = autoScale;
            c.fixedMin = fixedMin;
            c.fixedMax = fixedMax;
            c.width = width;
            c.height = height;
            c.window = window;
            c.colorMode = colorMode;
            c.accentColor = accentColor;
            return c;
        }
    }

    /**
     * A user-configurable two-cutoff threshold for a stat's green/yellow/red.
     */
    public static class ThresholdSettings {
        /**
         * false = ignore goodMin/warnMin and use the built-in default.
         */
        public boolean enabled = false;
        /**
         * Cutoff for the "good" (green) color band. Whether higher or lower values
         * count as better depends on the stat (e.g. TPS/FPS are higher-is-better,
         * while ping/CPU%/GPU temp are lower-is-better) — see each StatDefinition's
         * color() method for the exact comparison it uses.
         */
        public float goodMin;
        /**
         * Cutoff for the "warning" (yellow) color band; below/above this (per the
         * same higher-or-lower-is-better direction as goodMin) is "bad" (red).
         */
        public float warnMin;

        public ThresholdSettings() {
        }

        public ThresholdSettings(boolean enabled, float goodMin, float warnMin) {
            this.enabled = enabled;
            this.goodMin = goodMin;
            this.warnMin = warnMin;
        }

        /** Moves one cutoff, pushing the other along if they would cross. */
        public void step(boolean good, float by, boolean higherIsBetter) {
            float next = Math.max(0f, Math.round(((good ? goodMin : warnMin) + by) * 10f) / 10f);
            if (good) goodMin = next;
            else warnMin = next;
            if (higherIsBetter ? warnMin > goodMin : warnMin < goodMin) {
                if (good) warnMin = goodMin;
                else goodMin = warnMin;
            }
            normalize(higherIsBetter);
        }

        public ThresholdSettings copy() {
            return new ThresholdSettings(this.enabled, this.goodMin, this.warnMin);
        }

        /**
         * Enforces cut-offs that are finite, &gt;= 0 and ordered for the stat's direction
         * (see {@link ThresholdBands#normalize}). Already-valid values are left untouched.
         */
        public void normalize(boolean higherIsBetter) {
            ThresholdBands.Cutoffs c = ThresholdBands.normalize(goodMin, warnMin, higherIsBetter);
            goodMin = c.good();
            warnMin = c.warn();
        }
    }

    public static class StatListConfig {
        /**
         * Unique id, starts from 0.
         */
        public int id;
        /**
         * User-visible name shown in the GUI.
         */
        public String name;
        /** The list's own on/off switch. Missing from older configs, which leaves it on. */
        public boolean visible = true;
        /** Conditions for showing the list; none set means always. */
        public SmartRules smart = new SmartRules();

        // Per-stat enabled flags, display order, and individual settings.
        public Map<String, Boolean> statEnabled = defaultEnabledMap();
        public List<String> statOrder = defaultOrder();
        public Map<String, StatSettings> statSettings = new LinkedHashMap<>();
        /**
         * Per-stat color thresholds, keyed by Stat.name().
         */
        public Map<String, ThresholdSettings> statThresholds = defaultThresholds();

        // Position.
        public Corner anchorCorner = Corner.TOP_LEFT;
        /**
         * Offset from the anchor corner's horizontal edge, normalized as a fraction of
         * the screen's width so the list stays in the same relative spot at any GUI scale.
         */
        public double anchorFracX = 0.01;
        /**
         * Offset from the anchor corner's vertical edge, normalized as a fraction of
         * the screen's height so the list stays in the same relative spot at any GUI scale.
         */
        public double anchorFracY = 0.01;

        /**
         * Legacy raw-pixel offsets from before positions were normalized.
         */
        public Integer anchorDx = null;
        public Integer anchorDy = null;

        // Appearance.
        /**
         * Null only between loading a 1.x config and {@link #normalize}, which makes it
         * LEGACY. Lists created by this version are MODERN (see the id constructor).
         */
        public ListStyle style;
        public boolean showBackground = true;
        public boolean textShadow = false;
        /** Modern's card style, set by picking a theme. Null is {@link ModernTheme#CLASSIC}. */
        public ModernTheme modernTheme;
        /** Modern's card, outline and Modern or Legacy text shadow colors. Null keeps the look's own. */
        public Integer cardColor;
        public Integer edgeColor;
        public Integer shadowColor;
        /**
         * False only for lists saved while Modern forced a shadow on lists without a
         * background; {@link #adoptShadowToggle} turns their toggle on to match.
         */
        public boolean shadowFollowsToggle;
        /**
         * When true, overrideColor replaces each stat's normal/threshold color.
         */
        public boolean useCustomColor = false;
        /**
         * ARGB color used when useCustomColor is true.
         */
        public int overrideColor = 0xFFFFFFFF;

        public int overrideFillColor = 0xB8141820;
        public int overrideOutlineColor = 0x5E9BA9BE;
        /**
         * Text scale multiplier for this list, 0.5–2.0.
         */
        public float textScale = 1.0f;
        /**
         * Horizontal content padding in GUI pixels at 1x scale.
         */
        public int paddingX = 6;
        /**
         * Vertical content padding in GUI pixels at 1x scale.
         */
        public int paddingY = 5;

        // Snap.
        public SnapX snapX = SnapX.NONE;
        public SnapY snapY = SnapY.NONE;

        /**
         * false (default) = classic per-stat-line mode.
         */
        public boolean useTemplate = false;
        /**
         * One markup string per rendered line, used only when {@link #useTemplate} is true.
         */
        public List<String> templateLines = new ArrayList<>();

        public StatListConfig() {
        }

        public StatListConfig(int id) {
            this.id = id;
            this.name = "List " + id;
            this.style = ListStyle.MODERN;
            this.shadowFollowsToggle = true;
        }

        /** Keeps an older Modern list looking the same, once. */
        void adoptShadowToggle() {
            if (!shadowFollowsToggle && style == ListStyle.MODERN && !showBackground) textShadow = true;
            shadowFollowsToggle = true;
        }

        /**
         * TPS/MSPT/FPS start enabled so a brand-new list shows something useful out of the
         * box; every other stat starts disabled until the user opts in via the editor.
         */
        private static Map<String, Boolean> defaultEnabledMap() {
            Map<String, Boolean> m = new LinkedHashMap<>();
            for (Stat s : Stat.values()) {
                m.put(s.name(), s == Stat.TPS || s == Stat.MSPT || s == Stat.FPS);
            }
            return m;
        }

        private static List<String> defaultOrder() {
            List<String> l = new ArrayList<>();
            for (Stat s : Stat.values()) l.add(s.name());
            return l;
        }

        public boolean isEnabled(Stat stat) {
            return statEnabled.getOrDefault(stat.name(), false);
        }

        public void setEnabled(Stat stat, boolean value) {
            statEnabled.put(stat.name(), value);
        }

        /**
         * Adds this list's visible stats into {@code out} (enabled, no duplicates)
         * WITHOUT allocating — the per-tick demand-sampling path. Membership mirrors
         * {@link #getVisibleStats()} exactly; iteration order does not (an EnumSet
         * walks enum-declaration order), which is fine because demand is a membership
         * test. Rendering order keeps going through getVisibleStats().
         */
        public void collectVisibleStats(java.util.EnumSet<Stat> out) {
            for (String n : statOrder) {
                Stat s = Stat.byName(n);
                if (s != null && isEnabled(s)) out.add(s);
            }
        }

        /**
         * Returns stats in statOrder order, enabled only, no duplicates.
         */
        public List<Stat> getVisibleStats() {
            List<Stat> result = new ArrayList<>();
            fillVisibleStats(result, EnumSet.noneOf(Stat.class));
            return result;
        }

        /** {@link #getVisibleStats()} into collections the caller keeps, which it empties first. */
        public void fillVisibleStats(List<Stat> out, EnumSet<Stat> seen) {
            out.clear();
            seen.clear();
            for (String n : statOrder) {
                Stat s = Stat.byName(n);
                if (s != null && isEnabled(s) && seen.add(s)) out.add(s);
            }
        }

        /**
         * Gets (or lazily creates) the settings for a stat.
         */
        public StatSettings getStatSettings(Stat stat) {
            StatSettings ss = statSettings.get(stat.name());
            if (ss == null) {
                ss = new StatSettings();
                ss.decimals = StatRegistry.get(stat).defaultDecimals();
                statSettings.put(stat.name(), ss);
            }
            if (ss.graphStyle == null) ss.graphStyle = new GraphStyle();
            return ss;
        }

        /**
         * The custom threshold for a stat, or null if the stat isn't threshold-capable
         * (i.e. not in {@link MineTunerConfig#THRESHOLD_STATS}).
         */
        public ThresholdSettings getThreshold(Stat stat) {
            if (!THRESHOLD_STATS.contains(stat)) return null;
            return statThresholds.get(stat.name());
        }

        /**
         * Back-fills any fields added since this config was written.
         */
        public void backFill() {
            if (name == null) name = "List " + id;
            if (statEnabled == null) statEnabled = new LinkedHashMap<>();
            if (statOrder == null) statOrder = new ArrayList<>();
            if (statSettings == null) statSettings = new LinkedHashMap<>();
            if (anchorCorner == null) anchorCorner = Corner.TOP_LEFT;
            if (snapX == null) snapX = SnapX.NONE;
            if (snapY == null) snapY = SnapY.NONE;
            // Names that no longer map to a Stat (renamed/removed constants) are dropped so
            // they are not carried around forever.
            // Repeats go too, and any other spelling becomes the stat's own name.
            EnumSet<Stat> ordered = EnumSet.noneOf(Stat.class);
            statOrder.removeIf(n -> n == null || Stat.byName(n) == null || !ordered.add(Stat.byName(n)));
            statOrder.replaceAll(n -> Stat.byName(n).name());
            if (statThresholds == null) statThresholds = new LinkedHashMap<>();
            // Gson leaves this null (not the field initializer) if it's missing
            // from an old config's JSON.
            if (templateLines == null) templateLines = new ArrayList<>();
            if (smart == null) smart = new SmartRules();
            smart.normalize();

            // Migrate old raw-pixel anchorDx/anchorDy (pre-normalized-position
            // configs) into normalized anchorFracX/Y, dividing by a reference
            // 1x-GUI-scale-ish screen size at save time, which we don't know
            // anymore but approximate with REFERENCE_W/H below. This keeps
            // existing lists close to where they were, and from then on their
            // position is scale-stable. anchorDx/Dy are nulled out after
            // migrating so this doesn't re-run on later loads and doesn't
            // clobber a position the user has since re-dragged.
            if (anchorDx != null || anchorDy != null) {
                final double REFERENCE_W = 320.0; // matches Minecraft's default GUI-scaled width at scale 1 on a common 1080p.
                final double REFERENCE_H = 240.0;
                anchorFracX = (anchorDx != null ? anchorDx : 4) / REFERENCE_W;
                anchorFracY = (anchorDy != null ? anchorDy : 4) / REFERENCE_H;
                anchorDx = null;
                anchorDy = null;
            }

            for (Stat s : Stat.values()) {
                statEnabled.putIfAbsent(s.name(), false);
                if (ordered.add(s)) statOrder.add(s.name());
                StatSettings ss = statSettings.computeIfAbsent(s.name(),
                        k -> {
                            StatSettings fresh = new StatSettings();
                            fresh.decimals = StatRegistry.get(s).defaultDecimals();
                            return fresh;
                        });
                if (ss.graphStyle == null) ss.graphStyle = new GraphStyle();
            }
            // Only if something is missing, and at most once: the entries go into this list's map.
            Map<String, ThresholdSettings> defaults = null;
            for (Stat s : THRESHOLD_STATS) {
                if (statThresholds.get(s.name()) == null) {
                    if (defaults == null) defaults = defaultThresholds();
                    statThresholds.put(s.name(), defaults.get(s.name()));
                }
                statThresholds.get(s.name())
                        .normalize(StatRegistry.get(s).higherIsBetter());
            }
        }

        /**
         * Clamps every per-list numeric and every nested graph/stat setting into its valid
         * range and repairs null enum fields. {@code textScaleMin/Max} are the global bounds.
         */
        void normalize(float textScaleMin, float textScaleMax) {
            if (anchorCorner == null) anchorCorner = Corner.TOP_LEFT;
            if (snapX == null) snapX = SnapX.NONE;
            if (snapY == null) snapY = SnapY.NONE;
            if (style == null) style = ListStyle.LEGACY;
            textScale = Sanitize.clamp(textScale, textScaleMin, textScaleMax, 1.0f);
            paddingX = Sanitize.clamp(paddingX, 0, ListTheme.MAX_PADDING);
            paddingY = Sanitize.clamp(paddingY, 0, ListTheme.MAX_PADDING);
            anchorFracX = Sanitize.clamp(anchorFracX, 0.0, 1.0, 0.01);
            anchorFracY = Sanitize.clamp(anchorFracY, 0.0, 1.0, 0.01);
            for (StatSettings ss : statSettings.values()) ss.normalize();
        }

        /**
         * Display name used in the GUI header.
         */
        public String displayName() {
            return (name == null || name.isBlank()) ? "List " + id : name;
        }

        /**
         * Deep-copies this list's settings into a brand-new list with the given id,
         * nested mutable maps included, so editing the copy can never affect the original.
         * Implemented as a Gson round-trip (the config's own persistence format) so a field
         * added in the future is copied automatically instead of being silently dropped.
         */
        public StatListConfig duplicate(int newId) {
            StatListConfig copy = GSON.fromJson(GSON.toJson(this), StatListConfig.class);
            copy.id = newId;
            copy.name = displayName() + " (copy)";
            // Nudge the copy so it doesn't sit exactly on top of the original;
            // 0.02 of screen size lands close to the old 12px-at-reference-size
            // nudge without hardcoding a pixel amount that would drift when
            // rendered at a different GUI scale than duplication happened at.
            copy.anchorFracX = anchorFracX + 0.02;
            copy.anchorFracY = anchorFracY + 0.02;
            // Legacy raw-pixel offsets are never carried over to a copy.
            copy.anchorDx = null;
            copy.anchorDy = null;
            return copy;
        }
    }
}
