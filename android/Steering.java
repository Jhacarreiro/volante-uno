package pt.volante.uno;

/** Immutable snapshot shared between the panel and USB worker. */
final class Steering {
    static final int[] RANGES = {270, 360, 540};
    static final int DEFAULT_RANGE = 360;
    static final int DEFAULT_COMPENSATION = 20;
    static final int PPR = 600;
    final int range, compensation, curve;

    Steering(int degrees, int percent, int sensitivity) {
        int selected = DEFAULT_RANGE;
        for (int candidate : RANGES) if (degrees == candidate) selected = degrees;
        range = selected;
        compensation = percent == 10 || percent == 30 ? percent : DEFAULT_COMPENSATION;
        curve = Math.max(0, Math.min(2, sensitivity));
    }

    // Clamp the running position, not just the output. Subtraction wraps at 32 bits.
    static final class Tracker {
        private int last, position;
        private boolean ready;
        synchronized void center() { ready=false; position=0; }
        synchronized int move(int raw, int range) {
            int delta=ready ? raw-last : 0;
            last=raw;
            ready=true;
            int stop=range*PPR/180;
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
        double x = Math.min(1.0, angle * 2.0 / range);
        double response = x + 0.30 * curve * x * (1.0 - x);
        double offset = compensation / 100.0;
        double magnitude = offset * Math.min(1.0, angle / 3.0) + (1.0 - offset) * response;
        int value = (int)Math.round(32767 * magnitude);
        return (ticks < 0) != reverse ? -value : value;
    }
}
