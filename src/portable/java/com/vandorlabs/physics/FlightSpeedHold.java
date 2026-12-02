package com.vandorlabs.physics;

import com.vandorlabs.screen.SpeedAutopilotPanel;

/** Signed deci-kb/h setting. Zero has no selection and a negative value retains a disengaged target. */
public final class FlightSpeedHold {
    private static final int MIN = 684;
    private static final int MAX = 10800;
    private static final int STEP = 100;
    private static final double UNITS_PER_BLOCK_PER_TICK = 720;

    private FlightSpeedHold() {}

    public static int stored(int value) {
        int speed = Math.abs(value);
        return speed >= MIN && speed <= MAX ? value : 0;
    }

    public static int change(int current, int action, double speed) {
        if (!SpeedAutopilotPanel.control(action) || SpeedAutopilotPanel.heading(action)) return current;
        int selected = Math.abs(current);
        if (selected == 0 || action == SpeedAutopilotPanel.CAPTURE)
            selected = (int)Math.round(Math.abs(speed) * UNITS_PER_BLOCK_PER_TICK);
        if (action == SpeedAutopilotPanel.INCREASE) selected += STEP;
        if (action == SpeedAutopilotPanel.DECREASE) selected -= STEP;
        selected = Math.max(MIN, Math.min(MAX, selected));
        boolean enabled = action == SpeedAutopilotPanel.TOGGLE ? current <= 0 : current > 0;
        return enabled ? selected : -selected;
    }

    public static double limit(double automaticTarget, int setting) {
        return setting > 0 ? Math.min(automaticTarget, setting / UNITS_PER_BLOCK_PER_TICK) : automaticTarget;
    }
}
