package pt.volante.uno;

/** Immutable snapshot shared between the panel and USB worker. */
final class Steering {
    static final int[] RANGES = {270, 360, 540};
    static final int DEFAULT_RANGE = 360;
    static final int DEFAULT_COMPENSATION = 10;
    static final int[] LEVELS = {5, 10, 20};
    static final int SOFT = 1;
    static final int PPR = 600;
    final int range, compensation, type, stop;

    Steering(int degrees, int percent, int mode) {
        int selected = DEFAULT_RANGE;
        for (int candidate : RANGES) if (degrees == candidate) selected = degrees;
        range = selected;
        compensation = percent == 5 || percent == 20 ? percent : DEFAULT_COMPENSATION;
        type = mode == 0 || mode == 2 ? mode : SOFT;
        stop = range * PPR / 180;
    }

    int level() { return compensation == 5 ? 0 : compensation == 20 ? 2 : 1; }

    static int migrate(int old) {
        return old == 10 ? 5 : old == 30 ? 20 : DEFAULT_COMPENSATION;
    }

    // Clamp the running position, not just the output. Subtraction wraps at 32 bits.
    static final class Tracker {
        private int last, position;
        private boolean ready;
        synchronized void center() { ready=false; position=0; }
        synchronized int move(int raw, Steering profile) {
            int delta=ready ? raw-last : 0;
            last=raw;
            ready=true;
            int stop=profile.stop;
            position=(int)Math.max(-stop,Math.min(stop,(long)position+delta));
            return position;
        }
    }

    static double degrees(int ticks) {
        return ticks * 90.0 / PPR;
    }

    // One revolution has 4 edges per pulse. Ramp compensation over 3 physical
    // degrees, preserving true neutral and a monotonic response to full lock.
    int axis(int ticks, boolean reverse) {
        double angle = Math.abs(degrees(ticks));
        double x = Math.min(1.0, Math.abs((double)ticks) / stop);
        // Blend linear and cubic response. All three profiles share the same end stops.
        double response = x + 0.25 * type * (x*x*x - x);
        double offset = compensation / 100.0;
        double magnitude = offset * Math.min(1.0, angle / 3.0) + (1.0 - offset) * response;
        int value = (int)Math.round(32767 * magnitude);
        return (ticks < 0) != reverse ? -value : value;
    }
}
