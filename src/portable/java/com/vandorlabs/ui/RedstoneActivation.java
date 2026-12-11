package com.vandorlabs.ui;

/** Existing saved activation indices and labels, shared by mechanism editors. */
public final class RedstoneActivation {
    public static final int MANUAL=0,ON=1,OFF=2,SIGNAL=3;
    private RedstoneActivation(){}
    public static int mode(boolean enabled,boolean inverted){return !enabled?MANUAL:inverted?OFF:ON;}
    public static String label(int mode){return label(mode,"Manual");}
    public static String label(int mode,String inactive){return mode==ON?"Redstone ON":mode==OFF?"Redstone OFF":mode==SIGNAL?"Signal level":inactive;}
    public static String deployment(boolean analog){return "Deployment: "+(analog?"Analog (0-15)":"Digital (on/off)");}
    public static int body(boolean enabled,boolean hovered){return enabled?(hovered?0xff354958:0xff24323e):0xff202a32;}
    public static int border(boolean enabled,boolean hovered){return enabled?(hovered?0xffa4d4e8:0xff607c8c):0xff3e505c;}
    public static int text(boolean enabled){return enabled?0xffe0e8ec:0xff82939f;}
}
