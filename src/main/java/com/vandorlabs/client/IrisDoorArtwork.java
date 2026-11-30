package com.vandorlabs.client;

import com.vandorlabs.render.IrisShutter;
import com.vandorlabs.tiles.ScreenHousingTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import java.util.ArrayList;
import java.util.List;

/** The blades share one material and keep their solid geometry throughout the stroke. */
final class IrisDoorArtwork {
    private static final ResourceLocation FRAME=texture("shutter_frame");
    private static final String[] STYLES={"windowed","hazard_shutter","pressure_seal","sensor_interlock","observation_window"};
    private static final ResourceLocation WINDOWED=texture("blade_windowed");
    private static final ResourceLocation[][] LEAF_SKINS=new ResourceLocation[STYLES.length][5];
    static {
        for(int style=1;style<STYLES.length;style++)
            for(int count=4;count<=8;count++)
                LEAF_SKINS[style][count-4]=texture("blade_"+STYLES[style]+"_"+count);
    }
    private static final Face[] RAIL=housing(false),WALL=housing(true);
    private static final java.util.Map<Integer,Face[]> BLADES=new java.util.HashMap<>();
    private static final Writer WRITER=new Writer();
    private static ResourceLocation texture(String name){return new ResourceLocation("vandorlabs","textures/iris/"+name+".png");}

