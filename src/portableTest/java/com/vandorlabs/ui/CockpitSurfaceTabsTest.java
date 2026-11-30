package com.vandorlabs.ui;

import static com.vandorlabs.ui.CockpitDialogLayout.*;

/** Protect the player-facing tab names and the picker a monitor or touch panel opens. */
public final class CockpitSurfaceTabsTest {
    public static void main(String[] args) {
        int[] tabs = {ARTWORK, CONTROLS, ROWS, RECEIVE};
        String[] labels = {"Displays", "Controls", "Rows", "Redstone"};
        for (int width : new int[]{320, 460, 580}) {
            CockpitDialogLayout layout = new CockpitDialogLayout(width, 280);
            for (int selected : tabs) {
                DialogPage page = layout.surfaceTabs(selected);
                int right = layout.left;
                for (int i = 0; i < tabs.length; i++) {
                    DialogControl tab = page.controls().get(i);
                    check(tab.label.equals(labels[i]) && tab.id == 400 + tabs[i], "tab action for " + labels[i]);
                    check(tab.enabled == (tabs[i] != selected), "selected tab");
                    check(tab.x >= right && tab.x + tab.width <= layout.left + layout.width, "tab bounds");
                    right = tab.x + tab.width;
                }
            }
        }
        check(isArtworkPage(CONTROLS) && inputArtwork(CONTROLS, false), "Controls opens control textures on monitors");
        check(isArtworkPage(ARTWORK) && !inputArtwork(ARTWORK, false), "Displays opens monitor textures");
        check(inputArtwork(ARTWORK, true) && inputArtwork(CONTROLS, true), "keyboard artwork");
        check(!isArtworkPage(ROWS) && !isArtworkPage(RECEIVE), "row and receiver editors");
        System.out.println("Cockpit surface tabs and picker roles PASS");
    }

    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
    }
}
