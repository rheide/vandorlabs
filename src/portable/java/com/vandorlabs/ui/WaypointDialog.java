package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind.*;

/** General and redstone controls for the placed Waypoint. */
public final class WaypointDialog {
    public static final int WIDTH=300, HEIGHT=282;
    public static final DialogStyle.Shell STYLE=new DialogStyle.Shell(0xee171b23,0,0,14,12,24);
    public static final int GENERAL=100, REDSTONE=101, DONE=1, AUTO=3, DIRECT=4, STOP=5, DEPART=6, HOVER=7,
            TRANSMITTER=90, DELAY=91, OUTPUT=92, DELAY_LABEL=93, OUTPUT_LABEL=94;
    private static final String[] MODES={"Park","Taxi","Hover"};

    public static DialogPage page(int left,int top,int height,boolean redstone,boolean separateTransmitter,
                                  boolean automatic,boolean direct,int stop,int depart,int hover,boolean enableHover,
                                  String delay,String output){
        final int x=left+14, width=WIDTH-28, tabWidth=(WIDTH-32)/2;
        DialogPage.Builder page=new DialogPage.Builder()
                .add(GENERAL,TAB,x,top+32,tabWidth,20,"General",redstone)
                .add(REDSTONE,TAB,left+18+tabWidth,top+32,tabWidth,20,"Redstone",!redstone)
                .add(DONE,BUTTON,x,top+height-32,width,20,"Done",true);
        if(redstone){
            if(separateTransmitter)page.add(TRANSMITTER,BUTTON,x,top+70,width,20,"Transmitter...",true);
            else page.add(OUTPUT_LABEL,LABEL,x,top+56,width,9,"Transmit channels",true)
                    .add(OUTPUT,FIELD,x,top+70,width,18,output,true);
            page.add(DIRECT,BUTTON,x,top+140,width,20,directLabel(direct),true);
        }else{
            boolean compact=height<260;
            page.add(AUTO,BUTTON,x,top+64,width,20,automaticLabel(automatic),true)
                    .add(DELAY_LABEL,LABEL,x,top+101,164,9,"Delay (ticks; 20 = 1s)",true)
                    .add(DELAY,FIELD,left+180,top+96,104,18,delay,true)
                    .add(STOP,BUTTON,x,top+(compact?120:126),width,20,stopLabel(stop),true)
                    .add(DEPART,BUTTON,x,top+(compact?144:152),width,20,departLabel(depart),true)
                    .add(HOVER,SLIDER,x,top+(compact?168:178),width,20,hoverLabel(hover),enableHover);
        }
        return page.build();
    }

    public static String automaticLabel(boolean value){return "Auto departure: "+(value?"On":"Off");}
    public static String directLabel(boolean value){return "Direct signal to vehicle: "+(value?"On":"Off");}
    public static String stopLabel(int mode){return "Stopped mode: "+MODES[mode];}
    public static String departLabel(int mode){return "Departure mode: "+MODES[mode];}
    public static String hoverLabel(int height){return "Hover height: "+height+" blocks";}
    private WaypointDialog(){}
}
