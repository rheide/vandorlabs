package com.vandorlabs.ui;

import com.vandorlabs.drives.MaxwellModels;
import com.vandorlabs.drives.MaxwellSoundSynth;
import static com.vandorlabs.ui.DialogControl.Kind.*;

/** The complete Maxwell editor. Coordinates are resolved once for both Minecraft versions. */
public final class DriveDialog {
    public static final DialogStyle.Shell SHELL = new DialogStyle.Shell(0xff19232c,0xff304858,26,12,10,26);
    public static final int CHANNEL_LABEL=54, CHANNEL_FIELD=68;
    public static final int ENGINE=20, REDSTONE=21, DONE=7, CHANNELS=6, ACTIVATION=1, SIGNAL=9;
    public static final int PURGE=93, MODEL=94, SOUND=95, TONE=96, RUMBLE=97, VOLUME=98, PREVIEW=99;
    public static final int FUEL=101, ACTIVITY=102, HELP=103, RECEIVE_LABEL=104;
    public static int height(int h) { return h<280 ? 18 : 20; }
    public static int rowY(int h,boolean receiving,int row) { return (receiving?96:62)+row*(h<280?20:24); }

    public static DialogPage page(ProgrammableDialogLayout p, boolean receiving, int model, int sound,
            int tone, int rumble, int volume, boolean preview, int activation, boolean analog,
            int fuel, int capacity, int throttle, String channels) {
        DialogPage.Builder page=new DialogPage.Builder();
        int w=ProgrammableDialogLayout.CONTROLS_WIDTH, h=height(p.height), x=p.controlsX, y=p.top;
        int tabWidth=(p.width-22)/2;
        page.add(ENGINE,TAB,p.left+12,y+30,tabWidth-2,18,"Engine",receiving);
        page.add(REDSTONE,TAB,p.left+12+tabWidth,y+30,tabWidth-2,18,"Redstone",!receiving);
        page.add(DONE,BUTTON,x,p.doneY,w,20,"Done",true);
        if (receiving) {
            page.add(RECEIVE_LABEL,LABEL,p.listX,y+CHANNEL_LABEL,p.width-24,9,"Receive channels",true);
            page.add(CHANNELS,FIELD,p.listX,y+CHANNEL_FIELD,p.width-24,18,channels,true);
            page.add(ACTIVATION,DialogControl.Kind.ACTIVATION,p.listX,y+rowY(p.height,true,0),p.width-24,h,
                    "Activation: "+RedstoneActivation.label(activation,"Disabled"),true);
            page.add(SIGNAL,BUTTON,p.listX,y+rowY(p.height,true,1),p.width-24,h,analog?"Signal: Analog":"Signal: Digital",true);
        } else {
            int first=y+rowY(p.height,false,0), second=y+rowY(p.height,false,1);
            page.add(MODEL,BUTTON,x,first,w,h,"Model: "+MaxwellModels.label(model),true);
            page.add(SOUND,BUTTON,x,second,w/2-1,h,"Sound: "+MaxwellSoundSynth.label(sound),true);
            page.add(PREVIEW,BUTTON,x+w/2+1,second,w/2-1,h,"Preview: "+(preview?"On":"Off"),sound!=MaxwellSoundSynth.OFF);
            page.add(TONE,SLIDER,x,y+rowY(p.height,false,2),w,h,"Tone: "+tone,true);
            page.add(RUMBLE,SLIDER,x,y+rowY(p.height,false,3),w,h,"Rumble: "+rumble,true);
            page.add(VOLUME,SLIDER,x,y+rowY(p.height,false,4),w,h,"Volume: "+volume,true);
            page.add(PURGE,BUTTON,x,y+rowY(p.height,false,5),w,h,"Purge Tank",true);
            page.add(FUEL,LABEL,p.listX,y+93,p.listWidth,9,"Fuel  "+fuel+" / "+capacity+" mB",true);
            page.add(ACTIVITY,LABEL,p.listX,y+110,p.listWidth,9,activity(throttle),true);
            page.add(HELP,LABEL,p.listX,y+131,p.listWidth,60,"With Redstone activation disabled, the drive supplies thrust during powered Flight. Analog signals scale fuel burn with signal strength.",true);
        }
        return page.build();
    }
    public static String activity(int throttle){return throttle==15?"Afterburner":throttle>0?"Burning":"Idle";}
    private DriveDialog() {}
}
