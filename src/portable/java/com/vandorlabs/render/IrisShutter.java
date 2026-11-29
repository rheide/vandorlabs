package com.vandorlabs.render;

/** Dimensions of the five-leaf shutter in pixels of a two-block opening. */
public final class IrisShutter {
    public static final int SIZE = 32, BLADES = 5;
    public static final double PITCH = 2 * Math.PI / BLADES;
    public static final double PIN_X = 16 * Math.cos(Math.toRadians(42));
    public static final double PIN_Y = 16 * Math.sin(Math.toRadians(42));
    public static final double SWEEP = Math.toRadians(60);

    /** Closed blade surface. Adjacent copies share their curved meeting edge. */
    public static double angle(double across, double radiusFraction) {
        double underlap=Math.toRadians(10)*Math.sin(Math.PI*radiusFraction);
        double start=Math.toRadians(-95)-underlap,end=PITCH/2+underlap;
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
    private static final int[][] OCCUPIED=new int[STEPS+1][SIZE];
    static {
        // Sample the same curved plates on the Minecraft pixel grid once. Small
        // inspection ports do not make a player-sized passage through a blade.
        for(int step=0;step<=STEPS;step++){
            double angle=SWEEP*step/STEPS,c=Math.cos(angle),s=Math.sin(angle);
            for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++){
                boolean solid=framePixel(x,y);
                for(int blade=0;blade<BLADES&&!solid;blade++){
                    double a=-PITCH*blade,dx=x-15.5,dy=y-15.5;
                    double px=dx*Math.cos(a)-dy*Math.sin(a)-PIN_X;
                    double py=dx*Math.sin(a)+dy*Math.cos(a)-PIN_Y;
                    // Undo the bearing rotation to test this point on the closed plate.
                    double bx=PIN_X+c*px+s*py,by=PIN_Y-s*px+c*py;
                    double radius=Math.hypot(bx,by)/18;
                    double direction=Math.atan2(by,bx)-angle(.5,radius);
                    solid=radius<=1 && Math.cos(direction)>=Math.cos(angle(1,radius)-angle(.5,radius))-1e-8;
                }
                if(solid)OCCUPIED[step][y]|=1<<x;
            }
        }
    }

    public static boolean occupied(int step,int x,int y){return (OCCUPIED[step][y]&(1<<x))!=0;}

    /** Keep the bore round. Only the outside edge of the stationary casing extends on long mounts. */
    public static double coordinate(int edge,double span,double diameter){
        if(edge==0)return 0;
        if(edge==SIZE)return span;
        return (span-diameter)/2+edge*diameter/SIZE;
    }
    private IrisShutter() {}
}
