package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Logical pages for the Vehicle Controller and the carried vehicle's controller readout. */
public final class VehicleControllerDialog {
    public static final DialogStyle.Shell SHELL=new DialogStyle.Shell(0xff101820,0xff1b2b34,26,14,10,26);
    public static final String TITLE="Vehicle Controller", NAME_LABEL="Vehicle name";
    public static final String CHIP_HELP="Attach a Data Chip Mount to write vehicle data.";
    public static final String SECURITY_HELP="Configure the accepted card on the attached Access Card Mount. Leave the accepted card inserted to allow Taxi / Hover conversion. Removing it blocks new conversions. Park remains available.";
    public static final int VEHICLE=0, REDSTONE=1, SECURITY=2, FLIGHT=3, TAB_FIRST=90;
    public static final int DONE=1, ACTIVATION=4, MODE_FIRST=10, NAME=30, WRITE=31, SECURITY_TOGGLE=32, SAFE_PARK=33, SCAN=34, CONVERT=35;
    public static final int TEXT_X=14, NAME_LABEL_Y=63, MODE_Y=130, COUNT_Y=144, WEIGHT_Y=157, STATUS_Y=174, FLIGHT_Y=63;
    public static final int CHIP_HELP_Y=100, SECURITY_LABEL_Y=62, SECURITY_HELP_Y=134;
    public static final int NAME_MAX_LENGTH=40, TYPING_DELAY=6;
    private static final String[] PAGE_LABELS={"Vehicle","Redstone","Security","Flight"};
    private static final String[] MODE_LABELS={"Block / Park","Taxi","Hover","Flight"};

    public static int width(int viewport) { return Math.min(380,viewport-16); }
    public static int height(int viewport) { return Math.min(260,viewport-16); }
    public static int contentWidth(int panelWidth) { return panelWidth-28; }
    public static int modeLabelY(int index) { return 136+index*22; }
    public static String modeLabel(int mode) { return MODE_LABELS[mode]; }
    public static String modeButtonLabel(int mode) { return mode==0?"Park":modeLabel(mode); }

    public static DialogControl tab(int left,int top,int width,int page,int index,int tabs,int selected) {
        int w=contentWidth(width), cell=(w-(tabs-1)*4)/tabs;
        int extent=index==tabs-1?w-index*(cell+4):cell;
        return control(TAB_FIRST+page,TAB,left,top,index*(cell+4),32,extent,20,PAGE_LABELS[page],selected!=page);
    }
    public static DialogControl name(int left,int top,int width,String value) {
        return control(NAME,FIELD,left,top,0,76,contentWidth(width)/2-4,18,value,true);
    }
    public static DialogControl write(int left,int top,int width,boolean enabled) {
        return control(WRITE,BUTTON,left,top,0,100,contentWidth(width)/2-4,20,"Write Vehicle Chip",enabled);
    }
    public static DialogControl security(int left,int top,int width,boolean locked,boolean enabled) {
        return control(SECURITY_TOGGLE,BUTTON,left,top,0,76,contentWidth(width),20,securityLabel(locked),enabled);
    }
    public static String securityLabel(boolean locked) { return "Security: "+(locked?"ON":"OFF"); }

    public static DialogControl receive(int left,int top,int width,String value) {
        return control(0,FIELD,left,top,0,72,contentWidth(width),18,value,true);
    }
    public static DialogControl activation(int left,int top,int width,int mode) {
        return control(ACTIVATION,BUTTON,left,top,0,94,contentWidth(width),20,RedstoneActivation.label(mode),true);
    }
    public static DialogControl modeChannels(int left,int top,int width,int mode,String value) {
        return control(MODE_FIRST+mode,FIELD,left,top,48,132+mode*22,contentWidth(width)-48,16,value,true);
    }
    public static DialogControl mode(int left,int top,int width,int height,int mode) {
        int cell=(contentWidth(width)-8)/3;
        return control(MODE_FIRST+mode,BUTTON,left,top,mode*(cell+4),height-58,cell,20,modeButtonLabel(mode),true);
    }
    public static DialogControl scan(int left,int top,int width,int height) {
        int cell=(contentWidth(width)-8)/3;
        return control(SCAN,BUTTON,left,top,0,height-58,cell,20,"Scan craft",true);
    }
    public static DialogControl convert(int left,int top,int width,int height,boolean installed) {
        int w=contentWidth(width), offset=installed?(w-8)/3+4:0;
        return control(CONVERT,BUTTON,left,top,offset,height-58,w-offset,20,
                installed?"Assemble in Taxi Mode":"Park as blocks",true);
    }
    public static DialogControl done(int left,int top,int width,int height,boolean hasSafePark) {
        int w=contentWidth(width);
        return control(DONE,BUTTON,left,top,0,height-28,hasSafePark?w/2-4:w,20,"Done",true);
    }
    public static DialogControl safePark(int left,int top,int width,int height,boolean emergency) {
        int half=contentWidth(width)/2;
        return control(SAFE_PARK,BUTTON,left,top,half+4,height-28,half-4,20,emergency?"Emergency Park":"Safe Park",true);
    }
    private static DialogControl control(int id,DialogControl.Kind kind,int left,int top,int x,int y,int width,int height,String label,boolean enabled) {
        return new DialogControl(id,kind,left+TEXT_X+x,top+y,width,height,label,enabled);
    }

    private VehicleControllerDialog() {}
}
