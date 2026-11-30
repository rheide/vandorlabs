package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind.*;

public final class PropulsionDialog {
    public static final int PICK=110,CHANNELS=111,CAPTION=112;
    public static DialogControl channels(ProgrammableDialogLayout p,String draft){
        return new DialogControl(CHANNELS,FIELD,p.listX,p.top+68,p.width-24,18,draft,true);
    }
    public static DialogPage page(ProgrammableDialogLayout p,int page,int particles,boolean programmable,int shape,
            boolean connected,boolean join,boolean inverted,boolean analog,int threshold,String draft,boolean valid){
        DialogPage.Builder b=new DialogPage.Builder();
        int tab=(p.width-22)/2;
        b.add(100,TAB,p.listX,p.top+30,tab-2,18,"General",page!=0);
        b.add(101,TAB,p.listX+tab,p.top+30,tab-2,18,"Redstone",page!=1);
        b.add(1,BUTTON,p.controlsX,p.doneY,154,20,"Done",valid);
        b.add(CAPTION,LABEL,p.listX,p.top+54,p.width-24,9,page==0?"Wall texture":"Receive channels",true);
        if(page==0){
            b.add(PICK,PICKER,p.listX,p.top+64,p.listWidth,Math.max(2,(p.height-98)/22)*22,"",true);
            b.add(2,BUTTON,p.controlsX,p.top+64,154,20,"Particles: "+new String[]{"Off","Light","Medium","Heavy"}[particles],true);
            if(programmable)b.add(4,BUTTON,p.controlsX,p.top+88,154,20,"Shape: "+new String[]{"Block","Hexagon","Wedge"}[shape],true);
            if(connected)b.add(3,BUTTON,p.controlsX,p.top+(programmable?112:88),154,20,"Join: "+(join?"On":"Off"),true);
        }else{
            b.add(channels(p,draft));
            b.add(16,ACTIVATION,p.listX,p.top+96,p.width-24,20,"Activation: "+RedstoneActivation.label(inverted?2:1),true);
            b.add(5,BUTTON,p.listX,p.top+120,p.width-24,20,analog?"Brightness: Signal":"Brightness: On/Off",true);
            b.add(6,BUTTON,p.listX,p.top+144,p.width-24,20,"Particles at level: "+threshold,true);
        }
        return b.build();
    }
    private PropulsionDialog(){}
}
