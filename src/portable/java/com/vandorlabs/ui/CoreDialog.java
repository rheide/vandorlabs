package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Decorative drive and navigation Core display, Engine and Redstone pages. */
public final class CoreDialog {
    public static final int FIRST_TAB=20, DONE=7, RECEIVING=6, RECEIVE_LABEL=8, ACTIVATION=1;
    public static final int ANIMATED=3, SPEED=4, ENGINE_POLARITY=16, BRIGHTNESS=9;
    public static final int MATERIAL=NavigationTableDialog.MATERIAL, ENGINE_INFO=31;
    public static final String MODEL_ARTWORK="Model artwork", BLACK="Black", DISPLAYS="Displays";
    private static final String DECORATIVE="Decorative drive. Redstone controls activation and light brightness. It supplies no vehicle thrust.";

    public static String[] surfaceLabels(boolean keyboard) {
        return keyboard?new String[]{DISPLAYS,"Keyboard"}:new String[]{DISPLAYS};
    }
    public static int receivingPage(int surfaceCount,boolean decorative) { return surfaceCount+(decorative?1:0); }
    public static String brightness(boolean levels) { return levels?"Brightness: Signal":"Brightness: On/Off"; }
    public static DialogPage page(ProgrammableDialogLayout panel,int selected,String[] surfaces,boolean decorative,
                                  boolean animated,int speed,boolean redstone,boolean inverted,boolean levels,String draft) {
        int receiving=receivingPage(surfaces.length,decorative), tabWidth=(panel.width-22)/(receiving+1);
        DialogPage.Builder page=new DialogPage.Builder();
        for(int index=0;index<=receiving;index++){
            String label=index==receiving?"Redstone":index==surfaces.length?"Engine":surfaces[index];
            page.add(FIRST_TAB+index,TAB,panel.listX+tabWidth*index,panel.top+30,tabWidth-2,18,label,index!=selected);
        }
        int rowHeight=DriveDialog.height(panel.height);
        page.add(DONE,BUTTON,panel.controlsX,panel.doneY,ProgrammableDialogLayout.CONTROLS_WIDTH,20,"Done",true);
        if(selected==receiving){
            int width=panel.width-24,x=panel.listX;
            page.add(RECEIVE_LABEL,LABEL,x,panel.top+DriveDialog.CHANNEL_LABEL,width,9,"Receive channels",true)
                .add(RECEIVING,FIELD,x,panel.top+DriveDialog.CHANNEL_FIELD,width,18,draft,true)
                .add(ACTIVATION,DialogControl.Kind.ACTIVATION,x,controlY(panel,true,0),width,rowHeight,
                        NavigationTableDialog.activationLabel(redstone),true);
            if(decorative){
                page.add(ENGINE_POLARITY,DialogControl.Kind.ACTIVATION,x,controlY(panel,true,1),width,rowHeight,
                        "Engine: "+RedstoneActivation.label(inverted?RedstoneActivation.OFF:RedstoneActivation.ON),true)
                    .add(BRIGHTNESS,BUTTON,x,controlY(panel,true,2),width,rowHeight,brightness(levels),true);
            }
        }else if(decorative&&selected==surfaces.length){
            page.add(ENGINE_INFO,LABEL,panel.listX,panel.top+64,panel.listWidth,60,DECORATIVE,true);
        }else if(selected<surfaces.length){
            page.add(NavigationTableDialog.materialPicker(panel))
                .add(ANIMATED,BUTTON,panel.controlsX,controlY(panel,false,0),ProgrammableDialogLayout.CONTROLS_WIDTH,
                        rowHeight,NavigationTableDialog.animationLabel(animated),true)
                .add(SPEED,BUTTON,panel.controlsX,controlY(panel,false,1),ProgrammableDialogLayout.CONTROLS_WIDTH,
                        rowHeight,NavigationTableDialog.speedLabel(speed),true);
        }
        return page.build();
    }
    private static int controlY(ProgrammableDialogLayout panel,boolean receiving,int index) {
        return panel.top+DriveDialog.rowY(panel.height,receiving,index);
    }
    private CoreDialog() {}
}
