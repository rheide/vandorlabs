package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.*;
import com.vandorlabs.canopy.*;
import com.vandorlabs.neoforge.canopy.*;
import java.util.*;
import java.util.function.Function;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.model.Material;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

/** Authored standalone canopy backend. Hosts supply one immutable snapshot and their cosmetic pose. */
@EventBusSubscriber(modid="vandorlabs",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class NativeCanopyRenderer {
    private NativeCanopyRenderer(){}
    private record Publication(long generation,Bake bake){}
    private static final AtomicLong GENERATION=new AtomicLong();
    private static final com.google.common.cache.Cache<Object,Publication> PENDING=com.google.common.cache.CacheBuilder.newBuilder().weakKeys().maximumSize(2).build();
    private static volatile Publication active;
    public static void prepare(Object bakery,NativeFlatWallModel.Bake materials,Function<Material,TextureAtlasSprite> textures){PENDING.put(bakery,new Publication(GENERATION.incrementAndGet(),new Bake(materials,textures)));}
    public static net.minecraft.client.resources.model.BakedModel terrain(Object bakery,net.minecraft.client.resources.model.BakedModel empty){var publication=PENDING.getIfPresent(bakery);if(publication==null)throw new IllegalStateException("Canopy terrain bake not prepared");return new NativeCanopyTerrainModel(empty,publication.bake());}
    public static Bake currentBake(){Publication found=active;return found==null?null:found.bake;}
    @SubscribeEvent public static void reload(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event){
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener)manager->NativeCanopyHud.clear());
    }
    @SubscribeEvent public static synchronized void completed(ModelEvent.BakingCompleted event){Publication found=PENDING.getIfPresent(event.getModelBakery());PENDING.invalidate(event.getModelBakery());if(found!=null&&(active==null||found.generation>active.generation)){if(active!=null)active.bake.clear();active=found;}}
    @EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)
    public static final class WorldEvents {
        @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload event){if(event.getLevel().isClientSide()){Bake found=currentBake();if(found!=null)found.clear();}}
    }
    private record Key(String kind,int facing,int width,int mask,int roof,boolean centered,int depth,int scale,int shade,int tint,int mount,int motion,int hinge,int angle,int material,int layout,com.vandorlabs.persistence.CanopySettingsData.SideFinish side,boolean openable,boolean slide,double aspect,long pose){}
    public static final class Mesh implements CanopyEmission.Sink {
        private final float[] data;private final int[] colors;private final TextureAtlasSprite[] sprites;private final int[] directions;private TextureAtlasSprite sprite;private int count;
        private Mesh(int count,boolean chunk){data=new float[count*8];colors=new int[count];sprites=chunk?new TextureAtlasSprite[count/4]:null;directions=chunk?new int[count/4]:null;}
        public int vertices(){return count;}
        private int bytes(){return 96+data.length*4+colors.length*4+(sprites==null?0:64+sprites.length*16);}
        @Override public void quad(int direction){if(sprites!=null){sprites[count/4]=sprite;directions[count/4]=direction;}}
        @Override public void vertex(float x,float y,float z,float u,float v,int color,float nx,float ny,float nz){int at=count*8;data[at]=x;data[at+1]=y;data[at+2]=z;data[at+3]=u;data[at+4]=v;data[at+5]=nx;data[at+6]=ny;data[at+7]=nz;colors[count++]=color;}
        private List<BakedQuad> quads(){if(sprites==null||count==0)return List.of();var result=new ArrayList<BakedQuad>(count/4);for(int q=0;q<count/4;q++){int[] packed=new int[32];for(int vertex=0;vertex<4;vertex++){int source=(q*4+vertex)*8,at=vertex*8;packed[at]=Float.floatToRawIntBits(data[source]);packed[at+1]=Float.floatToRawIntBits(data[source+1]);packed[at+2]=Float.floatToRawIntBits(data[source+2]);packed[at+3]=colors[q*4+vertex];packed[at+4]=Float.floatToRawIntBits(data[source+3]);packed[at+5]=Float.floatToRawIntBits(data[source+4]);packed[at+7]=((byte)(data[source+5]*127)&255)|(((byte)(data[source+6]*127)&255)<<8)|(((byte)(data[source+7]*127)&255)<<16);}result.add(new BakedQuad(packed,-1,Direction.from3DDataValue(directions[q]),sprites[q],false,false));}return List.copyOf(result);}
        private void emit(PoseStack.Pose pose,VertexConsumer target,int light,int overlay){NativePreparedVertices.emit(data,colors,count,pose,target,light,overlay);}
    }
    public static final class Draw {
        private final Mesh body,pane;
        final List<NativeCanopyHud.Triangle> hud,sideDisplay;
        private final List<BakedQuad> solid,glass,all;
        private Draw(Mesh body,Mesh pane,List<NativeCanopyHud.Triangle> hud,List<NativeCanopyHud.Triangle> sideDisplay){
            this.hud=hud;this.sideDisplay=sideDisplay;this.body=body;this.pane=pane;
            solid=body.quads();glass=pane.quads();var combined=new ArrayList<BakedQuad>(solid.size()+glass.size());combined.addAll(solid);combined.addAll(glass);all=List.copyOf(combined);
        }
        public List<BakedQuad> terrain(boolean pane){return pane?glass:solid;}
        public List<BakedQuad> terrain(){return all;}
        public int bodyVertices(){return body.vertices();}public int paneVertices(){return pane.vertices();}
        public int bytes(){return 128+(hud.size()+sideDisplay.size())*400+body.bytes()+pane.bytes()+all.size()*672;}
        public double[] bounds(){double[] b={Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY};for(Mesh mesh:new Mesh[]{body,pane})for(int i=0;i<mesh.count;i++)for(int a=0;a<3;a++){double v=mesh.data[i*8+a];b[a]=Math.min(b[a],v);b[a+3]=Math.max(b[a+3],v);}return b;}
        public void emit(PoseStack.Pose pose,MultiBufferSource target,int light,int overlay,boolean body,boolean pane){if(body&&this.body.count>0)this.body.emit(pose,target.getBuffer(NativePanelPlaybackRenderer.frameRenderType(true)),light,overlay);if(pane&&this.pane.count>0)this.pane.emit(pose,target.getBuffer(NativePanelPlaybackRenderer.frameRenderType(true,false)),light,overlay);}
    }
    public static final class Bake {
        private static final int LIMIT=8*1024*1024;
        private final NativeFlatWallModel.Bake materials;
        private final Function<Material,TextureAtlasSprite> textures;
        private final LinkedHashMap<Key,Draw> draws=new LinkedHashMap<>(16,.75F,true);
        private static final class Binding {long pose;Key key;final int bytes;Binding(long pose,Key key,int bytes){this.pose=pose;this.key=key;this.bytes=bytes;}}
        private final IdentityHashMap<NativeCanopyRenderSnapshot,Binding> bindings=new IdentityHashMap<>();
        private final ArrayDeque<NativeCanopyRenderSnapshot> bindingOrder=new ArrayDeque<>();
        private int bytes,bindingBytes;private long builds;
        Bake(NativeFlatWallModel.Bake materials,Function<Material,TextureAtlasSprite> textures){this.materials=materials;this.textures=textures;}
        public synchronized int retainedBytes(){return bytes+bindingBytes;}
        public synchronized long builds(){return builds;}
        public synchronized void clear(){draws.clear();bindings.clear();bindingOrder.clear();bytes=bindingBytes=0;}
        private ProgrammableModel.MaterialSnapshot panel(int choice){return materials.surfaces.get(materials.index(choice));}
        private ProgrammableModel.MaterialSnapshot surface(CanopyFace face,int material){
            if(face.baseMaterial.equals("panel"))return panel(material);
            String name=face.material;
            if(!name.contains(":"))name="vandorlabs:canopy/"+name;
            else if(name.startsWith("vandorlabs:blocks/programmable_glass/low/"))name="vandorlabs:glass-palette/"+name.substring("vandorlabs:blocks/programmable_glass/low/".length());
            return new ProgrammableModel.MaterialSnapshot(textures.apply(new Material(TextureAtlas.LOCATION_BLOCKS,ResourceLocation.parse(name))),1,1);
        }
        private static CanopyEmission.Sprite sprite(ProgrammableModel.MaterialSnapshot material){var s=material.sprite();return new CanopyEmission.Sprite(s.getU0(),s.getU0()+(s.getU1()-s.getU0())*material.usedU(),s.getV0(),s.getV0()+(s.getV1()-s.getV0())*material.usedV());}
        private void emit(List<CanopyEmission.Prepared> faces,Mesh target,com.vandorlabs.persistence.CanopySettingsData settings,boolean chunk){
            for(var face:faces){
                var material=surface(face.source,settings.material(face.source.sideGlazing));
                target.sprite=material.sprite();
                CanopyEmission.emit(face,sprite(material),chunk,target);
            }
        }
        private static List<NativeCanopyHud.Triangle> display(List<CanopyFace> faces,NativeCanopyRenderSnapshot visual,double progress){
            var posed=new CanopyDrawingGeometry(faces,visual.kind(),visual.width(),visual.settings().data()).posed(progress,visual.centered());
            return NativeCanopyHud.triangles(posed,visual.facing());
        }
        public synchronized Draw draw(NativeCanopyRenderSnapshot visual,double progress){
            if(!Double.isFinite(progress))throw new IllegalArgumentException("Canopy cosmetic pose");
            var state=visual.settings().data();if(!(visual.kind().equals("canopy")||visual.kind().equals("long_canopy")||com.vandorlabs.persistence.CanopySettingsData.supports(visual.kind())&&state.openable))progress=0;
            long pose=Double.doubleToLongBits(progress);Binding binding=bindings.get(visual);
            if(binding!=null&&binding.pose==pose){Draw found=draws.get(binding.key);if(found!=null)return found;}
            var s=visual.settings().data();double aspect=s.material<0?1:panel(s.material).usedU()/panel(s.material).usedV();
            Key key=binding!=null&&binding.pose==pose?binding.key:new Key(visual.kind(),visual.facing(),visual.width(),visual.mask(),visual.roof(),visual.centered(),s.depth,s.scale,s.shade,s.tint,s.mount,s.motion,s.hinge,s.angle,s.material,s.textureLayout(),s.side,s.openable,s.slideForward,aspect,pose);
            Draw draw=draws.get(key);
            if(draw==null){
                var authored=NativeCanopyModels.builtin().geometry(visual.kind(),visual.width(),visual.mask(),visual.roof(),visual.centered(),s);
                boolean separateRoof=CanopyGlazing.separateRoof(visual.kind(),s.angle);
                boolean supportsDisplays=CanopyGlazing.supportsDisplays(visual.kind());
                boolean independent=supportsDisplays&&s.side!=null;
                int sideChoice=s.material(true);
                double sideAspect=independent&&sideChoice>=0?panel(sideChoice).usedU()/panel(sideChoice).usedV():aspect;
                var base=CanopyShapes.finish(authored,s,aspect,sideAspect,choice->"vandorlabs:blocks/"+ModernFinishCatalog.option(choice).id(),independent,separateRoof);
                var faces=new CanopyDrawingGeometry(base,visual.kind(),visual.width(),s).posed(progress,visual.centered());
                List<CanopyEmission.Prepared> body=new ArrayList<>(),pane=new ArrayList<>();
                for(var face:faces){
                    int choice=s.material(face.sideGlazing),tint=s.tint(face.sideGlazing);
                    var prepared=new CanopyEmission.Prepared(face,visual.facing(),CanopyEmission.opacity(face,choice,tint));
                    (CanopyEmission.translucent(face,choice,tint)?pane:body).add(prepared);
                }
                boolean chunk=visual.kind().equals("regular_canopy_glass");Mesh a=new Mesh(body.stream().mapToInt(CanopyEmission.Prepared::vertexCount).sum(),chunk),b=new Mesh(pane.stream().mapToInt(CanopyEmission.Prepared::vertexCount).sum(),chunk);
                emit(body,a,s,chunk);emit(pane,b,s,chunk);
                List<NativeCanopyHud.Triangle> main=List.of(),side=List.of();
                boolean mainInstrument=supportsDisplays&&com.vandorlabs.screen.VehicleInstrument.flightFace(s.material);
                boolean sideInstrument=independent&&com.vandorlabs.screen.VehicleInstrument.flightFace(sideChoice);
                if(mainInstrument||sideInstrument){
                    var projection=new CanopyHudSurface.Projection(authored,separateRoof,com.vandorlabs.persistence.CanopySettingsData.supports(visual.kind()));
                    if(mainInstrument)main=display(projection.faces(authored,false),visual,progress);
                    if(sideInstrument)side=display(projection.faces(authored,true),visual,progress);
                }
                draw=new Draw(a,b,main,side);builds++;if(draw.bytes()+128<=LIMIT){draws.put(key,draw);bytes+=draw.bytes()+128;}
            }
            if(binding==null){binding=new Binding(pose,key,512+s.channels.size()*32+visual.kind().length()*2);bindings.put(visual,binding);bindingOrder.addLast(visual);bindingBytes+=binding.bytes;}else{binding.pose=pose;binding.key=key;}
            while(bindings.size()>1024){var old=bindings.remove(bindingOrder.removeFirst());bindingBytes-=old.bytes;}
            while(bytes+bindingBytes>LIMIT&&!draws.isEmpty()){var old=draws.entrySet().iterator().next();bytes-=old.getValue().bytes()+128;draws.remove(old.getKey());}
            while(bytes+bindingBytes>LIMIT&&!bindingOrder.isEmpty()){var old=bindings.remove(bindingOrder.removeFirst());bindingBytes-=old.bytes;}
            return draw;
        }
    }
}
