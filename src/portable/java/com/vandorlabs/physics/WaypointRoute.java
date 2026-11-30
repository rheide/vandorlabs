package com.vandorlabs.physics;

/** Horizontal route selection. Face indices are South, West, North and East. */
public final class WaypointRoute {
    public static final int END = -1, AMBIGUOUS = -2;

    private WaypointRoute() {}

    public static int next(int options, int facing, boolean first) {
        if (first) {
            if ((options & (1 << facing)) != 0) return facing;
            options &= ~(1 << ((facing + 2) & 3));
        }
        if (options == 0) return END;
        return Integer.bitCount(options) == 1 ? Integer.numberOfTrailingZeros(options) : AMBIGUOUS;
    }
}
