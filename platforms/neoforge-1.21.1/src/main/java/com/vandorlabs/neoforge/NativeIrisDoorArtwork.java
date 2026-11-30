package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.vandorlabs.neoforge.door.NativeDoorSettings;
import com.vandorlabs.render.IrisDoorMesh;
import com.vandorlabs.render.IrisDoorMesh.Artwork;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

/** Irises use the entity cutout pipeline with packed block light, overlay, and physical normals. */
final class NativeIrisDoorArtwork {
    private static final RenderType ATLAS=RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS);
    private static final RenderType FRAME=layer("shutter_frame");
    private static final RenderType[][] SKINS=new RenderType[Artwork.values().length][5];
    static {
        for(Artwork artwork:Artwork.values())if(artwork!=Artwork.DOOR)
            for(int count=4;count<=8;count++)
                SKINS[artwork.ordinal()][count-4]=layer(artwork.texture(count));
    }

    private static RenderType layer(String skin){
        return RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath("vandorlabs","textures/iris/"+skin+".png"));
    }

    private final IrisDoorMesh mesh=new IrisDoorMesh();
    private final Writer writer=new Writer();

    void render(NativeDoorRenderer.Bake bake,NativeDoorSettings cfg,boolean paired,boolean right,float progress,
                int columns,int rows,double size,double depth,PoseStack.Pose pose,MultiBufferSource buffers,int light,int overlay){
        boolean full=cfg.fullIris(),diagonal=cfg.diagonalFrame();
        mesh.configure((paired?2:1)*size*columns,2*size*rows,paired,right,full);
        writer.setup(pose,light,overlay,columns,rows,mesh.blockPerPixel(),size,
                paired?(right?0:size):size*.5,depth+(diagonal&&!cfg.door().sliding?5.24/16:0));
        try{
            if(!full){
                frame(bake,diagonal,false,cfg.frames().front,buffers);
                frame(bake,diagonal,true,cfg.frames().interior,buffers);
            }
            if(cfg.iris()){
                int choice=cfg.faceTexture(),count=cfg.irisBlades();
                Artwork artwork=NativeDoorSettings.irisArtwork(choice)
                        ?Artwork.fromChoice(ModernFinishCatalog.entry(choice).id()):Artwork.DOOR;
                var material=artwork==Artwork.DOOR?bake.irisFace(cfg):null;
                writer.begin(buffers.getBuffer(material==null?SKINS[artwork.ordinal()][count-4]:ATLAS),material);
                mesh.blades(artwork,count,progress,writer);
            }
        }finally{
            writer.pose=null;
            writer.target=null;
        }
    }

    private void frame(NativeDoorRenderer.Bake bake,boolean diagonal,boolean wall,int choice,MultiBufferSource buffers){
        var material=bake.irisFrame(choice,wall);
        writer.begin(buffers.getBuffer(material==null?FRAME:ATLAS),material);
        mesh.frame(wall,diagonal,material!=null,writer);
    }

    private static final class Writer implements IrisDoorMesh.VertexSink {
        private final Vector3f position=new Vector3f(),normal=new Vector3f();
        private PoseStack.Pose pose;
        private VertexConsumer target;
        private int light,overlay,columns,rows;
        private double scaleX,scaleY,xOrigin,yOrigin,depth;
        private float u0,v0,uSpan,vSpan;

        void setup(PoseStack.Pose pose,int light,int overlay,int columns,int rows,
                   double unit,double size,double xOrigin,double depth){
            this.pose=pose;
            this.light=light;
            this.overlay=overlay;
            this.columns=columns;
            this.rows=rows;
            scaleX=unit/columns;
            scaleY=unit/rows;
            this.xOrigin=xOrigin;
            yOrigin=size;
            this.depth=depth;
        }

        void begin(VertexConsumer target,ProgrammableModel.MaterialSnapshot material){
            this.target=target;
            if(material==null){
                u0=v0=0;
                uSpan=vSpan=1;
            }else{
                var sprite=material.sprite();
                u0=sprite.getU0();
                v0=sprite.getV0();
                uSpan=(sprite.getU1()-u0)*material.usedU();
                vSpan=(sprite.getV1()-v0)*material.usedV();
            }
        }

        @Override public void vertex(double x,double y,double z,double u,double v,int shade,float nx,float ny,float nz){
            pose.pose().transformPosition((float)(xOrigin+x*scaleX),(float)(yOrigin+y*scaleY),(float)(depth+z),position);
            // Counter the joined opening's planar stretch so blade normals remain rigid in world space.
            pose.transformNormal(nx*columns,ny*rows,nz,normal);
            target.addVertex(position.x,position.y,position.z).setColor(shade,shade,shade,255)
                    .setUv(u0+(float)u*uSpan,v0+(float)v*vSpan).setOverlay(overlay)
                    .setLight(light).setNormal(normal.x,normal.y,normal.z);
        }
    }
}
