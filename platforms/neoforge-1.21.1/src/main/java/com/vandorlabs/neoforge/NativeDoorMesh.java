package com.vandorlabs.neoforge;

import com.google.gson.JsonArray;
import com.mojang.blaze3d.vertex.*;
import com.vandorlabs.neoforge.client.NativeDoorSpriteSource;
import com.vandorlabs.render.DoorMeshTransform;
import java.util.*;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Door body/pane backend. Bake owns static meshes; live motion never rebuilds them. */
public final class NativeDoorMesh {
    private static final int BUDGET=16*1024*1024,MAX_MESH=1024*1024;
    private final net.minecraft.client.renderer.texture.TextureAtlasSprite[] sprites;
    private final int[] source;private final boolean[] shade;private final boolean panel,lit,unlit;
    private NativeDoorMesh(int[] source,boolean[] shade,boolean panel,net.minecraft.client.renderer.texture.TextureAtlasSprite[] sprites){this.sprites=sprites;this.source=source;this.shade=shade;this.panel=panel;boolean lit=false,unlit=false;for(boolean value:shade){lit|=value;unlit|=!value;}this.lit=lit;this.unlit=unlit;}
    public boolean hasDiffuse(boolean value){return value?lit:unlit;}
    public int vertices(){return source.length/8;}
    public int retainedBytes(){return 96+source.length*4+shade.length*9;}
    /** Drop this generation-local byte-bounded cache on resource reload. */
    public static final class Bake {
        private final com.google.common.cache.Cache<BakedModel,NativeDoorMesh> meshes=com.google.common.cache.CacheBuilder.newBuilder().maximumWeight(BUDGET).weigher((BakedModel key,NativeDoorMesh mesh)->mesh.retainedBytes()+64).build();
        public NativeDoorMesh prepare(BakedModel model,JsonArray elements){
            var mesh=meshes.getIfPresent(model);if(mesh!=null)return mesh;if(!NativeAuthoredControlBake.isStatic(model))return null;
            var corrected=elements==null?model:NativeAuthoredControlBake.correct(model,null,new NativeMountedControlGeometry.Authored(elements,0,0));
            var quads=new ArrayList<BakedQuad>();for(Direction side:Direction.values())quads.addAll(corrected.getQuads(null,side,RandomSource.create(0),ModelData.EMPTY,null));quads.addAll(corrected.getQuads(null,null,RandomSource.create(0),ModelData.EMPTY,null));
            mesh=prepareQuads(quads,false);meshes.put(model,mesh);return mesh;
        }
        public long retainedBytes(){meshes.cleanUp();return meshes.asMap().values().stream().mapToLong(mesh->mesh.retainedBytes()+64).sum();}
        public void clear(){meshes.invalidateAll();}
    }
    public static NativeDoorMesh prepareQuads(List<BakedQuad> quads,boolean panel){return prepareQuads(quads,panel,true);}
    public static NativeDoorMesh prepareMappedQuads(List<BakedQuad> quads,boolean panel){return prepareQuads(quads,panel,false);}
    private static NativeDoorMesh prepareQuads(List<BakedQuad> quads,boolean panel,boolean content){
        if((long)quads.size()*128>MAX_MESH)throw new IllegalArgumentException("Door single-model byte budget");
        int[] source=new int[quads.size()*32];boolean[] shade=new boolean[quads.size()];var sprites=new net.minecraft.client.renderer.texture.TextureAtlasSprite[quads.size()];int at=0,q=0;
        for(var quad:quads){int[] data=quad.getVertices();if(data.length!=32)throw new IllegalArgumentException("Native Door vertex format");System.arraycopy(data,0,source,at,32);sprites[q]=quad.getSprite();shade[q++]=quad.isShade();
            if(content&&quad.getSprite().contents() instanceof NativeDoorSpriteSource.Contents descriptor){float u0=quad.getSprite().getU0(),v0=quad.getSprite().getV0();for(int v=0;v<4;v++){int i=at+v*8;source[i+4]=Float.floatToRawIntBits(u0+(Float.intBitsToFloat(source[i+4])-u0)*descriptor.usedU());source[i+5]=Float.floatToRawIntBits(v0+(Float.intBitsToFloat(source[i+5])-v0)*descriptor.usedV());}}at+=32;
        }return new NativeDoorMesh(source,shade,panel,sprites);
    }
    /** World-free terrain vertices use the same transformed coordinates and atlas UVs as the moving mesh. */
    void terrain(List<BakedQuad> quads,Direction face,double depth,double[] move,double size,double offset){
        terrain(quads,face,depth,move,size,offset,1);
    }
    void terrain(List<BakedQuad> quads,Direction face,double depth,double[] move,double size,double offset,float opacity){
        int[] transformed=source.clone();
        DoorMeshTransform.write(source,8,transformed,panel,false,face.get3DDataValue(),0,0,0,depth,0,
            move[0],move[1],move[2],move[3],move[4],size,offset);
        double angle=Math.toRadians(move[4]),cos=Math.cos(angle),sin=Math.sin(angle);
        for(int q=0;q<shade.length;q++){
            int[] vertices=Arrays.copyOfRange(transformed,q*32,q*32+32);
            int packed=source[q*32+7];
            double nx=(byte)packed/127.,ny=(byte)(packed>>>8)/127.,nz=(byte)(packed>>>16)/127.;
            double rx=cos*nx+sin*nz,rz=-sin*nx+cos*nz;
            double x=face==Direction.NORTH?-rx:face==Direction.EAST?rz:face==Direction.WEST?-rz:rx;
            double z=face==Direction.NORTH?-rz:face==Direction.EAST?-rx:face==Direction.WEST?rx:rz;
            int normal=((byte)Math.round(x*127)&255)|(((byte)Math.round(ny*127)&255)<<8)|(((byte)Math.round(z*127)&255)<<16);
            for(int i=0;i<32;i+=8){
                int rgba=vertices[i+3];
                vertices[i+3]=(rgba&0xffffff)|((int)((rgba>>>24)*opacity)<<24);
                vertices[i+6]=0;vertices[i+7]=normal;
            }
            quads.add(new BakedQuad(vertices,-1,Direction.getNearest((float)x,(float)ny,(float)z),sprites[q],shade[q],false));
        }
    }
    /** Numeric control pad uses the same exact six-face source as TESlidingDoor. */
    public static NativeDoorMesh numericPad(net.minecraft.client.renderer.texture.TextureAtlasSprite buttons,net.minecraft.client.renderer.texture.TextureAtlasSprite wall,boolean sliding,boolean farEdge,com.vandorlabs.render.SpaceDoorControlPanel.Side side){
        var quads=new ArrayList<BakedQuad>();
        com.vandorlabs.render.DoorControlPadMesh.UV buttonUV=new com.vandorlabs.render.DoorControlPadMesh.UV(){public float u(double p){return buttons.getU((float)(p/16));}public float v(double p){return buttons.getV((float)(p/16));}};
        com.vandorlabs.render.DoorControlPadMesh.UV wallUV=new com.vandorlabs.render.DoorControlPadMesh.UV(){public float u(double p){return wall.getU((float)(p/16));}public float v(double p){return wall.getV((float)(p/16));}};
        com.vandorlabs.render.DoorControlPadMesh.emit(sliding,farEdge,side,buttonUV,wallUV,(x0,y0,z0,x1,y1,z1,x2,y2,z2,x3,y3,z3,u0,v0,u1,v1,u2,v2,u3,v3)->{
            float[] points={x0,y0,z0,u0,v0,x1,y1,z1,u1,v1,x2,y2,z2,u2,v2,x3,y3,z3,u3,v3};int[] data=new int[32];
            double ax=x1-x0,ay=y1-y0,az=z1-z0,bx=x2-x0,by=y2-y0,bz=z2-z0,nx=ay*bz-az*by,ny=az*bx-ax*bz,nz=ax*by-ay*bx,length=Math.sqrt(nx*nx+ny*ny+nz*nz);nx/=length;ny/=length;nz/=length;
            int normal=((byte)(int)(nx*127)&255)|(((byte)(int)(ny*127)&255)<<8)|(((byte)(int)(nz*127)&255)<<16);
            for(int v=0;v<4;v++){for(int a=0;a<3;a++)data[v*8+a]=Float.floatToRawIntBits(points[v*5+a]/16);data[v*8+3]=-1;data[v*8+4]=Float.floatToRawIntBits(points[v*5+3]);data[v*8+5]=Float.floatToRawIntBits(points[v*5+4]);data[v*8+7]=normal;}
            quads.add(new BakedQuad(data,-1,Direction.getNearest((float)nx,(float)ny,(float)nz),quads.isEmpty()?buttons:wall,false,false));
        });return prepareQuads(quads,true);
    }
    private static final class Scratch {int[] transformed=new int[0];final org.joml.Vector3f position=new org.joml.Vector3f(),normal=new org.joml.Vector3f();}
    private static final ThreadLocal<Scratch> SCRATCH=ThreadLocal.withInitial(Scratch::new);
    /** Caller selects the body/pane layer and diffuse group; source colors and UVs survive. */
    public void emit(PoseStack.Pose pose,VertexConsumer target,Direction face,double depth,int light,int overlay,double shiftX,double shiftY,double pivotX,double pivotZ,double angle,double size,double leafOffset,float opacity,boolean diffuse){
        emit(pose,target,face,depth,light,overlay,shiftX,shiftY,pivotX,pivotZ,angle,size,leafOffset,opacity,diffuse,1);
    }
    /** {@code across}: how many modules wide a joined Large Door leaf is inside its group's stretch. */
    public void emit(PoseStack.Pose pose,VertexConsumer target,Direction face,double depth,int light,int overlay,double shiftX,double shiftY,double pivotX,double pivotZ,double angle,double size,double leafOffset,float opacity,boolean diffuse,double across){
        var s=SCRATCH.get();if(s.transformed.length<source.length)s.transformed=new int[source.length];DoorMeshTransform.write(source,8,s.transformed,panel,false,face.get3DDataValue(),0,0,0,depth,light,shiftX,shiftY,pivotX,pivotZ,angle,size,leafOffset,across);
        double radians=Math.toRadians(angle),cos=Math.cos(radians),sin=Math.sin(radians);
        for(int q=0;q<shade.length;q++){if(shade[q]!=diffuse)continue;for(int v=0;v<4;v++){
            int at=q*32+v*8,n=source[at+7];double nx=(byte)n/127D,ny=(byte)(n>>>8)/127D,nz=(byte)(n>>>16)/127D,rx=cos*nx+sin*nz,rz=-sin*nx+cos*nz;
            double wx=face==Direction.NORTH?-rx:face==Direction.EAST?rz:face==Direction.WEST?-rz:rx,wz=face==Direction.NORTH?-rz:face==Direction.EAST?-rx:face==Direction.WEST?rx:rz;
            pose.pose().transformPosition(Float.intBitsToFloat(s.transformed[at]),Float.intBitsToFloat(s.transformed[at+1]),Float.intBitsToFloat(s.transformed[at+2]),s.position);pose.transformNormal((float)wx,(float)ny,(float)wz,s.normal);
            int color=source[at+3],alpha=Math.max(0,Math.min(255,(int)((color>>>24)*opacity)));target.addVertex(s.position.x,s.position.y,s.position.z).setColor(color&255,(color>>>8)&255,(color>>>16)&255,alpha).setUv(Float.intBitsToFloat(source[at+4]),Float.intBitsToFloat(source[at+5])).setOverlay(overlay).setLight(light).setNormal(s.normal.x,s.normal.y,s.normal.z);
        }}
    }
}
