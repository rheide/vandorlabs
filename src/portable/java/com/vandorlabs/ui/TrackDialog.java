package com.vandorlabs.ui;

import com.vandorlabs.gear.track.core.TrackVisualState;

/** Source standalone Track style editor and status line. */
public final class TrackDialog {
    public static final int WIDTH=280, HEIGHT=146, STYLE=0, DONE=4;
    public static final int STATUS_X=12, STATUS_Y=70, STATUS_WIDTH=WIDTH-24, STATUS_LINES=4, STATUS_LINE_HEIGHT=9;
    public static final String TITLE="Track";
    private static final String[] STYLES={"Compact","Armoured","Bogie"};

    public static int styles() { return STYLES.length; }
    public static String styleLabel(int selected) { return "Style: "+STYLES[selected]; }
    public static String status(boolean armMounted, TrackVisualState appearance) {
        if (armMounted) return "Mounted on an arm";
        if (appearance.sideMask!=0 || appearance.mount==TrackVisualState.Mount.TOP || appearance.mount==TrackVisualState.Mount.TOP_HIGH)
            return "Mounted Track ready";
        return "Track ready";
    }
    public static String failed(String error) { return "ERROR: "+error; }
    public static Control style(int left,int top,int value,boolean enabled) {
        return new Control(STYLE,left+40,top+40,styleLabel(value),enabled);
    }
    public static Control done(int left,int top) { return new Control(DONE,left+40,top+116,"Done",true); }

    public static final class Control extends DialogControl {
        private Control(int id,int x,int y,String label,boolean enabled) {
            super(id,x,y,200,20,label,false,enabled);
        }
    }

    private TrackDialog() {}
}
