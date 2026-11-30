package com.vandorlabs.ui;

import com.vandorlabs.screen.ScreenFamily;
import java.util.ArrayList;
import java.util.List;
import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Top-level navigation of all stationary programmable screen roles. IDs identify surfaces
 * independently of their visual order (the Half Console displays its upper monitor first). */
public final class ScreenNotebook {
    public static final int PRIMARY=90, SECONDARY=91, SIDES=92, FRAME=93, REDSTONE=94, ARM=95, STATE=1650;
    private static final String[] ANALOG={"0","1-5","6-10","11-15"};
    public static boolean primaryControls(ScreenFamily family){
        return family==ScreenFamily.HALF_INPUT||family==ScreenFamily.HALF_CONSOLE;
    }
    public static DialogPage tabs(ProgrammableDialogLayout p,boolean primaryControls,boolean paired,
            boolean upperFirst,boolean arm,int selected,int activationSlot,int mode,int state) {
        List<Integer> ids=new ArrayList<>();
        if(paired&&upperFirst)addSurface(ids,SECONDARY,activationSlot,mode);
        addSurface(ids,PRIMARY,activationSlot,mode);
        if(paired&&!upperFirst)addSurface(ids,SECONDARY,activationSlot,mode);
        ids.add(SIDES);ids.add(FRAME);ids.add(REDSTONE);
        if(arm)ids.add(ARM);
        DialogPage.Builder page=new DialogPage.Builder();
        int gap=2, inset=12, span=(p.width-22)/ids.size();
        int[] weights=new int[ids.size()];
        int total=0;
        for(int i=0;i<ids.size();i++){
            String label=label(ids.get(i),primaryControls,mode);
            weights[i]=Math.max(14,label.length()*6+8);
            total+=weights[i];
        }
        boolean weighted=arm||mode>0;
        int minimum=total-4*ids.size();
        if(weighted)inset=Math.max(4,Math.min(inset,(p.width-minimum-gap*(ids.size()-1))/2));
        int x=p.left+inset,available=p.width-2*inset-gap*(ids.size()-1);
        for(int i=0;i<ids.size();i++){
            int id=ids.get(i), width=span-gap;
            if(weighted){
                width=available<minimum?available*weights[i]/total:weights[i]-4+(available-minimum)/ids.size();
                if(i==ids.size()-1)width=p.left+p.width-inset-x;
            }
            boolean current=id>=STATE ? selected==PRIMARY+activationSlot&&id==STATE+state : id==selected;
            page.add(id,TAB,x,p.top+30,width,18,label(id,primaryControls,mode),!current);
            x+=width+gap;
        }
        return page.build();
    }
    private static void addSurface(List<Integer> ids,int id,int slot,int mode){
        if(mode==0||id!=PRIMARY+slot){ids.add(id);return;}
        for(int i=0;i<4;i++)if(mode==2||i==0||i==3)ids.add(STATE+i);
    }
    private static String label(int id,boolean primaryControls,int mode){
        if(id>=STATE)return mode==1?(id==STATE?"Off":"On"):ANALOG[id-STATE];
        switch(id){
            case PRIMARY:return primaryControls?"Controls":"Displays";
            case SECONDARY:return primaryControls?"Displays":"Controls";
            case SIDES:return "Sides";
            case FRAME:return "Frame";
            case REDSTONE:return "Redstone";
            case ARM:return "Arm";
            default:throw new IllegalArgumentException("Unknown screen tab "+id);
        }
    }
    public static DialogPage stateControls(ProgrammableDialogLayout p,int playback,int speed,
            boolean inheritsRows,boolean hasArtwork,boolean input,boolean sizeChoice){
        DialogPage.Builder page=new DialogPage.Builder();
        for(DialogControl c:ScreenEditorDialog.playback(p,playback,speed,ScreenEditorDialog::fallback).controls()){
            int id=c.id>=1&&c.id<=3?659+c.id:c.id>=10&&c.id<=12?653+c.id:c.id;
            page.add(id,c.kind,c.x,c.y,c.width,c.height,c.label,c.enabled&&(!inheritsRows||c.kind==LABEL));
        }
        int resetY=input?(sizeChoice?152:128):148;
        page.add(666,BUTTON,p.controlsX,p.top+resetY,154,20,"Use Shared Artwork",hasArtwork);
        return page.build();
    }
    public static DialogPage receiver(ProgrammableDialogLayout p,String channels,int mode,boolean inverted){
        int width=Math.min(400,p.width-24),x=p.left+(p.width-width)/2;
        return new DialogPage.Builder()
            .add(100,LABEL,x,p.top+58,width,9,"Receive channels (blank = local)",true)
            .add(40,FIELD,x,p.top+70,width,18,channels,true)
            .add(32,BUTTON,x,p.top+100,width,20,"",true)
            .add(640,BUTTON,x,p.top+100,width-84,20,"Activation: "+new String[]{"Disabled","Digital","Analog"}[mode],true)
            .add(641,BUTTON,x+width-80,p.top+100,80,20,inverted?"Signal: Low":"Signal: High",true)
            .add(198,BUTTON,x,p.top+130,width,20,"Transmitter...",true).build();
    }
    private ScreenNotebook(){}
}
