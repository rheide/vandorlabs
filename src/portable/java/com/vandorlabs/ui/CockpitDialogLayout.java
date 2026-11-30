package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind;
import java.util.function.IntPredicate;
import java.util.function.ToIntFunction;

/** Logical widget declarations for the Forge and NeoForge cockpit editors. */
public final class CockpitDialogLayout {
    public static final int WIDTH = 580, HEIGHT = 280, MARGIN = 12;
    public static final int HEADER = 28, TAB_HEIGHT = 20, CHILD_Y = 50, CHILD_HEIGHT = 18;
    public static final int SURFACE_TAB_Y = 74, CONTENT_Y = 100, DONE_WIDTH = 84, DONE_Y = 26;
    public static final int DISPLAYS = 0, TOUCH = 1, THROTTLE = 2, PILOT = 3, CASING = 4, REDSTONE = 5;
    public static final int ARTWORK = 0, RECEIVE = 1, CONTROLS = 2;
    private static final String[] LABELS = {"Displays", "Touch", "Throttle", "Pilot", "Casing", "Redstone"};

    public final int width, height, left, top;

    public CockpitDialogLayout(int screenWidth, int screenHeight) {
        width = Math.min(WIDTH, screenWidth - MARGIN);
        height = Math.min(HEIGHT, screenHeight - MARGIN);
        left = (screenWidth - width) / 2;
        top = (screenHeight - height) / 2;
    }

    public DialogPage categories(int selected, IntPredicate visible, ToIntFunction<String> measure) {
        DialogPage.Builder result = new DialogPage.Builder();
        int x = left + 12;
        for (int i = DISPLAYS; i <= REDSTONE; i++) {
            if (!visible.test(i)) continue;
            String label = LABELS[i];
            int w = measure.applyAsInt(label) + 7;
            result.add(200 + i, Kind.TAB, x, top + HEADER, w, TAB_HEIGHT, label, selected != i);
            x += w + 2;
        }
        return result.build();
    }

    public DialogPage children(int[] ids, String[] labels, int selected) {
        DialogPage.Builder result = new DialogPage.Builder();
        if (ids.length < 2) return result.build();
        int w = Math.min(110, (width - 24) / ids.length);
        for (int i = 0; i < ids.length; i++) result.add(300 + ids[i], Kind.TAB,
            left + 12 + i * w, top + CHILD_Y, w - 2, CHILD_HEIGHT, labels[i], ids[i] != selected);
        return result.build();
    }

    public DialogPage surfaceTabs(int selected) {
        DialogPage.Builder result = new DialogPage.Builder();
        int[] ids = {ARTWORK, CONTROLS, RECEIVE};
        String[] labels = {"Displays", "Controls", "Redstone"};
        int x = left + 12;
        for (int i = 0; i < ids.length; i++) result.add(400 + ids[i], Kind.TAB,
            x + i * 80, top + SURFACE_TAB_Y, i == 2 ? 84 : 76, 18, labels[i], ids[i] != selected);
        return result.build();
    }

    public DialogPage artwork(boolean monitor, boolean split, boolean bottom, boolean animated, String speed) {
        DialogPage.Builder result = new DialogPage.Builder();
        int x = left + 12, controlWidth = Math.min(154, (width - 30) / 2), right = left + width - controlWidth - 12;
        result.add(0, Kind.PICKER, x, top + CONTENT_Y, right - x - 10, height - CONTENT_Y - 34, "", true);
        result.add(30, Kind.BUTTON, right, top + 104, controlWidth, 20, "Animation: " + (animated ? "On" : "Off"), true);
        result.add(31, Kind.BUTTON, right, top + 128, controlWidth, 20, "Speed: " + speed, true);
        result.add(33, Kind.BUTTON, right, top + 152, controlWidth, 20, "Blank surface", true);
        if (monitor) {
            result.add(35, Kind.BUTTON, right, top + 176, controlWidth, 18, "Split display: " + (split ? "On" : "Off"), true);
            if (split) result.add(36, Kind.BUTTON, right, top + 196, controlWidth, 18, "Editing: " + (bottom ? "Bottom" : "Top"), true);
        }
        return result.build();
    }

    public DialogPage casing(boolean throttles, int count, boolean heightControl, int heightPixels, boolean editable) {
        DialogPage.Builder result = new DialogPage.Builder();
        int x = left + 12, body = width - 24, y = top + 76;
        if (throttles) result.add(13, Kind.BUTTON, x, y, body, 20, "Throttles: " + (count == 1 ? "Single" : "Twin"), editable);
        if (heightControl) result.add(12, Kind.BUTTON, x, y, body, 20, "Height: +" + heightPixels + "px", editable);
        int content = throttles || heightControl ? CONTENT_Y : 76;
        result.add(0, Kind.PICKER, x, top + content, body - 8, height - content - 34, "", true);
        result.add(34, Kind.BUTTON, x, doneY(), 110, 20, "Default casing", editable);
        return result.build();
    }

    public DialogPage throttle(String label, String channels, int low, int high, String operation, boolean editable) {
        DialogPage.Builder result = new DialogPage.Builder();
        int x = left + 12, y = top + 76, w = width - 24;
        result.add(0, Kind.FIELD, x, y + 12, w, 18, label, editable);
        result.add(1, Kind.FIELD, x, y + 52, w, 18, channels, editable);
        result.add(42, Kind.BUTTON, x, y + 84, w / 2 - 2, 20, "Low: " + low, editable);
        result.add(43, Kind.BUTTON, x + w / 2 + 2, y + 84, w / 2 - 2, 20, "High: " + high, editable);
        result.add(41, Kind.BUTTON, x, Math.min(y + 106, doneY() - 20), w, 20, operation, editable);
        return result.build();
    }

    public DialogControl done() { return new DialogControl(2, Kind.BUTTON, doneX(), doneY(), DONE_WIDTH, 20, "Done", true); }
    public int doneX() { return left + width - DONE_WIDTH - 8; }
    public int doneY() { return top + height - DONE_Y; }
}
