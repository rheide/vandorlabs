package com.vandorlabs.screen;

/** Stable saved choices for the Vehicle Status folder. */
public enum VehicleInstrument {
    STATUS(-3, "Status"),
    ATTITUDE(-21, "Attitude Indicator"),
    COMPASS(-22, "Compass"),
    ALTIMETER(-23, "Altimeter"),
    AIRSPEED(-24, "Airspeed Indicator"),
    HUD(-25, "HUD (Small)"),
    HUD_LARGE(-26, "HUD (Large)"),
    AUTOPILOT(-28, "Autopilot"),
    RESERVES(-29, "Fuel and Battery");

    public static boolean flightFace(int choice) {
        VehicleInstrument instrument=forChoice(choice);
        return instrument!=null&&instrument!=STATUS&&instrument!=AUTOPILOT&&instrument!=RESERVES;
    }

    public static boolean splitPanel(boolean enabled, int top, int bottom) {
        return enabled && (includes(top) || includes(bottom));
    }

    public boolean isHud() { return this == HUD || this == HUD_LARGE; }


    public static final java.util.List<VehicleInstrument> CHOICES =
            java.util.Collections.unmodifiableList(java.util.Arrays.asList(values()));

    public String pickerLabel(boolean half) { return half ? label + " (Half)" : label; }

    /** Interactive faces use the same pixel grid for drawing and hit testing. */
    public int cockpitHeight(boolean split, boolean touch, int authoredHeight) {
        return interactive(choice) ? (split || touch ? 64 : 128) : authoredHeight;
    }
    public final int choice;
    public final String label;

    VehicleInstrument(int choice, String label) {
        this.choice = choice;
        this.label = label;
    }

    /** Second palette, encoded in the existing per-face choice so split screens can differ. */
    public int goldChoice(){return choice-64;}
    public static boolean gold(int choice){VehicleInstrument face=forChoice(choice);return face!=null&&choice==face.goldChoice();}
    public static VehicleInstrument forChoice(int choice) {
        if (choice >= 0) return null;
        for (VehicleInstrument instrument : CHOICES) {
            if (instrument.choice == choice || instrument.goldChoice()==choice) return instrument;
        }
        return null;
    }

    public static boolean interactive(int choice){VehicleInstrument face=forChoice(choice);return face==STATUS||face==AUTOPILOT;}

    public static boolean includes(int choice) {
        return forChoice(choice) != null;
    }
}
