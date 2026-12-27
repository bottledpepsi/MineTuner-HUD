package bottled.minetuner.gui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SelectionCycleTest {

    @Test
    void repeatedClicksReachEveryOverlappingList() {
        List<Integer> under = List.of(3, 2, 1);
        assertEquals(3, SelectionCycle.next(under, -1, 3));
        assertEquals(2, SelectionCycle.next(under, 3, 3));
        assertEquals(1, SelectionCycle.next(under, 2, 3));
        assertEquals(3, SelectionCycle.next(under, 1, 3));
    }
}
