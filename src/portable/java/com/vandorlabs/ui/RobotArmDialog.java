package com.vandorlabs.ui;

import com.vandorlabs.display.RobotArmPose;
import static com.vandorlabs.ui.DialogControl.Kind.*;

public final class RobotArmDialog {
    public static final int JOINTS=1,LENGTH=2,STYLE=3,DONE=4;
    public static DialogPage page(ProgrammableDialogLayout layout,int joints,int length,int style){
        DialogPage.Builder page=new DialogPage.Builder();
        int x=layout.left+12,w=layout.width-24,y=layout.top;
        page.add(JOINTS,BUTTON,x,y+33,w,20,joints(joints),true);
        page.add(LENGTH,SLIDER,x,y+58,w,20,length(length),true);
        page.add(STYLE,BUTTON,x,y+83,w,20,style(style),true);
        page.add(DONE,BUTTON,x,layout.doneY,w,20,"Done",true);
        return page.build();
    }
    public static String joints(int count){return "Articulation points: "+count;}
    public static String style(int style){return "Appearance: "+(style==RobotArmPose.PRISM?"Prism":"Foundry");}
    public static String length(int quarters){
        String[] fractions={"",".25",".5",".75"};
        return "Arm length: "+(quarters/4)+fractions[quarters%4]+(quarters==4?" block":" blocks");
    }
    private RobotArmDialog(){}
}
