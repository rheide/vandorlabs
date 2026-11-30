package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vandorlabs.neoforge.glass.*;
import com.vandorlabs.neoforge.shape.*;
import com.vandorlabs.neoforge.client.*;
import com.vandorlabs.render.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Inactive ordinary pane/selected-frame backend; authored default rails stay available to a terrain model. */
@EventBusSubscriber(modid="vandorlabs",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class NativeFlatGlassRenderer {
 private static final int BUDGET=8*1024*1024;
 private record Source(BakedModel model,List<BakedQuad> neutral){}
  private record Owned(Object key,int bytes,boolean defaults){}
 private record Pane(List<BakedQuad> quads,ProgrammableModel.MaterialSnapshot source,NativeMaterialPlayback.Material media,boolean opaque,RenderType staticLayer,RenderType liveLayer){}
 private record Draw(List<BakedQuad> frame,Pane pane,int bytes,boolean glowing){}
 /** Scalar/value lookup for world-free immutable publications; the reusable probe is never retained. */
 private static final class DrawKey {
  private NativeFlatGlassVisual visual;private int hash;
  DrawKey(){}DrawKey(NativeFlatGlassVisual visual){set(visual);}
  void set(NativeFlatGlassVisual value){visual=value;var g=value.settings().glass();var f=value.settings().frames();var pose=value.pose();int h=g.material;h=31*h+g.shade;h=31*h+g.tint;h=31*h+f.front;h=31*h+f.interior;h=31*h+f.exterior;h=31*h+value.settings().playback().hashCode();h=31*h+(pose.rotated?1:0);h=31*h+pose.depth;h=31*h+pose.size;h=31*h+value.layout().hashCode();h=31*h+value.authoredMask();h=31*h+value.frameMask();h=31*h+Objects.hashCode(value.contact());h=31*h+value.contactFacing().ordinal();h=31*h+Double.hashCode(value.contactNear());hash=31*h+(value.inert()?1:0);}
  void clear(){visual=null;hash=0;}
  @Override public int hashCode(){return hash;}
  @Override public boolean equals(Object other){if(this==other)return true;if(!(other instanceof DrawKey key))return false;var a=visual;var b=key.visual;if(a==b)return true;if(a==null||b==null)return false;return a.settings().same(b.settings())&&a.pose().rotated==b.pose().rotated&&a.pose().depth==b.pose().depth&&a.pose().size==b.pose().size&&a.layout().equals(b.layout())&&a.authoredMask()==b.authoredMask()&&a.frameMask()==b.frameMask()&&Objects.equals(a.contact(),b.contact())&&a.contactFacing()==b.contactFacing()&&Double.doubleToLongBits(a.contactNear())==Double.doubleToLongBits(b.contactNear())&&a.inert()==b.inert();}
 }

 public static final class Bake {
  private final Map<String,Source> sources;private NativeFlatWallModel.Bake materials;private final Function<Material,TextureAtlasSprite> textures;private final ResourceManager resources;
  @SuppressWarnings("unchecked")private final List<BakedQuad>[] defaults=new List[3*3*2*256];private final Map<DrawKey,Draw> draws=new HashMap<>();private final DrawKey lookup=new DrawKey();private final ArrayDeque<Owned> order=new ArrayDeque<>();private int bytes;private long builds;
  Bake(Map<ModelResourceLocation,BakedModel> models,Function<Material,TextureAtlasSprite> textures,NativeFlatWallModel.Bake materials,ResourceManager resources){this.materials=materials;this.textures=textures;this.resources=resources;var sources=new HashMap<String,Source>();for(String id:NativeFlatGlassAssets.models()){var model=Objects.requireNonNull(models.get(ModelResourceLocation.standalone(ResourceLocation.parse(id))),id);List<BakedQuad> neutral=null;if(NativeDoorArtwork.isStatic(model)){if(NativeDoorArtwork.canonicalGeometry(id,resources))neutral=NativeDoorArtwork.quads(id,model);else{var quads=new ArrayList<BakedQuad>();for(Direction side:new Direction[]{null,Direction.DOWN,Direction.UP,Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST})quads.addAll(model.getQuads(null,side,RandomSource.create(42),ModelData.EMPTY,null));neutral=NativeDoorArtwork.content(quads);}}sources.put(id,new Source(model,neutral));}this.sources=Map.copyOf(sources);}
  private record CornerMesh(CornerGlassGeometry geometry,List<BakedQuad> source){}
  private final com.google.common.cache.Cache<CornerMesh,List<BakedQuad>> cornerMeshes=com.google.common.cache.CacheBuilder.newBuilder()
      .maximumWeight(BUDGET/4).weigher((CornerMesh key,List<BakedQuad> quads)->cost(quads)).build();
  List<BakedQuad> corner(CornerGlassGeometry geometry,List<BakedQuad> source){
   if(source.isEmpty())return source;
   var key=new CornerMesh(geometry,source);
   var found=cornerMeshes.getIfPresent(key);
   if(found!=null)return found;
   var result=source.stream().flatMap(quad->projectCorner(quad,geometry).stream()).toList();
   cornerMeshes.put(key,result);
   return result;
  }
  /** The flat glass quad bent onto the bevel by the shared corner geometry. */
  static List<BakedQuad> projectCorner(BakedQuad quad,CornerGlassGeometry geometry){
   int[] source=quad.getVertices();int stride=source.length/4;
   double[][] input=new double[4][];
   for(int i=0;i<4;i++){int at=i*stride;input[i]=new double[]{Float.intBitsToFloat(source[at]),Float.intBitsToFloat(source[at+1]),Float.intBitsToFloat(source[at+2]),
     Float.intBitsToFloat(source[at+4]),Float.intBitsToFloat(source[at+5])};}
   var clipped=geometry.projectQuad(input);
   var result=new java.util.ArrayList<BakedQuad>(clipped.size()/4);
   for(int q=0;q+4<=clipped.size();q+=4){
    int[] data=source.clone();float[][] vertices=new float[4][3];
    for(int i=0;i<4;i++){
     double[] v=clipped.get(q+i);int at=i*stride;
     for(int axis=0;axis<3;axis++){vertices[i][axis]=(float)v[axis];data[at+axis]=Float.floatToRawIntBits(vertices[i][axis]);}
     data[at+4]=Float.floatToRawIntBits((float)v[3]);data[at+5]=Float.floatToRawIntBits((float)v[4]);
    }
    var a=new org.joml.Vector3f(vertices[1]).sub(new org.joml.Vector3f(vertices[0]));
    var b=new org.joml.Vector3f(vertices[2]).sub(new org.joml.Vector3f(vertices[0]));
    var normal=a.cross(b);Direction face=quad.getDirection();
    if(normal.lengthSquared()>1E-10F){
     normal.normalize();face=Direction.getNearest(normal.x,normal.y,normal.z);
     int packed=((int)(normal.x*127)&255)|(((int)(normal.y*127)&255)<<8)|(((int)(normal.z*127)&255)<<16);
     for(int i=0;i<4;i++)data[i*stride+7]=packed;
    }
    result.add(new BakedQuad(data,quad.getTintIndex(),face,quad.getSprite(),quad.isShade(),quad.hasAmbientOcclusion()));
   }
   return result;
  }
  private static int cost(List<BakedQuad> values){long cost=96;for(var q:values)cost+=96L+q.getVertices().length*4L;return (int)Math.min(Integer.MAX_VALUE,cost);}
  private void retain(Object key,int cost,boolean defaults){bytes+=cost;order.addLast(new Owned(key,cost,defaults));while(bytes>BUDGET&&!order.isEmpty()){var old=order.removeFirst();bytes-=old.bytes;if(old.defaults)this.defaults[(Integer)old.key]=null;else draws.remove((DrawKey)old.key);}}
  private static BakedQuad rotate(BakedQuad q){int[] data=q.getVertices().clone();int stride=data.length/4;for(int v=0;v<4;v++){int at=v*stride;float x=Float.intBitsToFloat(data[at]),z=Float.intBitsToFloat(data[at+2]);data[at]=Float.floatToRawIntBits(1-z);data[at+2]=Float.floatToRawIntBits(x);int normal=data[at+7],nx=(byte)normal,nz=(byte)(normal>>>16);data[at+7]=(normal&0xff00ff00)|((-nz)&255)|((nx&255)<<16);}Direction face=q.getDirection().getAxis().isHorizontal()?q.getDirection().getClockWise():q.getDirection();return new BakedQuad(data,q.getTintIndex(),face,q.getSprite(),q.isShade(),q.hasAmbientOcclusion());}
  public synchronized List<BakedQuad> authored(FlatGlassPolicy.Pose pose,int mask){int key=(((pose.size*3+pose.depth)*2+(pose.rotated?1:0))<<8)|mask;var found=defaults[key];if(found!=null)return found;var quads=new ArrayList<BakedQuad>();boolean cache=true;for(var part:NativeFlatGlassAssets.frame(pose,mask)){var source=sources.get(part.model());var selected=source.neutral;if(selected==null){cache=false;var values=new ArrayList<BakedQuad>();for(Direction side:new Direction[]{null,Direction.DOWN,Direction.UP,Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST})values.addAll(source.model.getQuads(null,side,RandomSource.create(42),ModelData.EMPTY,null));selected=NativeDoorArtwork.content(values);}for(var q:selected)quads.add(part.y()==90?rotate(q):q);}found=List.copyOf(quads);builds++;int cost=cost(found)+96;if(cache&&cost<=BUDGET){defaults[key]=found;retain(key,cost,true);}return found;}
  private ProgrammableModel.MaterialSnapshot surface(int choice){var preview=com.vandorlabs.neoforge.door.NativeDoorAssets.preview(choice);var entry=ModernFinishCatalog.option(choice);if(preview!=entry){var sprite=textures.apply(new Material(TextureAtlas.LOCATION_BLOCKS,ResourceLocation.parse(preview.texture())));float u=preview.u(),v=preview.v();if(sprite.contents() instanceof NativeDoorSpriteSource.Contents c){u=c.usedU();v=c.usedV();}return new ProgrammableModel.MaterialSnapshot(sprite,u,v);}var source=materials.surfaces.get(choice);if(source!=null)return source;var custom=NativeBlockMaterials.material(choice);if(custom!=null)return new ProgrammableModel.MaterialSnapshot(custom.lower(),1,1);return materials.surfaces.getOrDefault(ModernFinishCatalog.storedChoice(choice),materials.surfaces.get(0));}
  private NativePanelQuads.Material palette(int shade,int tint){String name=com.vandorlabs.tiles.GlassTextures.texture(shade,1,tint).substring("vandorlabs:blocks/programmable_glass/low/".length());return new NativePanelQuads.Material(new ProgrammableModel.MaterialSnapshot(textures.apply(new Material(TextureAtlas.LOCATION_BLOCKS,ResourceLocation.parse("vandorlabs:glass-palette/"+name))),1,1));}
  private NativePanelQuads.Material interior(int choice){if(choice<0)return materials.originalMetal;var selected=materials.interiors.get(choice);return selected==null?new NativePanelQuads.Material(surface(choice)):selected;}
  synchronized Draw draw(NativeFlatGlassVisual visual){Draw found;try{lookup.set(visual);found=draws.get(lookup);}finally{lookup.clear();}if(found!=null)return found;var g=visual.settings().glass();var f=visual.settings().frames();var media=g.material<0?null:materials.playback(g.material);var glass=g.material<0?palette(g.shade,g.tint):new NativePanelQuads.Material(media==null?surface(g.material):materials.surfaces.get(0));var rail=f.front<0?materials.originalGlassRail:materials.glassRails.getOrDefault(f.front,new NativePanelQuads.Material(surface(f.front)));var inner=interior(f.interior);var outer=interior(f.exteriorChoice());List<BakedQuad> frame=List.of(),pane;boolean opaque=GlassRenderPolicy.opaque(g.tint);float opacity=GlassRenderPolicy.opacity(g.material,g.tint);double aspect=media==null?glass.surface().usedU()/glass.surface().usedV():media.aspect();
   if(visual.contact()!=null){var layout=visual.materialLayout();var corner=visual.contact().corner();boolean bar=corner.frontArm!=null&&corner.backArm!=null&&Math.abs(corner.frontArm-corner.backArm)<1E-7&&corner.straightLeft!=corner.straightRight;if(bar){var panes=new ArrayList<BakedQuad>();var frames=new ArrayList<BakedQuad>();for(int role=0;role<2;role++){panes.addAll(NativePanelQuads.flatGlassBarPart(visual.contactFacing(),visual.contactNear(),corner,corner.frontArm,role,false,glass,rail,inner,outer,g.material<0?0:g.textureLayout(),layout,opacity,aspect,g.material>=0));if(g.framed)frames.addAll(NativePanelQuads.flatGlassBarPart(visual.contactFacing(),visual.contactNear(),corner,corner.frontArm,role,true,glass,rail,inner,outer,0,layout,1,aspect,false));}pane=List.copyOf(panes);frame=List.copyOf(frames);}else{pane=NativePanelQuads.flatGlassCornerPane(visual.contactFacing(),visual.contactNear(),corner,glass,g.material<0?0:g.textureLayout(),layout,opacity,aspect,g.material>=0);if(g.framed)frame=NativePanelQuads.flatGlassCornerFrame(visual.contactFacing(),visual.contactNear(),corner,glass,rail,inner,outer);}}
   else{pane=g.material<0?NativePanelQuads.flatGlassBuiltin(visual.facing(),visual.pose().depth,glass,opacity):NativePanelQuads.flatGlassReplacement(visual.facing(),visual.pose().depth,glass,g.textureLayout(),visual.layout(),opacity,aspect);if(g.framed&&visual.selectedFrame()){var entry=ModernFinishCatalog.option(f.front);boolean selected=f.front>=0,border=selected&&entry.frame()!=null&&entry.frame().border();double[] widths=selected?NativeTrapdoorFrameBorders.read(resources,entry).fractions():new double[]{1D/16,1D/16,1D/16,1D/16};frame=NativePanelQuads.flatGlassSelectedFrame(visual.facing(),visual.pose().depth,visual.frameMask(),selected,border,widths,selected&&entry.frame()!=null?entry.frame().aspect():1,rail,inner,outer,selected?new NativePanelQuads.Material(surface(f.front)):null);}}
   var source=glass.surface();var projection=new Pane(pane,source,media,opaque,opaque?Layers.OPAQUE_PANE:Layers.PANE,media==null?null:NativeFlatGlassLayers.media(media.texture(visual.settings().playback().mode()),opaque));int cost=cost(frame)+cost(pane)+512;boolean glow=visual.settings().frameLight()>0;found=new Draw(frame,projection,cost,glow);builds++;if(cost<=BUDGET){var key=new DrawKey(visual);draws.put(key,found);retain(key,cost,false);}return found;
  }
  public synchronized long retainedBytes(){return bytes;}public synchronized long builds(){return builds;}public synchronized void clear(){Arrays.fill(defaults,null);draws.clear();lookup.clear();order.clear();cornerMeshes.invalidateAll();bytes=0;}
 }
 private record Prepared(long generation,Bake bake){}
 private static final AtomicLong GENERATION=new AtomicLong();private static final com.google.common.cache.Cache<Object,Prepared> PENDING=com.google.common.cache.CacheBuilder.newBuilder().weakKeys().maximumSize(2).build();private static volatile Prepared active;
 public static Bake prepare(Object bakery,Map<ModelResourceLocation,BakedModel> models,Function<Material,TextureAtlasSprite> textures,NativeFlatWallModel.Bake materials,ResourceManager resources){if(!NativeFlatGlassResources.active())return null;var bake=new Bake(models,textures,materials,resources);PENDING.put(bakery,new Prepared(GENERATION.incrementAndGet(),bake));return bake;}
 @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST) public static synchronized void completed(ModelEvent.BakingCompleted event){var ready=PENDING.getIfPresent(event.getModelBakery());PENDING.invalidate(event.getModelBakery());if(ready!=null&&(active==null||ready.generation>active.generation)){if(ready.bake.materials==null)ready.bake.materials=NativePanelPlaybackRenderer.currentBake();if(ready.bake.materials!=null)active=ready;}}
 @SubscribeEvent public static void shaders(net.neoforged.neoforge.client.event.RegisterShadersEvent event)throws java.io.IOException {if(NativeFlatGlassResources.active())NativeFlatGlassLayers.shaders(event);}
 public static Bake currentBake(){return active==null?null:active.bake;}
 private static final class Layers {static final RenderType PANE=NativePanelPlaybackRenderer.renderType(TextureAtlas.LOCATION_BLOCKS,false),OPAQUE_PANE=NativePanelPlaybackRenderer.renderType(TextureAtlas.LOCATION_BLOCKS,true);}
 @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)public static void buffers(net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent event){if(NativeFlatGlassResources.active()){event.registerRenderBuffer(Layers.PANE);NativeFlatGlassLayers.buffers(event);}}
 public static RenderType renderAt(Bake bake,NativeFlatGlassVisual visual,PoseStack poses,MultiBufferSource buffers,int light,int overlay){var draw=bake.draw(visual);if(!draw.frame.isEmpty())NativePanelPlaybackRenderer.emit(draw.frame,bake.materials.surfaces.get(0),null,PanelPlayback.DEFAULT,0,poses.last(),buffers.getBuffer(visual.contact()==null?NativeFlatGlassLayers.FRAME:NativePanelPlaybackRenderer.frameRenderType()),draw.glowing&&visual.contact()==null?(light&0xffff0000)|240:light,overlay);var pane=draw.pane;var playback=visual.settings().playback();var layer=pane.media!=null?pane.liveLayer:pane.staticLayer;NativePanelPlaybackRenderer.emit(pane.quads,pane.source,pane.media,playback,NativeMaterialPlayback.tick(),poses.last(),buffers.getBuffer(layer),draw.glowing&&visual.settings().glass().framed&&visual.settings().glass().material>=0&&pane.opaque?(light&0xffff0000)|240:light,overlay);return layer;}
 public static void renderCornerAt(Bake bake,NativeGlassEntity owner,NativeCornerGlassBlock block,PoseStack poses,
          MultiBufferSource buffers,int light,int overlay){
  if(owner.inert())return;
  var settings=owner.settings();
  int mask=block.frameMask(owner);
  var pose=new FlatGlassPolicy.Pose(false,0,settings.glass().size);
  var visual=new NativeFlatGlassVisual(settings,pose,NativePanelLayout.UNIT,mask,mask,null,Direction.NORTH,6,false);
  var geometry=block.projection(owner.getBlockState());
  var draw=bake.draw(visual);
  var source=visual.authoredFrame()?bake.authored(pose,mask):draw.frame;
  if(!source.isEmpty())NativePanelPlaybackRenderer.emit(bake.corner(geometry,source),bake.materials.surfaces.get(0),null,
          PanelPlayback.DEFAULT,0,poses.last(),buffers.getBuffer(NativeFlatGlassLayers.FRAME),
          draw.glowing?(light&0xffff0000)|240:light,overlay);
  var pane=draw.pane;
  NativePanelPlaybackRenderer.emit(bake.corner(geometry,pane.quads),pane.source,pane.media,settings.playback(),
          NativeMaterialPlayback.tick(),poses.last(),buffers.getBuffer(pane.media!=null?pane.liveLayer:pane.staticLayer),light,overlay);
 }
 @EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)public static final class Lifecycle {@SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload event){if(event.getLevel().isClientSide()){var bake=currentBake();if(bake!=null)bake.clear();}}}
 private NativeFlatGlassRenderer(){}
}
