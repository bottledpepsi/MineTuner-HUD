package bottled.minetuner.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HardwareUpdateTest {

    @Test
    void keepsOnlyANewerWholeList(@TempDir Path dir) throws IOException {
        Path cache = dir.resolve("hardware-cache.csv");
        String parts = "gpu,A,1\n".repeat(20);
        assertThrows(IOException.class, () -> HardwareUpdate.keep(cache, "<html>not found</html>"));
        assertFalse(HardwareUpdate.keep(cache, "# version 1\n" + parts));
        assertTrue(HardwareUpdate.keep(cache, "# version 99\n" + parts));
        assertFalse(HardwareUpdate.keep(cache, "# version 99\n" + parts));
        assertTrue(Files.exists(cache));
    }
}
