package bottled.minetuner.stat;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Every stat the HUD can show. The constant names are saved in config files. */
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
