package bottled.minetuner.gui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StatListTest {

    @Test
    void aDroppedStatTakesTheTargetsPlace() {
        var order = new ArrayList<>(List.of("a", "b", "c", "d"));
        StatList.move(order, "a", "c");
        assertEquals(List.of("b", "c", "a", "d"), order);
        StatList.move(order, "d", "b");
        assertEquals(List.of("d", "b", "c", "a"), order);
        StatList.move(order, "c", "c");
        assertEquals(List.of("d", "b", "c", "a"), order);
    }
}
