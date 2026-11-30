package com.vandorlabs.ui;

/** Material picker for the armor piece held by the player. */
public final class ArmorDialog {
    public static final DialogStyle.Shell SHELL=new DialogStyle.Shell(0xff18242f,0,0,12,12,24);
    public final int width,height,left,top,rows;
    public final DialogControl picker,done,preview,caption;
    public ArmorDialog(int screenWidth,int screenHeight) {
        width=Math.min(284,screenWidth-16);
        height=Math.min(268,screenHeight-16);
        left=(screenWidth-width)/2;top=(screenHeight-height)/2;
        rows=Math.max(2,(height-82)/ProgrammableDialogLayout.ROW_HEIGHT);
        picker=new DialogControl(1,DialogControl.Kind.PICKER,left+12,top+38,width-34,
                rows*ProgrammableDialogLayout.ROW_HEIGHT,"",true);
        done=new DialogControl(0,DialogControl.Kind.BUTTON,left+(width-100)/2,top+height-30,100,20,"Done",true);
        preview=new DialogControl(2,DialogControl.Kind.SLOT,left+width-22,top+10,16,16,"",true);
        caption=new DialogControl(3,DialogControl.Kind.LABEL,left+12,top+26,width-24,9,"Armor texture",true);
    }
}
