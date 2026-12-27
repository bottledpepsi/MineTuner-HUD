package bottled.minetuner.gui;

import bottled.minetuner.config.MineTunerConfig;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** One line of the side panel. {@code id} names it across frames, for animation and dragging. */
record Row(String id, String label, Control control) {

    interface Control {
    }

    record Toggle(boolean on, Runnable flip) implements Control {
    }

    record Segmented(List<String> labels, int selected, IntConsumer pick) implements Control {
    }

    /** {@code shown} is the readout; null shows the value as a percentage. */
    record Slider(float value, float min, float max, float step, Consumer<Float> set, String shown)
            implements Control {
        Slider(float value, float min, float max, float step, Consumer<Float> set) {
            this(value, min, max, step, set, null);
        }
    }

    /** A color's name and a sample of it; {@code toggle} opens or closes its picker. */
    record Color(int argb, Runnable toggle) implements Control {
    }

    /**
     * A minus and a plus around a value; {@code by} receives -1 or 1. {@code type} takes a typed
     * value, or is null if the number can't be typed.
     */
    record Stepper(String value, IntConsumer by, Consumer<String> type) implements Control {
    }

    record Action(Runnable press) implements Control {
    }

    /** A line of text; {@code strong} is white, otherwise muted. */
    record Info(boolean strong) implements Control {
    }

    /** A stat: name, settings cog, on/off and drag handle. */
    record Item(MineTunerConfig.Stat stat, boolean on, boolean open, Runnable flip, Runnable settings)
            implements Control {
    }

    /** A row of color dots; {@code pick} receives the index of the one clicked. */
    record Swatches(int[] colors, int selected, IntConsumer pick) implements Control {
    }

    /** A full-width button with an optional delete beside it; {@code delete} is null without one. */
    record Pick(Runnable press, Runnable delete) implements Control {
    }

    /** A text field; {@code delete} is null without one, and {@code armed} means it was pressed once. */
    record Field(String value, String placeholder, int maxLength, Consumer<String> save, Runnable delete,
                 boolean armed) implements Control {
    }

    static Row info(String id, String text, boolean strong) {
        return new Row(id, text, new Info(strong));
    }
}
