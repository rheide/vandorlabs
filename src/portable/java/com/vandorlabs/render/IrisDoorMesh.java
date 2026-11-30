package com.vandorlabs.render;

import java.util.ArrayList;
import java.util.List;

/** Solid iris plates and casting in shutter pixels, with depth in block units. */
public final class IrisDoorMesh {
    public enum Artwork {
        DOOR(""), WINDOWED("windowed"), HAZARD_SHUTTER("hazard_shutter"), PRESSURE_SEAL("pressure_seal"),
        SENSOR_INTERLOCK("sensor_interlock"), OBSERVATION_WINDOW("observation_window");

        private static final Artwork[] VALUES=values();
        private final String id;
        private final String[] textures=new String[5];
        Artwork(String name){
            this.id="iris_blade_"+name;
            if(!name.isEmpty())for(int i=0;i<textures.length;i++)
                textures[i]="blade_"+name+("windowed".equals(name)?"":"_"+(i+4));
        }
        public static Artwork fromChoice(String id){
            for(int i=1;i<VALUES.length;i++)if(VALUES[i].id.equals(id))return VALUES[i];
            return DOOR;
        }
        public String texture(int count){return textures[count-4];}
        private boolean template(){return this!=DOOR&&this!=WINDOWED;}
    }

    @FunctionalInterface
    public interface VertexSink {
        void vertex(double x,double y,double z,double u,double v,int shade,float nx,float ny,float nz);
    }

    private static final Face[] RAIL=housing(false), WALL=housing(true);
    // The four template skins differ only in their texture. Door finishes project UVs in closed space.
    private static final Face[][][] BLADES=buildBlades();

    private static Face[][][] buildBlades(){
        Face[][][] meshes=new Face[5][][];
        for(int count=4;count<=8;count++){
            Face[][] kinds=new Face[count+2][];
            for(int leaf=0;leaf<count;leaf++)kinds[leaf]=blade(count,leaf*2*Math.PI/count,Artwork.DOOR);
            kinds[count]=blade(count,0,Artwork.WINDOWED);
            kinds[count+1]=blade(count,0,Artwork.HAZARD_SHUTTER);
            meshes[count-4]=kinds;
        }
        return meshes;
    }

    private static final double COS=Math.cos(Math.toRadians(.65)),S=Math.sin(Math.toRadians(.65))/Math.sqrt(2);
    private double[][] from=new double[12][5],to=new double[12][5];
    private double width,height,diameter,xExtent,yExtent,left,right;
    private boolean paired,rightHand,full,extendRails;

    public void configure(double width,double height,boolean paired,boolean rightHand,boolean full){
        this.width=width;
        this.height=height;
        this.paired=paired;
        this.rightHand=rightHand;
        this.full=full;
        diameter=IrisShutter.diameter(full,width,height);
        xExtent=16*width/diameter;
        yExtent=16*height/diameter;
    }

    public double blockPerPixel(){return diameter/32;}

    /** The joined leaves share a seam, but the moving tips may travel past the casting. */
    private void clipAtSeam(double minimum,double maximum){
        left=paired&&rightHand?0:minimum;
        right=paired&&!rightHand?0:maximum;
    }

    public void frame(boolean wall,boolean extendRails,boolean materialOverride,VertexSink sink){
        this.extendRails=extendRails;
        clipAtSeam(extendRails?Double.NEGATIVE_INFINITY:-xExtent,extendRails?Double.POSITIVE_INFINITY:xExtent);
        mesh(wall?WALL:RAIL,1,0,0,0,materialOverride,sink);
    }

    public void blades(Artwork artwork,int count,double progress,VertexSink sink){
        clipAtSeam(Double.NEGATIVE_INFINITY,Double.POSITIVE_INFINITY);
        IrisShutter.Travel travel=IrisShutter.travel(full,count,(int)width,(int)height);
        double pin=IrisShutter.pinAngle(count),px=16*Math.cos(pin),py=16*Math.sin(pin);
        double fraction=Math.max(0,Math.min(1,progress));
        for(int leaf=0;leaf<count;leaf++){
            double open=travel.angle(leaf,fraction),c=Math.cos(open),s=Math.sin(open);
            double dx=px*(1-c)+py*s,dy=py*(1-c)-px*s;
            double yaw=leaf*2*Math.PI/count,ca=Math.cos(yaw),sa=Math.sin(yaw);
            int kind=artwork==Artwork.DOOR?leaf:artwork==Artwork.WINDOWED?count:count+1;
            mesh(BLADES[count-4][kind],ca*c-sa*s,sa*c+ca*s,ca*dx-sa*dy,sa*dx+ca*dy,false,sink);
        }
    }

