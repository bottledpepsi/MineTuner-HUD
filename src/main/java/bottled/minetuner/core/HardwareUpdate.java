package bottled.minetuner.core;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;

/** Fetches a newer hardware list when the player asks. Nothing else in What-If touches the network. */
public final class HardwareUpdate {

    private static final URI SOURCE = URI.create("https://raw.githubusercontent.com/bottledpepsi/MineTuner-HUD/"
            + "main/src/main/resources/assets/minetuner/hardware.csv");
    private static final int MAX_BYTES = 256 * 1024;

    private HardwareUpdate() {
    }

    /** True if a newer list was saved to {@code cache}. Blocks, so call it off the render thread. */
    public static boolean refresh(Path cache) throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()) {
            var response = client.send(HttpRequest.newBuilder(SOURCE).timeout(Duration.ofSeconds(20)).build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                byte[] bytes = body.readNBytes(MAX_BYTES + 1);
                if (response.statusCode() != 200 || bytes.length > MAX_BYTES) throw new IOException("bad reply");
                return keep(cache, new String(bytes, StandardCharsets.UTF_8));
            }
        }
    }

    /** Saves {@code text} if it reads as a list newer than the one bundled and the one already cached. */
    static boolean keep(Path cache, String text) throws IOException {
        List<String> lines = text.lines().toList();
        int have = 0;
        if (Files.isRegularFile(cache)) have = HardwareList.version(Files.readAllLines(cache));
        if (HardwareList.parse(lines).size() < 20) throw new IOException("not a hardware list");
        if (HardwareList.version(lines) <= Math.max(have, bundledVersion())) return false;
        Files.createDirectories(cache.getParent());
        Path temp = cache.resolveSibling(cache.getFileName() + ".tmp");
        Files.writeString(temp, text);
        Files.move(temp, cache, StandardCopyOption.REPLACE_EXISTING);
        return true;
    }

    private static int bundledVersion() throws IOException {
        try (var in = HardwareList.class.getResourceAsStream("/assets/minetuner/hardware.csv")) {
            return in == null ? 0 : HardwareList.version(
                    new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
        }
    }
}
