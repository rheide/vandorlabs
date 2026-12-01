package com.vandorlabs.physics;

/** Control rates and lift response shared by the Flight runtimes. */
public final class AircraftAttitude {
    // Values live in FlightTuning; keep docs/flight-calculator.html in sync with any change.
    public static final float TRIM_PITCH = FlightTuning.TRIM_PITCH, MAX_PITCH = FlightTuning.MAX_PITCH, MIN_PITCH = FlightTuning.MIN_PITCH;
    private static final float ROLL_RATE = FlightTuning.ROLL_RATE;

    private AircraftAttitude() {}

    public static float pitch(float current, float input) {
        float next = current + input;
        if (next > TRIM_PITCH) next -= (next - TRIM_PITCH) * FlightTuning.PITCH_TRIM_DECAY;
        return Math.max(MIN_PITCH, Math.min(MAX_PITCH, next));
    }

    public static float rollRate(float current, int steer, double response) {
        if (steer == 0) return 0;
        float target = ROLL_RATE * steer * (float) (FlightTuning.ROLL_SHARE + FlightTuning.ROLL_SHARE_PER_RESPONSE * response);
        return approach(current, target, 1.35F);
    }

    /**
     * Elevator rate in degrees per tick, eased toward the commanded rate so a one-tick tap gives about a
     * third of it and a held key reaches it within four ticks. Release stops it twice as fast.
     */
    public static float elevatorRate(float current, float target) {
        float step = target == 0 ? Math.max(Math.abs(current), .01F) : Math.max(Math.abs(target) * FlightTuning.ELEVATOR_EASE, .01F);
        if (target != 0 && Math.signum(target) != Math.signum(current)) current = 0;
        return approach(current, target, step);
    }

    public static float bank(float current, float rate) {
        return wrap(current + rate);
    }

    public static float levelBank(float current) {
        return approach(wrap(current), 0, 4);
    }

    public static float coordinatedTurn(double roll, double response) {
        return (float) (Math.sin(roll) * (FlightTuning.TURN_RATE + FlightTuning.TURN_RATE_PER_RESPONSE * response));
    }

    public static double bankSink(double roll, double speed) {
        return (1 - Math.cos(roll)) * Math.min(FlightTuning.MAX_BANK_SINK, FlightTuning.BANK_SINK + speed * FlightTuning.BANK_SINK_PER_SPEED);
    }

    public static float recoveryPitch(float current, float pilotPitch, double excessAltitude, boolean gliding) {
        float glideAngle = gliding ? 14 : 5;
        if (!gliding) glideAngle += (float) Math.min(11, Math.log1p(excessAltitude) * 1.35);
        return Math.min(pilotPitch, approach(current, -glideAngle, 2.25F));
    }

    /** Ease into the flare early enough to lift a long nose clear of the runway. */
    public static double flareHeight(double hullLength, double sink) {
        return Math.min(20, Math.max(5, hullLength * .15 + 10 * Math.max(0, sink)));
    }

    public static float flarePitch(float current, double hullLength) {
        double angle = Math.toDegrees(Math.atan2(.75, Math.max(1, hullLength * .5)));
        return approach(current, (float) -Math.min(4, angle), 2.25F);
    }

    public static double propulsion(float pitch) {
        return 1 - FlightTuning.STEEP_CLIMB_THRUST_LOSS * Math.min(1, Math.max(0, (pitch - TRIM_PITCH) / (MAX_PITCH - TRIM_PITCH)));
    }

    public static boolean validPitch(float pitch) {
        return Float.isFinite(pitch) && pitch >= MIN_PITCH && pitch <= MAX_PITCH;
    }

    public static boolean validBank(float bank) {
        return Float.isFinite(bank) && bank >= -180 && bank < 180;
    }

    public static float wrap(float angle) {
        angle %= 360;
        if (angle >= 180) angle -= 360;
        if (angle < -180) angle += 360;
        return angle;
    }

    private static float approach(float current, float target, float distance) {
        return current + Math.max(-distance, Math.min(distance, target - current));
    }
}
