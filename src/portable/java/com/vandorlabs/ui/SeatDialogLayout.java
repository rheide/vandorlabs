package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind;

/** Shared programmable chair and connected seat arrangements. */
public final class SeatDialogLayout {
    public static final int CHAIR_WIDTH=256,CHAIR_HEIGHT=210,CONNECTED_WIDTH=260,CONNECTED_HEIGHT=134;
    public static final int JOIN=6,HEIGHT=11,ANGLE=12,DONE=10,PREVIEW=20,LEGS=21;
    public static final int PREVIEW_X=151,PREVIEW_Y=26,PREVIEW_WIDTH=92,PREVIEW_HEIGHT=109;
    public static final int MODEL_X=169,MODEL_Y=57;
    public static final float MODEL_SCALE=3.5F;
    public static final int SELECTED_X=141,SELECTED_Y=31,CHOICE_STEP=24;
    private static final String[] CHAIR_HEIGHTS={"Low (-2 px)","Middle","High (+2 px)"};
    private static final String[] CONNECTED_HEIGHTS={"Low (-2 px)","Default","High (+2 px)"};

    private SeatDialogLayout() {}

    public static DialogPage chair(int left,int top,int height,int angle,String[] styles,String done,String preview) {
        DialogPage.Builder result=new DialogPage.Builder();
        for(int i=0;i<styles.length;i++)result.add(i,Kind.BUTTON,left+14,top+25+CHOICE_STEP*i,126,20,styles[i],true);
        result.add(HEIGHT,Kind.BUTTON,left+14,top+151,112,20,chairHeight(height),true);
        result.add(ANGLE,Kind.SLIDER,left+130,top+151,112,20,angleText(angle),true);
        result.add(DONE,Kind.BUTTON,left+154,top+175,88,20,done,true);
        result.add(PREVIEW,Kind.LABEL,left+159,top+33,80,8,preview,true);
        return result.build();
    }

    public static DialogPage connected(int left,int top,boolean joined,int height,String done) {
        return new DialogPage.Builder()
            .add(JOIN,Kind.BUTTON,left+14,top+30,232,20,"Join: "+(joined?"On":"Off"),true)
            .add(HEIGHT,Kind.BUTTON,left+14,top+57,232,20,"Height: "+CONNECTED_HEIGHTS[height],true)
            .add(LEGS,Kind.LABEL,left+14,top+84,232,8,"Default legs: +1 px",true)
            .add(DONE,Kind.BUTTON,left+14,top+100,232,20,done,true)
            .build();
    }

    public static String angleText(int angle) { return "Angle: "+(angle*45)+"\u00b0"; }
    public static String chairHeight(int height) { return "Height: "+CHAIR_HEIGHTS[height]; }
}
