package com.vandorlabs.screen;

/** Authored keyboard artwork for a fresh cockpit or chair, in both game versions. */
public final class CockpitArtworkDefaults {
    public static String keyboard(String surfaceId) {
        switch (surfaceId) {
            case "touch_left_forward": return "console_controls_navigation_controls";
            case "touch_right_forward": return "console_controls_sensor_controls";
            case "touch_center_keyboard": return "extra_bare_personal_terminal";
            default: return "console_controls_communications_keyboard";
        }
    }

    private CockpitArtworkDefaults() {}
}
