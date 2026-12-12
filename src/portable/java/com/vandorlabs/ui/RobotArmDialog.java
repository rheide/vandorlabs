package com.vandorlabs.ui;

import com.vandorlabs.display.RobotArmPose;
import static com.vandorlabs.ui.DialogControl.Kind.*;

public final class RobotArmDialog {
    public static final int JOINTS=1,LENGTH=2,STYLE=3,DONE=4,FIRST_ANGLE=10,FIRST_TYPE=30;
    public static final int PAYLOAD_YAW=6,PAYLOAD_PITCH=7,PAYLOAD_ROLL=8,AXES=9;
    private static final String[] NAMES={"Base swivel","Shoulder","Elbow 1","Elbow 2","Elbow 3","Elbow 4","Payload yaw","Payload pitch","Payload roll"};
    public static boolean validAxis(int axis,int elbows){return axis>=0&&(axis<elbows+2||axis>=PAYLOAD_YAW&&axis<AXES);}
    public static String angle(int axis,int degrees){return NAMES[axis]+": "+degrees+"\u00b0";}
    public static DialogPage page(ProgrammableDialogLayout layout,int joints,int length,int style,int[] kinds){
        DialogPage.Builder page=new DialogPage.Builder();
        int x=layout.left+10,w=(layout.width-26)/2,right=x+w+6,y=layout.top+52;
        int row=Math.min(23,(layout.doneY-y)/8),h=Math.min(20,row-1);
        page.add(JOINTS,BUTTON,right,y,w,h,joints(joints),true);
        page.add(LENGTH,SLIDER,right,y+row,w,h,length(length),true);
        page.add(STYLE,BUTTON,x,y+row*6,w,h,style(style),true);
        for(int i=0;i<2;i++)page.add(FIRST_ANGLE+i,SLIDER,x,y+i*row,w,h,angle(i,0),true);
        for(int i=0;i<joints;i++){
            int at=y+(i+2)*row,kind=kinds[i],button=Math.min(124,(layout.width-26)/3);
            int start=x+button+5,space=layout.width-25-button;
            String name=kind==1?"Actuator":kind==2?"Ball joint":"Circular";
            page.add(FIRST_TYPE+i,BUTTON,x,at,button,h,(i+1)+". "+name,true);
            if(kind!=1)page.add(FIRST_ANGLE+2+i,SLIDER,start,at,kind==2?(space-4)/2:space,h,"Bend",true);
            if(kind!=0){
                int offset=kind==2?(space-4)/2+4:0;
                page.add(FIRST_ANGLE+AXES+i,SLIDER,start+offset,at,space-offset,h,kind==1?"Stroke":"Swing",true);
            }
        }
        for(int i=0;i<3;i++)page.add(FIRST_ANGLE+PAYLOAD_YAW+i,SLIDER,i==1?x:right,y+(i==0?6:7)*row,w,h,angle(i+PAYLOAD_YAW,0),true);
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
