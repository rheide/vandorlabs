package com.vandorlabs.ui;

import com.vandorlabs.display.RobotArmPose;
import static com.vandorlabs.ui.DialogControl.Kind.*;

public final class RobotArmDialog {
    public static final int JOINTS=1,LENGTH=2,STYLE=3,DONE=4,FIRST_ANGLE=10;
    public static final int PAYLOAD_YAW=6,PAYLOAD_PITCH=7,PAYLOAD_ROLL=8,AXES=9;
    private static final String[] NAMES={"Base swivel","Shoulder","Elbow 1","Elbow 2","Elbow 3","Elbow 4","Payload yaw","Payload pitch","Payload roll"};
    public static boolean validAxis(int axis,int elbows){return axis>=0&&(axis<elbows+2||axis>=PAYLOAD_YAW&&axis<AXES);}
    public static String angle(int axis,int degrees){return NAMES[axis]+": "+degrees+"\u00b0";}
    public static DialogPage page(ProgrammableDialogLayout layout,int joints,int length,int style){
        DialogPage.Builder page=new DialogPage.Builder();
        int x=layout.left+10,w=(layout.width-26)/2,right=x+w+6,y=layout.top+32;
        int row=Math.min(23,(layout.doneY-y-2)/6),height=Math.min(20,row-1);
        page.add(JOINTS,BUTTON,right,y,w,height,joints(joints),true);
        page.add(LENGTH,SLIDER,right,y+row,w,height,length(length),true);
        page.add(STYLE,BUTTON,right,y+row*2,w,height,style(style),true);
        for(int i=0;i<AXES;i++){
            boolean payload=i>=PAYLOAD_YAW;
            int at=payload?i-PAYLOAD_YAW+3:i;
            page.add(FIRST_ANGLE+i,SLIDER,payload?right:x,y+at*row,w,height,angle(i,0),true);
        }
        page.add(DONE,BUTTON,x,layout.doneY,layout.width-20,20,"Done",true);
        return page.build();
    }
    public static String joints(int count){return "Articulation points: "+count;}
    public static String style(int style){return "Appearance: "+(style==RobotArmPose.CYBER?"Cyber":style==RobotArmPose.PRISM?"Prism":"Foundry");}
    public static String length(int quarters){
        String[] fractions={"",".25",".5",".75"};
        return "Arm length: "+(quarters/4)+fractions[quarters%4]+(quarters==4?" block":" blocks");
    }
    private RobotArmDialog(){}
}
