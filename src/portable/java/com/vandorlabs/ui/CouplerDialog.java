package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Vehicle Coupler Redstone page, with space for a manual latch where available. */
public final class CouplerDialog {
    public static final int WIDTH=260, HEIGHT=218;
    public static final String TITLE="Vehicle Coupler", CHANNEL_LABEL="Receive channels";
    public static final DialogStyle.Shell SHELL=DialogStyle.PORT;
    public static final int LABEL_X=12, LABEL_Y=60, STATUS_X=12, STATUS_Y=152, STATUS_HEIGHT=9, STATUS_WIDTH=WIDTH-24;
    public static final int CHANNELS=0, POLARITY=1, DONE=2, JOINT=3, LATCH=4, REDSTONE=100;

    public static DialogControl tab(int x,int y) {
        return new DialogControl(REDSTONE,TAB,x+12,y+32,112,20,"Redstone",false);
    }
    public static DialogControl channels(int x,int y,String value) {
        return new DialogControl(CHANNELS,FIELD,x+12,y+72,STATUS_WIDTH,18,value,true);
    }
    public static DialogControl polarity(int x,int y,boolean inverted) {
        return new DialogControl(POLARITY,ACTIVATION,x+12,y+102,STATUS_WIDTH,20,polarityLabel(inverted),true);
    }
    public static DialogControl joint(int x,int y,boolean articulation,boolean manualLatch) {
        return new DialogControl(JOINT,BUTTON,x+12,y+126,manualLatch?116:STATUS_WIDTH,20,jointLabel(articulation),true);
    }
    public static DialogControl latch(int x,int y,boolean engaged) {
        return new DialogControl(LATCH,BUTTON,x+132,y+126,116,20,latchLabel(engaged),true);
    }
    public static DialogControl done(int x,int y) {
        return new DialogControl(DONE,BUTTON,x+12,y+188,STATUS_WIDTH,20,"Done",true);
    }
    public static String polarityLabel(boolean inverted) {
        return "Activation: "+RedstoneActivation.label(inverted?RedstoneActivation.OFF:RedstoneActivation.ON);
    }
    public static String jointLabel(boolean articulation) { return "Articulation: "+(articulation?"Yes":"No"); }
    public static String latchLabel(boolean engaged) { return engaged?"Release Coupler":"Engage Coupler"; }

    private CouplerDialog() {}
}
