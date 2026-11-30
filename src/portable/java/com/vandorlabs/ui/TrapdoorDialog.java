package com.vandorlabs.ui;

import com.vandorlabs.persistence.TrapdoorData;
import com.vandorlabs.render.TextureLayoutMode;
import static com.vandorlabs.ui.DialogControl.Kind.*;

public final class TrapdoorDialog {
    public static final int PICKS=90,CHANNELS=91,CAPTION=92;
    public static DialogControl picker(ProgrammableDialogLayout p){
        return new DialogControl(PICKS,PICKER,p.listX,p.top+64,p.listWidth,Math.max(2,(p.height-92)/22)*22,"",true);
    }
    public static DialogControl channels(ProgrammableDialogLayout p,String value){
        return new DialogControl(CHANNELS,FIELD,p.listX,p.top+68,p.width-24,18,value,true);
    }
    public static DialogPage page(ProgrammableDialogLayout p,int page,TrapdoorData c,boolean diagonal,boolean joined,
            boolean canOffset,String facing,int groupOpening,int hinge,boolean rotation,String channelText,boolean valid){
        DialogPage.Builder b=new DialogPage.Builder();
        b.add(100,TAB,p.listX,p.top+30,110,20,"General",page!=0);
        b.add(101,TAB,p.listX+114,p.top+30,110,20,"Redstone",page!=1);
        if(page==0){
            int x=p.controlsX,y=p.top+64,w=ProgrammableDialogLayout.CONTROLS_WIDTH,half=(w-2)/2;
            b.add(picker(p));
            b.add(1,BUTTON,x,y,w,20,TrapdoorOptions.motionLabel(diagonal,c.sliding,c.cover,c.intoWall,c.overSurface),true);y+=22;
            b.add(2,BUTTON,x,y,diagonal?half:w,20,TrapdoorOptions.positionLabel(diagonal,c.position),!diagonal||c.position!=2);
            if(diagonal)b.add(7,BUTTON,x+half+2,y,half,20,TrapdoorOptions.heightLabel(c.position),true);
            y+=22;b.add(6,BUTTON,x,y,w,20,"Texture: "+TextureLayoutMode.label(c.layout()),true);
            y+=22;b.add(diagonal?5:joined?11:8,BUTTON,x,y,diagonal?half:w,20,
                    diagonal?"Flip slope":joined?TrapdoorOptions.groupOpeningLabel(groupOpening):"Hinge: "+facing,diagonal||joined||canOffset);
            if(diagonal){
                b.add(10,BUTTON,x+half+2,y,half,20,TrapdoorOptions.hingeLabel(hinge),!c.sliding);
                b.add(9,BUTTON,x,y+22,w,20,TrapdoorOptions.rotationLabel(rotation),!c.sliding);
            }
        }else{
            b.add(CAPTION,LABEL,p.listX,p.top+54,p.width-24,9,"Receive channels",true);
            b.add(channels(p,channelText));
            b.add(3,ACTIVATION,p.listX,p.top+96,p.width-24,20,"Activation: "+RedstoneActivation.label(c.trigger),true);
        }
        b.add(4,BUTTON,p.controlsX,p.doneY,154,20,"Done",valid);
        return b.build();
    }
    private TrapdoorDialog(){}
}
