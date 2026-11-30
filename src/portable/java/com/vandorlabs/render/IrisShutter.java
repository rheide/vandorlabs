package com.vandorlabs.render;

/** Dimensions of the five-leaf shutter in pixels of a two-block opening. */
public final class IrisShutter {
    public static final int SIZE = 32, BLADES = 5;
    /** Sweep the closed plate between its two curved edges. */
    public static double angle(double across,double radiusFraction,int blades){
        double underlap=Math.toRadians(10)*Math.sin(Math.PI*radiusFraction);
        double pitch=2*Math.PI/blades;
        double start=Math.toRadians(-95)-underlap,end=pitch/2+underlap;
        // The widened heel surrounds the bearing at the outer end of the plate.
        double heel=Math.max(0,Math.min(1,(radiusFraction-.76)/.12));
        end+=Math.toRadians(8)*heel;
        return start+(end-start)*across-Math.toRadians(30)*(1-radiusFraction);
    }

    public static boolean framePixel(int x, int y) {
        double dx = x + .5 - SIZE / 2, dy = y + .5 - SIZE / 2;
        return dx * dx + dy * dy >= 15.35 * 15.35;
    }

    public static final int STEPS=16;
    public static double sweep(boolean full){return full?Math.PI:Math.PI/2;}
    public static double pinAngle(int blades){return Math.PI/blades+Math.toRadians(6);}
    public static double radius(double angle,boolean full){
        double square=16/Math.max(Math.abs(Math.cos(angle)),Math.abs(Math.sin(angle)));
        return full?square:16;
    }
    public static double pinRadius(double yaw,int blades,boolean full){
        // In Full mode a half-turn around a point on the square edge carries the whole plate
        // to the outside of that edge, with its heel still at the original bearing.
        return full?radius(yaw+pinAngle(blades),true):16;
    }
    private static final int[][][][] MASKS=new int[2][5][][];
    private static int[][] mask(boolean full,int blades){
        int[][][] variants=MASKS[full?1:0];
        synchronized(variants){
            if(variants[blades-4]!=null)return variants[blades-4];
            int[][] rows=new int[STEPS+1][SIZE];
            for(int step=0;step<=STEPS;step++){
                double progress=step/(double)STEPS,turn=sweep(full)*progress,c=Math.cos(turn),s=Math.sin(turn);
                for(int blade=0;blade<blades;blade++){
                    double yaw=2*Math.PI*blade/blades,ca=Math.cos(yaw),sa=Math.sin(yaw);
                    double pin=pinAngle(blades),rPin=pinRadius(yaw,blades,full);
                    double pinX=rPin*Math.cos(pin),pinY=rPin*Math.sin(pin);
                    for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++){
                        double dx=x-15.5,dy=y-15.5;
                        double px=ca*dx+sa*dy-pinX,py=-sa*dx+ca*dy-pinY;
                        double bx=pinX+c*px+s*py,by=pinY-s*px+c*py;
                        double bearing=Math.atan2(by,bx);
                        double r=Math.hypot(bx,by)/radius(bearing+yaw,full);
                        double middle=angle(.5,r,blades);
                        if((!full&&framePixel(x,y))||(r<=1&&Math.cos(bearing-middle)>=Math.cos(angle(1,r,blades)-middle)-1e-8))
                            rows[step][y]|=1<<x;
                    }
                }
            }
            return variants[blades-4]=rows;
        }
    }
    public static int[] rows(boolean full,int blades,int step){return mask(full,blades)[step];}

    /** Keep the bore round. Only the outside edge of the stationary casing extends on long mounts. */
    public static double coordinate(int edge,double span,double diameter){
        if(edge==0)return 0;
        if(edge==SIZE)return span;
        return (span-diameter)/2+edge*diameter/SIZE;
    }
    private IrisShutter() {}
}
