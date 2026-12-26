package pt.volante.uno;

/** Immutable snapshot shared between the panel and USB worker. */
final class Steering {
    static final int[] RANGES = {180, 270, 360, 540, 900};
    static final int DEFAULT_RANGE = 360;
    static final int DEFAULT_COMPENSATION = 20;
    static final int PPR = 600;
    final int range, compensation, curve;

    Steering(int degrees, int percent, int sensitivity) {
        int selected = DEFAULT_RANGE;
        for (int candidate : RANGES) if (degrees == candidate) selected = degrees;
        range = selected;
        compensation = Math.max(0, Math.min(30, percent));
        curve = Math.max(-2, Math.min(2, sensitivity));
    }

    static double degrees(int ticks) {
        return ticks * 90.0 / PPR;
    }

    // One revolution has 4 edges per pulse. Ramp compensation over 3 physical
    // degrees, preserving true neutral and a monotonic response to full lock.
    int axis(int ticks, boolean reverse) {
        double angle = Math.abs(degrees(ticks));
        double x = Math.min(1.0, angle * 2.0 / range);
        double response = x + 0.30 * curve * x * (1.0 - x);
        double offset = compensation / 100.0;
        double magnitude = offset * Math.min(1.0, angle / 3.0) + (1.0 - offset) * response;
        int value = (int)Math.round(32767 * magnitude);
        return (ticks < 0) != reverse ? -value : value;
    }
}
