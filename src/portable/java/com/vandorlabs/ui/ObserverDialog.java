package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Observer status and Redstone pages. The transmitter anchor binds the shared range and transmitter controls. */
public final class ObserverDialog {
    public static final int OBSERVER=20, REDSTONE=21, ACTIVATION=1, RECEIVE=6, DONE=7,
            TRANSMITTER=90, SCAN=92, RECEIVE_LABEL=93, STATUS=94, RADIUS=95;
    public static final String[] UNPOWERED={"Silent dish awaits","Bring power beneath its base","Maps wake with the dawn"};

    public static DialogPage page(ProgrammableDialogLayout panel,boolean redstone,boolean radar,boolean activation,String receive){
        int x=panel.listX,y=panel.top,width=panel.width-24,tabWidth=(panel.width-22)/2;
        DialogPage.Builder page=new DialogPage.Builder()
                .add(OBSERVER,TAB,x,y+30,tabWidth-2,18,"Observer",redstone)
                .add(REDSTONE,TAB,x+tabWidth,y+30,tabWidth-2,18,"Redstone",!redstone)
                .add(DONE,BUTTON,panel.controlsX,panel.doneY,ProgrammableDialogLayout.CONTROLS_WIDTH,20,"Done",true);
        if(redstone){
            page.add(RECEIVE_LABEL,LABEL,x,y+DriveDialog.CHANNEL_LABEL,width,9,"Receive channels",true)
                .add(RECEIVE,FIELD,x,y+DriveDialog.CHANNEL_FIELD,width,18,receive,true)
                .add(ACTIVATION,BUTTON,x,y+DriveDialog.rowY(panel.height,true,0),width,DriveDialog.height(panel.height),
                        activationLabel(activation),true)
                .add(TRANSMITTER,BUTTON,InlineTransmissionDialog.x(panel.left,panel.width),y+126,
                        InlineTransmissionDialog.width(panel.width),20,"Transmitter...",true);
        }else{
            page.add(SCAN,BUTTON,x,y+62,width,20,scanLabel(radar),true)
                .add(STATUS,LABEL,x,y+100,width,9,"",true)
                .add(RADIUS,LABEL,x,y+150,width,9,"",true);
        }
        return page.build();
    }

    public static String activationLabel(boolean enabled){return "Activation: "+RedstoneActivation.label(RedstoneActivation.mode(enabled,false));}
    public static String scanLabel(boolean radar){return radar?"Mode: Scanning":"Mode: Idle";}
    public static String powerLabel(boolean scanning){return "RF connected · "+(scanning?"Scanning":"Idle");}
    public static String radiusLabel(int radius){return "Scanning radius: "+radius+" blocks";}
    private ObserverDialog(){}
}
