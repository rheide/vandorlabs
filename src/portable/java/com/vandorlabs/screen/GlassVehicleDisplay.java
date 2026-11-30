package com.vandorlabs.screen;

/**
 * The Vehicle Status choice shown on a Programmable Glass or Programmable Diagonal Glass pane. Zero means the
 * pane shows only its glass; any other value is a {@link VehicleInstrument} choice.
 */
public final class GlassVehicleDisplay {
    public static final String TAG="GlassVehicleDisplay";
    public static final int NONE=0;
    /** Panels are drawn as a square 128-pixel Vehicle Status screen on each face of the pane. */
    public static final int HEIGHT=128;

    /** Distance of a panel in front of the pane surface, in 1/16 block. */
    public static final double LIFT=.06;

    private GlassVehicleDisplay(){}

    /**
     * Panel faces in the pane's local 1/16-block frame as {x0,x1,bottomY,bottomZ,topY,topZ}; the panel's left
     * edge is at x1, as on every programmable screen. The second face is in the frame turned half a turn about
     * the block's vertical centre line, so each face reads correctly from its own side.
     */
    public static double[][] flatFaces(boolean framed){
        double inset=framed?1:0,near=7-LIFT;
        double[] face={inset,16-inset,inset,near,16-inset,near};
        return new double[][]{face,face};
    }
    /** The 4-pixel diagonal pane's middle runs from z=low at y=0 to z=high at y=16. */
    public static double[][] diagonalFaces(boolean inverted,double span,boolean framed){
        double low=inverted?span:0,high=inverted?0:span,inset=framed?1:0;
        return new double[][]{{inset,16-inset,0,low-2-LIFT,16,high-2-LIFT},{inset,16-inset,0,14-low-LIFT,16,14-high-LIFT}};
    }
    /** Wide / Half Height glass swaps the original slope's depth and height. Its thickness is vertical. */
    public static double[][] wideHalfFaces(boolean inverted, boolean framed){
        double inset=framed?1:0, lift=2+LIFT;
        double low=inverted?8:0, high=low+8;
        double nearOffset=inverted?-lift:lift;
        double bottomZ=inverted?16:0, topZ=16-bottomZ;
        return new double[][]{
            {inset,16-inset,low+nearOffset,bottomZ,high+nearOffset,topZ},
            {inset,16-inset,low-nearOffset,16-bottomZ,high-nearOffset,16-topZ}
        };
    }
    /**
     * Panel pixel {x,y} (0 to 128) where a ray in the face's frame meets it, or null. {@code from} and {@code to}
     * are ray endpoints in 1/16 block.
     */
    public static double[] hit(double[] face,double[] from,double[] to){
        double[] topRight={face[1],face[4],face[5]},topLeft={face[0],face[4],face[5]},bottomRight={face[1],face[2],face[3]};
        double[] across=sub(topLeft,topRight),down=sub(bottomRight,topRight),normal=cross(across,down),ray=sub(to,from);
        double facing=dot(normal,ray);
        if(facing<=0)return null; // across x down points into the pane: only the face turned toward the viewer.
        double t=dot(normal,sub(topRight,from))/facing;
        if(t<0||t>1)return null;
        double[] point={from[0]+ray[0]*t,from[1]+ray[1]*t,from[2]+ray[2]*t},relative=sub(point,topRight);
        double u=dot(relative,across)/dot(across,across),v=dot(relative,down)/dot(down,down);
        return u<0||u>1||v<0||v>1?null:new double[]{u*128,v*HEIGHT,t};
    }
    /** The same point in the frame turned half a turn about the block's vertical centre line. */
    public static double[] turned(double[] point){return new double[]{16-point[0],point[1],16-point[2]};}
    private static double[] sub(double[] a,double[] b){return new double[]{a[0]-b[0],a[1]-b[1],a[2]-b[2]};}
    private static double dot(double[] a,double[] b){return a[0]*b[0]+a[1]*b[1]+a[2]*b[2];}
    private static double[] cross(double[] a,double[] b){return new double[]{a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]};}

    public static int clamp(int choice){return VehicleInstrument.includes(choice)?choice:NONE;}
    public static boolean shown(int choice){return choice!=NONE&&VehicleInstrument.includes(choice);}
}
