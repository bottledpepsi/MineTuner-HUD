package bottled.minetuner.core;

/** The part of a time axis on screen, as fractions of the whole: {@code start} and {@code span}. */
public record ZoomWindow(double start, double span) {

    public static final ZoomWindow ALL = new ZoomWindow(0, 1);
    private static final double MIN_SPAN = 0.02;

    /** Scales the span by {@code factor}, keeping what is at {@code anchor} (0 to 1 across) in place. */
    public ZoomWindow zoom(double anchor, double factor) {
        double next = Math.max(MIN_SPAN, Math.min(1, span * factor));
        return at(start + anchor * (span - next), next);
    }

    /** Moves by {@code widths} of what is on screen. */
    public ZoomWindow pan(double widths) {
        return at(start + widths * span, span);
    }

    private static ZoomWindow at(double start, double span) {
        return new ZoomWindow(Math.max(0, Math.min(1 - span, start)), span);
    }
}
