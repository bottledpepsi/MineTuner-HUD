package bottled.minetuner.gui;

import java.util.List;

/** Which list a click selects where several overlap. */
final class SelectionCycle {

    private SelectionCycle() {
    }

    /**
     * {@code top} normally. If the selected list is already under the cursor, the one below it,
     * wrapping round, so a list that is completely covered can still be reached.
     */
    static int next(List<Integer> under, int selected, int top) {
        int at = under.indexOf(selected);
        return at < 0 ? top : under.get((at + 1) % under.size());
    }
}
