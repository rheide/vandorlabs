package com.vandorlabs.render;

/** North-local physical profile shared by diagonal screen collision and mesh picking. */
public final class DiagonalScreenProfile {
    private static int drop(boolean shallow){return shallow?ScreenSurface.DIAGONAL_DROP:0;}
    public static int firstSlice(boolean shallow){return shallow?drop(true)-1:0;}
    public static double height(int slice,boolean shallow){return Math.max(1,slice+1-drop(shallow))/16D;}

    public static boolean contains(double x,double y,double z,boolean inverted,boolean shallow){
        double height=z<1D/16?1D/16:z>=15D/16?1:z;
        double drop=drop(shallow)/16D;
        if(shallow)height=z<drop?1D/16:height-drop;
        return x>=0&&x<=1&&y>=0&&y<=1&&z>=firstSlice(shallow)/16D&&z<=1
                &&(inverted?y>=1-height:y<=height);
    }

    private DiagonalScreenProfile(){}
}
