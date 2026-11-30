package com.vandorlabs.ui;

import com.vandorlabs.persistence.FrameSettings;
import com.vandorlabs.screen.VehicleInstrument;
import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Artwork and playback controls used by both screen editors. Labels come from the caller's locale. */
public final class ScreenEditorDialog {
    public static final int PLAYBACK_LABEL=4001,SPEED_LABEL=4002,DONE=20;
    public static final int DIAGONAL_PROFILE=33,COMPACT_INPUT_SIZE=30;
    public static final int FRAME_TEXTURE=3003,DISPLAY_TEXTURE=3004,SPLIT_TOP=3005,SPLIT_BOTTOM=3006,
        SPLIT_DISPLAY=3007,FRAME_FRONT=3008,FRAME_PICKER=3010,SPLIT_PICKER=3011;
    public static final String SPLIT_REDSTONE_LABEL="Redstone (Half)...",INSTRUMENT_FOLDER="Vehicle Status";
    public static void vehicleChoices(boolean half, java.util.function.BiConsumer<VehicleInstrument,String> add) {
        for (VehicleInstrument instrument : VehicleInstrument.CHOICES)
            add.accept(instrument,instrument.pickerLabel(half));
    }

    private static final String[] KEYS={"off","static","animated","slow","normal","fast","display","speed"};
    private static final String[] ENGLISH={"Off","Static","Animated","Slow","Normal","Fast","Displays","Speed"};
    public static String fallback(String key){
        for(int i=0;i<KEYS.length;i++)if(KEYS[i].equals(key))return ENGLISH[i];
        throw new IllegalArgumentException("Unknown screen label "+key);
    }
    public static DialogPage playback(ProgrammableDialogLayout p,int playback,int speed,
            java.util.function.Function<String,String> translate){
        DialogPage.Builder page=new DialogPage.Builder();
        int width=(ProgrammableDialogLayout.CONTROLS_WIDTH+2)/3;
        for(int i=0;i<3;i++){
            int x=p.controlsX+i*width;
            page.add(1+i,BUTTON,x,p.top+66,width-2,18,translate.apply(KEYS[i]),i!=playback);
            page.add(10+i,BUTTON,x,p.top+100,width-2,18,translate.apply(KEYS[i+3]),i!=speed);
        }
        page.add(PLAYBACK_LABEL,LABEL,p.controlsX,p.top+54,154,9,translate.apply("display"),true);
        page.add(SPEED_LABEL,LABEL,p.controlsX,p.top+88,154,9,translate.apply("speed"),true);
        return page.build();
    }
    public static DialogPage displayFrame(ProgrammableDialogLayout p,boolean fit,boolean split){
        DialogPage.Builder page=new DialogPage.Builder();
        page.add(DISPLAY_TEXTURE,BUTTON,p.controlsX,p.top+124,154,20,texture(!fit),true);
        page.add(SPLIT_DISPLAY,BUTTON,p.controlsX,p.top+148,154,20,"Split display: "+(split?"On":"Off"),true);
        return page.build();
    }
    public static DialogPage splitTabs(ProgrammableDialogLayout p,boolean bottom){
        int width=p.listWidth/2;
        return new DialogPage.Builder().add(SPLIT_TOP,TAB,p.listX,p.top+54,width-2,18,"Top",bottom)
                .add(SPLIT_BOTTOM,TAB,p.listX+width,p.top+54,width-2,18,"Bottom",!bottom).build();
    }
    public static DialogControl splitPicker(ProgrammableDialogLayout p){
        return picker(SPLIT_PICKER,p,78,110);
    }
    public static DialogPage frame(ProgrammableDialogLayout p,FrameSettings state){
        return new DialogPage.Builder().add(picker(FRAME_PICKER,p,54,88))
            .add(FRAME_TEXTURE,BUTTON,p.controlsX,p.top+54,154,20,texture(state.tile),true)
            .add(FRAME_FRONT,BUTTON,p.controlsX,p.top+78,154,20,state.front>=0&&!state.bare?"Framed":"Bare",true)
            .build();
    }
    private static String texture(boolean tiled){return "Texture: "+(tiled?"Tile":"Fit (Aspect)");}
    private static DialogControl picker(int id,ProgrammableDialogLayout p,int top,int reserved){
        int rows=Math.max(2,(p.height-reserved)/ProgrammableDialogLayout.ROW_HEIGHT);
        return new DialogControl(id,PICKER,p.listX,p.top+top,p.listWidth,rows*ProgrammableDialogLayout.ROW_HEIGHT,"",true);
    }
    public static boolean frameAction(int id){
        return id==FRAME_TEXTURE||id==FRAME_FRONT||id==DISPLAY_TEXTURE||id==SPLIT_DISPLAY;
    }
    public static FrameSettings toggleFrame(FrameSettings state,int id,int defaultFrame){
        if(!frameAction(id))return state;
        boolean install=id==FRAME_FRONT&&state.front<0;
        return new FrameSettings(install?defaultFrame:state.front,state.interior,state.exterior,1,state.splitTop,state.splitBottom,
            id==FRAME_TEXTURE?!state.tile:state.tile,id==DISPLAY_TEXTURE?!state.displayFit:state.displayFit,
            id==SPLIT_DISPLAY?!state.split:state.split,id==FRAME_FRONT?!install&&!state.bare:state.bare);
    }
    public static FrameSettings front(FrameSettings state,int value){
        return new FrameSettings(value,state.interior,state.exterior,1,state.splitTop,state.splitBottom,
            state.tile,state.displayFit,state.split,state.bare);
    }
    public static FrameSettings split(FrameSettings state,boolean bottom,int value){
        return new FrameSettings(state.front,state.interior,state.exterior,1,bottom?state.splitTop:value,bottom?value:state.splitBottom,
            state.tile,state.displayFit,state.split,state.bare);
    }
    public static DialogControl done(ProgrammableDialogLayout p){
        return new DialogControl(DONE,BUTTON,p.controlsX,p.doneY,ProgrammableDialogLayout.CONTROLS_WIDTH,20,"Done",true);
    }
    public static DialogControl compactInputSize(ProgrammableDialogLayout p,boolean small){
        return new DialogControl(COMPACT_INPUT_SIZE,BUTTON,p.controlsX,p.top+128,ProgrammableDialogLayout.CONTROLS_WIDTH,
            20,inputSizeLabel(small),true);
    }
    public static String inputSizeLabel(boolean small){return "Size: "+(small?"Small":"Full");}
    public static DialogControl diagonalProfile(ProgrammableDialogLayout p,boolean shallow){
        return new DialogControl(DIAGONAL_PROFILE,BUTTON,p.controlsX,p.top+172,ProgrammableDialogLayout.CONTROLS_WIDTH,20,
                diagonalProfileLabel(shallow),true);
    }
    public static String diagonalProfileLabel(boolean shallow){return "Profile: "+(shallow?"Shallow":"Full");}
    private ScreenEditorDialog(){}
}
