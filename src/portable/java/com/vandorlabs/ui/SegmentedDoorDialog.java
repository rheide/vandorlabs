package com.vandorlabs.ui;

import com.vandorlabs.persistence.SegmentedDoorData;
import com.vandorlabs.tiles.GlassTextures;
import com.vandorlabs.render.TextureLayoutMode;
import static com.vandorlabs.ui.DialogControl.Kind.*;

public final class SegmentedDoorDialog {
    public static final int PICK=100,TREAD=101,CHANNELS=102,CAPTION=103,HELP=104;
    public static DialogPage page(ProgrammableDialogLayout p,int page,SegmentedDoorData d,boolean gate,
            boolean glass,boolean local,int ticks,String channels,boolean valid){
        DialogPage.Builder b=new DialogPage.Builder();
        int[] tabs=glass?new int[]{2,3,1}:new int[]{2,1};
        int tabWidth=(p.width-22)/tabs.length;
        for(int i=0;i<tabs.length;i++){
            int id=tabs[i];
            b.add(90+id,TAB,p.listX+tabWidth*i,p.top+30,tabWidth-2,18,id==2?"Door":id==3?"Glass":"Redstone",page!=id);
        }
        int x=p.controlsX,y=p.top+54;
        if(page==1){
            b.add(CHANNELS,FIELD,p.listX,p.top+68,p.width-24,18,channels,true);
            b.add(CAPTION,LABEL,p.listX,p.top+56,p.width-24,9,"Channels",true);
            b.add(2,ACTIVATION,p.listX,p.top+96,154,20,"Activation: "+RedstoneActivation.label(Math.max(0,d.activation)),true);
            b.add(1,BUTTON,p.listX,p.top+120,154,20,"Local Redstone: "+(local?"On":"Off"),true);
            b.add(HELP,LABEL,p.listX,p.top+152,Math.max(80,p.listWidth),50,"Configure any section with Shift-right-click or the Configurizer. Redstone activation disables manual opening and closing.",true);
        }else{
            b.add(PICK,PICKER,p.listX,y,p.width-190,Math.max(2,(p.height-64)/22)*22,"",true);
            if(page==2){
                int gap=Math.min(24,(p.height-88)/10),h=Math.max(1,Math.min(20,gap-2));
                b.add(6,BUTTON,x,y,154,h,"Slide: "+new String[]{"Up","Down","Left","Right"}[d.direction],true);
                b.add(7,BUTTON,x,y+gap,154,h,"Angle: "+(d.straight?"Straight":"Perpendicular"),true);
                b.add(5,BUTTON,x,y+2*gap,154,h,"Speed: "+(ticks<=5?"Fast":ticks<=10?"Medium":"Slow"),true);
                b.add(14,BUTTON,x,y+3*gap,154,h,"Pos: "+new String[]{"Middle","Near","Far"}[d.position],true);
                if(gate)b.add(HELP,LABEL,x,y+5*gap,154,40,"Authored gate model. Window settings are retained.",true);
                else {
                    b.add(8,BUTTON,x,y+4*gap,154,h,"Texture: "+TextureLayoutMode.label(d.layout),true);
                    b.add(9,BUTTON,x,y+5*gap,154,h,"Segment: "+(d.window?"Window":"Solid"),true);
                    if(d.window){
                        b.add(10,BUTTON,x,y+6*gap,154,h,"Shape: "+new String[]{"Hexagon","Octagon","Square","Round"}[d.shape],true);
                        b.add(11,BUTTON,x,y+7*gap,154,h,"Window: "+(d.join?"Fit":"Tile"),true);
                    }
                }
                int treadY=y+8*gap;
                b.add(CAPTION,LABEL,x,treadY+3,60,9,"Tread Px",true);
                b.add(TREAD,FIELD,x+68,treadY,36,Math.min(18,h),Integer.toString(d.treadPixels),!d.straight);
                b.add(17,BUTTON,x+110,treadY,20,Math.min(18,h),"-",!d.straight);
                b.add(18,BUTTON,x+132,treadY,20,Math.min(18,h),"+",!d.straight);
            }else{
                b.add(12,BUTTON,x,y,154,20,"Tint: "+GlassTextures.tintLabel(d.glass.tint),true);
                if(d.glass.material>=0)b.add(13,BUTTON,x,y+24,154,20,"Texture: "+TextureLayoutMode.label(d.glass.layout),true);
            }
        }
        b.add(0,BUTTON,page==1?p.listX:x,p.doneY,154,20,"Done",valid);
        return b.build();
    }
    private SegmentedDoorDialog(){}
}
