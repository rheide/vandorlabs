package com.vandorlabs.ui;

import com.vandorlabs.appliance.ApuRules;
import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Both editors resolve Generator and Redstone from the same state and viewport. */
public final class ApuDialog {
    public static final int GENERATOR=20, REDSTONE=21, RUN=30, DONE=7;
    public static final int RECEIVE=1, POWER=2, FUEL=3, INLET=40, TANK=41, ENERGY=42, STATUS=43;
    public static final DialogStyle.Shell SHELL=DriveDialog.SHELL;
    public static DialogPage page(ProgrammableDialogLayout p,boolean redstone,int mode,String receive,String power,String fuel) {
        DialogPage.Builder page=new DialogPage.Builder();
        int tabWidth=(p.width-22)/2,x=p.listX,y=p.top,w=p.width-24;
        page.add(GENERATOR,TAB,x,y+30,tabWidth-2,18,"Generator",redstone);
        page.add(REDSTONE,TAB,x+tabWidth,y+30,tabWidth-2,18,"Redstone",!redstone);
        page.add(DONE,BUTTON,p.controlsX,p.doneY,ProgrammableDialogLayout.CONTROLS_WIDTH,20,"Done",true);
        if(redstone){
            field(page,RECEIVE,x,y+64,w,"Activation channels (blank: adjacent redstone)",receive);
            field(page,POWER,x,y+108,w,"Transmit RF level on",power);
            field(page,FUEL,x,y+152,w,"Transmit fuel level on",fuel);
        }else{
            page.add(RUN,BUTTON,p.controlsX,y+62,ProgrammableDialogLayout.CONTROLS_WIDTH,20,run(mode),true);
            page.add(INLET,LABEL,x,y+66,p.listWidth,9,"",true);
            page.add(TANK,LABEL,x,y+82,p.listWidth,9,"",true);
            page.add(ENERGY,LABEL,x,y+98,p.listWidth,9,"",true);
            page.add(STATUS,LABEL,x,y+114,p.listWidth,9,"",true);
            page.add(44,LABEL,x,y+136,p.controlsX-x-12,76,"Converts 1 mB of fuel into "+ApuRules.RF_PER_MB+
                    " RF, making up to "+ApuRules.GENERATION_RF_PER_TICK+" RF/t and delivering up to "+ApuRules.OUTPUT_RF_PER_TICK+
                    " RF/t: enough for a Survey Dish (20 RF/t) with spare for Battery Modules. On a vehicle it powers the craft directly; placed, it delivers RF from its bottom face.",true);
        }
        return page.build();
    }
    private static void field(DialogPage.Builder page,int id,int x,int y,int width,String title,String value){
        page.add(50+id,LABEL,x,y,width,9,title,true);
        page.add(id,FIELD,x,y+12,width,18,value,true);
    }
    public static String run(int mode){return "Run: "+ApuRules.modeLabel(mode);}
    public static String text(DialogControl c,boolean inlet,boolean running,int fuel,int energy,String fluid){
        switch(c.id){
            case INLET:return "Fuel inlet: "+(inlet?"Connected":"Not connected");
            case TANK:return "Fuel  "+fuel+" / "+ApuRules.TANK_MB+" mB"+(fuel>0&&!fluid.isEmpty()?"  "+fluid:"");
            case ENERGY:return "Energy  "+energy+" / "+ApuRules.ENERGY_CAPACITY+" RF";
            case STATUS:return running?"Running":fuel==0?"Stopped: no fuel":"Stopped";
            default:return c.label;
        }
    }
    public static int color(DialogControl c,boolean inlet,boolean running){
        return c.id==INLET?(inlet?0x8fe3a4:0xe3a48f):c.id==STATUS&&running?0x8fe3a4:0xabcfe8;
    }
    private ApuDialog(){}
}
