package bottled.minetuner.core;

import java.util.List;
import java.util.Locale;
import java.util.function.IntPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Picks the card Minecraft renders on from the cards the system lists. */
public final class GpuCardMatcher {

    public record Card(String name, String vendor) {
    }

    private static final Pattern BRACKETED = Pattern.compile("\\[([^\\]]+)]");

    /** Cut from a renderer name in this order; the last turns what is left into spaces. */
    private static final Pattern[] NOISE = {
            Pattern.compile("\\((r|tm)\\)"),
            Pattern.compile("/.*"),        // OpenGL: ".../PCIe/SSE2"
            Pattern.compile("\\(.*"),      // Mesa: "(radeonsi, ...)"
            Pattern.compile("\\b(nvidia|amd|mesa)\\b"),
            Pattern.compile("[^a-z0-9]+")};

    private static final Pattern NVIDIA = Pattern.compile("nvidia|geforce|quadro|0x10de");
    private static final Pattern AMD = Pattern.compile("\\bamd\\b|\\bati\\b|radeon|advanced micro|0x1002");
    private static final Pattern INTEL = Pattern.compile("\\bintel\\b|0x8086");
    private static final Pattern APPLE = Pattern.compile("\\bapple\\b");

    private GpuCardMatcher() {
    }

    /**
     * Index of the card to read, or -1 if there is no safe choice. A non-blank {@code override} is a
     * part of a card name and is the only rule applied. Otherwise: the only card, then the same name,
     * then a name inside the other, then the only card from the renderer's vendor.
     */
    public static int pick(String renderer, String rendererVendor, List<Card> cards, String override) {
        if (override != null && !override.isBlank()) {
            String wanted = override.trim().toLowerCase(Locale.ROOT);
            for (int i = 0; i < cards.size(); i++) {
                if (cards.get(i).name().toLowerCase(Locale.ROOT).contains(wanted)) return i;
            }
            return -1;
        }
        if (cards.size() == 1) return 0;
        String game = normalize(renderer);
        if (game.isBlank()) return -1;

        int[] found = matching(cards.size(), i -> normalize(cards.get(i).name()).equals(game));
        if (found[0] == 0) {
            found = matching(cards.size(), i -> contains(game, normalize(cards.get(i).name())));
        }
        if (found[0] == 0) {
            String vendor = vendorOf(renderer + " " + rendererVendor);
            if (vendor != null) {
                found = matching(cards.size(),
                        i -> vendor.equals(vendorOf(cards.get(i).vendor() + " " + cards.get(i).name())));
            }
        }
        return found[0] == 1 ? found[1] : -1;
    }

    /** {count, first index}. */
    private static int[] matching(int size, IntPredicate test) {
        int count = 0, first = -1;
        for (int i = 0; i < size; i++) {
            if (!test.test(i)) continue;
            if (count++ == 0) first = i;
        }
        return new int[]{count, first};
    }

    private static boolean contains(String a, String b) {
        if (a.isBlank() || b.isBlank()) return false;
        String x = " " + a + " ", y = " " + b + " ";
        return x.contains(y) || y.contains(x);
    }

    /** Strips the decoration drivers and lspci add around a model name. */
    static String normalize(String name) {
        if (name == null) return "";
        String s = name.toLowerCase(Locale.ROOT);
        Matcher bracket = BRACKETED.matcher(s); // lspci: "TU106 [GeForce RTX 2060]"
        if (bracket.find()) s = bracket.group(1);
        for (int step = 0; step < NOISE.length; step++) {
            s = NOISE[step].matcher(s).replaceAll(step == NOISE.length - 1 ? " " : "");
        }
        return s.trim();
    }

    private static String vendorOf(String text) {
        String s = text.toLowerCase(Locale.ROOT);
        if (NVIDIA.matcher(s).find()) return "nvidia";
        if (AMD.matcher(s).find()) return "amd";
        if (INTEL.matcher(s).find()) return "intel";
        if (APPLE.matcher(s).find()) return "apple";
        return null;
    }
}
