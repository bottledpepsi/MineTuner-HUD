package bottled.minetuner.core;

/**
 * When a list should show. With no condition set it always does; with several, either all of
 * them must hold or any one of them. Saved with the list, so the field names are the file's.
 */
public final class SmartRules {

    /** The vanilla dimension ids; a modded one is any other id path. */
    public static final String OVERWORLD = "overworld", NETHER = "the_nether", END = "the_end";

    public static final int MIN_FPS = 1, MAX_FPS = 1000, DEFAULT_FPS = 60;

    /** What the conditions are checked against. {@code dimension} is the id's path. */
    public record World(String dimension, boolean multiplayer, boolean holdingTool, boolean fpsLow) {
    }

    public boolean inDimension;
    public String dimension = NETHER;
    public boolean multiplayer;
    public boolean holdingTool;
    public boolean lowFps;
    public int fpsBelow = DEFAULT_FPS;
    public boolean matchAny;

    public int count() {
        return (inDimension ? 1 : 0) + (multiplayer ? 1 : 0) + (holdingTool ? 1 : 0) + (lowFps ? 1 : 0);
    }

    public void normalize() {
        if (dimension == null || dimension.isBlank()) dimension = NETHER;
        // Lists saved by 1.5.0 hold the old constant names.
        dimension = switch (dimension) {
            case "OVERWORLD" -> OVERWORLD;
            case "NETHER" -> NETHER;
            case "END" -> END;
            default -> dimension;
        };
        fpsBelow = Sanitize.clamp(fpsBelow, MIN_FPS, MAX_FPS);
    }

    /** Why the list is hidden, or "" when it shows: the first condition that doesn't hold. */
    public String unmet(World world) {
        if (shows(world)) return "";
        if (matchAny && count() > 1) return "any";
        if (inDimension && !dimension.equals(world.dimension())) return "dimension";
        if (multiplayer && !world.multiplayer()) return "multiplayer";
        if (holdingTool && !world.holdingTool()) return "tool";
        return "fps";
    }

    public boolean shows(World world) {
        int set = count();
        if (set == 0) return true;
        int met = (inDimension && dimension.equals(world.dimension()) ? 1 : 0)
                + (multiplayer && world.multiplayer() ? 1 : 0)
                + (holdingTool && world.holdingTool() ? 1 : 0)
                + (lowFps && world.fpsLow() ? 1 : 0);
        return matchAny ? met > 0 : met == set;
    }
}
