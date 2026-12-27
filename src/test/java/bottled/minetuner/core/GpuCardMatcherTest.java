package bottled.minetuner.core;

import bottled.minetuner.core.GpuCardMatcher.Card;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GpuCardMatcherTest {

    private static List<Card> cards(String... namesAndVendors) {
        var out = new java.util.ArrayList<Card>();
        for (int i = 0; i < namesAndVendors.length; i += 2) {
            out.add(new Card(namesAndVendors[i], namesAndVendors[i + 1]));
        }
        return out;
    }

    private static int pick(String renderer, List<Card> cards) {
        return GpuCardMatcher.pick(renderer, "", cards, "");
    }

    @Test
    void laptopWithTwoVendors() {
        var cards = cards("Intel(R) UHD Graphics 770", "Intel Corporation (0x8086)",
                "NVIDIA GeForce RTX 4060 Laptop GPU", "NVIDIA (0x10de)");
        assertEquals(1, pick("NVIDIA GeForce RTX 4060 Laptop GPU/PCIe/SSE2", cards));
        assertEquals(0, pick("Intel(R) UHD Graphics 770", cards));
    }

    @Test
    void laptopWithTwoAmdCards() {
        var cards = cards("AMD Radeon(TM) Graphics", "Advanced Micro Devices, Inc.",
                "AMD Radeon RX 6600M", "Advanced Micro Devices, Inc.");
        assertEquals(1, pick("AMD Radeon RX 6600M", cards));
        assertEquals(0, pick("AMD Radeon(TM) Graphics", cards));
        assertEquals(-1, pick("AMD Something Else", cards), "same vendor twice is ambiguous");
    }

    @Test
    void linuxNames() {
        var cards = cards("TU106 [GeForce RTX 2060]", "NVIDIA Corporation", "UHD Graphics 620", "Intel Corporation");
        assertEquals(0, pick("NVIDIA GeForce RTX 2060/PCIe/SSE2", cards));
        assertEquals(1, pick("Mesa Intel(R) UHD Graphics 620 (KBL GT2)", cards));
    }

    @Test
    void exactNameBeatsALongerOne() {
        var cards = cards("NVIDIA GeForce RTX 4070 Ti", "", "NVIDIA GeForce RTX 4070", "");
        assertEquals(1, pick("NVIDIA GeForce RTX 4070/PCIe/SSE2", cards));
    }

    @Test
    void refusesToGuess() {
        var twins = cards("NVIDIA GeForce RTX 3090", "", "NVIDIA GeForce RTX 3090", "");
        assertEquals(-1, pick("NVIDIA GeForce RTX 3090", twins));
        assertEquals(-1, pick("llvmpipe", cards("A", "", "B", "")));
        assertEquals(-1, pick("A", List.of()));
    }

    @Test
    void oneCardNeedsNoName() {
        assertEquals(0, pick("anything", cards("Card", "")));
    }

    @Test
    void overrideWinsAndNeverFallsBack() {
        var cards = cards("Intel(R) UHD Graphics", "", "NVIDIA GeForce RTX 4060", "");
        assertEquals(0, GpuCardMatcher.pick("NVIDIA GeForce RTX 4060", "", cards, " uhd "));
        assertEquals(-1, GpuCardMatcher.pick("NVIDIA GeForce RTX 4060", "", cards, "radeon"));
    }
}
