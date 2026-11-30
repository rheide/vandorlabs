package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Artwork and playback controls used by both screen editors. Labels come from the caller's locale. */
public final class ScreenEditorDialog {
    public static final int PLAYBACK_LABEL=4001,SPEED_LABEL=4002,DONE=20;
    private static final String[] KEYS={"off","static","animated","slow","normal","fast","display","speed"};
    private static final String[] ENGLISH={"Off","Static","Animated","Slow","Normal","Fast","Displays","Speed"};
    public static String fallback(String key){
        for(int i=0;i<KEYS.length;i++)if(KEYS[i].equals(key))return ENGLISH[i];
        throw new IllegalArgumentException("Unknown screen label "+key);
    }
    public static DialogPage playback(ProgrammableDialogLayout p,int playback,int speed,
            java.util.function.Function<String,String> translate){
        DialogPage.Builder page=new DialogPage.Builder();
        int width=(ProgrammableDialogLayout.CONTROLS_WIDTH+2)/3;
        for(int i=0;i<3;i++){
            int x=p.controlsX+i*width;
            page.add(1+i,BUTTON,x,p.top+66,width-2,18,translate.apply(KEYS[i]),i!=playback);
            page.add(10+i,BUTTON,x,p.top+100,width-2,18,translate.apply(KEYS[i+3]),i!=speed);
        }
        page.add(PLAYBACK_LABEL,LABEL,p.controlsX,p.top+54,154,9,translate.apply("display"),true);
        page.add(SPEED_LABEL,LABEL,p.controlsX,p.top+88,154,9,translate.apply("speed"),true);
        return page.build();
    }
    public static DialogPage displayFrame(ProgrammableDialogLayout p,boolean fit,boolean split){
        DialogPage.Builder page=new DialogPage.Builder();
        page.add(3004,BUTTON,p.controlsX,p.top+124,154,20,"Texture: "+(fit?"Fit (Aspect)":"Tile"),true);
        page.add(3007,BUTTON,p.controlsX,p.top+148,154,20,"Split display: "+(split?"On":"Off"),true);
        return page.build();
    }
    public static DialogPage splitTabs(ProgrammableDialogLayout p,boolean bottom){
        int width=p.listWidth/2;
        return new DialogPage.Builder().add(3005,TAB,p.listX,p.top+54,width-2,18,"Top",bottom)
                .add(3006,TAB,p.listX+width,p.top+54,width-2,18,"Bottom",!bottom).build();
    }
    public static DialogControl done(ProgrammableDialogLayout p){
        return new DialogControl(DONE,BUTTON,p.controlsX,p.doneY,ProgrammableDialogLayout.CONTROLS_WIDTH,20,"Done",true);
    }
    private ScreenEditorDialog(){}
}
