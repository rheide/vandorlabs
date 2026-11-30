package com.vandorlabs.physics;

/** Horizontal route selection. Face indices are South, West, North and East. */
public final class WaypointRoute {
    public static final int END = -1, AMBIGUOUS = -2, LOOKAHEAD_CELLS = 6;
    private static final double CORNER_LOOKAHEAD = 2.5, STAIR_LOOKAHEAD = 4;

    private WaypointRoute() {}

    /** Keep ordinary corners short and average several alternating legs on a diagonal. */
    public static double lookahead(int[] headings, int count) {
        if (count < 3) return CORNER_LOOKAHEAD;
        int first = headings[0], previous = first, second = -1, changes = 0;
        for (int i = 1; i < count; i++) {
            int heading = headings[i];
            if (heading != first && heading != second) {
                if (second >= 0 || (heading & 1) == (first & 1)) return CORNER_LOOKAHEAD;
                second = heading;
            }
            if (heading != previous) changes++;
            previous = heading;
        }
        return changes >= 2 ? STAIR_LOOKAHEAD : CORNER_LOOKAHEAD;
    }

    public static int next(int options, int facing, boolean first) {
        if (first) {
            if ((options & (1 << facing)) != 0) return facing;
            options &= ~(1 << ((facing + 2) & 3));
        }
        if (options == 0) return END;
        return Integer.bitCount(options) == 1 ? Integer.numberOfTrailingZeros(options) : AMBIGUOUS;
    }
}
