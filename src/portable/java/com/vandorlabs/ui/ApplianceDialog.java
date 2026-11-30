package com.vandorlabs.ui;

import com.vandorlabs.appliance.ApplianceAutomation;
import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Printer and Scanner inventory and redstone pages in the standard machine shell. */
public final class ApplianceDialog {
    public static final int WIDTH = InfuserDialog.WIDTH, HEIGHT = InfuserDialog.HEIGHT;
    public static final DialogStyle.Shell SHELL = InfuserDialog.STYLE;
    public static final int RUN = 0, INVENTORY = 1, REDSTONE = 2, TRIGGER = 3, RECEIVE = 40;
    public static final int FOOTER = 50;

    public static DialogPage page(int left, int top, boolean scanner, boolean redstone, int activation, String channels) {
        DialogPage.Builder page = new DialogPage.Builder();
        int tabWidth = (WIDTH - 30) / 2;
        page.add(INVENTORY, TAB, left + 12, top + 32, tabWidth, 20, "Inventory", redstone);
        page.add(REDSTONE, TAB, left + 18 + tabWidth, top + 32, tabWidth, 20, "Redstone", !redstone);
        if (redstone) {
            page.add(10, LABEL, left + 12, top + 68, WIDTH - 24, 9, "Receive channels (blank = local)", true);
            page.add(RECEIVE, FIELD, left + 12, top + 80, WIDTH - 24, 18, channels, true);
            page.add(TRIGGER, BUTTON, left + 12, top + 110, WIDTH - 24, 20, trigger(activation), true);
            page.add(FOOTER, LABEL, left + 12, top + 140, WIDTH - 24, 9, "Runs once per selected signal edge.", true);
        } else {
            page.add(RUN, BUTTON, left + 12, top + 182, 72, 20, scanner ? "Scan" : "Print", true);
            page.add(11, LABEL, left + 36, top + 60, 48, 9, "Chip", true);
            page.add(12, LABEL, left + 104, top + 60, 64, 9, scanner ? "Original" : "Ink sac", true);
            if (!scanner) page.add(13, LABEL, left + 176, top + 60, 64, 9, "Paper", true);
            page.add(14, LABEL, left + (scanner ? 175 : 247), top + 60, 48, 9, "Output", true);
            page.add(15, LABEL, left + 100, top + 112, 72, 9, "Inventory", true);
            page.add(FOOTER, LABEL, left + 12, top + 210, WIDTH - 24, 9,
                    scanner ? "Original documents remain in the top frame." : "One ink sac + one paper per print.", true);
        }
        return page.build();
    }

    public static int machineSlots(boolean scanner) { return scanner ? 3 : 4; }

    public static int slotX(boolean scanner, int index) {
        int machine = machineSlots(scanner);
        return index < machine ? 40 + index * 72 : InfuserDialog.INVENTORY_X + (index - machine) % 9 * 18;
    }

    public static int slotY(boolean scanner, int index) {
        int machine = machineSlots(scanner);
        return index < machine ? 74 : index < machine + 27 ? InfuserDialog.INVENTORY_Y + (index - machine) / 9 * 18
                : InfuserDialog.HOTBAR_Y;
    }

    public static String trigger(int activation) { return "Trigger: " + ApplianceAutomation.label(activation); }

    private ApplianceDialog() {}
}
