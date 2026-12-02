package com.vandorlabs.physics;

import com.vandorlabs.screen.SpeedAutopilotPanel;

/** Compass target encoded as ±(degrees + 1), so north and an unset target are distinct. */
public final class FlightHeadingHold {
    private static final int STEP_DEGREES = 5;
    private static final float MAX_BANK = 25F;
    private static final float MAX_ROLL_PER_TICK = 1.5F;

    private FlightHeadingHold() {}

    public static int stored(int value) {
        return value >= -360 && value <= 360 ? value : 0;
    }

    public static float compass(float facing, float yaw) {
        return (AircraftAttitude.wrap(facing + 180 + yaw) + 360) % 360;
    }

    public static int change(int current, int action, float heading) {
        if (!SpeedAutopilotPanel.heading(action)) return current;
        int target = Math.abs(current) - 1;
        if (current == 0 || action == SpeedAutopilotPanel.HEADING_CAPTURE) target = Math.round(heading);
        if (action == SpeedAutopilotPanel.HEADING_INCREASE) target += STEP_DEGREES;
        if (action == SpeedAutopilotPanel.HEADING_DECREASE) target -= STEP_DEGREES;
        int setting = Math.floorMod(target, 360) + 1;
        boolean enabled = action == SpeedAutopilotPanel.HEADING_TOGGLE ? current <= 0 : current > 0;
        return enabled ? setting : -setting;
    }

    public static float bank(int setting, float heading, float currentBank) {
        float error = AircraftAttitude.wrap(setting - 1 - heading);
        float target = Math.max(-MAX_BANK, Math.min(MAX_BANK, error * 1.5F));
        float correction = AircraftAttitude.wrap(target - currentBank);
        return AircraftAttitude.wrap(currentBank + Math.max(-MAX_ROLL_PER_TICK, Math.min(MAX_ROLL_PER_TICK, correction)));
    }
}
