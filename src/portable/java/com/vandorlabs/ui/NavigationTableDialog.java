package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Shared display material and receiving pages for the Navigation Table. */
public final class NavigationTableDialog {
    public static final DialogStyle.Shell STYLE=new DialogStyle.Shell(0xff19232c,0xff304858,26,12,10,26);
    public static final int DISPLAY=20, REDSTONE=21, ACTIVATION=1, ANIMATED=3, SPEED=4, RECEIVING=6, DONE=7,
            RECEIVE_LABEL=8, MATERIAL=30;

    public static DialogPage page(ProgrammableDialogLayout panel, boolean redstone, String draft,
                                  boolean activation, boolean animated, int speed) {
        int tabWidth=(panel.width-22)/2;
        DialogPage.Builder page=new DialogPage.Builder()
                .add(DISPLAY,TAB,panel.listX,panel.top+30,tabWidth-2,18,"Displays",redstone)
                .add(REDSTONE,TAB,panel.listX+tabWidth,panel.top+30,tabWidth-2,18,"Redstone",!redstone)
                .add(DONE,BUTTON,panel.controlsX,panel.doneY,ProgrammableDialogLayout.CONTROLS_WIDTH,20,"Done",true);
        if(redstone){
            page.add(RECEIVE_LABEL,LABEL,panel.listX,panel.top+DriveDialog.CHANNEL_LABEL,panel.width-24,9,"Receive channels",true)
                .add(RECEIVING,FIELD,panel.listX,panel.top+DriveDialog.CHANNEL_FIELD,panel.width-24,18,draft,true);
            page.add(ACTIVATION,DialogControl.Kind.ACTIVATION,panel.listX,panel.top+DriveDialog.rowY(panel.height,true,0),
                    panel.width-24,DriveDialog.height(panel.height),activationLabel(activation),true);
        }else{
            page.add(materialPicker(panel));
            page.add(ANIMATED,BUTTON,panel.controlsX,panel.top+DriveDialog.rowY(panel.height,false,0),
                        ProgrammableDialogLayout.CONTROLS_WIDTH,DriveDialog.height(panel.height),animationLabel(animated),true)
                .add(SPEED,BUTTON,panel.controlsX,panel.top+DriveDialog.rowY(panel.height,false,1),
                        ProgrammableDialogLayout.CONTROLS_WIDTH,DriveDialog.height(panel.height),speedLabel(speed),true);
        }
        return page.build();
    }

    static DialogControl materialPicker(ProgrammableDialogLayout panel) {
        int rowHeight=ProgrammableDialogLayout.ROW_HEIGHT;
        int pickerRows=Math.max(2,((panel.height-72)/12)*12/rowHeight);
        return new DialogControl(MATERIAL,PICKER,panel.listX,panel.top+58,panel.listWidth,pickerRows*rowHeight,"",true);
    }

    public static String activationLabel(boolean enabled) {
        return "Activation: "+RedstoneActivation.label(RedstoneActivation.mode(enabled,false));
    }
    public static String animationLabel(boolean animated){return animated?"Animated":"Static";}
    public static String speedLabel(int speed){return "Speed: "+new String[]{"Slow","Normal","Fast"}[speed];}
    private NavigationTableDialog(){}
}
