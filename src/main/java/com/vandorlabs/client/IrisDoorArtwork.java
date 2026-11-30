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
    private static final String[] STYLES={"plain","windowed","industrial"};
    private static final ResourceLocation[] SKINS={texture("blade_plain"),texture("blade_windowed"),texture("blade_industrial")};
    private static final Face[] HOUSING=housing();
    private static final java.util.Map<Integer,Face[]> BLADES=new java.util.HashMap<>();
    private static final Writer WRITER=new Writer();
    private static ResourceLocation texture(String name){return new ResourceLocation("vandorlabs","textures/iris/"+name+".png");}

    static void draw(com.vandorlabs.tiles.TileEntitySpaceDoor tile,float progress,boolean right,boolean paired,int light,double halfWidth,double halfHeight){
        int choice=tile.getFaceTexture(),count=tile.irisBlades(),style=0;
        boolean full=tile.fullIris();
        if(ScreenHousingTextures.irisArtwork(choice)){
            String id=ScreenHousingTextures.IDS[ScreenHousingTextures.canonicalChoice(choice)];
            for(int i=1;i<STYLES.length;i++)if(id.endsWith(STYLES[i]))style=i;
        }
        GlStateManager.translate(paired?(right?0:1):.5,1,0);
        double width=(paired?2:1)*halfWidth,height=2*halfHeight,diameter=Math.min(width,height);
        GlStateManager.scale((full?width:diameter)/(32*halfWidth),(full?height:diameter)/(32*halfHeight),1);
        WRITER.xExtent=16*width/diameter;WRITER.yExtent=16*height/diameter;
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.color(1,1,1,1);
        WRITER.left=paired&&right?0:-WRITER.xExtent;
        WRITER.right=paired&&!right?0:WRITER.xExtent;
        WRITER.light=light;
        if(!full){
            WRITER.begin(FRAME);
            WRITER.mesh(HOUSING,1,0,0,0,0);
            Tessellator.getInstance().draw();
        }
        // Only split the two draws at their shared seam; moving tips can pass the frame.
        WRITER.left=paired&&right?0:Double.NEGATIVE_INFINITY;WRITER.right=paired&&!right?0:Double.POSITIVE_INFINITY;
        boolean doorArt=!ScreenHousingTextures.irisArtwork(choice);
        WRITER.begin(doorArt?net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE:SKINS[style]);
        if(doorArt){
            boolean missingFile=choice>=com.vandorlabs.tiles.FilesystemTextures.ID_BASE&&ScreenHousingTextures.localIndex(choice)==0;
            int base=choice<0||missingFile?ScreenHousingTextures.doorIndex(tile.getDesign(),tile.getDetail()):choice;
            net.minecraft.client.renderer.texture.TextureMap atlas=Minecraft.getMinecraft().getTextureMapBlocks();
            WRITER.sprite=atlas.getAtlasSprite(ScreenHousingTextures.fullTexture(base));
            if(WRITER.sprite==atlas.getMissingSprite())WRITER.sprite=atlas.getAtlasSprite(
                    ScreenHousingTextures.fullTexture(ScreenHousingTextures.doorIndex(tile.getDesign(),tile.getDetail())));
        }
        double open=IrisShutter.sweep(full)*Math.max(0,Math.min(1,progress));
        double c=Math.cos(open),s=Math.sin(open);
        // Rotate around the fixed pin in blade space, then place each copy around the ring.
        double pin=IrisShutter.pinAngle(count);
        for(int leaf=0;leaf<count;leaf++){
            double a=leaf*2*Math.PI/count,ca=Math.cos(a),sa=Math.sin(a);
            double r=IrisShutter.pinRadius(a,count,full),px=r*Math.cos(pin),py=r*Math.sin(pin);
            double dx=px*(1-c)+py*s,dy=py*(1-c)-px*s;
            int key=count*128+(full?64:0)+(doorArt?32:0)+(style==1?16:0)+leaf;
            Face[] mesh=BLADES.get(key);
            if(mesh==null){mesh=blade(style==1,count,full,a,doorArt);BLADES.put(key,mesh);}
            WRITER.mesh(mesh,ca*c-sa*s,sa*c+ca*s,ca*dx-sa*dy,sa*dx+ca*dy,
                    .42+leaf*.022);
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
    private static double[] surface(int col,int row,double z,int count,boolean full,double yaw,boolean doorArt){
        double u=col/16D,t=row/8D,a=IrisShutter.angle(u,t,count);
        double r=IrisShutter.radius(a+yaw,full)*t;
        if(doorArt)return point(r*Math.cos(a),r*Math.sin(a),z,
                Math.max(0,Math.min(1,.5+r*Math.cos(a+yaw)/32)),Math.max(0,Math.min(1,.5-r*Math.sin(a+yaw)/32)));
        return point(r*Math.cos(a),r*Math.sin(a),z,u,1-t);
    }
    private static boolean metal(int col,int row,boolean window){
        return col>=0&&col<16&&row>=0&&row<8&&!(window&&((col>=2&&col<6)||(col>=10&&col<14))&&row>=3&&row<6);
    }
    private static Face[] blade(boolean window,int count,boolean full,double yaw,boolean doorArt){
        List<Face> faces=new ArrayList<>();
        for(int row=0;row<8;row++)for(int col=0;col<16;col++){
            if(!metal(col,row,window))continue;
            double[][] lo=new double[4][],hi=new double[4][];
            int[] cols={col,col,col+1,col+1},rows={row,row+1,row+1,row};
            for(int i=0;i<4;i++){lo[i]=surface(cols[i],rows[i],-.009,count,full,yaw,doorArt);hi[i]=surface(cols[i],rows[i],.009,count,full,yaw,doorArt);}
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
    private static double[] frameVertex(int x,int y,double z){return point(x-16,y-16,z,x/32D,1-y/32D);}
    private static Face[] housing(){
        List<Face> faces=new ArrayList<>();
        for(int y=0;y<32;y++)for(int x=0;x<32;){
            if(!IrisShutter.framePixel(x,y)){x++;continue;}
            int start=x++;
            while(x<32&&IrisShutter.framePixel(x,y)&&x!=1&&x!=31)x++;
            for(double z:new double[]{.337,.663}){
                double[] a=frameVertex(start,y,z),b=frameVertex(x,y,z),c=frameVertex(x,y+1,z),d=frameVertex(start,y+1,z);
                faces.add(z>.5?new Face(a,b,c,d):new Face(d,c,b,a));
            }
        }
        for(int y=0;y<32;y++)for(int x=0;x<32;x++)if(IrisShutter.framePixel(x,y)){
            int[] xs={x,x+1,x+1,x},ys={y,y,y+1,y+1};
            int[] dx={0,1,0,-1},dy={-1,0,1,0};
            for(int k=0;k<4;k++){
                int xx=x+dx[k],yy=y+dy[k];
                if(xx>=0&&xx<32&&yy>=0&&yy<32&&IrisShutter.framePixel(xx,yy))continue;
                int j=(k+1)%4;
                double u=(x+.5)/32,v=1-(y+.5)/32;
                faces.add(new Face(point(xs[k]-16,ys[k]-16,.337,u,v),point(xs[j]-16,ys[j]-16,.337,u,v),
                        point(xs[j]-16,ys[j]-16,.663,u,v),point(xs[k]-16,ys[k]-16,.663,u,v)));
            }
        }
        return faces.toArray(new Face[0]);
    }

    private static final class Writer {
        final BufferBuilder buffer=Tessellator.getInstance().getBuffer();
        double[][] from=new double[12][5],to=new double[12][5];
        double left,right,xExtent,yExtent;
        int light;
        net.minecraft.client.renderer.texture.TextureAtlasSprite sprite;
        void begin(ResourceLocation skin){
            sprite=null;Minecraft.getMinecraft().getTextureManager().bindTexture(skin);
            GlStateManager.enableAlpha();GlStateManager.alphaFunc(GL11.GL_GREATER,.1F);
            buffer.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
        }
        void mesh(Face[] faces,double c,double s,double dx,double dy,double dz){
            for(Face f:faces){
                for(int i=0;i<4;i++){
                    double[] v=f.vertices[i],p=from[i];
                    double x=v[0],y=v[1];
                    if(faces==HOUSING){if(Math.abs(x)==16)x=Math.copySign(xExtent-.045,x);if(Math.abs(y)==16)y=Math.copySign(yExtent-.045,y);}
                    p[0]=dx+c*x-s*y;p[1]=dy+s*x+c*y;p[2]=v[2]+dz;p[3]=v[3];p[4]=v[4];
                }
                int n=clip(4,0,left,1);n=clip(n,0,right,-1);
                float nx=(float)(c*f.nx-s*f.ny),ny=(float)(s*f.nx+c*f.ny),nz=(float)f.nz;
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
            int shade=nz==0?153:255;
            buffer.pos(p[0],p[1],p[2]).color(shade,shade,shade,255).tex(sprite==null?p[3]:sprite.getInterpolatedU(p[3]*16),sprite==null?p[4]:sprite.getInterpolatedV(p[4]*16))
                    .lightmap(light>>>16,light&65535).normal(nx,ny,nz).endVertex();
        }
    }
    private IrisDoorArtwork(){}
}
