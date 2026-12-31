package bottled.minetuner.hud;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.FpsLatch;
import bottled.minetuner.core.SmartRules;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Which lists their conditions are hiding right now. Checked once a tick, not per frame. */
public final class SmartLists {

    private static final Map<Integer, FpsLatch> LATCHES = new HashMap<>();
    private static final Set<Integer> HIDDEN = new HashSet<>();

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
            if (rules.count() > 0 && !rules.shows(new SmartRules.World(dimension, multiplayer, tool, fpsLow))) {
                HIDDEN.add(list.id);
            }
        }
    }

    public static boolean hides(MineTunerConfig.StatListConfig list) {
        return HIDDEN.contains(list.id);
    }
}
