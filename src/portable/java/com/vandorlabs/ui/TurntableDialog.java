package com.vandorlabs.ui;

import java.util.Locale;
import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Shared Turntable Mechanism and Redstone pages. */
public final class TurntableDialog {
    public static final String TITLE="Turntable Controller", INVALID_CHANNELS="Use comma-separated channel numbers";
    public static final DialogStyle.Shell SHELL=new DialogStyle.Shell(DialogStyle.COPY.body,0,0,12,8,24);
    public static final int MECHANISM=0, REDSTONE=1;
    public static final int TAB_FIRST=90, SCAN_MODE=2, ROTATE_MODE=3, DIRECTION=4, TURN=5, SAVE=6;
    public static final int SCAN=7, RESTORE=8, DONE=9, HEIGHT=10, ANGLE=11, RPM=12, SNAP=13;
    public static final int STATUS_X=10, STATUS_TEXT_X=14, STATUS_RIM=10, STATUS_TEXT_RIM=28;
    private static final String[] PAGES={"Mechanism","Redstone"};
    private static final String[] ACTIONS={"Scan","Restore","Done"};
    private static final String[] BANKS={"Scan","Rotate","Direction pulse","Restore pulse"};

    public static int width(int viewport) { return Math.min(400,viewport-12); }
    public static int height(int viewport) { return Math.min(280,viewport-12); }
    public static DialogControl tab(int left,int top,int page,int selected) {
        return new DialogControl(TAB_FIRST+page,TAB,left+12+page*116,top+26,112,18,PAGES[page],page!=selected);
    }
    public static DialogControl slider(int left,int top,int width,int id,String label,boolean enabled) {
        int x=id==ANGLE||id==RPM?146:12;
        int y=id==ANGLE?156:id==SNAP?178:50;
        int extent=id==HEIGHT?130:id==SNAP?width-24:width-158;
        return new DialogControl(id,SLIDER,left+x,top+y,extent,20,label,enabled);
    }
    public static DialogControl bank(int left,int top,int width,int index,String value) {
        return new DialogControl(index,FIELD,left+152,top+75+index*20,width-166,18,value,true);
    }
    public static String bankLabel(int index) { return BANKS[index]; }
    public static int bankLabelY(int index) { return 78+index*20; }
    public static String modeLabel(int index,int mode) {
        return BANKS[index]+": "+RedstoneActivation.label(mode);
    }
    public static DialogControl mode(int left,int top,int index,int mode) {
        return new DialogControl(SCAN_MODE+index,BUTTON,left+12,top+74+index*20,130,20,modeLabel(index,mode),true);
    }
    public static String directionLabel(boolean clockwise) { return clockwise?"Clockwise":"Counterclockwise"; }
    public static DialogControl direction(int left,int top,boolean clockwise,boolean explicitTurn) {
        return new DialogControl(DIRECTION,BUTTON,left+12,top+156,explicitTurn?102:130,20,directionLabel(clockwise),true);
    }
    public static DialogControl turn(int left,int top,boolean enabled) {
        return new DialogControl(TURN,BUTTON,left+116,top+156,26,20,"Turn",enabled);
    }
    public static DialogControl save(int left,int top,boolean enabled) {
        return new DialogControl(SAVE,BUTTON,left+12,top+150,130,20,"Save Redstone",enabled);
    }
    public static DialogControl action(int left,int top,int width,int height,int id,boolean enabled) {
        int extent=(width-30)/3;
        return new DialogControl(id,BUTTON,left+12+(id-SCAN)*(extent+2),top+height-26,extent,20,ACTIONS[id-SCAN],enabled);
    }
    public static int statusTop(int page) { return page==MECHANISM?82:176; }
    public static int statusBottom(int page,int height) { return page==MECHANISM?146:height-28; }
    public static String rpm(int steps) { return String.format(Locale.ROOT,"RPM: %.1f",steps/2D); }
    public static String snap(int steps) { return String.format(Locale.ROOT,"Auto-snap: %.1f degrees",steps/10D); }
    public static String restore(double angle) {
        int nearest=Math.floorMod((int)Math.round(angle/90)*90,360);
        return "Restore at "+nearest+" degrees (nearest block heading)";
    }

    private TurntableDialog() {}
}
