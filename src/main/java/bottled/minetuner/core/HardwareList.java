package bottled.minetuner.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The player's own list of relative speeds, one "gpu,Name,score" or "cpu,Name,score" line each. The mod ships
 * no scores: none were found that it may redistribute.
 */
public final class HardwareList {

    public record Part(String kind, String name, float score) {
    }

    private HardwareList() {
    }

    public static List<Part> load(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return List.of();
        List<Part> parts = new ArrayList<>();
        for (String line : Files.readAllLines(file)) {
            String[] c = line.split(",");
            if (line.startsWith("#") || c.length != 3) continue;
            try {
                float score = Float.parseFloat(c[2].trim());
                String kind = c[0].trim().toLowerCase(Locale.ROOT);
                if (score > 0 && (kind.equals("gpu") || kind.equals("cpu"))) {
                    parts.add(new Part(kind, c[1].trim(), score));
                }
            } catch (NumberFormatException e) {
                // A damaged line.
            }
        }
        return parts;
    }

    /** The longest listed name that the detected one contains. A laptop part never matches a desktop entry. */
    public static Optional<Part> match(List<Part> parts, String kind, String detected) {
        String found = detected.toLowerCase(Locale.ROOT);
        return parts.stream()
                .filter(p -> p.kind().equals(kind) && !p.name().isEmpty())
                .filter(p -> {
                    String name = p.name().toLowerCase(Locale.ROOT);
                    return found.contains(name) && laptop(found) == laptop(name);
                })
                .max(Comparator.comparingInt(p -> p.name().length()));
    }

    private static boolean laptop(String name) {
        return name.contains("laptop") || name.contains("mobile");
    }
}
