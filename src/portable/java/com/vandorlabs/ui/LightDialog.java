package com.vandorlabs.ui;

import com.vandorlabs.render.TextureLayoutMode;
import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Programmable Light, Frame and Slab editors. Coordinates are absolute logical GUI pixels. */
public final class LightDialog {
    public static final int PICK=1, LEVEL=2, CAPTION=3, CHANNELS=4;
    public static DialogControl channels(ProgrammableDialogLayout p,String draft){
        return new DialogControl(CHANNELS,FIELD,p.listX,p.top+68,p.width-24,18,draft,true);
    }
    public static DialogPage page(ProgrammableDialogLayout p,int page,boolean frame,boolean join,boolean small,
            int layout,int off,int activation,boolean numeric,String draft,boolean valid,String onOff) {
        DialogPage.Builder b=new DialogPage.Builder();
        String[] titles={"ON","OFF","Sides","Redstone"};
        int span=(p.width-22)/4;
        for(int i=0;i<4;i++)b.add(90+i,TAB,p.listX+span*i,p.top+30,span-2,18,titles[i],i!=page);
        b.add(100,BUTTON,p.controlsX,p.doneY,154,20,"Done",valid);
        if(page==3){
            b.add(CAPTION,LABEL,p.listX,p.top+54,p.width-24,9,"Receive channels",true);
            b.add(channels(p,draft));
            b.add(102,ACTIVATION,p.listX,p.top+96,p.width-24,20,"Activation: "+RedstoneActivation.label(numeric?3:activation),true);
        }else{
            b.add(PICK,PICKER,p.listX,p.top+54,p.listWidth,p.rows(true)*ProgrammableDialogLayout.ROW_HEIGHT,"",true);
            b.add(101,BUTTON,p.controlsX,p.top+54,154,20,"Join: "+onOff,true);
            if(frame)b.add(103,BUTTON,p.controlsX,p.top+76,154,20,"Size: "+(small?"Small":"Full"),true);
            if(page==1)b.add(105,BUTTON,p.controlsX,p.top+96,154,20,off<0?"OFF: Automatic":"Use automatic OFF",off>=0);
            else b.add(104,BUTTON,p.controlsX,p.top+96,154,20,"Texture: "+TextureLayoutMode.label(layout),true);
            if(page==0){
                b.add(CAPTION,LABEL,p.controlsX,p.top+136,154,9,numeric?"Signal offset":"Light Level",true);
                b.add(LEVEL,SLIDER,p.controlsX+4,p.top+152,146,14,"",true);
            }
        }
        return b.build();
    }
    private LightDialog(){}
}
