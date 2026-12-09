package com.vandorlabs.client;

import com.vandorlabs.animation.VisualClock;
import com.vandorlabs.vehicle.VehicleShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

/** Cached material-colored chip thumbnail; no vehicle worlds or tile renderers. */
public final class VehicleShapeRenderer {
    private static final java.util.Map<int[],VehicleShape> SHAPES=new java.util.LinkedHashMap<>(128,.75F,true);
    // Bounded adaptive samples; no compressed payload or tile NBT is retained.
    private static final int SAMPLE_BUDGET=8*1024*1024;private static int sampleBytes;
    private static final java.util.Map<VehicleShape,VehiclePreviewSampler.Sample> DETAILS=new java.util.IdentityHashMap<>();
    public static VehicleShape shape(net.minecraft.nbt.NBTTagCompound tag){
        if(tag==null)return null;int[] bits=tag.getIntArray("VehicleShape");if(bits.length!=VehicleShape.WORDS)return null;
        VehicleShape shape=SHAPES.get(bits);if(shape!=null)return shape;
        return remember(VehicleShape.read(tag),VehiclePreviewSampler.read(tag));
    }
    /** Called once when a controller dialog opens, using the same sampler as a written chip. */
    public static VehicleShape shape(com.vandorlabs.vehicle.VehicleStructure structure){return remember(VehicleShape.of(structure),VehiclePreviewSampler.sample(structure));}
    private static VehicleShape remember(VehicleShape shape,VehiclePreviewSampler.Sample sample){
        while(!SHAPES.isEmpty()&&(SHAPES.size()>=128||sample!=null&&sampleBytes+sample.bytes()>SAMPLE_BUDGET)){
            java.util.Iterator<VehicleShape> it=SHAPES.values().iterator();dropShape(it.next());it.remove();
        }
        if(sample!=null){DETAILS.put(shape,sample);sampleBytes+=sample.bytes();}SHAPES.put(shape.bits,shape);return shape;
    }
    public static VehicleShape controller(com.vandorlabs.tiles.TileEntityVehicleController controller){VehicleShape shape=shape(controller.preview);return shape==null?controller.shape:shape;}
    private static void dropShape(VehicleShape shape){VehiclePreviewSampler.Sample removed=DETAILS.remove(shape);if(removed!=null)sampleBytes-=removed.bytes();Mesh[] meshes=MESHES.remove(shape);if(meshes!=null)for(Mesh mesh:meshes)if(mesh!=null){retained-=mesh.bytes;GLAllocation.deleteDisplayLists(mesh.list);}}
    private static final VisualClock CLOCK=new VisualClock();
    private static final java.util.Map<VehicleShape,Mesh[]> MESHES=new java.util.LinkedHashMap<>(32,.75F,true);
    private static final java.util.Map<Object,Motion> MOTION=new java.util.WeakHashMap<>();
    private static int retained;
    static int meshBuilds;
    private static final class Mesh{final int list,bytes;Mesh(int list,int bytes){this.list=list;this.bytes=bytes;}}
    private static final class Motion{double tick,angle;int speed;Motion(double tick,int speed){this.tick=tick;this.speed=speed;}}
    public static double angle(Object owner,int speed){return angleAt(owner,ticks(),speed);}
    static double angleAt(Object owner,double tick,int speed){Motion motion=MOTION.get(owner);if(motion==null){motion=new Motion(tick,speed);MOTION.put(owner,motion);}motion.angle+=(tick-motion.tick)*(.6*(1<<motion.speed));motion.tick=tick;motion.speed=Math.max(0,Math.min(2,speed));return motion.angle;}
    static void clear(){for(Mesh[] variants:MESHES.values())for(Mesh mesh:variants)if(mesh!=null)GLAllocation.deleteDisplayLists(mesh.list);MESHES.clear();MOTION.clear();SHAPES.clear();DETAILS.clear();VehiclePreviewSampler.clear();retained=0;sampleBytes=0;}
    private VehicleShapeRenderer(){}
    public static double ticks(){return CLOCK.sample(System.nanoTime(),Minecraft.getMinecraft().isGamePaused());}
    public static void draw(VehicleShape shape,float cx,float cy,float width,float height){
        draw(shape,cx,cy,width,height,ticks()*1.2);
    }
    // Generic, Pinnacle, Ashiro, Paladyne, Vektor, Seyr, Vandor. Bright shaded previews.
    private static final int[] COLORS={0xeeeeee,0xffd34d,0xff6868,0x8aff75,0xa78bff,0xff9b45,0xa5e0e6};
    static int chipColor(net.minecraft.item.ItemStack chip){int company=chip.getMetadata();return COLORS[company>=0&&company<COLORS.length?company:0];}
    public static void draw(VehicleShape shape,float cx,float cy,float width,float height,double angle){draw(shape,cx,cy,width,height,angle,6);}
    public static void drawChip(VehicleShape shape,float cx,float cy,float width,float height,double angle,net.minecraft.item.ItemStack chip){int company=chip.getMetadata();draw(shape,cx,cy,width,height,angle,company>=0&&company<COLORS.length?company:0);}
    private static void draw(VehicleShape shape,float cx,float cy,float width,float height,double angle,int company){
        draw(shape,cx,cy,width,height,angle,company,false);
    }
    /** Place the same cached material mesh in a three-dimensional world-space projection. */
    public static void project(VehicleShape shape,float size,double angle,int company){
        draw(shape,0,0,size,size,angle,company>=0&&company<COLORS.length?company:0,true);
    }
    private static void draw(VehicleShape shape,float cx,float cy,float width,float height,double angle,int company,boolean world){
        if(shape==null)return;
        VehiclePreviewSampler.Sample detailed=DETAILS.get(shape);if(detailed!=null)company=0;
        GlStateManager.pushMatrix();try(TurntableRenderState saved=new TurntableRenderState()){
            if(!world){GlStateManager.translate(cx,cy,.5);GlStateManager.scale(1,1,.005); }
            float span=detailed==null?20:detailed.span;float scale=Math.min(width/span,height/span);GlStateManager.scale(scale,world?scale:-scale,scale);
            if(!world)GlStateManager.rotate(22,1,0,0);GlStateManager.rotate((float)angle,0,1,0);GlStateManager.translate(detailed==null?-shape.centerX:-detailed.centerX,detailed==null?-shape.centerY:-detailed.centerY,detailed==null?-shape.centerZ:-detailed.centerZ);
            if(world)RedstoneScreenRenderer.bindWhite();else GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();GlStateManager.disableCull();GlStateManager.enableDepth();GlStateManager.depthMask(true);
            int variant=world?COLORS.length+company:company;
            Mesh[] variants=MESHES.get(shape);
            Mesh mesh=variants==null?null:variants[variant];
            if(mesh==null){
                // Display lists retain immutable position/colour vertices; rotations only change the matrix.
                int list=GLAllocation.generateDisplayLists(1);org.lwjgl.opengl.GL11.glNewList(list,org.lwjgl.opengl.GL11.GL_COMPILE);
                int bytes;try{bytes=build(shape,COLORS[company],detailed,world);}finally{org.lwjgl.opengl.GL11.glEndList();}
                mesh=new Mesh(list,bytes);meshBuilds++;
                while(!MESHES.isEmpty()&&(MESHES.size()>=128||retained+bytes>8*1024*1024)){java.util.Iterator<Mesh[]> it=MESHES.values().iterator();Mesh[] removed=it.next();it.remove();for(Mesh old:removed)if(old!=null){retained-=old.bytes;GLAllocation.deleteDisplayLists(old.list);}}
                variants=MESHES.get(shape);if(variants==null){variants=new Mesh[2*COLORS.length];MESHES.put(shape,variants);}variants[variant]=mesh;retained+=bytes;
            }
            GlStateManager.callList(mesh.list);
        }finally{GlStateManager.popMatrix();}
    }
    private static int build(VehicleShape shape,int fallbackColor,VehiclePreviewSampler.Sample detailed,boolean world){
            int width=detailed==null?VehicleShape.SIZE:detailed.width,height=detailed==null?VehicleShape.SIZE:detailed.height,depth=detailed==null?VehicleShape.SIZE:detailed.depth;
            BufferBuilder b=Tessellator.getInstance().getBuffer();b.setTranslation(0,0,0);b.begin(7,world?BlockSurfaceFormat.get():DefaultVertexFormats.POSITION_COLOR);
            for(int y=0;y<height;y++)for(int z=0;z<depth;z++)for(int x=0;x<width;x++)if(occupied(shape,detailed,x,y,z)){
                int color=detailed==null?fallbackColor:detailed.color(x,y,z);
                if(z==0||!occupied(shape,detailed,x,y,z-1))face(b,world,x,y,z,x,y+1,z,x+1,y+1,z,x+1,y,z,shade(color,85,165,16),shade(color,140,224,8),shade(color,165,230,0));
                if(z==depth-1||!occupied(shape,detailed,x,y,z+1))face(b,world,x,y,z+1,x+1,y,z+1,x+1,y+1,z+1,x,y+1,z+1,shade(color,112,165,16),shade(color,181,224,8),shade(color,200,230,0));
                if(x==0||!occupied(shape,detailed,x-1,y,z))face(b,world,x,y,z,x,y,z+1,x,y+1,z+1,x,y+1,z,shade(color,65,165,16),shade(color,119,224,8),shade(color,150,230,0));
                if(x==width-1||!occupied(shape,detailed,x+1,y,z))face(b,world,x+1,y,z,x+1,y+1,z,x+1,y+1,z+1,x+1,y,z+1,shade(color,90,165,16),shade(color,156,224,8),shade(color,180,230,0));
                if(y==height-1||!occupied(shape,detailed,x,y+1,z))face(b,world,x,y+1,z,x,y+1,z+1,x+1,y+1,z+1,x+1,y+1,z,shade(color,165,165,16),shade(color,224,224,8),shade(color,230,230,0));
                if(y==0||!occupied(shape,detailed,x,y-1,z))face(b,world,x,y,z,x+1,y,z,x+1,y,z+1,x,y,z+1,shade(color,50,165,16),shade(color,90,224,8),shade(color,110,230,0));
            }
            int bytes=b.getVertexCount()*b.getVertexFormat().getNextOffset();Tessellator.getInstance().draw();return bytes;
    }
    private static boolean occupied(VehicleShape shape,VehiclePreviewSampler.Sample detailed,int x,int y,int z){return detailed==null?shape.occupied(x,y,z):detailed.occupied(x,y,z);}
    private static int shade(int color,int light,int base,int shift){return Math.min(255,((color>>shift)&255)*light/base);}
    private static void face(BufferBuilder b,boolean world,double x,double y,double z,double a,double c,double d,double e,double f,double g,double h,double i,double j,int r,int green,int blue){
        if(world){
            float nx=(float)((c-y)*(g-z)-(d-z)*(f-y)),ny=(float)((d-z)*(e-x)-(a-x)*(g-z)),nz=(float)((a-x)*(f-y)-(c-y)*(e-x));
            emitWorld(b,x,y,z,r,green,blue,nx,ny,nz);
            emitWorld(b,a,c,d,r,green,blue,nx,ny,nz);
            emitWorld(b,e,f,g,r,green,blue,nx,ny,nz);
            emitWorld(b,h,i,j,r,green,blue,nx,ny,nz);
            return;
        }
        b.pos(x,y,z).color(r,green,blue,255).endVertex();b.pos(a,c,d).color(r,green,blue,255).endVertex();b.pos(e,f,g).color(r,green,blue,255).endVertex();b.pos(h,i,j).color(r,green,blue,255).endVertex();
    }
    private static void emitWorld(BufferBuilder b,double x,double y,double z,int red,int green,int blue,float nx,float ny,float nz){
        b.pos(x,y,z).color(red,green,blue,255).tex(.5,.5).lightmap(240,240).normal(nx,ny,nz).endVertex();
    }
}
