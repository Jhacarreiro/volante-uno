package pt.volante.uno;

/** Immutable snapshot shared between the panel and USB worker. */
final class Steering {
    static final int[] RANGES = {270, 360, 540};
    static final int DEFAULT_RANGE = 360;
    static final int DEFAULT_COMPENSATION = 10;
    static final int[] LEVELS = {5, 10, 20};
    static final int SOFT = 1;
    static final int PPR = 600;
    final int range, compensation, type, stop, auto;
    static final int OFF=0, ALWAYS=1, UNWIND=2;

    Steering(int degrees, int percent, int mode) {
        this(degrees,percent,mode,OFF);
    }

    Steering(int degrees,int percent,int mode,int autoMode) {
        auto=autoMode==ALWAYS || autoMode==UNWIND ? autoMode : OFF;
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
        private static final int JITTER=13; // 1.95 degrees, cumulative
        private int last, position, mode, limit, anchor, origin, extreme;
        private long idleSince, started, previous;
        private boolean ready, armed, returning, resting;
        static final int RESET=1, ARMED=2, RETURN=4, CANCEL=8, DONE=16, STOP=32;
        int flags;

        synchronized void center() { ready=false; position=0; }
        synchronized int move(int raw, Steering p) {
            return move(raw,p,System.nanoTime()/1000000);
        }

        synchronized int move(int raw, Steering p, long now) {
            int delta=ready ? raw-last : 0;
            last=raw;
            flags=ready ? 0 : RESET;
            if(!ready || mode!=p.auto || limit!=p.stop || now-previous>150 || now<previous) {
                if(returning) flags|=CANCEL;
                armed=returning=resting=false;
                idleSince=now;
                extreme=anchor=raw-delta;
                mode=p.auto;
                limit=p.stop;
            }
            previous=now;
            ready=true;
            int motion=raw-anchor;
            boolean moved=Math.abs((long)motion)>JITTER;
            if(returning || resting) {
                if(!moved) {
                    if(resting) return 0;
                    return decay(now);
                }
                if(returning) flags|=CANCEL;
                returning=resting=false;
                // Replay the small displacement ignored during the return.
                extreme=anchor;
                delta=motion;
            }

            int before=position;
            long target=(long)position+delta;
            position=(int)Math.max(-limit,Math.min(limit,target));
            if(position!=target) flags|=STOP;
            if(mode==OFF) return position;

            if((long)before*position<=0) {
                armed=false;
                extreme=raw;
            }
            // Detect reversals from the furthest physical sample even at a clipped stop.
            if(mode==UNWIND && position!=0) {
                long change=(long)(raw-extreme)*Integer.signum(position);
                if(armed) change=-change;
                if(change>0) extreme=raw;
                if(change < -JITTER) {
                    armed=!armed;
                    extreme=raw;
                    moved=true;
                }
            }
            if(moved) {
                idleSince=now;
                anchor=raw;
            }
            if(armed) flags|=ARMED;
            if(position!=0 && (mode==ALWAYS || armed) && now-idleSince>=1000) {
                armed=false;
                returning=true;
                started=now;
                origin=position;
                anchor=raw;
                return decay(now);
            }
            return position;
        }

        private int decay(long now) {
            double duration=800*Math.sqrt(Math.abs((double)origin)/limit);
            double left=Math.max(0,1-(now-started)/duration);
            position=(int)Math.round(origin*left*left);
            flags|=RETURN;
            if(position==0) {
                returning=false;
                resting=true;
                flags|=DONE;
            }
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