    static void draw(com.vandorlabs.tiles.TileEntitySpaceDoor tile,float progress,boolean right,boolean paired,int light,double halfWidth,double halfHeight){
        int choice=tile.getFaceTexture(),count=tile.irisBlades(),style=0;
        boolean full=tile.fullIris();
        if(ScreenHousingTextures.irisArtwork(choice)){
            String id=ScreenHousingTextures.IDS[ScreenHousingTextures.canonicalChoice(choice)];
            for(int i=1;i<STYLES.length;i++)if(id.endsWith(STYLES[i])){style=i;break;}
        }
        GlStateManager.translate(paired?(right?0:1):.5,1,0);
        double width=(paired?2:1)*halfWidth,height=2*halfHeight,diameter=IrisShutter.diameter(full,width,height);
        GlStateManager.scale(diameter/(32*halfWidth),diameter/(32*halfHeight),1);
        WRITER.xExtent=16*width/diameter;WRITER.yExtent=16*height/diameter;
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.color(1,1,1,1);
        WRITER.left=paired&&right?0:-WRITER.xExtent;
        WRITER.right=paired&&!right?0:WRITER.xExtent;
        WRITER.light=light;
        if(!full){
            drawHousing(tile,false);
        }
        // Only split the two draws at their shared seam; moving tips can pass the frame.
        WRITER.left=paired&&right?0:Double.NEGATIVE_INFINITY;WRITER.right=paired&&!right?0:Double.POSITIVE_INFINITY;
        boolean doorArt=!ScreenHousingTextures.irisArtwork(choice);
        boolean window=!doorArt&&style==0;
        boolean template=!doorArt&&!window;
        WRITER.begin(doorArt?net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE:template?LEAF_SKINS[style][count-4]:WINDOWED);
        if(doorArt){
            boolean missingFile=choice>=com.vandorlabs.tiles.FilesystemTextures.ID_BASE&&ScreenHousingTextures.localIndex(choice)==0;
            int base=choice<0||missingFile?ScreenHousingTextures.doorIndex(tile.getDesign(),tile.getDetail()):choice;
            net.minecraft.client.renderer.texture.TextureMap atlas=Minecraft.getMinecraft().getTextureMapBlocks();
            WRITER.sprite=atlas.getAtlasSprite(ScreenHousingTextures.fullTexture(base));
            if(WRITER.sprite==atlas.getMissingSprite())WRITER.sprite=atlas.getAtlasSprite(
                    ScreenHousingTextures.fullTexture(ScreenHousingTextures.doorIndex(tile.getDesign(),tile.getDetail())));
        }
        IrisShutter.Travel travel=IrisShutter.travel(full,count,(int)width,(int)height);
        WRITER.bladeScale=diameter/32;
        double pin=IrisShutter.pinAngle(count),px=16*Math.cos(pin),py=16*Math.sin(pin);
        for(int leaf=0;leaf<count;leaf++){
            double open=travel.angle(leaf,Math.max(0,Math.min(1,progress)));
            double c=Math.cos(open),s=Math.sin(open);
            double dx=px*(1-c)+py*s,dy=py*(1-c)-px*s;
            double a=leaf*2*Math.PI/count,ca=Math.cos(a),sa=Math.sin(a);
            int key=count*64+(doorArt?32+leaf:0)+(window?16:template?17:0);
            Face[] mesh=BLADES.get(key);
            if(mesh==null){mesh=blade(window,count,a,doorArt,template);BLADES.put(key,mesh);}
            WRITER.mesh(mesh,ca*c-sa*s,sa*c+ca*s,ca*dx-sa*dy,sa*dx+ca*dy);
        }
        Tessellator.getInstance().draw();
        GlStateManager.enableCull();GlStateManager.enableLighting();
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
    private static double[] surface(int col,int row,double z,int count,double yaw,boolean doorArt,boolean template){
        double x=IrisShutter.leafX(col,row,count),y=IrisShutter.leafY(col,row,count);
        // The 1024px leaf sheets use the same physical pivot and scale for every blade count.
        if(template)return point(x,y,z,(316.5+x*(100.0/3))/1024,(458.5-y*(100.0/3))/1024);
        if(doorArt)return point(x,y,z,.5+(x*Math.cos(yaw)-y*Math.sin(yaw))/32,.5-(x*Math.sin(yaw)+y*Math.cos(yaw))/32);
        return point(x,y,z,col/16D,1-row/8D);
    }
    private static boolean metal(int col,int row,boolean window){
        return col>=0&&col<16&&row>=0&&row<8&&!(window&&((col>=2&&col<6)||(col>=10&&col<14))&&row>=3&&row<6);
    }
    private static Face[] blade(boolean window,int count,double yaw,boolean doorArt,boolean template){
        List<Face> faces=new ArrayList<>();
        // On planar artwork UVs are affine in x/y. Only the perimeter needs subdivisions.
        // The interior fan point sees the entire curved outline at every supported blade count.
        if(!window){
            double[] top=surface(11,6,.009,count,yaw,doorArt,template);
            double[] bottom=surface(11,6,-.009,count,yaw,doorArt,template);
            double[] a=surface(0,0,.009,count,yaw,doorArt,template);
            double[] b=surface(0,0,-.009,count,yaw,doorArt,template);
            for(int i=1;i<=32;i++){
                int col=IrisShutter.perimeterCol(i),row=IrisShutter.perimeterRow(i);
                double[] nextA=surface(col,row,.009,count,yaw,doorArt,template);
                double[] nextB=surface(col,row,-.009,count,yaw,doorArt,template);
                faces.add(new Face(a,nextA,top,top));
                faces.add(new Face(nextB,b,bottom,bottom));
                faces.add(new Face(b,nextB,nextA,a));
                a=nextA;b=nextB;
            }
            return faces.toArray(new Face[0]);
        }
        for(int row=0;row<8;row++)for(int col=0;col<16;col++){
            if(!metal(col,row,window))continue;
            double[][] lo=new double[4][],hi=new double[4][];
            int[] cols={col,col,col+1,col+1},rows={row,row+1,row+1,row};
            for(int i=0;i<4;i++){lo[i]=surface(cols[i],rows[i],-.009,count,yaw,doorArt,template);hi[i]=surface(cols[i],rows[i],.009,count,yaw,doorArt,template);}
            faces.add(new Face(hi[0],hi[1],hi[2],hi[3]));
            faces.add(new Face(lo[3],lo[2],lo[1],lo[0]));
            boolean[] edge={!metal(col-1,row,window),!metal(col,row+1,window),!metal(col+1,row,window),!metal(col,row-1,window)};
            for(int i=0;i<4;i++)if(edge[i]){
                int j=(i+1)%4;
                faces.add(new Face(lo[i],lo[j],hi[j],hi[i]));
            }
        }
        return faces.toArray(new Face[0]);
    }
    static void drawDiagonalFrame(com.vandorlabs.tiles.TileEntitySpaceDoor tile,boolean right,boolean paired,int light,double halfWidth,double halfHeight){
        double width=(paired?2:1)*halfWidth,height=2*halfHeight,diameter=Math.min(width,height);
        GlStateManager.translate(paired?(right?0:1):.5,1,tile.isSliding()?0:5.24/16);
        GlStateManager.scale(diameter/(32*halfWidth),diameter/(32*halfHeight),1);
        WRITER.xExtent=16*width/diameter;
        WRITER.yExtent=16*height/diameter;
        WRITER.left=paired&&right?0:Double.NEGATIVE_INFINITY;
        WRITER.right=paired&&!right?0:Double.POSITIVE_INFINITY;
        WRITER.light=light;
        GlStateManager.disableLighting();GlStateManager.disableCull();GlStateManager.color(1,1,1,1);
        drawHousing(tile,true);
        GlStateManager.enableCull();GlStateManager.enableLighting();
    }

    private static void drawHousing(com.vandorlabs.tiles.TileEntitySpaceDoor tile,boolean extendRails){
        WRITER.extendRails=extendRails;
        drawFrameFaces(RAIL,tile.frameAppearance.front>=0?tile.frameAppearance.rail(""):null);
        drawFrameFaces(WALL,tile.frameAppearance.interior>=0?tile.frameAppearance.interior(""):null);
        WRITER.extendRails=false;
    }
    private static void drawFrameFaces(Face[] faces,String sprite){
        WRITER.begin(sprite==null?FRAME:net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
        if(sprite!=null)WRITER.sprite=Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(sprite);
        WRITER.mesh(faces,1,0,0,0);
        Tessellator.getInstance().draw();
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
    private static final class Writer {
        final BufferBuilder buffer=Tessellator.getInstance().getBuffer();
        double[][] from=new double[12][5],to=new double[12][5];
        // Seat each solid plate at the same shallow angle about its local diagonal.
        // Rotate in block units: front, back and artwork all retain their exact dimensions.
        static final double COS=Math.cos(Math.toRadians(.65)),S=Math.sin(Math.toRadians(.65))/Math.sqrt(2);
        double bladeScale;
        double left,right,xExtent,yExtent;
        boolean extendRails;
        double framePosition(double coordinate,double extent){
            if(Math.abs(coordinate)>15.99999)return Math.copySign(extent-.045,coordinate);
            if(extendRails&&coordinate!=0)return coordinate+Math.copySign(extent-16,coordinate);
            return coordinate;
        }
        int light;
        net.minecraft.client.renderer.texture.TextureAtlasSprite sprite;
        void begin(ResourceLocation skin){
            sprite=null;Minecraft.getMinecraft().getTextureManager().bindTexture(skin);
            GlStateManager.enableAlpha();GlStateManager.alphaFunc(GL11.GL_GREATER,.1F);
            buffer.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
        }
        void mesh(Face[] faces,double c,double s,double dx,double dy){
            boolean blade=faces!=RAIL&&faces!=WALL;
            double zToPixels=blade?S/bladeScale:0,pixelsToZ=S*bladeScale;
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
                    if(faces==RAIL&&sprite!=null){
                        // Project onto the finished face before clipping either leaf of a joined door.
                        p[3]=.5+x/(2*xExtent);p[4]=.5-y/(2*yExtent);
                    }else if(faces==WALL&&sprite!=null){
                        p[4]=(v[2]-.337)/(.663-.337);
                    }
                }
                int n=4;
                if(left!=Double.NEGATIVE_INFINITY)n=clip(n,0,left,1);
                if(right!=Double.POSITIVE_INFINITY)n=clip(n,0,right,-1);
                double fx=f.nx,fy=f.ny,fz=f.nz;
                if(blade){
                    double shift=(fx+fy)*((COS-1)/2)-fz*S;
                    fz=fz*COS+(fx+fy)*S;
                    fx+=shift;fy+=shift;
                }
                float nx=(float)(c*fx-s*fy),ny=(float)(s*fx+c*fy),nz=(float)fz;
                if(n==4){for(int i=0;i<4;i++)vertex(from[i],nx,ny,nz);}
                else for(int i=2;i<n;i++){vertex(from[0],nx,ny,nz);vertex(from[i-1],nx,ny,nz);vertex(from[i],nx,ny,nz);vertex(from[i],nx,ny,nz);}
            }
        }
        int clip(int n,int axis,double edge,int sign){
            if(n==0)return 0;
            int inside=0;
            for(int i=0;i<n;i++)if((from[i][axis]-edge)*sign>=0)inside++;
            if(inside==n||inside==0)return inside;
            int count=0;
            double[] prev=from[n-1];
            for(int i=0;i<n;i++){
                double[] curr=from[i];
                boolean a=(prev[axis]-edge)*sign>=0,b=(curr[axis]-edge)*sign>=0;
                if(a!=b){
                    double t=(edge-prev[axis])/(curr[axis]-prev[axis]);
                    double[] cut=to[count++];
                    for(int k=0;k<5;k++)cut[k]=prev[k]+t*(curr[k]-prev[k]);
                }
                if(b)System.arraycopy(curr,0,to[count++],0,5);
                prev=curr;
            }
            double[][] swap=from;from=to;to=swap;
            return count;
        }
        void vertex(double[] p,float nx,float ny,float nz){
            int shade=Math.abs(nz)<.02?153:255;
            buffer.pos(p[0],p[1],p[2]).color(shade,shade,shade,255).tex(sprite==null?p[3]:sprite.getInterpolatedU(p[3]*16),sprite==null?p[4]:sprite.getInterpolatedV(p[4]*16))
                    .lightmap(light>>>16,light&65535).normal(nx,ny,nz).endVertex();
        }
    }
    private IrisDoorArtwork(){}
}