    private double framePosition(double coordinate,double extent){
        if(Math.abs(coordinate)>15.99999)return Math.copySign(extent-.045,coordinate);
        if(extendRails&&coordinate!=0)return coordinate+Math.copySign(extent-16,coordinate);
        return coordinate;
    }

    /** Vertices retain blade-local UVs throughout the stroke. */
    private static double[] point(double x,double y,double z,double u,double v){return new double[]{x,y,z,u,v};}
    private static final class Face {
        final double[][] vertices;
        final double nx,ny,nz;
        Face(double[] a,double[] b,double[] c,double[] d){
            vertices=new double[][]{a,b,c,d};
            double ax=b[0]-a[0],ay=b[1]-a[1],az=b[2]-a[2];
            double bx=d[0]-a[0],by=d[1]-a[1],bz=d[2]-a[2];
            double x=ay*bz-az*by,y=az*bx-ax*bz,z=ax*by-ay*bx;
            double len=Math.sqrt(x*x+y*y+z*z);
            nx=len==0?0:x/len;ny=len==0?0:y/len;nz=len==0?1:z/len;
        }
    }
    private static double[] surface(int col,int row,double z,int count,double yaw,Artwork artwork){
        double x=IrisShutter.leafX(col,row,count),y=IrisShutter.leafY(col,row,count);
        // The 1024px leaf sheets use the same physical pivot and scale for every blade count.
        if(artwork.template())return point(x,y,z,(316.5+x*(100.0/3))/1024,(458.5-y*(100.0/3))/1024);
        if(artwork==Artwork.DOOR)return point(x,y,z,.5+(x*Math.cos(yaw)-y*Math.sin(yaw))/32,.5-(x*Math.sin(yaw)+y*Math.cos(yaw))/32);
        return point(x,y,z,col/16D,1-row/8D);
    }
    private static boolean metal(int col,int row){
        return col>=0&&col<16&&row>=0&&row<8&&!(((col>=2&&col<6)||(col>=10&&col<14))&&row>=3&&row<6);
    }
    private static Face[] blade(int count,double yaw,Artwork artwork){
        boolean window=artwork==Artwork.WINDOWED;
        List<Face> faces=new ArrayList<>();
        // On planar artwork UVs are affine in x/y. Only the perimeter needs subdivisions.
        // The interior fan point sees the entire curved outline at every supported blade count.
        if(!window){
            double[] top=surface(11,6,.009,count,yaw,artwork);
            double[] bottom=surface(11,6,-.009,count,yaw,artwork);
            double[] a=surface(0,0,.009,count,yaw,artwork);
            double[] b=surface(0,0,-.009,count,yaw,artwork);
            for(int i=1;i<=32;i++){
                int col=IrisShutter.perimeterCol(i),row=IrisShutter.perimeterRow(i);
                double[] nextA=surface(col,row,.009,count,yaw,artwork);
                double[] nextB=surface(col,row,-.009,count,yaw,artwork);
                faces.add(new Face(a,nextA,top,top));
                faces.add(new Face(nextB,b,bottom,bottom));
                faces.add(new Face(b,nextB,nextA,a));
                a=nextA;b=nextB;
            }
            return faces.toArray(new Face[0]);
        }
        for(int row=0;row<8;row++)for(int col=0;col<16;col++){
            if(!metal(col,row))continue;
            double[][] lo=new double[4][],hi=new double[4][];
            int[] cols={col,col,col+1,col+1},rows={row,row+1,row+1,row};
            for(int i=0;i<4;i++){lo[i]=surface(cols[i],rows[i],-.009,count,yaw,artwork);hi[i]=surface(cols[i],rows[i],.009,count,yaw,artwork);}
            faces.add(new Face(hi[0],hi[1],hi[2],hi[3]));
            faces.add(new Face(lo[3],lo[2],lo[1],lo[0]));
            boolean[] edge={!metal(col-1,row),!metal(col,row+1),!metal(col+1,row),!metal(col,row-1)};
            for(int i=0;i<4;i++)if(edge[i]){
                int j=(i+1)%4;
                faces.add(new Face(lo[i],lo[j],hi[j],hi[i]));
            }
        }
        return faces.toArray(new Face[0]);
    }
    private static double[] framePoint(int index,boolean outer,double z){
        double a=(index%64)*Math.PI/32,dx=Math.cos(a),dy=Math.sin(a);
        if(Math.abs(dx)<1e-12)dx=0;
        if(Math.abs(dy)<1e-12)dy=0;
        double perimeter=16/Math.max(Math.abs(dx),Math.abs(dy));
        double radius=outer?perimeter:IrisShutter.apertureRadius(dx,dy);
        double x=dx*radius,y=dy*radius;
        return point(x,y,z,.5+x/32,.5-y/32);
    }
    private static Face[] housing(boolean walls){
        List<Face> faces=new ArrayList<>();
        for(int i=0;i<64;i++){
            if(walls){
                for(boolean outer:new boolean[]{false,true})
                    faces.add(wall(i,outer));
            }else for(double z:new double[]{.337,.663}){
                double[] a=framePoint(i,false,z),b=framePoint(i,true,z),c=framePoint(i+1,true,z),d=framePoint(i+1,false,z);
                faces.add(z>.5?new Face(a,b,c,d):new Face(d,c,b,a));
            }
        }
        return faces.toArray(new Face[0]);
    }
    /** Wall UVs run along the rim and across its thickness. A frontal projection collapses the depth. */
    private static Face wall(int i,boolean outer){
        double[] a=framePoint(i,outer,.337),b=framePoint(i+1,outer,.337);
        double[] c=framePoint(i+1,outer,.663),d=framePoint(i,outer,.663);
        // Sample an opaque strip at the top of the casting (the centre of the original artwork is empty).
        double u0=(i%16)/16D,u1=(i%16+1)/16D;
        a[3]=d[3]=u0;b[3]=c[3]=u1;
        a[4]=b[4]=.009;c[4]=d[4]=.038;
        return new Face(a,b,c,d);
    }
    private void mesh(Face[] faces,double c,double s,double dx,double dy,boolean materialOverride,VertexSink sink){
        boolean blade=faces!=RAIL&&faces!=WALL;
        double zToPixels=blade?S/blockPerPixel():0,pixelsToZ=S*blockPerPixel();
        for(Face f:faces){
            for(int i=0;i<4;i++){
                double[] v=f.vertices[i],p=from[i];
                double x=v[0],y=v[1],z=v[2];
                if(blade){
                    double shift=(x+y)*((COS-1)/2)-z*zToPixels;
                    z=.5+z*COS+(x+y)*pixelsToZ;
                    x+=shift;y+=shift;
                }else{x=framePosition(x,xExtent);y=framePosition(y,yExtent);}
                p[0]=dx+c*x-s*y;p[1]=dy+s*x+c*y;p[2]=z;p[3]=v[3];p[4]=v[4];
                if(faces==RAIL&&materialOverride){
                    // Project onto the finished face before clipping either leaf of a joined door.
                    p[3]=.5+x/(2*xExtent);p[4]=.5-y/(2*yExtent);
                }else if(faces==WALL&&materialOverride){
                    p[4]=(v[2]-.337)/(.663-.337);
                }
            }
            int n=4;
            if(left!=Double.NEGATIVE_INFINITY)n=clip(n,left,1);
            if(right!=Double.POSITIVE_INFINITY)n=clip(n,right,-1);
            double fx=f.nx,fy=f.ny,fz=f.nz;
            if(blade){
                double shift=(fx+fy)*((COS-1)/2)-fz*S;
                fz=fz*COS+(fx+fy)*S;
                fx+=shift;fy+=shift;
            }
            float nx=(float)(c*fx-s*fy),ny=(float)(s*fx+c*fy),nz=(float)fz;
            if(n==4){for(int i=0;i<4;i++)vertex(sink,from[i],nx,ny,nz);}
            else for(int i=2;i<n;i++){vertex(sink,from[0],nx,ny,nz);vertex(sink,from[i-1],nx,ny,nz);vertex(sink,from[i],nx,ny,nz);vertex(sink,from[i],nx,ny,nz);}
        }
    }
    private int clip(int n,double edge,int sign){
        if(n==0)return 0;
        int inside=0;
        for(int i=0;i<n;i++)if((from[i][0]-edge)*sign>=0)inside++;
        if(inside==n||inside==0)return inside;
        int count=0;
        double[] prev=from[n-1];
        for(int i=0;i<n;i++){
            double[] curr=from[i];
            boolean a=(prev[0]-edge)*sign>=0,b=(curr[0]-edge)*sign>=0;
            if(a!=b){
                double t=(edge-prev[0])/(curr[0]-prev[0]);
                double[] cut=to[count++];
                for(int k=0;k<5;k++)cut[k]=prev[k]+t*(curr[k]-prev[k]);
            }
            if(b)System.arraycopy(curr,0,to[count++],0,5);
            prev=curr;
        }
        double[][] swap=from;from=to;to=swap;
        return count;
    }
    private static void vertex(VertexSink sink,double[] p,float nx,float ny,float nz){
        int shade=Math.abs(nz)<.02?153:255;
        sink.vertex(p[0],p[1],p[2],p[3],p[4],shade,nx,ny,nz);
    }
}
