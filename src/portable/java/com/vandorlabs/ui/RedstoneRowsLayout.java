package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind;

/** The row list and its inline editing controls, shared by both cockpit dialogs. */
public final class RedstoneRowsLayout {
    public static final int BASE = 600;
    public static final int ADD = BASE, DELETE = BASE + 1, UP = BASE + 2, DOWN = BASE + 3;
    public static final int TYPE = BASE + 4, LOW = BASE + 5, HIGH = BASE + 6;
    public static final int LABEL = BASE + 8, CHANNELS = BASE + 9;
    public static final int ROW_HEIGHT = 20, LABEL_WIDTH = 86;
    public static final int LIST_SELECTED = 0xff365c70, LIST_IDLE = 0xff22313e;
    private static final String[] KINDS = {"Toggle", "Slider", "Pulse", "Channel status"};

    public final int x, y, right, height, width;

    public RedstoneRowsLayout(int x,int y,int width,int height) {
        this.x=x;this.y=y;this.width=width;this.height=height;
        this.right=x+Math.max(80,width-184);
    }

    public DialogPage controls(int count,int selected,int maxRows,int kind,int low,int high) {
        DialogPage.Builder result=new DialogPage.Builder();
        int w=x+width-right;
        int quarter=w/4;
        result.add(ADD,Kind.BUTTON,right,y,quarter-2,18,"Add",count<maxRows);
        result.add(DELETE,Kind.BUTTON,right+quarter,y,quarter-2,18,"Del",selected>=0);
        result.add(UP,Kind.BUTTON,right+2*quarter,y,quarter-2,18,"Up",selected>0);
        result.add(DOWN,Kind.BUTTON,right+3*quarter,y,quarter-2,18,"Down",selected>=0&&selected<count-1);
        result.add(LABEL,Kind.FIELD,right+32,y+22,w-32,18,"Label",selected>=0);
        result.add(CHANNELS,Kind.FIELD,right+42,y+44,w-42,18,kind==3?"Listen":"Targets",selected>=0);
        result.add(TYPE,Kind.BUTTON,right,y+66,w,18,"Control: "+KINDS[kind],selected>=0);
        result.add(LOW,Kind.BUTTON,right,y+86,w/2-2,18,"Low: "+low,selected>=0&&kind==1);
        result.add(HIGH,Kind.BUTTON,right+w/2+2,y+86,w/2-2,18,"High: "+high,selected>=0&&kind==1);
        return result.build();
    }

    public int visibleRows(int offset) { return Math.max(1,(height-offset)/ROW_HEIGHT); }
}
