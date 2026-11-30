package com.vandorlabs.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Source Pressure Plate controls and texture-picker layout. */
public final class PlateDialog {
    public static final int GENERAL = 100, REDSTONE = 101, TRANSMITTER = 90, DONE = 2, OUTPUT = 1, SENSITIVITY = 3;
    public static final int PICKER_Y = 62, CHANNEL_Y = 49, HINT_X = 12, HINT_Y = 142;
    public static final String TITLE = "Programmable Pressure Plate";
    public static final String HINT = "Wood: On/Off. Gold: full power at 15 entities. Iron: full power at 150.";
    private static final String[] OUTPUTS = {"Disabled", "Pressed", "Released"};
    private static final String[] SENSITIVITIES = {"Wood", "Gold", "Iron"};

    public static List<Control> controls(ProgrammableDialogLayout layout, int page, int mode, int sensitivity) {
        List<Control> controls = new ArrayList<>();
        int tabWidth = (layout.listWidth + 2) / 2;
        controls.add(new Control(GENERAL, layout.listX, layout.top + 30, tabWidth - 2, 18, "General", true, page != 0));
        controls.add(new Control(REDSTONE, layout.listX + tabWidth, layout.top + 30, tabWidth - 2, 18, "Redstone", true, page != 1));
        if (page == 0) {
            controls.add(setting(layout, OUTPUT, layout.top + 64, output(mode)));
            controls.add(setting(layout, SENSITIVITY, layout.top + 90, sensitivity(sensitivity)));
        } else {
            controls.add(new Control(TRANSMITTER, InlineTransmissionDialog.x(layout.left, layout.width), layout.top + 64,
                    InlineTransmissionDialog.width(layout.width), InlineTransmissionDialog.CONTROL_HEIGHT,
                    "Redstone Transmitter...", false, true));
        }
        controls.add(setting(layout, DONE, layout.doneY, "Done"));
        return Collections.unmodifiableList(controls);
    }

    private static Control setting(ProgrammableDialogLayout layout, int id, int y, String label) {
        return new Control(id, layout.controlsX, y, ProgrammableDialogLayout.CONTROLS_WIDTH, 20, label, false, true);
    }

    public static int pickerRows(ProgrammableDialogLayout layout) { return layout.rows(true) - 1; }
    public static int modes() { return OUTPUTS.length; }
    public static int sensitivities() { return SENSITIVITIES.length; }
    public static String output(int mode) { return "Output: " + OUTPUTS[mode]; }
    public static String sensitivity(int value) { return "Sensitivity: " + SENSITIVITIES[value]; }

    public static final class Control extends DialogControl {
        private Control(int id, int x, int y, int width, int height, String label, boolean tab, boolean enabled) {
            super(id, x, y, width, height, label, tab, enabled);
        }
    }

    private PlateDialog() {}
}
