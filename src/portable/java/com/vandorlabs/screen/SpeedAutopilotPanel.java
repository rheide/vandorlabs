package com.vandorlabs.screen;

/** Shared pixel bounds and labels for both independent flight controls. */
public final class SpeedAutopilotPanel {
    public static final int TOGGLE=7, DECREASE=8, CAPTURE=9, INCREASE=10;
    public static final int HEADING_TOGGLE=11, HEADING_DECREASE=12, HEADING_CAPTURE=13, HEADING_INCREASE=14;
    private static final int[] LEFT={4,32,57,105}, RIGHT={29,54,102,125};
    public static boolean control(int action){return action>=TOGGLE && action<=HEADING_INCREASE;}
    public static boolean heading(int action){return action>=HEADING_TOGGLE && action<=HEADING_INCREASE;}
    public static int left(int action){return LEFT[(action-TOGGLE)%4];}
    public static int right(int action){return RIGHT[(action-TOGGLE)%4];}
    public static int row(boolean heading,int height){return heading?height/2:0;}
    public static int top(int action,int height){return row(heading(action),height)+height/4-2;}
    public static int bottom(int action,int height){return row(heading(action),height)+height/2-2;}
    public static int action(int height,double x,double y){
        for(int i=TOGGLE;i<=HEADING_INCREASE;i++)
            if(x>=left(i)&&x<right(i)&&y>=top(i,height)&&y<bottom(i,height))return i;
        return -1;
    }
    public static String label(int action,boolean on){
        switch(action){
            case TOGGLE: case HEADING_TOGGLE:return on?"ON":"OFF";
            case CAPTURE:return "Lock IAS";
            case HEADING_CAPTURE:return "Lock HDG";
            case INCREASE:return "+10";
            case HEADING_INCREASE:return "+5°";
            case HEADING_DECREASE:return "-5°";
            default:return "-10";
        }
    }
    public static String target(boolean heading,int setting){
        String number=setting==0?"---":heading?Integer.toString(Math.abs(setting)-1)
                :Math.abs(setting)/10+"."+Math.abs(setting)%10;
        return heading?"HDG  "+number+"°":"IAS  "+number+" kb/h";
    }
    private SpeedAutopilotPanel(){}
}
