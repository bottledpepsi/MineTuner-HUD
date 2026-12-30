package bottled.minetuner.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HardwareListTest {

    @Test
    void matchesTheDetectedName(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("hardware.csv");
        Files.writeString(file, "# kind,name,score\ngpu,RTX 1,1\ngpu,RTX 1 Ti,2\ngpu,bad,x\n");
        var parts = HardwareList.load(file);
        assertEquals(2, parts.size());
        assertEquals("RTX 1 Ti", HardwareList.match(parts, "gpu", "NVIDIA RTX 1 Ti/PCIe").orElseThrow().name());
        assertTrue(HardwareList.match(parts, "gpu", "RTX 1 Laptop GPU").isEmpty());
    }

    @Test
    void theBundledListReadsAndMatchesDetectedNames() throws IOException {
        var parts = HardwareList.bundled();
        assertTrue(parts.size() > 100);
        assertEquals("i5-12400", HardwareList.match(parts, "cpu", "Intel Core i5-12400F").orElseThrow().name());
        assertTrue(HardwareList.match(parts, "cpu", "Intel Core i7-12700H").isEmpty());
        assertEquals("Ryzen 5 5600",
                HardwareList.match(parts, "cpu", "AMD Ryzen 5 5600 6-Core Processor").orElseThrow().name());
        assertEquals("i3-12100", HardwareList.match(parts, "cpu", "Intel Core i3-12100F").orElseThrow().name());
        assertEquals("RTX 3070 Ti",
                HardwareList.match(parts, "gpu", "NVIDIA GeForce RTX 3070 Ti/PCIe/SSE2").orElseThrow().name());
    }

    @Test
    void theFirstListWithAKindSuppliesAllOfIt() {
        var mine = HardwareList.parse(java.util.List.of("gpu,A,1"));
        var theirs = HardwareList.parse(java.util.List.of("gpu,B,2", "cpu,C,3"));
        assertEquals(java.util.List.of("A", "C"),
                HardwareList.combine(mine, theirs).stream().map(HardwareList.Part::name).toList());
    }
}
