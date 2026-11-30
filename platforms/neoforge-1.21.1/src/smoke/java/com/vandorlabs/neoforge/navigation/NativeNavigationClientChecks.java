package com.vandorlabs.neoforge.navigation;
import com.vandorlabs.neoforge.*;import com.vandorlabs.neoforge.screen.*;import net.minecraft.client.Minecraft;import net.minecraft.core.*;import net.minecraft.world.*;import net.minecraft.world.level.*;import net.minecraft.world.level.block.Blocks;import net.minecraft.world.phys.*;import net.neoforged.api.distmarker.Dist;import net.neoforged.bus.api.SubscribeEvent;import net.neoforged.fml.common.EventBusSubscriber;import net.neoforged.neoforge.client.event.*;import net.neoforged.neoforge.network.PacketDistributor;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.NavigationTableDialog;
/** Real packets, native raster textures and framebuffer captures in an isolated Survival scene. */
@EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)
public final class NativeNavigationClientChecks {
 private static int stage,ticks,stageTicks,zoom;private static String capture;private static boolean drawn,refinementSeen;
 private static NativeNavigationImage preview;
 private static int previewAt;
 private static void need(boolean value,String why){if(!value)throw new AssertionError("Navigation player stage="+stage+" tick="+ticks+": "+why);}
 private static void next(int value){stage=value;stageTicks=0;}private static void mode(int op){PacketDistributor.sendToServer(new NativeNavigationClientFixture.Mode(op));}
 private static boolean ack(Minecraft m,int n){return m.level.getBlockState(NativeNavigationClientFixture.ACK.east(n)).is(Blocks.STONE);}private static NativeNavigationTableEntity table(Minecraft m){return m.level.getBlockEntity(NativeNavigationClientFixture.TABLE) instanceof NativeNavigationTableEntity t?t:null;}
 private static void bay(Minecraft m){var p=NativeNavigationClientFixture.TABLE;need(m.player.getInventory().selected==0&&m.gameMode.getPlayerMode()==GameType.SURVIVAL,"client Survival/main-slot synchronized");m.gameMode.useItemOn(m.player,InteractionHand.MAIN_HAND,new BlockHitResult(new Vec3(p.getX()+.5,p.getY()+.23,p.getZ()+1),Direction.SOUTH,p,false));}
 @SubscribeEvent public static void tick(ClientTickEvent.Post event){if(!NativeNavigationClientFixture.enabled())return;var m=Minecraft.getInstance();if(m.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen intro){intro.onClose();return;}if(stage==9&&m.level==null){System.out.println("[vandorlabs][navigation-client] client PASS realSurvival/moduleInsertExtract/angledButtonRay/nativeRaster/pin/player/haiku/tableScreen/fixedPixels/sourceMeshes");m.stop();next(10);return;}need(!(m.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen),"unexpected disconnect");if(m.level==null||m.player==null||m.gameMode==null)return;need(++ticks<2400&&++stageTicks<500,"timeout held="+m.player.getMainHandItem()+" mode="+m.gameMode.getPlayerMode()+" pos="+m.player.position()+" gui="+m.screen);if(stageTicks%100==0)System.out.println("[vandorlabs][navigation-client] progress stage="+stage+" ticks="+stageTicks+" held="+m.player.getMainHandItem());m.getToasts().clear();m.gui.getChat().clearMessages(true);var t=table(m);
  if(t!=null&&t.reader()!=null&&!refinementSeen)observeRefinement(t.reader());
  switch(stage){case 0->{if(!ack(m,0)||t==null||!t.formed()||!t.hasModuleBay()||m.gameMode.getPlayerMode()!=GameType.SURVIVAL||!m.player.getMainHandItem().is(NativeNavigationItems.MODULE)||m.player.position().distanceToSqr(.5,96,5.5)>.01)return;models(m);bay(m);next(1);}case 1->{if(t.moduleStack().isEmpty()||!m.player.getMainHandItem().isEmpty()||NativeNavigationModuleData.count(t.moduleStack())==0)return;var owner=t.reader();var image=NativeNavigationClient.image(owner.getBlockPos(),0);if(image==null||image.empty()||!image.pin()||!refinementSeen)return;need(image.columns()>0,"real nonempty native map raster received");carriedTray(m,t);need(t.canvas().width>300&&t.canvas().count==8,"joined table fixed physical pixels+WRITE");mode(0);capture="map-and-module";next(2);}case 2->{if(!ack(m,1)||capture!=null)return;if(NativeNavigationClientFixture.fullBay()){if(!m.player.getMainHandItem().is(NativeNavigationItems.MODULE))return;bay(m);next(20);}else{bay(m);next(3);}}case 20->{if(stageTicks<8)return;need(!t.moduleStack().isEmpty()&&m.player.getMainHandItem().is(NativeNavigationItems.MODULE)&&m.player.getMainHandItem().getCount()==1&&m.screen==null,"full bay rejected insertion must not extract existing module or consume held cassette");mode(10);next(21);}case 21->{if(!ack(m,5)||!m.player.getMainHandItem().isEmpty())return;bay(m);next(3);}case 3->{if(!t.moduleStack().isEmpty()||!m.player.getMainHandItem().is(NativeNavigationItems.MODULE))return;zoom=NativeNavigationClient.image(t.reader().getBlockPos(),0).zoom();mode(1);next(4);}case 4->{if(!ack(m,2)||!m.player.getMainHandItem().isEmpty()||stageTicks<8)return;m.gameRenderer.pick(1);need(m.hitResult instanceof BlockHitResult,"fresh table button block ray");var hit=(BlockHitResult)m.hitResult;need(m.level.getBlockEntity(hit.getBlockPos()) instanceof NativeNavigationTableEntity,"actual angled table ray target "+hit);m.gameMode.useItemOn(m.player,InteractionHand.MAIN_HAND,hit);capture="zoom-transition";next(5);}case 5->{var image=NativeNavigationClient.image(t.reader().getBlockPos(),0);if(image==null||image.zoom()==zoom)return;need(m.screen==null,"authored angled plane action consumed as map button");mode(2);next(6);}case 6->{if(!ack(m,3)||stageTicks<30)return;var h=m.level.getBlockEntity(NativeNavigationClientFixture.HAIKU);need(h instanceof NativeNavigationTableEntity,"haiku singleton");var image=NativeNavigationClient.image(NativeNavigationClientFixture.HAIKU,0);if(image==null||!image.unlinked())return;need(m.level.getBlockEntity(NativeNavigationClientFixture.SCREEN) instanceof NativeScreenEntity screen&&NativeScreenNavigation.selected(screen,0)&&NativeScreenNavigation.canvas(screen,0).count==7,"existing chip-capable screen Navigation excludes WRITE");var tablePower=NativeNavigationClient.image(t.reader().getBlockPos(),0);
 var screenPower=NativeNavigationClient.image(NativeNavigationClientFixture.SCREEN,0);
 if(tablePower==null||!tablePower.noPower()||screenPower==null||!screenPower.noPower())return;
 System.out.println("[vandorlabs][navigation-client] linked table/screen power-haiku PASS");capture="navigation-scene";next(7);}case 7->{if(capture!=null)return;mode(3);next(8);}case 8->{
  if(!ack(m,4)||m.player.getInventory().selected!=0||m.gameMode.getPlayerMode()!=GameType.SURVIVAL
          ||!m.player.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get())
          ||m.player.position().distanceToSqr(.5,96,5.5)>.01)return;
  var pos=NativeNavigationClientFixture.TABLE;
  m.gameMode.useItemOn(m.player,InteractionHand.MAIN_HAND,new BlockHitResult(
          new Vec3(pos.getX()+.5,pos.getY()+.23,pos.getZ()+1),Direction.SOUTH,pos,false));
  next(11);
 }case 11->{
  if(!(m.screen instanceof NativeNavigationTableScreen editor))return;
  var layout=new com.vandorlabs.ui.ProgrammableDialogLayout(editor.width,editor.height);
  var page=NavigationTableDialog.page(layout,false,"71",false,true,1);
  var playback=page.control(NavigationTableDialog.ANIMATED);
  var speed=page.control(NavigationTableDialog.SPEED);
  click(editor,playback,0);need(caption(editor,playback).equals("Static"),"left click selects Static");
  click(editor,playback,1);need(caption(editor,playback).equals("Animated"),"right click selects Animated");
  click(editor,speed,1);need(caption(editor,speed).equals("Speed: Slow"),"right click selects the previous speed");
  click(editor,speed,1);need(caption(editor,speed).equals("Speed: Fast"),"right click wraps to Fast");
  var picker=editor.materialPicker();
  int artwork=NativeNavigationClientFixture.animatedArtwork();
  picker.searchField().setValue(ModernFinishCatalog.option(artwork).label());
  int row=picker.rows().indexOf(artwork)-picker.scroll();
  need(row>=0&&editor.mouseClicked(layout.listX+8,picker.top()+row*22+8,0),"select authored artwork in the real picker");
  click(editor,page.control(NavigationTableDialog.REDSTONE),0);
  var field=editor.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
          .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
  need(field.getValue().equals("71"),"receiving field loads server channels");
  field.setValue("73");
  var activation=NavigationTableDialog.page(layout,true,"73",false,true,2).control(NavigationTableDialog.ACTIVATION);
  click(editor,activation,1);need(caption(editor,activation).equals("Activation: Redstone ON"),"right click selects Redstone activation");
  click(editor,page.control(NavigationTableDialog.DONE),0);
  mode(4);
  next(12);
 }case 12->{
  if(!ack(m,6)||t==null||t.reader()==null||!t.reader().artworkOn())return;
  artwork(m,t.reader(),true);
  mode(5);next(13);
 }case 13->{
  var pos=NativeNavigationClientFixture.DISH;
  if(!ack(m,7)||!m.player.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get())
          ||m.player.getInventory().selected!=0||m.gameMode.getPlayerMode()!=GameType.SURVIVAL
          ||m.player.position().distanceToSqr(pos.getX()+.5,pos.getY(),pos.getZ()-2.5)>.01
          ||!(m.level.getBlockEntity(pos) instanceof com.vandorlabs.neoforge.navigation.observer.NativeObserverEntity observer)
          ||!observer.scanning()||t==null||t.reader()==null||t.reader().artworkOn())return;
  artwork(m,t.reader(),false);
  System.out.println("[vandorlabs][navigation-client] table-artwork PASS animated resource/frame UV and joined-member power on/off");
  m.gameMode.useItemOn(m.player,InteractionHand.MAIN_HAND,new BlockHitResult(
          new Vec3(pos.getX()+.5,pos.getY()+.5,pos.getZ()),Direction.NORTH,pos,false));
  next(14);
 }case 14->{
  if(!(m.screen instanceof com.vandorlabs.neoforge.navigation.observer.client.NativeObserverScreen editor))return;
  var layout=new com.vandorlabs.ui.ProgrammableDialogLayout(editor.width,editor.height);
  var page=com.vandorlabs.ui.ObserverDialog.page(layout,false,true,false,"71");
  var radar=page.control(com.vandorlabs.ui.ObserverDialog.SCAN);
  need(editor.mouseClicked(radar.x+5,radar.y+5,0),"ordinary click sets Observer Idle");
  editor.mouseReleased(radar.x+5,radar.y+5,0);
  need(editor.mouseClicked(radar.x+5,radar.y+5,1),"reverse click restores Observer Scanning");
  var tab=page.control(com.vandorlabs.ui.ObserverDialog.REDSTONE);
  need(editor.mouseClicked(tab.x+5,tab.y+5,0),"open the shared Observer Redstone tab");
  editor.mouseReleased(tab.x+5,tab.y+5,0);
  var fields=editor.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
          .map(net.minecraft.client.gui.components.EditBox.class::cast).toList();
  need(fields.size()==2&&fields.getFirst().getValue().equals("71"),"separate receiver and transmitter fields");
  fields.getFirst().setValue("73");
  fields.getLast().setValue("79");
  var activation=com.vandorlabs.ui.ObserverDialog.page(layout,true,true,false,"73")
          .control(com.vandorlabs.ui.ObserverDialog.ACTIVATION);
  need(editor.mouseClicked(activation.x+5,activation.y+5,0),"select Observer Redstone activation");
  editor.mouseReleased(activation.x+5,activation.y+5,0);
  var done=page.control(com.vandorlabs.ui.ObserverDialog.DONE);
  need(editor.mouseClicked(done.x+5,done.y+5,0),"close the shared Observer editor with Done");
  mode(6);
  next(15);
 }case 15->{if(!ack(m,8))return;m.level.disconnect();m.disconnect();next(9);}default->{}}
 }
 private static void click(NativeNavigationTableScreen editor,DialogControl control,int button){
  need(editor.mouseClicked(control.x+5,control.y+5,button),"click table control "+control.id);
  editor.mouseReleased(control.x+5,control.y+5,button);
 }
 private static String caption(NativeNavigationTableScreen editor,DialogControl control){
  return editor.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
          .map(net.minecraft.client.gui.components.Button.class::cast)
          .filter(b->b.getX()==control.x&&b.getY()==control.y).findFirst().orElseThrow().getMessage().getString();
 }
 private static void artwork(Minecraft m,NativeNavigationTableEntity table,boolean visible){
  var material=com.vandorlabs.neoforge.client.NativeMaterialPlayback.capture(ModernFinishCatalog.option(table.texture()));
  var mode=com.vandorlabs.animation.ScreenBehavior.ANIMATED;
  int frame=material.frame(mode,table.playback().speed(),com.vandorlabs.neoforge.client.NativeMaterialPlayback.tick());
  var artwork=net.minecraft.client.renderer.RenderType.entityCutoutNoCull(material.texture(mode));
  var sink=new Sink();
  m.getBlockEntityRenderDispatcher().getRenderer(table).render(table,0,new com.mojang.blaze3d.vertex.PoseStack(),
          layer->layer==artwork?sink:new Sink(),0xf000f0,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
  need(sink.vertices==(visible?4:0)&&(!visible||Math.abs(sink.firstV-material.top(mode,frame))<1e-6),
          "table renderer emits the selected animation frame only while powered");
 }
 private static void observeRefinement(NativeNavigationTableEntity table){
  var image=NativeNavigationClient.image(table.getBlockPos(),0);
  var canvas=table.canvas();
  if(image==null||image.pixels()==null||image.empty()||!canvas.canRefine(image.zoom()))return;
  if(image.columns()==canvas.gridWidth(image.zoom())&&image.rows()==canvas.gridHeight(image.zoom())){
   if(image!=preview){preview=image;previewAt=ticks;}
  }else if(preview!=null&&preview.x()==image.x()&&preview.z()==image.z()&&preview.zoom()==image.zoom()
          &&preview.width()==image.width()&&preview.height()==image.height()){
   need(image.revision()>preview.revision()&&image.columns()==canvas.gridWidth(image.zoom(),true)
           &&image.rows()==canvas.gridHeight(image.zoom(),true),"preview upgrades in place at twice the raster density");
   refinementSeen=true;
   System.out.println("[vandorlabs][navigation-client] refinement PASS "+preview.columns()+"x"+preview.rows()
           +" -> "+image.columns()+"x"+image.rows()+" client-ticks="+(ticks-previewAt));
   preview=null;
  }
 }
 @SubscribeEvent public static void frame(RenderFrameEvent.Post e)throws Exception{if(!NativeNavigationClientFixture.enabled()||capture==null)return;var m=Minecraft.getInstance();if(m.level==null||m.screen!=null||m.getOverlay()!=null||!drawn)return;var path=m.gameDirectory.toPath().resolve("screenshots/navigation-"+capture+".png");try(var image=net.minecraft.client.Screenshot.takeScreenshot(m.getMainRenderTarget())){java.nio.file.Files.createDirectories(path.getParent());image.writeToFile(path);int colored=0,cyan=0,gold=0,green=0;for(int y=0;y<image.getHeight()*4/5;y++)for(int x=image.getWidth()/5;x<image.getWidth()*4/5;x++){int c=image.getPixelRGBA(x,y),r=c&255,g=c>>>8&255,b=c>>>16&255;if(Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))>35)colored++;if(g>r+20&&g>b+20)green++;if(g>150&&b>150&&r<140)cyan++;if(r>150&&g>130&&b<140)gold++;}need(colored>300,"actual rendered colored map/source/controls framebuffer");if(!Boolean.getBoolean("vandorlabs.navigationFullBayNegative"))need(green>100,"actual framebuffer plains map keeps intended green palette instead of hurt-red overlay");int scale=(int)m.getWindow().getGuiScale();for(int index=0;index<3;index++){if(Boolean.getBoolean("vandorlabs.navigationFullBayNegative"))break;int ink=0;for(int py=0;py<16*scale;py++)for(int px=0;px<16*scale;px++){int color=image.getPixelRGBA((20+index*28)*scale+px,(m.getWindow().getGuiScaledHeight()-24)*scale+py)&0xffffff;if(color==0x302820)continue;ink++;need(px>=scale&&px<15*scale&&py>=scale&&py<15*scale,"actual inventory item padding "+index+" "+px+","+py);}need(ink>20,"visible native icon "+index);}System.out.println("[vandorlabs][navigation-client] capture "+capture+" PASS colored="+colored+" cyan="+cyan+" gold="+gold+" green="+green);}capture=null;drawn=false;}

 @SubscribeEvent public static void icons(RenderGuiEvent.Post event){if(!NativeNavigationClientFixture.enabled()||capture==null)return;var m=Minecraft.getInstance();var g=event.getGuiGraphics();var items=new net.minecraft.world.item.ItemStack[]{new net.minecraft.world.item.ItemStack(NativeNavigationTableBindings.FLAT),new net.minecraft.world.item.ItemStack(NativeNavigationTableBindings.ANGLED),new net.minecraft.world.item.ItemStack(NativeNavigationItems.MODULE)};int y=m.getWindow().getGuiScaledHeight()-28;for(int i=0;i<items.length;i++){int x=16+i*28;g.fill(x,y,x+24,y+24,0xff202830);g.renderItem(items[i],x+4,y+4);}g.flush();drawn=true;}

 private static void models(Minecraft m){com.vandorlabs.neoforge.navigation.observer.NativeObserverScaleRenderChecks.run();var t=table(m);var shell=m.getBlockRenderer().getBlockModel(t.getBlockState());var shellQuads=shell.getQuads(t.getBlockState(),null,net.minecraft.util.RandomSource.create(0));need(!shellQuads.isEmpty(),"native chunk-batched table shell");for(var quad:shellQuads)need(!quad.getSprite().contents().name().toString().contains("missingno"),"resolved table shell texture");for(var name:new String[]{"bay_frame","bay_module","chip_frame"}){var model=m.getModelManager().getModel(net.minecraft.client.resources.model.ModelResourceLocation.standalone(net.minecraft.resources.ResourceLocation.parse("vandorlabs:block/navigation_table/"+name)));var quads=new java.util.ArrayList<net.minecraft.client.renderer.block.model.BakedQuad>();var random=net.minecraft.util.RandomSource.create(0);quads.addAll(model.getQuads(null,null,random));for(var d:Direction.values())quads.addAll(model.getQuads(null,d,random));need(!quads.isEmpty(),"actual baked attachment "+name);for(var quad:quads){need(!quad.getSprite().contents().name().toString().contains("missingno"),"resolved attachment texture "+name);if(!name.equals("bay_frame"))continue;int[] words=quad.getVertices();int stride=words.length/4;for(var facing:Direction.Plane.HORIZONTAL){var transform=new org.joml.Matrix4f().translate(.5f,0,.5f).rotateY((float)Math.toRadians(-facing.toYRot()+180)).translate(-.5f,0,-.5f);for(int vertex=0;vertex<4;vertex++){int at=vertex*stride;var point=transform.transformPosition(Float.intBitsToFloat(words[at]),Float.intBitsToFloat(words[at+1]),Float.intBitsToFloat(words[at+2]),new org.joml.Vector3f());need(point.y>=1.74/16&&point.y<=5.76/16,"four-facing bay stays between foot and console plate");need(point.x>=-.01&&point.x<=1.01&&point.z>=-.01&&point.z<=1.01,"four-facing bay fits table recess");}}}}System.out.println("[vandorlabs][navigation-client] models PASS actualBakedAttachments/resolvedSprites/fourFacingBayRecess");}

 private static final class Sink implements com.mojang.blaze3d.vertex.VertexConsumer {
  int vertices;
  float firstV;
  public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x,float y,float z){vertices++;return this;}
  public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r,int g,int b,int a){return this;}
  public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u,float v){if(vertices==1)firstV=v;return this;}
  public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u,int v){return this;}
  public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u,int v){return this;}
  public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x,float y,float z){return this;}
 }
 private static void carriedTray(Minecraft m,NativeNavigationTableEntity source){var projected=com.vandorlabs.neoforge.transfer.NativeSnapshotAppearance.project(source.getBlockState(),source.getUpdateTag(m.level.registryAccess()),m.level.registryAccess());var empty=projected.copy();empty.remove("NavigationModule");var sink=new Sink();var bare=(NativeNavigationTableEntity)com.vandorlabs.neoforge.transfer.client.NativeSnapshotPalette.build(m.level,source.getBlockPos(),source.getBlockState(),empty,1024*1024).tile();need(bare.publicVisual()&&!bare.mutable(),"unpublished public tray is read-only");m.getBlockEntityRenderDispatcher().getRenderer(bare).render(bare,0,new com.mojang.blaze3d.vertex.PoseStack(),layer->sink,0xf000f0,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);int emptyCount=sink.vertices;var full=(NativeNavigationTableEntity)com.vandorlabs.neoforge.transfer.client.NativeSnapshotPalette.build(m.level,source.getBlockPos(),source.getBlockState(),projected,1024*1024).tile();need(!full.moduleStack().isEmpty()&&NativeNavigationModuleData.count(full.moduleStack())>0,"carried tray resolves bounded module display without world inventory lookup");m.getBlockEntityRenderDispatcher().getRenderer(full).render(full,0,new com.mojang.blaze3d.vertex.PoseStack(),layer->sink,0xf000f0,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);need(sink.vertices-emptyCount>emptyCount&&emptyCount>0,"actual unpublished BER emits cassette beyond empty bay frame");System.out.println("[vandorlabs][navigation-client] carried-tray PASS emptyVertices="+emptyCount+" fullVertices="+(sink.vertices-emptyCount)+" publicOnly/readOnly/selfLookup");}
 private NativeNavigationClientChecks(){}
}
