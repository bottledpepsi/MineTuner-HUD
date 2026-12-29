package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.ShareCode;
import bottled.minetuner.hud.TemplateEngine;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.List;

/** The Stats tab of a list in template mode: its lines, to edit, delete and add to. */
final class TemplateRows {

    private static final int LINE_MAX = 200;
    private static final long CONFIRM_NANOS = 3_000_000_000L;

    /** The template line whose delete button was pressed once. */
    private int armedLine = -1;
    private long armedAt;

    void reset() {
        armedLine = -1;
    }

    List<Row> rows(MineTunerConfig.StatListConfig list) {
        List<Row> rows = new ArrayList<>();
        boolean armedStill = System.nanoTime() - armedAt < CONFIRM_NANOS;
        for (int i = 0; i < list.templateLines.size(); i++) {
            int line = i;
            boolean armed = armedStill && line == armedLine;
            rows.add(new Row("line" + i, "", new Row.Field(list.templateLines.get(i),
                    I18n.get("gui.minetuner.template.empty_line"), LINE_MAX, typed -> {
                list.templateLines.set(line, typed);
                TemplateEngine.invalidate(list.id);
            }, () -> deleteLine(list, line, armed), armed)));
        }
        if (list.templateLines.size() < ShareCode.MAX_LINES) { // more could not be shared
            rows.add(new Row("addLine", I18n.get("gui.minetuner.template.add_line"), new Row.Action(() -> {
                list.templateLines.add("");
                TemplateEngine.invalidate(list.id);
            })));
        }
        return rows;
    }

    /** The first press asks, the second deletes. */
    private void deleteLine(MineTunerConfig.StatListConfig list, int line, boolean armed) {
        if (!armed) {
            armedLine = line;
            armedAt = System.nanoTime();
            return;
        }
        armedLine = -1;
        list.templateLines.remove(line);
        TemplateEngine.invalidate(list.id);
    }
}
