package com.vandorlabs.ui;

import java.util.List;

/** The Navigation channel page is shared by regular and diagonal glass. */
public final class GlassNavigationDialog {
    public static final int TAB = 274;
    public static final String LABEL = "Receive channels";

    public static List<DialogControl> tabs(ProgrammableDialogLayout panel, int glassTab, int firstFrame, int active) {
        int[] ids = {glassTab, firstFrame, firstFrame + 1, firstFrame + 2, TAB};
        String[] labels = {"Glass", "Front", "Interior", "Exterior", "Navigation"};
        int step = (panel.width - 22) / ids.length;
        DialogPage.Builder page = new DialogPage.Builder();
        for (int i = 0; i < ids.length; i++) {
            page.add(ids[i], DialogControl.Kind.TAB, panel.left + 12 + i * step, panel.top + 30,
                    step - 2, 18, labels[i], ids[i] != active);
        }
        return page.build().controls();
    }

    public static DialogControl field(ProgrammableDialogLayout panel) {
        return new DialogControl(0, DialogControl.Kind.FIELD, panel.left + 12, panel.top + 68,
                panel.width - 24, 18, "", true);
    }

    private GlassNavigationDialog() {}
}
