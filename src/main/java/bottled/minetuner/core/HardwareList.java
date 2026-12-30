package bottled.minetuner.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Relative gaming speeds, one "kind,name,score,vram_gb,watts,year" line each; the last three are optional. The
 * mod ships a list, an updated copy can be downloaded, and the player's own file beats both.
 *
 * <p>Scores only compare within one list, so a kind is always taken whole from a single source.
 */
public final class HardwareList {

    /** Zero in {@code vramGb}, {@code watts} or {@code year} means unknown. */
    public record Part(String kind, String name, float score, int vramGb, int watts, int year) {

        public Part(String kind, String name, float score) {
            this(kind, name, score, 0, 0, 0);
        }
    }

    private static final String BUNDLED = "/assets/minetuner/hardware.csv";

    private HardwareList() {
    }

    public static List<Part> load(Path file) throws IOException {
        return Files.isRegularFile(file) ? parse(Files.readAllLines(file)) : List.of();
    }

    public static List<Part> bundled() throws IOException {
        try (InputStream in = HardwareList.class.getResourceAsStream(BUNDLED)) {
            if (in == null) return List.of();
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
        }
    }

    /** For each kind, the first of {@code sources} that lists any part of it. */
    @SafeVarargs
    public static List<Part> combine(List<Part>... sources) {
        List<Part> out = new ArrayList<>();
        for (String kind : new String[]{"gpu", "cpu"}) {
            Arrays.stream(sources).map(s -> s.stream().filter(p -> p.kind().equals(kind)).toList())
                    .filter(s -> !s.isEmpty()).findFirst().ifPresent(out::addAll);
        }
        return out;
    }

    /** The number in a "# version N" first line, or 0. */
    public static int version(List<String> lines) {
        if (lines.isEmpty() || !lines.get(0).startsWith("# version ")) return 0;
        try {
            return Integer.parseInt(lines.get(0).substring(10).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static List<Part> parse(List<String> lines) {
        List<Part> parts = new ArrayList<>();
        for (String line : lines) {
            String[] c = line.split(",");
            if (line.startsWith("#") || c.length < 3 || c.length > 6) continue;
            try {
                float score = Float.parseFloat(c[2].trim());
                String kind = c[0].trim().toLowerCase(Locale.ROOT);
                int[] more = new int[3];
                for (int i = 3; i < c.length; i++) more[i - 3] = Integer.parseInt(c[i].trim());
                if (score > 0 && score < 1_000_000 && (kind.equals("gpu") || kind.equals("cpu"))) {
                    parts.add(new Part(kind, c[1].trim(), score, more[0], more[1], more[2]));
                }
            } catch (NumberFormatException e) {
                // A damaged line.
            }
        }
        return parts;
    }

    /**
     * The longest listed name that the detected one contains as a whole model number. A laptop part never
     * matches a desktop entry, so "i7-12700H" is not an "i7-12700".
     */
    public static Optional<Part> match(List<Part> parts, String kind, String detected) {
        String found = detected.toLowerCase(Locale.ROOT);
        return parts.stream()
                .filter(p -> p.kind().equals(kind) && !p.name().isEmpty())
                .filter(p -> {
                    String name = p.name().toLowerCase(Locale.ROOT);
                    return contains(found, name) && laptop(found) == laptop(name);
                })
                .max(Comparator.comparingInt(p -> p.name().length()));
    }

    private static boolean contains(String found, String name) {
        for (int at = found.indexOf(name); at >= 0; at = found.indexOf(name, at + 1)) {
            int end = at + name.length();
            // An "F" only means the chip has no graphics of its own.
            if (end < found.length() && found.charAt(end) == 'f') end++;
            if (end >= found.length() || !Character.isLetterOrDigit(found.charAt(end))) return true;
        }
        return false;
    }

    private static boolean laptop(String name) {
        return name.contains("laptop") || name.contains("mobile");
    }
}
