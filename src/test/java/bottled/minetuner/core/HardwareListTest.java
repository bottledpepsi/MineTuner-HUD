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
}
