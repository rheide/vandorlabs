package com.vandorlabs.animation;

/** The reversible travel shared by the Cockpit seat and screen bank. */
public final class CockpitTimeline {
    public static final int DURATION = 30;
    public static final double SEAT_TRAVEL = 1;
    public static final double SCREEN_TRAVEL = .75;

    public static double at(double from, boolean target, long started, double now) {
        if (now < started) return started - now > DURATION * 2 ? (target ? 1 : 0) : from;
        return interpolate(from, target, (now - started) / DURATION);
    }

    public static double interpolate(double from, boolean target, double fraction) {
        double t = Math.max(0, Math.min(1, fraction));
        return from + ((target ? 1 : 0) - from) * t * t * (3 - 2 * t);
    }

    public static boolean moving(double from, boolean target, long started, long now) {
        return now >= started && now - started < DURATION && Math.abs(from - (target ? 1 : 0)) > 1e-8;
    }

    private CockpitTimeline() {}
}
