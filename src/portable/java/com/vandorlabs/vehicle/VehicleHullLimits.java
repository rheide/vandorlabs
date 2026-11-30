package com.vandorlabs.vehicle;

/** Block and bounding-box limits for a single assembled craft on either loader. */
public final class VehicleHullLimits {
    public static final int MAX_BLOCKS = 32768;
    public static final int MAX_AXIS = 64;

    public static boolean fitsAxis(int min, int max) {
        return (long) max - min < MAX_AXIS;
    }

    private VehicleHullLimits() {}
}
