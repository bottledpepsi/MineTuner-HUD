package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NamesTest {

    @Test
    void blanksFallBackAndSpaceIsTrimmed() {
        assertEquals("Profile", Names.unique("  ", "Profile", List.of(), 32));
        assertEquals("PvP", Names.unique(" PvP ", "Profile", List.of(), 32));
    }

    @Test
    void repeatsAreNumberedWhateverTheCase() {
        assertEquals("pvp 3", Names.unique("pvp", "Profile", List.of("PvP", "PvP 2"), 32));
    }

    @Test
    void theLimitHoldsWithANumberToo() {
        assertEquals("abcd", Names.unique("abcdefgh", "Profile", List.of(), 4));
        assertEquals("ab 2", Names.unique("abcdefgh", "Profile", List.of("abcd"), 4));
    }
}
