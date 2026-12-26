package bottled.minetuner.gui;

import bottled.minetuner.core.EditBuffer;
import bottled.minetuner.core.Keys;
import net.minecraft.client.input.KeyEvent;

/** Editing keys shared by every text field: arrows, Home/End, delete and Ctrl+A/C/X/V. */
final class TextKeys {

    interface Clipboard {
        String readClipboard();

        void writeClipboard(String text);
    }

    private TextKeys() {
    }

    static void handle(EditBuffer buffer, KeyEvent event, Clipboard clipboard) {
        int key = event.key();
        boolean shift = (event.modifiers() & Keys.MOD_SHIFT) != 0;
        if ((event.modifiers() & Keys.MOD_CONTROL) != 0) {
            switch (key) {
                case Keys.A -> buffer.selectAll();
                case Keys.C -> clipboard.writeClipboard(buffer.copy());
                case Keys.X -> clipboard.writeClipboard(buffer.cut());
                case Keys.V -> buffer.paste(clipboard.readClipboard());
                default -> {
                }
            }
            return;
        }
        switch (key) {
            case Keys.BACKSPACE -> buffer.backspace();
            case Keys.DELETE -> buffer.deleteForward();
            case Keys.LEFT -> buffer.moveCursor(-1, shift);
            case Keys.RIGHT -> buffer.moveCursor(1, shift);
            case Keys.HOME -> buffer.moveCursor(-buffer.cursor(), shift);
            case Keys.END -> buffer.moveCursor(buffer.length() - buffer.cursor(), shift);
            default -> {
            }
        }
    }
}
