package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.Sanitize;
import bottled.minetuner.core.SmartRules;
import bottled.minetuner.hud.SmartLists;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The Smart tab: when the list shows, in plain words. */
final class SmartRows {

    private static final int FPS_STEP = 5;

    private SmartRows() {
    }

    static List<Row> rows(MineTunerConfig.StatListConfig list) {
        SmartRules rules = list.smart;
        List<Row> rows = new ArrayList<>();
        rows.add(Row.info("smart.title", text("title"), true));
        rows.add(toggle("smart.dimension", "dimension", rules.inDimension,
                () -> rules.inDimension = !rules.inDimension));
        if (rules.inDimension) {
            List<String> ids = dimensions(rules.dimension);
            rows.add(new Row("smart.which", "", new Row.Segmented(ids.stream().map(SmartRows::place).toList(),
                    ids.indexOf(rules.dimension), i -> rules.dimension = ids.get(i))));
        }
        rows.add(toggle("smart.multiplayer", "multiplayer", rules.multiplayer,
                () -> rules.multiplayer = !rules.multiplayer));
        rows.add(toggle("smart.tool", "tool", rules.holdingTool, () -> rules.holdingTool = !rules.holdingTool));
        rows.add(toggle("smart.fps", "fps", rules.lowFps, () -> rules.lowFps = !rules.lowFps));
        if (rules.lowFps) {
            rows.add(new Row("smart.limit", text("limit"), new Row.Stepper(Integer.toString(rules.fpsBelow),
                    by -> rules.fpsBelow = fps(rules.fpsBelow + by * FPS_STEP),
                    typed -> StatList.parse(typed, value -> rules.fpsBelow = fps(Math.round(value))))));
            if (Minecraft.getInstance().level != null) {
                rows.add(Row.info("smart.now",
                        I18n.get("gui.minetuner.smart.now", Minecraft.getInstance().getFps()), false));
            }
        }
        if (rules.count() > 1) {
            rows.add(new Row("smart.match", "", new Row.Segmented(List.of(text("all"), text("any")),
                    rules.matchAny ? 1 : 0, i -> rules.matchAny = i == 1)));
        }
        String status = status(list);
        if (status.equals("hidden")) status = "why." + SmartLists.why(list);
        String limit = Integer.toString(rules.fpsBelow);
        String place = place(rules.dimension);
        rows.add(Row.info("smart.status", I18n.get("gui.minetuner.smart." + status,
                status.equals("why.fps") ? limit : place), false));
        return rows;
    }

    /** The vanilla three, plus the saved one and the one the player is in if those are modded. */
    private static List<String> dimensions(String saved) {
        Set<String> ids = new LinkedHashSet<>(List.of(SmartRules.OVERWORLD, SmartRules.NETHER, SmartRules.END, saved));
        var level = Minecraft.getInstance().level;
        if (level != null) ids.add(level.dimension().identifier().getPath());
        return List.copyOf(ids);
    }

    private static String place(String id) {
        return switch (id) {
            case SmartRules.OVERWORLD -> text("dimension.overworld");
            case SmartRules.NETHER -> text("dimension.nether");
            case SmartRules.END -> text("dimension.end");
            default -> id;
        };
    }

    private static String status(MineTunerConfig.StatListConfig list) {
        if (!list.visible) return "off";
        if (list.smart.count() == 0) return "always";
        if (Minecraft.getInstance().level == null) return "waiting";
        return SmartLists.hides(list) ? "hidden" : "showing";
    }

    private static int fps(int value) {
        return Sanitize.clamp(value, SmartRules.MIN_FPS, SmartRules.MAX_FPS);
    }

    private static Row toggle(String id, String key, boolean on, Runnable flip) {
        return new Row(id, text(key), new Row.Toggle(on, flip));
    }

    private static String text(String key) {
        return I18n.get("gui.minetuner.smart." + key);
    }
}
