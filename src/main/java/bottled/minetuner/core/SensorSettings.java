package bottled.minetuner.core;

import java.net.URI;
import java.util.OptionalInt;

/** What the hardware sensor fields accept. */
public final class SensorSettings {

    private SensorSettings() {
    }

    public static boolean isHttpUrl(String typed) {
        try {
            URI uri = URI.create(typed.trim());
            String scheme = uri.getScheme();
            return uri.getHost() != null && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** A whole number from {@code min} to {@code max}, or empty. */
    public static OptionalInt millis(String typed, int min, int max) {
        try {
            int value = Integer.parseInt(typed.trim());
            return value < min || value > max ? OptionalInt.empty() : OptionalInt.of(value);
        } catch (NumberFormatException e) {
            return OptionalInt.empty();
        }
    }
}
