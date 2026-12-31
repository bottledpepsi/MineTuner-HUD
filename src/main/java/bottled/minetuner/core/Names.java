package bottled.minetuner.core;

import java.util.Collection;

/** Names people give things, kept distinct so each can be picked by name. */
public final class Names {

    private Names() {
    }

    /**
     * {@code wanted} without surrounding space, cut to {@code max} characters, and numbered if
     * it matches one of {@code taken} apart from case. {@code fallback} stands in for a blank.
     */
    public static String unique(String wanted, String fallback, Collection<String> taken, int max) {
        String base = wanted == null || wanted.isBlank() ? fallback : wanted.strip();
        String name = cut(base, max);
        for (int n = 2; isTaken(name, taken); n++) {
            String suffix = " " + n;
            name = cut(base, max - suffix.length()) + suffix;
        }
        return name;
    }

    private static boolean isTaken(String name, Collection<String> taken) {
        return taken.stream().anyMatch(name::equalsIgnoreCase);
    }

    private static String cut(String text, int max) {
        if (text.codePointCount(0, text.length()) <= max) return text;
        return text.substring(0, text.offsetByCodePoints(0, max)).strip();
    }
}
