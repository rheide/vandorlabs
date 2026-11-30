package com.vandorlabs.ui;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Source legacy telescopic landing gear controls and role-specific sizes. */
public final class LandingGearDialog {
    public static final int WIDTH=280, MAX_HEIGHT=246, X=14, FIELD_WIDTH=252, CHANNEL_Y=68, CHANNEL_HEIGHT=18;
    public static final int GENERAL=100, REDSTONE=101, ACTIVATION=0, LENGTH=2, DONE=3, SIZE=4;
    public static final int STEP_PIXELS=8, MAX_STEPS=8;
    public static final int CHANNEL_LABEL_Y=54, ACTIVATION_HINT_Y=132, MANUAL_HINT_Y=146;
    public static final String CHANNEL_LABEL="Receive channels";
    public static final String ACTIVATION_HINT="On: extend with power; Off: without";
    public static final String MANUAL_HINT="Manual: right-click to move";
    private static final String[] WHEELS={"Small","Medium","Large","Extra large","Extra large (2×2)"};

    public static int height(int screenHeight) { return Math.min(MAX_HEIGHT, screenHeight-8); }
    public static int wheelSizes() { return WHEELS.length; }
    public static String sizeLabel(int size,boolean nonWheeled) {
        return "Size: "+(nonWheeled?size==4?"Large (2x2)":"Small (1 block)":WHEELS[size]);
    }
    public static String lengthLabel(int pixels) { return "Extended length: "+pixels/16D+" blocks"; }

    public static List<Control> controls(int left,int top,int height,int page,int mode,int size,int pixels,boolean nonWheeled) {
        return Collections.unmodifiableList(Arrays.asList(
                new Control(ACTIVATION,left+X,top+96,FIELD_WIDTH,"Activation: "+RedstoneActivation.label(mode),false,true,page==1),
                new Control(SIZE,left+X,top+66,FIELD_WIDTH,sizeLabel(size,nonWheeled),false,true,page==0),
                new Control(LENGTH,left+X,top+98,FIELD_WIDTH,lengthLabel(pixels),false,true,page==0),
                new Control(GENERAL,left+X,top+32,122,"General",true,page!=0,true),
                new Control(REDSTONE,left+144,top+32,122,"Redstone",true,page!=1,true),
                new Control(DONE,left+X,top+height-30,FIELD_WIDTH,"Done",false,true,true)));
    }

    public static final class Control extends DialogControl {
        public final boolean visible;
        private Control(int id,int x,int y,int width,String label,boolean tab,boolean enabled,boolean visible) {
            super(id,x,y,width,20,label,tab,enabled);
            this.visible=visible;
        }
    }

    private LandingGearDialog() {}
}
