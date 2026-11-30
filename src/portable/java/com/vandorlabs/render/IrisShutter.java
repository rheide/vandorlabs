package com.vandorlabs.render;

/** Dimensions of the four- to eight-leaf shutter in pixels of a two-block opening. */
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

    public static final double FRAME_FLAT=14.5;
    private static final double FRAME_DIAGONAL=FRAME_FLAT*Math.sqrt(2);
    public static double apertureRadius(double dx,double dy){
        return Math.min(FRAME_FLAT/Math.max(Math.abs(dx),Math.abs(dy)),FRAME_DIAGONAL/(Math.abs(dx)+Math.abs(dy)));
    }
    public static boolean framePixel(int x,int y){
        double dx=Math.abs(x+.5-SIZE/2),dy=Math.abs(y+.5-SIZE/2);
        return Math.max(dx,dy)>=FRAME_FLAT||dx+dy>=FRAME_DIAGONAL;
    }
    private static final int[] FRAME_ROWS=new int[SIZE];
    static{
        for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++)if(framePixel(x,y))FRAME_ROWS[y]|=1<<x;
    }
    public static int frameRow(int y){return FRAME_ROWS[y];}

    public static final int STEPS=16;
    public static double sweep(boolean full){return full?Math.PI:Math.PI/2;}
    public static double pinAngle(int blades){return Math.PI/blades+Math.toRadians(6);}
    /** Physical diameter in opening units. A small allowance covers the chords of the mesh. */
    public static double diameter(boolean full,double width,double height){
        return full?Math.hypot(width,height)*1.005:Math.min(width,height);
    }
    public static double leafX(int col,int row,int blades){
        return 2*row*Math.cos(angle(col/16D,row/8D,blades));
    }
    public static double leafY(int col,int row,int blades){
        return 2*row*Math.sin(angle(col/16D,row/8D,blades));
    }

    private static final java.util.Map<Long,int[][]> MASKS=new java.util.LinkedHashMap<Long,int[][]>(32,.75f,true){
        private static final long serialVersionUID=1L;
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Long,int[][]> oldest){return size()>64;}
    };
    public static synchronized int[] rows(boolean full,int blades,int step,int width,int height){
        int gcd=gcd(width,height);
        width=full?width/gcd:1;
        height=full?height/gcd:1;
        long key=((long)width<<36)|((long)height<<4)|(blades-4)<<1|(full?1:0);
        int[][] phases=MASKS.get(key);
        if(phases==null){
            phases=new int[STEPS+1][];
            MASKS.put(key,phases);
        }
        if(phases[step]==null)phases[step]=mask(full,blades,step,width,height);
        return phases[step];
    }

    private static int[] mask(boolean full,int blades,int step,int width,int height){
        int[] rows=new int[SIZE];
        if(step==0){java.util.Arrays.fill(rows,-1);return rows;}
        if(!full)System.arraycopy(FRAME_ROWS,0,rows,0,SIZE);
        double scale=diameter(full,width,height);
        double turn=sweep(full)*step/STEPS,c=Math.cos(turn),s=Math.sin(turn);
        double pin=pinAngle(blades),pinX=16*Math.cos(pin),pinY=16*Math.sin(pin);
        for(int blade=0;blade<blades;blade++){
            double yaw=2*Math.PI*blade/blades,ca=Math.cos(yaw),sa=Math.sin(yaw);
            for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++){
                if((rows[y]&(1<<x))!=0)continue;
                double dx=(x-15.5)*width/scale,dy=(y-15.5)*height/scale;
                double px=ca*dx+sa*dy-pinX,py=-sa*dx+ca*dy-pinY;
                double bx=pinX+c*px+s*py,by=pinY-s*px+c*py;
                double squared=bx*bx+by*by;
                if(squared>256)continue;
                double r=Math.sqrt(squared)/16,middle=angle(.5,r,blades);
                if(Math.cos(Math.atan2(by,bx)-middle)>=Math.cos(angle(1,r,blades)-middle)-1e-8)
                    rows[y]|=1<<x;
            }
        }
        return rows;
    }
    private static int gcd(int a,int b){
        while(b!=0){int remainder=a%b;a=b;b=remainder;}
        return a;
    }

    /** Keep the bore round. Only the outside edge of the stationary casing extends on long mounts. */
    public static double coordinate(int edge,double span,double diameter){
        if(edge==0)return 0;
        if(edge==SIZE)return span;
        return (span-diameter)/2+edge*diameter/SIZE;
    }
    /** Extend straight rails along the long dimension while preserving the bevel angle. */
    public static double frameCoordinate(int edge,double span,double diameter){
        double local=edge*diameter/SIZE;
        return edge<SIZE/2?local:edge>SIZE/2?local+span-diameter:span/2;
    }
    private IrisShutter() {}
}
