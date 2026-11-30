package com.vandorlabs.render;

import java.util.ArrayList;
import java.util.List;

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
    /** Mount at the end of the existing widened heel, so it clears the rim on a short stroke. */
    public static double pinAngle(int blades){return angle(1,1,blades);}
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

    public static int perimeterCol(int i){return Math.max(0,Math.min(16,i-8));}
    public static int perimeterRow(int i){return Math.min(8,Math.min(i,32-i));}

    /** Cached travel and collision for one aperture shape, shared by rendering and gameplay. */
    public static final class Travel {
        private final double closed;
        private final double[] open;
        private final int[][] phases=new int[STEPS+1][];
        private Travel(boolean full,int blades,int width,int height){
            // Full leaves already reach the rectangular corners at zero. Keep their
            // closing overlap within the existing outer chord allowance.
            closed=Math.toRadians(full?-.06:-.5);
            open=new double[blades];
            double scale=diameter(full,width,height);
            double halfX=full?16*width/scale:FRAME_FLAT,halfY=full?16*height/scale:FRAME_FLAT;
            double pin=pinAngle(blades),px=16*Math.cos(pin),py=16*Math.sin(pin);
            double[] xs=new double[32],ys=new double[32];
            for(int i=0;i<32;i++){
                int col=perimeterCol(i),row=perimeterRow(i);
                xs[i]=leafX(col,row,blades)-px;ys[i]=leafY(col,row,blades)-py;
            }
            for(int blade=0;blade<blades;blade++){
                double yaw=2*Math.PI*blade/blades,c=Math.cos(yaw),s=Math.sin(yaw);
                double pinX=c*px-s*py,pinY=s*px+c*py;
                // Find the first clear pose, including clearance for the curved heel.
                int degrees=2;
                while(degrees<180&&intersects(xs,ys,pinX,pinY,yaw+Math.toRadians(degrees),halfX,halfY,full))degrees+=2;
                open[blade]=Math.toRadians(Math.min(180,degrees+.5));
            }
        }
        public double angle(int blade,double progress){return closed+(open[blade]-closed)*progress;}
    }

    private static boolean intersects(double[] xs,double[] ys,double px,double py,double angle,
                                      double halfX,double halfY,boolean full){
        double c=Math.cos(angle),s=Math.sin(angle);
        double x0=px+c*xs[31]-s*ys[31],y0=py+s*xs[31]+c*ys[31];
        for(int i=0;i<xs.length;i++){
            double x=px+c*xs[i]-s*ys[i],y=py+s*xs[i]+c*ys[i];
            if(crossesAperture(x0,y0,x,y,halfX,halfY,full))return true;
            x0=x;y0=y;
        }
        return false;
    }

    // Separating axes for a line segment and the rectangular or chamfered aperture.
    private static boolean crossesAperture(double x0,double y0,double x,double y,double hx,double hy,boolean full){
        if(outside(x0,x,hx)||outside(y0,y,hy))return false;
        double dx=x-x0,dy=y-y0,ax=Math.abs(dy),ay=Math.abs(dx);
        double support=hx*ax+hy*ay;
        if(!full){
            if(outside(x0+y0,x+y,FRAME_DIAGONAL)||outside(x0-y0,x-y,FRAME_DIAGONAL))return false;
            support=FRAME_FLAT*Math.max(ax,ay)+(FRAME_DIAGONAL-FRAME_FLAT)*Math.min(ax,ay);
        }
        return Math.abs(dx*y0-dy*x0)<=support;
    }
    private static boolean outside(double a,double b,double limit){return a>limit&&b>limit||a< -limit&&b< -limit;}

    private static final java.util.Map<Long,Travel> TRAVELS=new java.util.LinkedHashMap<Long,Travel>(32,.75f,true){
        private static final long serialVersionUID=1L;
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Long,Travel> oldest){return size()>64;}
    };
    public static synchronized Travel travel(boolean full,int blades,int width,int height){
        int gcd=gcd(width,height);
        width=full?width/gcd:1;
        height=full?height/gcd:1;
        long key=((long)width<<36)|((long)height<<4)|(blades-4)<<1|(full?1:0);
        Travel travel=TRAVELS.get(key);
        if(travel==null){travel=new Travel(full,blades,width,height);TRAVELS.put(key,travel);}
        return travel;
    }
    public static synchronized int[] rows(boolean full,int blades,int step,int width,int height){
        Travel travel=travel(full,blades,width,height);
        if(!full){width=1;height=1;}
        if(travel.phases[step]==null)travel.phases[step]=mask(travel,full,blades,step,width,height);
        return travel.phases[step];
    }

    /** Forge's aperture strips, in leaf-local coordinates before a Large Door's group projection. */
    public static List<LargeDoorGeometry.Box> collision(boolean full,boolean frame,int blades,int step,
            int width,int height,int column,int row,int columns,int rows,double depth,int facing){
        List<LargeDoorGeometry.Box> boxes=new ArrayList<>();
        int w=width*columns,h=height*rows,d=Math.min(w,h);
        int[] occupied=frame?null:rows(full,blades,step,w,h);
        for(int y=0;y<SIZE;y++){
            int strip=frame?frameRow(y):occupied[y];
            if(strip==0)continue;
            double y0=stripEdge(y,h,d,full,frame)/rows-row;
            double y1=stripEdge(y+1,h,d,full,frame)/rows-row;
            for(int x=0;x<SIZE;){
                int start=x++;
                if((strip&(1<<start))==0)continue;
                while(x<SIZE&&(strip&(1<<x))!=0)x++;
                double x0=stripEdge(start,w,d,full,frame)/columns-column;
                double x1=stripEdge(x,w,d,full,frame)/columns-column;
                if(width<3){x0=Math.max(0,x0);y0=Math.max(0,y0);x1=Math.min(1,x1);y1=Math.min(1,y1);}
                if(x0<x1&&y0<y1)LargeDoorGeometry.irisStrip(boxes,x0,y0,x1,y1,depth,facing);
            }
        }
        return boxes;
    }

    private static double stripEdge(int edge,int span,int diameter,boolean full,boolean frame){
        return frame?frameCoordinate(edge,span,diameter):coordinate(edge,span,full?span:diameter);
    }

    /** Test a point on the plane of the moving plates, including their visible overhang. */
    public static boolean containsBlade(boolean full,int blades,int step,int width,int height,double x,double y){
        double scale=SIZE/diameter(full,width,height);
        x=(x-width*.5)*scale;
        y=(y-height*.5)*scale;
        // A leaf and its pin each fit within radius 16; a rotated point cannot extend beyond 48.
        if(x*x+y*y>48*48)return false;
        Travel travel=travel(full,blades,width,height);
        double pin=pinAngle(blades),pinX=16*Math.cos(pin),pinY=16*Math.sin(pin);
        for(int blade=0;blade<blades;blade++){
            double yaw=2*Math.PI*blade/blades,ca=Math.cos(yaw),sa=Math.sin(yaw);
            double turn=travel.angle(blade,(double)step/STEPS),c=Math.cos(turn),s=Math.sin(turn);
            double px=ca*x+sa*y-pinX,py=-sa*x+ca*y-pinY;
            if(insideBlade(pinX+c*px+s*py,pinY-s*px+c*py,blades))return true;
        }
        return false;
    }

    private static int[] mask(Travel travel,boolean full,int blades,int step,int width,int height){
        int[] rows=new int[SIZE];
        if(step==0){java.util.Arrays.fill(rows,-1);return rows;}
        if(!full)System.arraycopy(FRAME_ROWS,0,rows,0,SIZE);
        double scale=diameter(full,width,height);
        double pin=pinAngle(blades),pinX=16*Math.cos(pin),pinY=16*Math.sin(pin);
        for(int blade=0;blade<blades;blade++){
            double turn=travel.angle(blade,(double)step/STEPS),c=Math.cos(turn),s=Math.sin(turn);
            double yaw=2*Math.PI*blade/blades,ca=Math.cos(yaw),sa=Math.sin(yaw);
            for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++){
                if((rows[y]&(1<<x))!=0)continue;
                double dx=(x-15.5)*width/scale,dy=(y-15.5)*height/scale;
                double px=ca*dx+sa*dy-pinX,py=-sa*dx+ca*dy-pinY;
                double bx=pinX+c*px+s*py,by=pinY-s*px+c*py;
                if(insideBlade(bx,by,blades))rows[y]|=1<<x;
            }
        }
        return rows;
    }
    private static boolean insideBlade(double x,double y,int blades){
        double squared=x*x+y*y;
        if(squared>256)return false;
        double r=Math.sqrt(squared)/16,middle=angle(.5,r,blades);
        return Math.cos(Math.atan2(y,x)-middle)>=Math.cos(angle(1,r,blades)-middle)-1e-8;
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
