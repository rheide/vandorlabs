package com.vandorlabs.ui;

import java.util.function.BiPredicate;

/** The same synthetic pages probe production widgets on both clients, independent of game data. */
public final class DialogWidgetPlacement {
    public interface Adapter {
        void check(DialogControl control);
    }

    public static void verify(Adapter adapter) {
        for (int[] viewport : new int[][] {{320,240}, {427,240}, {641,361}}) {
            for (DialogControl control : page(viewport[0],viewport[1]).controls()) adapter.check(control);
        }
    }

    public static DialogPage page(int width,int height) {
        ProgrammableDialogLayout panel = new ProgrammableDialogLayout(width,height);
        DialogPage.Builder page = new DialogPage.Builder();
        page.add(0, DialogControl.Kind.TAB, panel.left+9, panel.top+27, 79, 18, "Tab", true);
        page.add(1, DialogControl.Kind.TAB, panel.left+90, panel.top+27, 79, 18, "Selected", false);
        page.add(2, DialogControl.Kind.BUTTON, panel.controlsX, panel.doneY, 154, 20, "Done", true);
        page.add(3, DialogControl.Kind.BUTTON, panel.left+9, panel.top+66, 241, 17, "Wide", true);
        page.add(4, DialogControl.Kind.FIELD, panel.left+9, panel.top+90, 123, 18, "7, 19", true);
        page.add(5, DialogControl.Kind.SLIDER, panel.left+9, panel.top+115, 151, 18, "Level: 5", true);
        page.add(6, DialogControl.Kind.ACTIVATION, panel.left+201, panel.top+109, 111, 20, "Activation: Manual", true);
        return page.build();
    }

    public static void check(DialogControl control, int x, int y, int w, int h, String label,
                             boolean enabled, BiPredicate<Integer,Integer> hit) {
        if (x != control.x || y != control.y || w != control.width || h != control.height ||
                !control.label.equals(label) || enabled != control.enabled)
            throw new AssertionError("Widget " + control.id + " bounds " + x + "," + y + " " + w + "x" + h + " " + label);
        for (int dx : new int[]{-1, 0, w/2, w-1, w})
            for (int dy : new int[]{-1, 0, h/2, h-1, h}) {
                boolean expected = enabled && dx >= 0 && dx < w && dy >= 0 && dy < h;
                if (hit.test(x+dx,y+dy) != expected)
                    throw new AssertionError("Widget " + control.id + " hit at offset " + dx + "," + dy);
            }
    }
    private DialogWidgetPlacement() {}
}
