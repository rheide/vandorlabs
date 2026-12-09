package com.vandorlabs.ui;

import com.vandorlabs.persistence.CanopySettingsData;
import com.vandorlabs.render.TextureLayoutMode;
import com.vandorlabs.tiles.GlassTextures;
import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Placed Canopy editor and Long Canopy side finish. */
public final class CanopyDialog {
    public static final int MATERIAL=100,LABEL_ID=101;
    public static DialogPage page(ProgrammableDialogLayout p,int page,CanopySettingsData d,
            boolean panels,boolean resizable,boolean opening,String draft) {
        return page(p,page,d,panels,resizable,opening,draft,false);
    }
    public static DialogPage page(ProgrammableDialogLayout p,int page,CanopySettingsData d,
            boolean panels,boolean resizable,boolean opening,String draft,boolean placement) {
        DialogPage.Builder b=new DialogPage.Builder();
        boolean redstone=resizable||opening, side=page==2;
        int tabs=1+(panels?1:0)+(redstone?1:0), span=(p.width-22)/tabs;
        b.add(90,TAB,p.listX,p.top+30,span-2,18,panels?"Main":"Canopy",page!=0);
        if(panels)b.add(93,TAB,p.listX+span,p.top+30,span-2,18,"Side",!side);
        if(redstone)b.add(91,TAB,p.listX+(tabs-1)*span,p.top+30,span-2,18,"Redstone",page!=1);
        if(page==1){
            b.add(LABEL_ID,LABEL,p.listX,p.top+54,p.width-24,9,"Receive channels",true);
            b.add(10,FIELD,p.listX,p.top+68,p.width-24,18,draft,true);
            int mode=!d.redstone?0:d.activateOnPower?1:2;
            b.add(7,ACTIVATION,p.listX,p.top+96,p.width-24,20,"Activation: "+RedstoneActivation.label(mode),true);
        }else{
            int rows=Math.max(2,(p.height-88)/ProgrammableDialogLayout.ROW_HEIGHT);
            b.add(MATERIAL,PICKER,p.listX,p.top+54,p.listWidth,rows*ProgrammableDialogLayout.ROW_HEIGHT,"",true);
            int x=p.controlsX,y=p.top+54;
            if(!side&&placement){
                boolean horizontal=resizable==(d.mount>=2);
                b.add(13,BUTTON,x,y,154,20,"Placement: "+(horizontal?"Horizontal":"Vertical"),true);y+=22;
            }
            if(!side&&resizable){
                b.add(0,SLIDER,x,y,154,20,"Depth: "+d.depth+" px",true);y+=22;
                b.add(1,SLIDER,x,y,154,20,"Inner size: "+d.scale+"%",true);y+=22;
            }
            b.add(2,BUTTON,x,y,154,20,"Tint: "+GlassTextures.tintLabel(d.tint(side)),true);y+=22;
            b.add(12,BUTTON,x,y,154,20,"Texture: "+TextureLayoutMode.label(d.textureLayout(side)),true);y+=22;
            if(!side&&opening){
                b.add(3,BUTTON,x,y,154,20,"Opening: "+(d.motion==0?"Sliding":"Rear hinge"),true);y+=22;
                if(d.motion==0){b.add(11,BUTTON,x,y,154,20,"Slide: "+(d.slideForward?"Forward":"Backward"),true);y+=22;}
                b.add(4,BUTTON,x,y,154,20,"Front: "+new String[]{"Flat","Angled","Long Angled","Extra Long Angled"}[d.angle],true);
            }else if(!side&&resizable){
                b.add(5,BUTTON,x,y,154,20,"Openable: "+(d.openable?"On":"Off"),true);y+=22;
                b.add(6,BUTTON,x,y,154,20,"Hinge: "+new String[]{"Left","Right","Top","Bottom"}[d.hinge],true);
            }
        }
        b.add(8,BUTTON,p.controlsX,p.doneY,154,20,"Done",true);
        return b.build();
    }
    private CanopyDialog(){}
}
