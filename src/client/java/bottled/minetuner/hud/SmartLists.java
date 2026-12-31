package bottled.minetuner.hud;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.FpsLatch;
import bottled.minetuner.core.SmartRules;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;

import java.util.HashMap;
import java.util.Map;

/** Which lists their conditions are hiding right now. Checked once a tick, not per frame. */
public final class SmartLists {

    private static final Map<Integer, FpsLatch> LATCHES = new HashMap<>();
    /** Why each hidden list is hidden, as {@link SmartRules#unmet} names it. */
    private static final Map<Integer, String> HIDDEN = new HashMap<>();

    private SmartLists() {
    }

    public static void tick(Minecraft mc) {
        HIDDEN.clear();
        if (mc.level == null || mc.player == null) {
            LATCHES.clear();
            return;
        }
        String dimension = mc.level.dimension().identifier().getPath();
        boolean multiplayer = !mc.hasSingleplayerServer();
        boolean tool = mc.player.getMainHandItem().has(DataComponents.TOOL);
        long now = System.nanoTime() / 1_000_000;
        for (MineTunerConfig.StatListConfig list : MineTunerConfig.getInstance().lists) {
            SmartRules rules = list.smart;
            boolean fpsLow = false;
            if (rules.lowFps) {
                fpsLow = LATCHES.computeIfAbsent(list.id, id -> new FpsLatch())
                        .update(mc.getFps(), rules.fpsBelow, now);
            } else {
                LATCHES.remove(list.id);
            }
            String why = rules.unmet(new SmartRules.World(dimension, multiplayer, tool, fpsLow));
            if (!why.isEmpty()) HIDDEN.put(list.id, why);
        }
    }

    public static boolean hides(MineTunerConfig.StatListConfig list) {
        return HIDDEN.containsKey(list.id);
    }

    /** Why the list is hidden, or "" if its conditions aren't hiding it. */
    public static String why(MineTunerConfig.StatListConfig list) {
        return HIDDEN.getOrDefault(list.id, "");
    }
}
