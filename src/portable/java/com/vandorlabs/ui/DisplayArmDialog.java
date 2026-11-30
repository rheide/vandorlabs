package com.vandorlabs.ui;

import com.vandorlabs.display.AlignifierMotion;
import com.vandorlabs.display.DisplayArmSettings;
import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Pose page of the programmable screen editor, in logical GUI pixels. */
public final class DisplayArmDialog {
    public static final int SIZE=710, INPUT=711, FACING=712, RESET=713, SLIDER=720, VALUE=730;
    public static final int POSITION=740, ROTATION=741, HINT=742, MOUNT=743;
    private static final String[] AXES={"Right","Height","Forward","Yaw","Tilt","Roll"};

    public static int limit(int axis) {
        return axis<3 ? AlignifierMotion.MAX_OFFSET : axis==4 ? 90 : 180;
    }
    public static String label(int axis,int value) {
        return AXES[axis]+": "+value+(axis<3?" px":"°");
    }
    public static String mountLabel(String face) {
        return "Mount: "+("up".equals(face)?"top of support":"down".equals(face)?"underside of support":face+" side of support");
    }
    public static String ranges() {
        return "Ranges: ±"+AlignifierMotion.MAX_OFFSET+" px; tilt ±90°; yaw/roll ±180°";
    }
    public static DialogPage page(ProgrammableDialogLayout p,DisplayArmSettings pose,String facing,String mount) {
        DialogPage.Builder page=new DialogPage.Builder();
        int left=p.left+12, top=p.top+54, choice=(p.width-28)/3;
        page.add(SIZE,BUTTON,left,top,choice-2,20,pose.half?"Half height":"Full height",true);
        page.add(INPUT,BUTTON,left+choice,top,choice-2,20,"Input: "+(pose.input?"On":"Off"),true);
        page.add(FACING,BUTTON,left+2*choice,top,p.width-24-2*choice,20,
                "Faces: "+Character.toUpperCase(facing.charAt(0))+facing.substring(1),true);
        int column=(p.width-32)/2, controlsTop=p.top+93;
        int gap=Math.max(20,Math.min(25,(p.doneY-controlsTop-14)/3));
        int[] values={pose.right,pose.height,pose.forward,pose.yaw,pose.pitch,pose.roll};
        for(int axis=0;axis<values.length;axis++) {
            int x=left+axis/3*(column+8), y=controlsTop+axis%3*gap;
            page.add(SLIDER+axis,DialogControl.Kind.SLIDER,x,y,column-38,20,label(axis,values[axis]),true);
            page.add(VALUE+axis,FIELD,x+column-34,y+1,34,18,Integer.toString(values[axis]),true);
        }
        page.add(POSITION,LABEL,left,p.top+81,column,9,"Position (pixels)",true);
        page.add(ROTATION,LABEL,left+column+8,p.top+81,column,9,"Rotation (degrees)",true);
        int hintY=controlsTop+gap*2+28;
        if(hintY+20<p.doneY) {
            page.add(HINT,LABEL,left,hintY,p.width-24,9,"Offsets follow facing; right is viewer's right.",true);
            page.add(MOUNT,LABEL,left,hintY+11,p.width-24,9,mountLabel(mount),true);
        }
        page.add(RESET,BUTTON,left,p.doneY,Math.max(60,p.controlsX-left-8),20,"Reset pose",true);
        return page.build();
    }
    private DisplayArmDialog(){}
}
