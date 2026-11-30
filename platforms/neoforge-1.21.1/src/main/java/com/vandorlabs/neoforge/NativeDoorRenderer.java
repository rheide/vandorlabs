package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.*;
import com.vandorlabs.animation.*;
import com.vandorlabs.neoforge.door.*;
import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.render.*;
import java.util.*;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

/** Door body, pane, shutter, and control pad rendering. */
@EventBusSubscriber(modid="vandorlabs",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class NativeDoorRenderer implements BlockEntityRenderer<NativeProgrammableDoorEntity> {
 private static final int BUDGET=16*1024*1024;
 private record PartKey(String model,int face,int layout,int front,int inner,int glass,int shade,int tint,int glassLayout,double scale,double scaleY,DoorPanelSplit split,boolean mirror){}
 private record Part(NativeDoorMesh mesh,boolean opaque,boolean pane,NativeDoorMesh[] panels){int bytes(){return 128+(panels==null?mesh.retainedBytes():Arrays.stream(panels).mapToInt(NativeDoorMesh::retainedBytes).sum());}}
 private record Draw(Part fixed,Part leaf,Part pane,NativeDoorMesh pad,int cost){}
 private record DrawKey(NativeProgrammableDoorEntity.Visual visual,int columns,int rows){}
 private record Draws(Draw first,Draw second,int cost){}
 private record Base(List<net.minecraft.client.renderer.block.model.BakedQuad> quads,String particle){}
 public static final class Bake {
  private final Function<String,BakedModel> models;private final Map<String,TextureAtlasSprite> textures;private final NativeFlatWallModel.Bake materials;private final NativeReaderRenderer.Bake readers;
  private final com.google.common.cache.Cache<String,Base> bases=com.google.common.cache.CacheBuilder.newBuilder().maximumWeight(BUDGET).weigher((String id,Base value)->128+id.length()*2+value.quads.stream().mapToInt(q->96+q.getVertices().length*4).sum()).build();
  private final com.google.common.cache.Cache<PartKey,Part> parts=com.google.common.cache.CacheBuilder.newBuilder().maximumWeight(BUDGET).weigher((PartKey key,Part value)->256+key.model.length()*2+value.bytes()).build();
  private final IdentityHashMap<NativeProgrammableDoorEntity.Visual,Draws[]> snapshots=new IdentityHashMap<>();private final ArrayDeque<DrawKey> order=new ArrayDeque<>();private int retained;private long meshesBuilt;
  private final NativeDoorMesh[][][] pads=new NativeDoorMesh[2][2][2];
  private final NativeIrisDoorArtwork irisArtwork=new NativeIrisDoorArtwork();
  Bake(Function<String,BakedModel> models,Function<Material,TextureAtlasSprite> textures,NativeFlatWallModel.Bake materials){var selected=new HashMap<String,BakedModel>();for(String id:NativeDoorAssets.models())selected.put(id,Objects.requireNonNull(models.apply(id),id));for(String id:com.vandorlabs.neoforge.credentials.NativeReaderAssets.models())selected.put(id,Objects.requireNonNull(models.apply(id),id));this.models=Map.copyOf(selected)::get;
   var sprites=new HashMap<String,TextureAtlasSprite>();for(var descriptor:NativeDoorAssets.textures())sprites.put(descriptor.id(),textures.apply(new Material(TextureAtlas.LOCATION_BLOCKS,ResourceLocation.parse(descriptor.id()))));for(int shade=0;shade<com.vandorlabs.tiles.GlassTextures.IDS.length;shade++)for(int tint=0;tint<4;tint++){String name=com.vandorlabs.tiles.GlassTextures.texture(shade,1,tint).substring("vandorlabs:blocks/programmable_glass/low/".length()),id="vandorlabs:glass-palette/"+name;sprites.put(id,textures.apply(new Material(TextureAtlas.LOCATION_BLOCKS,ResourceLocation.parse(id))));}this.textures=Map.copyOf(sprites);this.materials=materials;this.readers=new NativeReaderRenderer.Bake(this.models,textures);TextureAtlasSprite buttons=sprite("vandorlabs:door-artwork/blocks/control_buttons"),wall=sprite("vandorlabs:door-artwork/blocks/dark_wall_panel");for(int sliding=0;sliding<2;sliding++)for(int far=0;far<2;far++)for(int side=0;side<2;side++)pads[sliding][far][side]=NativeDoorMesh.numericPad(buttons,wall,sliding!=0,far!=0,side==0?SpaceDoorControlPanel.Side.LEFT:SpaceDoorControlPanel.Side.RIGHT);}
  private TextureAtlasSprite sprite(String id){return Objects.requireNonNull(textures.get(id),id);}
  private ProgrammableModel.MaterialSnapshot material(int choice,boolean fullDoor){
   if(fullDoor){var entry=NativeDoorAssets.preview(choice);if(NativeDoorAssets.texture(entry.texture())!=null)return new ProgrammableModel.MaterialSnapshot(sprite(entry.texture()),entry.u(),entry.v());}
   var found=materials.surfaces.get(choice);if(found==null)found=materials.surfaces.get(ModernFinishCatalog.storedChoice(choice));return found==null?materials.surfaces.get(0):found;
  }
  ProgrammableModel.MaterialSnapshot irisFace(NativeDoorSettings settings){
   int choice=settings.faceTexture();
   if(choice<0||!ModernFinishCatalog.validChoice(choice)
       ||choice>=com.vandorlabs.tiles.MaterialChoicePolicy.CUSTOM_BASE&&!materials.surfaces.containsKey(choice))
    choice=NativeDoorAssets.stockChoice(settings.door().design);
   return material(choice<0?0:choice,true);
  }
  ProgrammableModel.MaterialSnapshot irisFrame(int choice,boolean wall){
   if(choice<0)return null;
   var material=(wall?materials.interiors:materials.glassRails).get(choice);
   return material==null?null:material.surface();
  }
  private Base base(String id){var cached=bases.getIfPresent(id);if(cached!=null)return cached;var model=Objects.requireNonNull(models.apply(id),id);java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> quads;
   if(NativeDoorArtwork.canonicalGeometry(id,Minecraft.getInstance().getResourceManager()))quads=NativeDoorArtwork.quads(id,model);else if(NativeDoorArtwork.isStatic(model)){var active=new ArrayList<net.minecraft.client.renderer.block.model.BakedQuad>();for(Direction side:Direction.values())active.addAll(model.getQuads(null,side,net.minecraft.util.RandomSource.create(0),net.neoforged.neoforge.client.model.data.ModelData.EMPTY,null));active.addAll(model.getQuads(null,null,net.minecraft.util.RandomSource.create(0),net.neoforged.neoforge.client.model.data.ModelData.EMPTY,null));quads=NativeDoorArtwork.content(active);}else quads=null;
   if(quads==null){var fallback=NativeDoorCanonicalBake.model(id,material->textures.getOrDefault(material.texture().toString(),model.getParticleIcon()));quads=NativeDoorArtwork.quads(id,fallback);}var value=new Base(quads,model.getParticleIcon().contents().name().getPath());bases.put(id,value);return value;}
  private static String model(NativeDoorSettings settings,boolean paired,boolean right,int part){var d=settings.door();return "vandorlabs:item/detailed_doors/low/"+SpaceDoorModels.modelId(d.design,d.sliding,d.framed)+(paired?"_paired":"")+(right?"_right_":"_left_")+(part==0?"fixed":part==1?"leaf":"glass")+(!d.sliding&&!d.hinges&&part!=2?"_no_hinges":"");}
  private Part part(NativeDoorSettings settings,boolean paired,boolean right,int part,double scale,int columns,int rows){
   var g=settings.glass();boolean reactor=settings.faceTexture()>=0&&ModernFinishCatalog.option(settings.faceTexture()).id().equals("utility_door_reactor");boolean company=settings.faceTexture()>=0&&NativeDoorArtworkPolicy.artwork(settings.faceTexture()).light();String id=model(settings,paired,right,part==2&&(company||reactor)?1:part);boolean mirror=(part==1||reactor&&part==2)&&settings.faceTexture()>=0&&NativeDoorArtworkPolicy.mirror(settings.faceTexture(),right&&(paired||scale>1),com.vandorlabs.neoforge.client.NativeBlockMaterials.material(settings.faceTexture())!=null);
   var key=new PartKey(id,part==1||reactor&&part==2?settings.faceTexture():-1,settings.textureLayout(),part==0?settings.frames().front:-1,part<2?settings.frames().interior:-1,part==2?g.material:NativeDoorGlass.ORIGINAL,part==2?g.shade:0,part==2?g.tint:1,part==2?g.layout:0,scale*columns,scale*rows,scale>1&&settings.door().sliding&&part!=0?DoorPanelSplit.forDirection(settings.door().direction):null,mirror);var found=parts.getIfPresent(key);if(found!=null)return found;boolean opaque=part!=2||!company&&(reactor||g.material!=NativeDoorGlass.ORIGINAL)&&GlassRenderPolicy.opaque(g.tint);
   List<BakedQuad> quads;
   if(part!=0&&settings.textureLayout()==TextureLayoutMode.TILE&&(columns>1||rows>1)){
    var destination=leafBounds(settings,paired,right);
    var tiled=new ArrayList<BakedQuad>();
    for(int hand=0;hand<2;hand++){
     boolean artworkRight=hand==1;
     var artwork=mapped(settings,paired,artworkRight,part,scale,1,1);
     var source=leafBounds(settings,paired,artworkRight);
     for(int column=0;column<columns;column++)if(JoinedDoorTiles.rightArtwork(right,columns,column)==artworkRight)
      for(int row=0;row<rows;row++)NativeDoorMaterials.appendTile(tiled,artwork,source,destination,column,row,columns,rows);
    }
    quads=tiled;
   }else quads=mapped(settings,paired,right,part,scale,columns,rows);
   NativeDoorMesh[] panels=null;NativeDoorMesh mesh=null;if(key.split!=null){var clipped=NativeDoorXPanels.build(quads,right,part==1,key.split);panels=new NativeDoorMesh[clipped.length];for(int i=0;i<clipped.length;i++)panels[i]=NativeDoorMesh.prepareMappedQuads(clipped[i],false);}else mesh=NativeDoorMesh.prepareMappedQuads(quads,false);var result=new Part(mesh,opaque,part==2,panels);parts.put(key,result);meshesBuilt++;return result;
  }
  private double[] leafBounds(NativeDoorSettings settings,boolean paired,boolean right){
   return NativeDoorMaterials.bounds(base(model(settings,paired,right,1)).quads,q->true);
  }
  private List<BakedQuad> mapped(NativeDoorSettings settings,boolean paired,boolean right,int part,double scale,int columns,int rows){
   var g=settings.glass();boolean reactor=settings.faceTexture()>=0&&ModernFinishCatalog.option(settings.faceTexture()).id().equals("utility_door_reactor");boolean company=settings.faceTexture()>=0&&NativeDoorArtworkPolicy.artwork(settings.faceTexture()).light();String id=model(settings,paired,right,part==2&&(company||reactor)?1:part);boolean mirror=(part==1||reactor&&part==2)&&settings.faceTexture()>=0&&NativeDoorArtworkPolicy.mirror(settings.faceTexture(),right&&(paired||scale>1),com.vandorlabs.neoforge.client.NativeBlockMaterials.material(settings.faceTexture())!=null);
   var source=base(id);var quads=source.quads;
   if(reactor&&part!=0){ProgrammableModel.MaterialSnapshot target;if(part==1)target=material(settings.faceTexture(),true);else if(g.material>=0)target=material(g.material,false);else{String name=com.vandorlabs.tiles.GlassTextures.texture(g.shade,1,g.tint).substring("vandorlabs:blocks/programmable_glass/low/".length());target=new ProgrammableModel.MaterialSnapshot(sprite("vandorlabs:glass-palette/"+name),1,1);}quads=NativeDoorMaterials.reactor(quads,part==2,target,materials.originalMetal.surface(),g,mirror,scale);}
   else if(part==2){if(company)quads=NativeDoorMaterials.companyGlass(quads,new ProgrammableModel.MaterialSnapshot(sprite("vandorlabs:door-artwork/blocks/space_doors/low/glass_tile"),1,1));else if(g.material!=NativeDoorGlass.ORIGINAL){ProgrammableModel.MaterialSnapshot target;if(g.material<0){String name=com.vandorlabs.tiles.GlassTextures.texture(g.shade,1,g.tint).substring("vandorlabs:blocks/programmable_glass/low/".length());target=new ProgrammableModel.MaterialSnapshot(sprite("vandorlabs:glass-palette/"+name),1,1);}else target=material(g.material,false);quads=NativeDoorMaterials.glass(quads,settings,scale*columns,scale*rows,target);if(scale>1)lastGlassScale=new double[]{scale*columns,scale*rows};}}
   else if(part==1&&settings.faceTexture()>=0)quads=NativeDoorMaterials.face(quads,settings,material(settings.faceTexture(),true),mirror,scale*columns,scale*rows);
   else quads=NativeDoorMaterials.frame(quads,source.particle,settings,part,scale,materials);
   return quads;
  }
  private Draw build(NativeDoorSettings cfg,boolean paired,boolean right,SpaceDoorControlPanel.Side side,double scale,int columns,int rows){
   Part fixed=cfg.diagonalFrame()||cfg.iris()&&!cfg.fullIris()?null:part(cfg,paired,right,0,scale,columns,rows);
   Part leaf=cfg.iris()?null:part(cfg,paired,right,1,scale,columns,rows),pane=null;
   boolean glass=cfg.faceTexture()<0&&(cfg.door().design==0||cfg.door().design==5||cfg.door().design==6||cfg.door().design==11||cfg.door().design==15||cfg.door().design==16||cfg.door().design==29);
   if(!cfg.iris()&&(glass||cfg.faceTexture()>=0&&(ModernFinishCatalog.option(cfg.faceTexture()).id().equals("utility_door_reactor")||NativeDoorArtworkPolicy.artwork(cfg.faceTexture()).light())))
    pane=part(cfg,paired,right,2,scale,columns,rows);
   NativeDoorMesh pad=side==SpaceDoorControlPanel.Side.NONE?null:pads[cfg.door().sliding?1:0][cfg.depth()==2?1:0][side==SpaceDoorControlPanel.Side.LEFT?0:1];
   int cost=1024+(fixed==null?0:fixed.bytes())+(leaf==null?0:leaf.bytes())+(pane==null?0:pane.bytes());
   return new Draw(fixed,leaf,pane,pad,cost);
  }
  private Draw draw(NativeProgrammableDoorEntity.Visual visual){return draw(visual,false);}
  private Draw draw(NativeProgrammableDoorEntity.Visual visual,boolean right){return draw(visual,right,1,1);}
  private Draw draw(NativeProgrammableDoorEntity.Visual visual,boolean right,int columns,int rows){
   int slot=columns*3+rows;var slots=snapshots.get(visual);var cached=slots==null?null:slots[slot];
   if(cached==null){
    var cfg=visual.settings();Draw first,second=null;
    if(visual.large()){
     boolean controls=visual.side()!=SpaceDoorControlPanel.Side.NONE&&cfg.panelMode()>0;
     first=build(cfg,true,false,controls&&!cfg.door().sliding?SpaceDoorControlPanel.Side.LEFT:SpaceDoorControlPanel.Side.NONE,1.5,columns,rows);
     second=build(cfg,true,true,controls&&cfg.door().sliding?SpaceDoorControlPanel.Side.RIGHT:SpaceDoorControlPanel.Side.NONE,1.5,columns,rows);
    }else{var state=visual.state();first=build(cfg,state.getValue(NativeProgrammableDoorBlock.PAIRED),state.getValue(NativeProgrammableDoorBlock.HINGE)==DoorHingeSide.LEFT,visual.side(),1,columns,rows);}
    int cost=1152+first.cost+(second==null?0:second.cost);cached=new Draws(first,second,cost);
    while(!order.isEmpty()&&(retained+cost>BUDGET||snapshots.size()>=1024)){
     var old=order.removeFirst();var entries=snapshots.get(old.visual());int index=old.columns()*3+old.rows();retained-=entries[index].cost;entries[index]=null;
     boolean empty=true;for(var value:entries)if(value!=null){empty=false;break;}if(empty)snapshots.remove(old.visual());
    }
    if(cost<=BUDGET){snapshots.computeIfAbsent(visual,key->new Draws[9])[slot]=cached;order.addLast(new DrawKey(visual,columns,rows));retained+=cost;}
   }
   return visual.large()&&right?cached.second:cached.first;
  }

  long snapshotBytes(){return retained;}
  long meshBuilds(){return meshesBuilt;}
 }
 private record Prepared(long generation,Bake bake){}
 private static final java.util.concurrent.atomic.AtomicLong GENERATION=new java.util.concurrent.atomic.AtomicLong();
 /** Shared reader frames follow the completed atlas generation, including resource reload. */
 public static NativeReaderRenderer.Bake currentReaderBake(){var current=active;return current==null?null:current.bake.readers;}
 private static final com.google.common.cache.Cache<Object,Prepared> PENDING=com.google.common.cache.CacheBuilder.newBuilder().weakKeys().maximumSize(2).build();private static volatile Prepared active;
 static void prepare(Object bakery,Map<ModelResourceLocation,BakedModel> models,Function<Material,TextureAtlasSprite> textures,NativeFlatWallModel.Bake materials){if(!BuiltInRegistries.BLOCK.containsKey(ResourceLocation.fromNamespaceAndPath("vandorlabs",NativeDoorSettings.ORDINARY_ID))&&!BuiltInRegistries.BLOCK.containsKey(ResourceLocation.fromNamespaceAndPath("vandorlabs",NativeDoorSettings.LARGE_ID))&&!"true".equals(System.getenv("VANDOR_DOOR_RENDER_CHECK"))&&!"true".equals(System.getenv("VANDOR_LARGE_DOOR_RENDER_CHECK")))return;PENDING.put(bakery,new Prepared(GENERATION.incrementAndGet(),new Bake(id->models.get(ModelResourceLocation.standalone(ResourceLocation.parse(id))),textures,materials)));}
 @SubscribeEvent public static synchronized void completed(ModelEvent.BakingCompleted event){var prepared=PENDING.getIfPresent(event.getModelBakery());PENDING.invalidate(event.getModelBakery());if(prepared!=null&&(active==null||prepared.generation>active.generation)){NativeDoorTerrain.clear();active=prepared;}}
 private static final VisualClock CLOCK=new VisualClock();private static final Map<Object,LinkedHashMap<BlockPos,DoorAnimation>> ANIMATIONS=new WeakHashMap<>();
 static float pose(Object world,BlockPos pos,boolean open,double time,boolean large){
  int duration=large?12:9;
  return pose(world,pos,open,time,duration,duration);
 }
 private static float pose(Object world,BlockPos pos,boolean open,double time,int opening,int closing){
  var map=ANIMATIONS.computeIfAbsent(world,ignored->new LinkedHashMap<>(32,.75F,true));
  var animation=map.get(pos);
  if(animation==null||animation.duration()!=opening||animation.closingDuration()!=closing){
   animation=new DoorAnimation(opening,closing);
   map.put(pos.immutable(),animation);
   if(map.size()>1024)map.remove(map.keySet().iterator().next());
  }
  return (float)animation.sample(open,time);
 }
 public static boolean terrainVisible(NativeProgrammableDoorEntity tile){return NativeDoorTerrain.visible(tile);}
 public static void clear(Object world){NativeDoorTerrain.clear();ANIMATIONS.remove(world);NativeReaderVisualClock.clear(world);LARGE_FALLBACKS.keySet().removeIf(tile->tile.getLevel()==world);}
 @EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)
 public static final class Lifecycle {
  @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload event){if(event.getLevel().isClientSide())clear(event.getLevel());}
 }
 private static final double[] NO_MOTION=new double[5];
 private static final ThreadLocal<double[]> POSE=ThreadLocal.withInitial(()->new double[5]);
 @Override public void render(NativeProgrammableDoorEntity tile,float partial,PoseStack poses,MultiBufferSource buffers,int light,int overlay){
  var current=active;
  if(current==null||tile.getLevel()==null)return;
  var bake=current.bake;
  if(tile instanceof NativeLargeDoorEntity large){
   renderLarge(bake,large,poses,buffers,light,overlay);
   return;
  }
  var visual=tile.doorVisual();
  var state=visual.state();
  if(visual.large()||state.getValue(NativeProgrammableDoorBlock.HALF)!=DoubleBlockHalf.LOWER)return;
  var cfg=visual.settings();
  var face=state.getValue(NativeProgrammableDoorBlock.FACING);
  boolean paired=state.getValue(NativeProgrammableDoorBlock.PAIRED),right=state.getValue(NativeProgrammableDoorBlock.HINGE)==DoorHingeSide.LEFT;
  double time=CLOCK.sample(System.nanoTime(),Minecraft.getInstance().isPaused());
  BlockPos owner=tile.getBlockPos();
  boolean open=NativeDoorTerrain.animationTarget(tile,visual,state.getValue(NativeProgrammableDoorBlock.OPEN));
  float progress=pose(tile.getLevel(),owner,open,time,cfg.openingTicks(false),cfg.closingTicks(false));
  boolean eligible=!cfg.iris()&&!cfg.diagonalFrame()&&!visual.recovery()&&cfg.securityMode()==0&&cfg.panelMode()!=2
      &&progress==(state.getValue(NativeProgrammableDoorBlock.OPEN)?1:0);
  var draw=bake.draw(visual);
  var motion=POSE.get();
  DoorRenderPose.write(cfg.door().sliding,cfg.door().framed,paired,right,cfg.door().direction,progress,1,motion);
  double depth=SpaceDoorData.positionOffset(cfg.door().sliding,cfg.door().framed,cfg.door().hinges,cfg.depth());
  boolean covered=NativeDoorTerrain.covered(tile,visual,eligible,()->{
      var quads=new ArrayList<net.minecraft.client.renderer.block.model.BakedQuad>();
      draw.fixed.mesh.terrain(quads,face,depth,NO_MOTION,1,0);draw.leaf.mesh.terrain(quads,face,depth,motion,1,0);
      var glass=new ArrayList<net.minecraft.client.renderer.block.model.BakedQuad>();
      if(draw.pane!=null)draw.pane.mesh.terrain(draw.pane.opaque?quads:glass,face,depth,motion,1,0);
      return new NativeDoorTerrain.Layers(quads,glass);
  });
  if(!covered)renderBody(bake,draw,cfg,paired,right,face,progress,depth,1,1,1,motion,poses,buffers,light,overlay);
  panels(bake,draw,visual,tile.getLevel(),owner,face,depth,time,visual.side(),1,poses,buffers,light,overlay);
 }
 public static void renderCarried(com.vandorlabs.neoforge.vehicle.NativeVehicleMechanisms.Door door, Object craft,
                                  BlockPos pos, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
  var current=active;
  if(current==null)return;
  var visual=door.visual();
  var settings=visual.settings();
  double time=CLOCK.sample(System.nanoTime(),Minecraft.getInstance().isPaused());
  float progress=pose(craft,pos,door.open(),time,settings.openingTicks(visual.large()),settings.closingTicks(visual.large()));
  if(visual.large())renderLargeGroup(current.bake,visual,craft,pos,progress,time,poses,buffers,light,overlay,
      door.horizontal(),door.columns(),door.rows());
  else renderAt(current.bake,visual,craft,pos,progress,time,poses,buffers,light,overlay);
 }
 static void renderAt(Bake bake,NativeProgrammableDoorEntity.Visual visual,Object world,BlockPos owner,float progress,double time,PoseStack poses,MultiBufferSource buffers,int light,int overlay){
  var cfg=visual.settings();
  var state=visual.state();
  Direction face=state.getValue(NativeProgrammableDoorBlock.FACING);
  boolean paired=state.getValue(NativeProgrammableDoorBlock.PAIRED),right=state.getValue(NativeProgrammableDoorBlock.HINGE)==DoorHingeSide.LEFT;
  var draw=bake.draw(visual);
  var motion=POSE.get();
  DoorRenderPose.write(cfg.door().sliding,cfg.door().framed,paired,right,cfg.door().direction,progress,1,motion);
  double depth=SpaceDoorData.positionOffset(cfg.door().sliding,cfg.door().framed,cfg.door().hinges,cfg.depth());
  renderBody(bake,draw,cfg,paired,right,face,progress,depth,1,1,1,motion,poses,buffers,light,overlay);
  panels(bake,draw,visual,world,owner,face,depth,time,visual.side(),1,poses,buffers,light,overlay);
 }
 static void renderLargeAt(Bake bake,NativeProgrammableDoorEntity.Visual visual,Object world,BlockPos owner,float progress,double time,PoseStack poses,MultiBufferSource buffers,int light,int overlay){
  renderLargeAt(bake,visual,world,owner,progress,time,poses,buffers,light,overlay,false);
 }
 static void renderLargeAt(Bake bake,NativeProgrammableDoorEntity.Visual visual,Object world,BlockPos owner,float progress,double time,PoseStack poses,MultiBufferSource buffers,int light,int overlay,boolean horizontal){
  renderLargeAt(bake,visual,world,owner,progress,time,poses,buffers,light,overlay,horizontal,1,1);
 }
 static void renderLargeAt(Bake bake,NativeProgrammableDoorEntity.Visual visual,Object world,BlockPos owner,float progress,double time,PoseStack poses,MultiBufferSource buffers,int light,int overlay,boolean horizontal,int columns,int rows){
  renderLargeAt(bake,visual,world,owner,progress,time,poses,buffers,light,overlay,horizontal,columns,rows,true);
 }
 private static void renderLargeAt(Bake bake,NativeProgrammableDoorEntity.Visual visual,Object world,BlockPos owner,float progress,double time,PoseStack poses,MultiBufferSource buffers,int light,int overlay,boolean horizontal,int columns,int rows,boolean body){
  var cfg=visual.settings();
  Direction facing=visual.state().getValue(NativeProgrammableDoorBlock.FACING);
  double size=1.5,depth=SpaceDoorData.positionOffset(cfg.door().sliding,cfg.door().framed,cfg.door().hinges,cfg.depth());
  poses.pushPose();
  try{
   poses.mulPose(largeOrientation(facing,horizontal));
   for(int hand=0;hand<2;hand++){
    boolean right=hand!=0;
    var draw=bake.draw(visual,right,columns,rows);
    var motion=POSE.get();
    DoorRenderPose.write(cfg.door().sliding,cfg.door().framed,true,right,cfg.door().direction,progress,size,motion);
    poses.pushPose();
    try{
     poses.translate(hand*size,0,0);
     if(body)renderBody(bake,draw,cfg,true,right,Direction.SOUTH,progress,depth,size,columns,rows,motion,poses,buffers,light,overlay);
     var side=draw.pad==null?SpaceDoorControlPanel.Side.NONE:right?SpaceDoorControlPanel.Side.RIGHT:SpaceDoorControlPanel.Side.LEFT;
     panels(bake,draw,visual,world,owner,Direction.SOUTH,depth,time,side,size,poses,buffers,light,overlay);
    }finally{poses.popPose();}
   }
  }finally{poses.popPose();}
 }
 private static void renderBody(Bake bake,Draw draw,NativeDoorSettings cfg,boolean paired,boolean right,Direction face,
                                float progress,double depth,double size,int columns,int rows,double[] motion,
                                PoseStack poses,MultiBufferSource buffers,int light,int overlay){
  if(draw.fixed!=null)emit(draw.fixed,poses.last(),buffers,face,depth,light,overlay,null,size);
  if(cfg.iris()||cfg.diagonalFrame()){
   poses.pushPose();
   try{
    poses.mulPose(FACING[face.get3DDataValue()]);
    bake.irisArtwork.render(bake,cfg,paired,right,progress,columns,rows,size,depth,poses.last(),buffers,light,overlay);
   }finally{poses.popPose();}
  }
  if(draw.leaf!=null){
   if(draw.leaf.panels!=null)emitSplit(draw.leaf,cfg,progress,size,poses.last(),buffers,depth,light,overlay);
   else{
    if(size>1)lastLeafAcross=columns;
    emit(draw.leaf,poses.last(),buffers,face,depth,light,overlay,motion,size,columns);
   }
  }
  if(draw.pane!=null){
   if(draw.pane.panels!=null)emitSplit(draw.pane,cfg,progress,size,poses.last(),buffers,depth,light,overlay);
   else emit(draw.pane,poses.last(),buffers,face,depth,light,overlay,motion,size,columns);
  }
 }
 private static org.joml.Matrix4f largeOrientation(Direction facing,boolean horizontal){
  return (horizontal?HORIZONTAL:FACING)[facing.get3DDataValue()];
 }
 private static void orientTerrain(List<BakedQuad> quads,org.joml.Matrix4f matrix,net.neoforged.neoforge.client.model.IQuadTransformer transform){
  quads.replaceAll(quad->{
   transform.processInPlace(quad);
   var face=Direction.rotate(matrix,quad.getDirection());
   return new BakedQuad(quad.getVertices(),quad.getTintIndex(),face,quad.getSprite(),quad.isShade(),quad.hasAmbientOcclusion());
  });
 }
 private static void terrainLeaf(Part part,List<BakedQuad> quads,Direction facing,double depth,double[] motion,
                                 double size,double offset,NativeDoorSettings cfg,double progress){
  if(part.panels==null){
   part.mesh.terrain(quads,facing,depth,motion,size,offset);
   return;
  }
  var split=DoorPanelSplit.forDirection(cfg.door().direction);
  double travel=DoorPanelSplit.travel(progress,cfg.door().framed,size);
  float opacity=part.pane&&cfg.glass().material!=NativeDoorGlass.ORIGINAL?GlassRenderPolicy.opacity(cfg.glass().material,cfg.glass().tint):1;
  for(int i=0;i<part.panels.length;i++){
   var slide=new double[]{size*split.shiftX(i,travel),size*split.shiftY(i,travel),0,0,0};
   part.panels[i].terrain(quads,facing,depth,slide,size,offset,opacity);
  }
 }
 private static void emitSplit(Part part,NativeDoorSettings cfg,double progress,double size,PoseStack.Pose pose,MultiBufferSource buffers,double depth,int light,int overlay){var split=DoorPanelSplit.forDirection(cfg.door().direction);double travel=DoorPanelSplit.travel(progress,cfg.door().framed,size);float opacity=part.pane&&cfg.glass().material!=NativeDoorGlass.ORIGINAL?GlassRenderPolicy.opacity(cfg.glass().material,cfg.glass().tint):1;RenderType layer=part.pane?(part.opaque?Layers.OPAQUE_PANE:Layers.PANE):NativePanelPlaybackRenderer.frameRenderType();for(int panel=0;panel<part.panels.length;panel++){var mesh=part.panels[panel];if(mesh.hasDiffuse(false))mesh.emit(pose,buffers.getBuffer(layer),Direction.SOUTH,depth,light,overlay,size*split.shiftX(panel,travel),size*split.shiftY(panel,travel),0,0,0,size,0,opacity,false);}}
 private record Fallback(NativeDoorSettings settings,net.minecraft.world.level.block.state.BlockState state,com.vandorlabs.neoforge.credentials.NativeDoorCredentialService.Projection readers,boolean recovery,NativeProgrammableDoorEntity.Visual visual){}
 private static final Map<NativeLargeDoorEntity,Fallback> LARGE_FALLBACKS=new WeakHashMap<>();
 private static NativeProgrammableDoorEntity.Visual largeFallback(NativeLargeDoorEntity tile){var settings=tile.settings();var state=tile.getBlockState().setValue(NativeProgrammableDoorBlock.PAIRED,true).setValue(NativeProgrammableDoorBlock.HINGE,DoorHingeSide.RIGHT).setValue(NativeProgrammableDoorBlock.HALF,DoubleBlockHalf.LOWER);var readers=tile.readerProjection();boolean recovery=tile.placementRecovery();var old=LARGE_FALLBACKS.get(tile);if(old!=null&&old.settings==settings&&old.state==state&&old.readers==readers&&old.recovery==recovery)return old.visual;var side=settings.door().panel?(settings.door().sliding?SpaceDoorControlPanel.Side.RIGHT:SpaceDoorControlPanel.Side.LEFT):SpaceDoorControlPanel.Side.NONE;var visual=new NativeProgrammableDoorEntity.Visual(settings,state,side,true,recovery,readers);LARGE_FALLBACKS.put(tile,new Fallback(settings,state,readers,recovery,visual));if(LARGE_FALLBACKS.size()>1024)LARGE_FALLBACKS.remove(LARGE_FALLBACKS.keySet().iterator().next());return visual;}
 private static void renderLarge(Bake bake,NativeLargeDoorEntity tile,PoseStack poses,MultiBufferSource buffers,int light,int overlay){
  if(!tile.rendersAssembly()){NativeDoorTerrain.retire(tile);return;}
  var projection=tile.largeVisual();
  var geometry=projection==null?null:projection.geometry();
  var visual=geometry==null?largeFallback(tile):projection.shared();
  double time=CLOCK.sample(System.nanoTime(),Minecraft.getInstance().isPaused());
  var cfg=visual.settings();
  boolean open=NativeDoorTerrain.animationTarget(tile,visual,visual.state().getValue(NativeProgrammableDoorBlock.OPEN));
  float progress=pose(tile.getLevel(),tile.getBlockPos(),open,time,cfg.openingTicks(true),cfg.closingTicks(true));
  boolean eligible=!cfg.iris()&&!cfg.diagonalFrame()&&geometry!=null&&geometry.columns()==1&&geometry.rows()==1&&!tile.joinEnabled()
      &&!visual.recovery()&&cfg.securityMode()==0&&cfg.panelMode()!=2
      &&progress==(visual.state().getValue(NativeProgrammableDoorBlock.OPEN)?1:0);
  boolean covered=NativeDoorTerrain.covered(tile,visual,eligible,()->{
      var quads=new ArrayList<net.minecraft.client.renderer.block.model.BakedQuad>();
      var glass=new ArrayList<net.minecraft.client.renderer.block.model.BakedQuad>();
      double size=1.5;
      Direction facing=visual.state().getValue(NativeProgrammableDoorBlock.FACING);
      double depth=SpaceDoorData.positionOffset(cfg.door().sliding,cfg.door().framed,cfg.door().hinges,cfg.depth());
      boolean horizontal=tile.isHorizontal();
      Direction meshFace=horizontal?Direction.SOUTH:facing;
      for(int hand=0;hand<2;hand++){
          boolean right=hand!=0;var draw=bake.draw(visual,right,1,1);double offset=hand*size;
          draw.fixed.mesh.terrain(quads,meshFace,depth,NO_MOTION,size,offset);
          var motion=new double[5];
          DoorRenderPose.write(cfg.door().sliding,cfg.door().framed,true,right,cfg.door().direction,progress,size,motion);
          terrainLeaf(draw.leaf,quads,meshFace,depth,motion,size,offset,cfg,progress);
          if(draw.pane!=null)terrainLeaf(draw.pane,draw.pane.opaque?quads:glass,meshFace,depth,motion,size,offset,cfg,progress);
      }
      if(horizontal){
          var matrix=largeOrientation(facing,true);
          var rotation=net.neoforged.neoforge.client.model.QuadTransformers.applying(new com.mojang.math.Transformation(matrix));
          orientTerrain(quads,matrix,rotation);
          orientTerrain(glass,matrix,rotation);
      }
      return new NativeDoorTerrain.Layers(quads,glass);
  });
  if(geometry==null||geometry.columns()==1&&geometry.rows()==1){
   renderLargeAt(bake,visual,tile.getLevel(),tile.getBlockPos(),progress,time,poses,buffers,light,overlay,tile.isHorizontal(),1,1,!covered);
   return;
  }
  renderLargeGroup(bake,visual,tile.getLevel(),tile.getBlockPos(),progress,time,poses,buffers,light,overlay,
      tile.isHorizontal(),geometry.columns(),geometry.rows());
 }
 private static void renderLargeGroup(Bake bake,NativeProgrammableDoorEntity.Visual visual,Object world,BlockPos owner,
                                      float progress,double time,PoseStack poses,MultiBufferSource buffers,int light,int overlay,
                                      boolean horizontal,int columns,int rows){
  var facing=visual.state().getValue(NativeProgrammableDoorBlock.FACING);
  var box=LargeDoorJoin.project(AABB::new,facing.get2DDataValue(),horizontal,columns,rows,0,0,0,1,1,1);
  poses.pushPose();
  try{
   poses.translate(box.minX,box.minY,box.minZ);
   poses.scale((float)box.getXsize(),(float)box.getYsize(),(float)box.getZsize());
   renderLargeAt(bake,visual,world,owner,progress,time,poses,buffers,light,overlay,horizontal,columns,rows);
  }finally{poses.popPose();}
 }
 private static final class Layers {
  static final RenderType PANE=NativePanelPlaybackRenderer.renderType(TextureAtlas.LOCATION_BLOCKS,false),OPAQUE_PANE=NativePanelPlaybackRenderer.renderType(TextureAtlas.LOCATION_BLOCKS,true);
  static final RenderType LIT_BODY=RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS),LIT_PANE=RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS);
 }
 private static void emit(Part part,PoseStack.Pose pose,MultiBufferSource buffers,Direction face,double depth,int light,int overlay,double[] motion,double size){emit(part,pose,buffers,face,depth,light,overlay,motion,size,1);}
 /** {@code across}: modules a joined Large Door leaf spans inside its group's sideways stretch. */
 private static void emit(Part part,PoseStack.Pose pose,MultiBufferSource buffers,Direction face,double depth,int light,int overlay,double[] motion,double size,double across){double x=motion==null?0:motion[0],y=motion==null?0:motion[1],px=motion==null?0:motion[2],pz=motion==null?0:motion[3],angle=motion==null?0:motion[4];RenderType layer=part.pane?(part.opaque?Layers.OPAQUE_PANE:Layers.PANE):NativePanelPlaybackRenderer.frameRenderType();if(part.mesh.hasDiffuse(false))part.mesh.emit(pose,buffers.getBuffer(layer),face,depth,light,overlay,x,y,px,pz,angle,size,0,1,false,across);if(part.mesh.hasDiffuse(true))part.mesh.emit(pose,buffers.getBuffer(part.opaque?Layers.LIT_BODY:Layers.LIT_PANE),face,depth,light,overlay,x,y,px,pz,angle,size,0,1,true,across);}
 private static final org.joml.Matrix4f[] FACING=new org.joml.Matrix4f[6];
 static{FACING[Direction.SOUTH.get3DDataValue()]=new org.joml.Matrix4f();FACING[Direction.NORTH.get3DDataValue()]=new org.joml.Matrix4f().m00(-1).m22(-1).m30(1).m32(1);FACING[Direction.EAST.get3DDataValue()]=new org.joml.Matrix4f().m00(0).m20(1).m02(-1).m22(0).m32(1);FACING[Direction.WEST.get3DDataValue()]=new org.joml.Matrix4f().m00(0).m20(-1).m02(1).m22(0).m30(1);}
 private static final org.joml.Matrix4f[] HORIZONTAL=new org.joml.Matrix4f[6];
 static {
  for(Direction facing:Direction.Plane.HORIZONTAL){
   int id=facing.get3DDataValue();
   HORIZONTAL[id]=new org.joml.Matrix4f(FACING[id]).translate(0,1,0).rotate(com.mojang.math.Axis.XP.rotationDegrees(90));
  }
 }
 private static void panels(Bake bake,Draw draw,NativeProgrammableDoorEntity.Visual visual,Object world,BlockPos owner,Direction face,double depth,double time,SpaceDoorControlPanel.Side side,double size,PoseStack poses,MultiBufferSource buffers,int light,int overlay){if(draw.pad==null)return;var cfg=visual.settings();poses.pushPose();try{poses.mulPose(FACING[face.get3DDataValue()]);for(int index=0;index<(cfg.panelMode()==2?2:1);index++){poses.pushPose();try{if(index!=0){poses.translate(0,0,1);poses.scale(1,1,-1);}if(cfg.securityMode()>0){Direction normal=side==SpaceDoorControlPanel.Side.LEFT?Direction.EAST:Direction.WEST;double cx=(side==SpaceDoorControlPanel.Side.LEFT?SpaceDoorControlPanel.x1(side):SpaceDoorControlPanel.x0(side))*size/16,cy=(SpaceDoorControlPanel.Y0+SpaceDoorControlPanel.Y1)*size/32+SpaceDoorControlPanel.verticalOffset(size),cz=(SpaceDoorControlPanel.z0(cfg.door().sliding,cfg.depth()==2)+SpaceDoorControlPanel.z1(cfg.door().sliding,cfg.depth()==2))/32+depth;poses.translate(cx,cy,cz);poses.scale((float)(.5*size),(float)(.5*size),(float)(.5*size));poses.translate(-.5+normal.getStepX()*.5,-.5,-.5);var target=buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));bake.readers.frame(false,normal,0,poses.last(),target,light,overlay,false);bake.readers.frame(false,normal,0,poses.last(),target,light,overlay,true);var reader=visual.readers().side(index);var clock=NativeReaderVisualClock.sampleAt(world,owner,index,reader.visual(),reader.motion(),time);NativeReaderRenderer.contents(reader.visual(),reader.motion(),clock.age(),clock.rejected(),normal,0,poses,buffers,light,overlay);}else draw.pad.emit(poses.last(),buffers.getBuffer(NativePanelPlaybackRenderer.frameRenderType()),Direction.SOUTH,depth,light,overlay,0,0,0,0,0,size,0,1,false);}finally{poses.popPose();}}}finally{poses.popPose();}}
 /** Test hook: the module count a Large Door leaf last swung with. */
 public static volatile int lastLeafAcross;
 /** Test hook: the glass tiling size last built for a Large Door leaf. */
 public static volatile double[] lastGlassScale;
 /** Large Door anchors draw the whole door or joined opening, which reaches beyond their own section. */
 @Override public boolean shouldRenderOffScreen(NativeProgrammableDoorEntity tile){return tile instanceof NativeLargeDoorEntity large&&large.rendersAssembly();}
 @Override public AABB getRenderBoundingBox(NativeProgrammableDoorEntity tile){var p=tile.getBlockPos();if(tile instanceof NativeLargeDoorEntity large){
   var projection=large.largeVisual();var geometry=projection==null?null:projection.geometry();
   int width=geometry==null?1:Math.max(geometry.columns(),geometry.rows());
   return new AABB(p.getX()-4*width,p.getY()-3*width,p.getZ()-4*width,p.getX()+5*width,p.getY()+7*width,p.getZ()+5*width);
  }var settings=tile.doorVisual().settings();if(settings.iris())return new AABB(p).inflate(4);boolean vertical=settings.door().direction!=0;return new AABB(p.getX()-1,p.getY()-(vertical?2:0),p.getZ()-1,p.getX()+2,p.getY()+(vertical?4:2),p.getZ()+2);}
}
