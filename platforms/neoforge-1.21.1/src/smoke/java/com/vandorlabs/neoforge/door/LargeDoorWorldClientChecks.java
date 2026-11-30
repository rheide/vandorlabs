package com.vandorlabs.neoforge.door;

import com.vandorlabs.neoforge.*;
import com.vandorlabs.neoforge.client.*;
import com.vandorlabs.neoforge.credentials.*;
import com.vandorlabs.ui.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;

/** Actual player placement/input/dialog/reader/harvest plus world BER culling and a disabled-renderer negative control. */
@EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)
public final class LargeDoorWorldClientChecks {
 private static int stage=LargeDoorWorldClientFixture.joinedOnly()?50:LargeDoorWorldClientFixture.horizontalOnly()?40:0,ticks,wait,frames,checks,horizontal;private static String capture;private static volatile boolean captured;private static java.lang.reflect.Field rendererField;private static Object savedRenderers;
 private static void need(boolean yes,String why){checks++;if(!yes)throw new IllegalStateException("Canonical Large Door client stage="+stage+": "+why);}
 private static void call(Minecraft mc,String name){try{var method=Minecraft.class.getDeclaredMethod(name);method.setAccessible(true);method.invoke(mc);}catch(ReflectiveOperationException error){throw new IllegalStateException("Actual Minecraft input "+name,error);}}
 private static void mode(int operation){PacketDistributor.sendToServer(new LargeDoorWorldClientFixture.Mode(operation));wait=ticks;}
 private static NativeLargeDoorEntity tile(Minecraft mc){return mc.level.getBlockEntity(LargeDoorWorldClientFixture.POS) instanceof NativeLargeDoorEntity tile?tile:null;}
 private static boolean actor(Minecraft mc,GameType type,Item item){return mc.gameMode.getPlayerMode()==type&&mc.player.getInventory().selected==0&&(item==Items.AIR?mc.player.getMainHandItem().isEmpty():mc.player.getMainHandItem().is(item))&&mc.player.getOffhandItem().isEmpty();}
 private static void click(NativeDoorScreen screen,int id){click(screen,id,0);}
 private static void click(NativeDoorScreen screen,int id,int mouse){var button=screen.button(id);need(button!=null&&button.active&&screen.mouseClicked(button.getX()+button.getWidth()/2D,button.getY()+button.getHeight()/2D,mouse),"actual dialog button "+id);}
 private static void tab(NativeDoorScreen screen,int page){var pages=SpaceDoorDialog.pages(screen.edit().design());for(int i=0;i<pages.length;i++)if(pages[i]==page){var p=screen.panel();int width=(p.width-22)/pages.length;need(screen.mouseClicked(p.left+12+i*width+width/2D,p.top+37,0)&&screen.page()==page,"actual dialog tab");return;}throw new IllegalStateException("Missing security tab");}
 private static void capture(String name){capture=name;captured=false;frames=0;}
 private static void renderer(Minecraft mc,boolean enable){renderer(mc,enable,tile(mc));}
 @SuppressWarnings("unchecked") private static void renderer(Minecraft mc,boolean enable,NativeLargeDoorEntity owner){try{if(rendererField==null){rendererField=net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher.class.getDeclaredField("renderers");rendererField.setAccessible(true);}var dispatcher=mc.getBlockEntityRenderDispatcher();if(!enable){savedRenderers=rendererField.get(dispatcher);var copy=new HashMap<>((Map<Object,Object>)savedRenderers);copy.remove(owner.getType());rendererField.set(dispatcher,copy);}else{rendererField.set(dispatcher,savedRenderers);savedRenderers=null;mc.levelRenderer.setSectionDirty(0,LargeDoorWorldClientFixture.POS.getY()>>4,0);}}catch(ReflectiveOperationException error){throw new IllegalStateException("Isolated renderer negative control",error);}}
 private static boolean allAir(Minecraft mc){for(int x=0;x<3;x++)for(int y=0;y<3;y++)if(!mc.level.getBlockState(LargeDoorWorldClientFixture.POS.east(x).above(y)).isAir())return false;return true;}
 private static boolean allOpen(Minecraft mc){for(int x=0;x<3;x++)for(int y=0;y<3;y++)if(!mc.level.getBlockState(LargeDoorWorldClientFixture.POS.east(x).above(y)).getValue(NativeLargeDoorBlock.OPEN))return false;return true;}
 @SubscribeEvent public static void tick(ClientTickEvent.Post event){if(!LargeDoorWorldClientFixture.enabled())return;var mc=Minecraft.getInstance();if(mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen screen){screen.onClose();return;}if(stage==30&&mc.level==null){String cases=LargeDoorWorldClientFixture.irisOnly()?"survival Iris placement, Full/Inset settings and joined blades":LargeDoorWorldClientFixture.joinedOnly()?"joined Large Door world geometry, actual follower editor and both click directions":LargeDoorWorldClientFixture.horizontalOnly()?"four survival side placements, real hatch clicks and joined arm travel":"upright and horizontal survival placement, reader controls, moved-leaf use, harvest and joined arm travel";System.out.println("[vandorlabs][large-door-world-client] client PASS checks="+checks+" "+cases+"; renderer masks checked separately");mc.stop();stage=31;return;}if(mc.player==null||mc.level==null||mc.gameMode==null)return;
  need(++ticks<3000,"timeout mode="+mc.gameMode.getPlayerMode()+" slot="+mc.player.getInventory().selected+" held="+mc.player.getMainHandItem()+" pos="+mc.player.position()+" pitch="+mc.player.getXRot()+" hit="+mc.hitResult+" screen="+mc.screen);var tile=tile(mc);var root=LargeDoorWorldClientFixture.POS;
  if(stage>=40&&stage<=46||stage==48)need(ticks<wait+240,"horizontal fixture="+horizontal+" camera="+mc.player.position()+" hit="+mc.hitResult+" held="+mc.player.getMainHandItem()+" captured="+captured+" tile="+horizontalTile(mc));
  switch(stage){
   case 0->{if(ticks<80||!actor(mc,GameType.SURVIVAL,LargeDoorWorldClientFixture.item())||mc.player.getMainHandItem().getCount()!=2||mc.player.getZ()<2.9)return;if(!(mc.hitResult instanceof BlockHitResult hit)||!hit.getBlockPos().equals(root.east().below())||hit.getDirection()!=net.minecraft.core.Direction.UP)return;var model=mc.getItemRenderer().getModel(mc.player.getMainHandItem(),mc.level,mc.player,0);need(model instanceof NativeDoorItemModel.Selected selected&&selected.modelId().contains("rotating"),"plain public Large icon binds measured source rotating policy");call(mc,"startUseItem");stage=1;wait=ticks;}
   case 1->{if(tile==null||mc.level.getBlockEntity(root.east(2).above(2))==null||mc.player.getMainHandItem().getCount()!=1||ticks<wait+20)return;need(!tile.settings().door().sliding&&mc.level.getBlockState(root).getRenderShape()==net.minecraft.world.level.block.RenderShape.MODEL,"public Large prototype and contained-fluid chunk bridge");need((Object)mc.getBlockEntityRenderDispatcher().getRenderer(tile) instanceof NativeDoorRenderer,"public Large production shared BER binding");need("Large Programmable Door".equals(LargeDoorWorldClientFixture.item().getDescription().getString()),"public Large locale");mode(0);stage=2;}
   case 2->{if(!actor(mc,GameType.SURVIVAL,VandorLabsBootstrap.CONFIGURIZER.get())||ticks<wait+20)return;var target=NativeDoorSelection.update(1);if(target==null||!target.hit().getBlockPos().equals(root.east(2).above(2)))return;call(mc,"startUseItem");stage=3;}
   case 3->{if(!(mc.screen instanceof NativeDoorScreen screen))return;need(screen.getMenu().getType()==NativeDoorRegistrations.MENU.get()&&screen.getMenu().tile.large(),"public shared dedicated Large menu");if(LargeDoorWorldClientFixture.irisOnly()){
    screen.activePicker().searchField().setValue("hazard shutter");
    int finish=screen.activePicker().rows().stream().filter(id->ModernFinishCatalog.option(id).id().equals("iris_blade_hazard_shutter")).findFirst().orElseThrow();
    screen.choose(finish);
    need(screen.button(SpaceDoorDialog.MOTION).getMessage().getString().contains("Iris (Inset)"),"Iris artwork selects inset motion");
    click(screen,24);
    click(screen,SpaceDoorDialog.MOTION);
    need(screen.button(SpaceDoorDialog.MOTION).getMessage().getString().contains("Iris (Full)"),"Iris Full motion");
    click(screen,1);stage=70;wait=ticks;return;
   }
   tab(screen,3);click(screen,SpaceDoorDialog.SECURITY);need(screen.edit().securityMode()==2,"source Stay Inserted option");var p=screen.panel();need(screen.mouseClicked(p.controlsX+144,p.top+144,0)&&screen.edit().allowed()==2,"real nonconsuming company picker");tab(screen,0);for(int i=0;i<3;i++)click(screen,SpaceDoorDialog.MOTION,1);need(screen.edit().sliding()&&screen.edit().direction()==3,"actual right-click selects preceding Large X motion");stage=4;wait=ticks;}
   case 4->{if(tile.settings().securityMode()!=2||tile.settings().securityAllowed()!=2||!tile.settings().door().sliding||tile.settings().door().direction!=3||ticks<wait+20)return;need(mc.player.getInventory().countItem(NativeCredentialItems.ACCESS_CARD.get())==1,"filter retains physical card");click((NativeDoorScreen)mc.screen,1);mode(1);stage=5;}
   case 5->{if(mc.screen!=null||!actor(mc,GameType.SURVIVAL,NativeCredentialItems.ACCESS_CARD.get())||mc.player.getMainHandItem().getCount()!=1||ticks<wait+20)return;if(NativeDoorSelection.update(1)==null)return;call(mc,"startUseItem");stage=6;wait=ticks;}
   case 6->{if(!tile.readerProjection().front().visual().occupied()||!allOpen(mc)||mc.player.getInventory().countItem(NativeCredentialItems.ACCESS_CARD.get())!=0||ticks<wait+30)return;var visual=tile.largeVisual();need(visual!=null&&visual.geometry()!=null&&visual.geometry().key().sliding()&&visual.geometry().key().direction()==3,"actual X open geometry reaches immutable Large client projection");need(tile.readerProjection().front().visual().company()==1,"occupied company visual reaches production client");mode(2);stage=7;}
   case 7->{if(!actor(mc,GameType.SURVIVAL,Items.AIR)||ticks<wait+20)return;if(NativeDoorSelection.update(1)==null)return;call(mc,"startUseItem");stage=8;wait=ticks;}
   case 8->{if(tile.readerProjection().front().visual().occupied()||tile.getBlockState().getValue(NativeLargeDoorBlock.OPEN)||mc.player.getInventory().countItem(NativeCredentialItems.ACCESS_CARD.get())!=1||ticks<wait+20)return;mode(3);mc.options.fov().set(30);mc.options.bobView().set(false);mc.options.cloudStatus().set(CloudStatus.OFF);mc.options.hideGui=true;stage=9;}
   case 9->{if(!actor(mc,GameType.SURVIVAL,NativeCredentialItems.ACCESS_CARD.get())||Math.abs(mc.player.getZ()+2)>.03||mc.player.getXRot()>-5||ticks<wait+40)return;var frustum=mc.levelRenderer.getFrustum();need(!frustum.isVisible(new AABB(0,80,0,16,96,16)),"real upper-only view excludes anchor render section");need(!frustum.isVisible(new AABB(root)),"real upper-only view excludes unit anchor");need(frustum.isVisible(tile.largeVisual().geometry().bounds())&&frustum.isVisible(mc.getBlockEntityRenderDispatcher().getRenderer(tile).getRenderBoundingBox(tile)),"resolved Large bounds retain visible top row");capture("canonical-large-upper-positive.png");stage=10;}
   case 10->{if(!captured)return;renderer(mc,false);need(mc.getBlockEntityRenderDispatcher().getRenderer(tile)==null,"Large renderer-disabled negative control");capture("canonical-large-upper-negative.png");stage=11;}
   case 11->{if(!captured)return;renderer(mc,true);need((Object)mc.getBlockEntityRenderDispatcher().getRenderer(tile) instanceof NativeDoorRenderer,"Large renderer restored");mc.options.hideGui=false;mc.options.fov().set(70);mode(4);stage=12;}
   case 12->{if(!actor(mc,GameType.SURVIVAL,VandorLabsBootstrap.CONFIGURIZER.get())||ticks<wait+25)return;if(NativeDoorSelection.update(1)==null)return;call(mc,"startUseItem");stage=13;}
   case 13->{if(!(mc.screen instanceof NativeDoorScreen screen))return;tab(screen,3);click(screen,SpaceDoorDialog.SECURITY,1);need(screen.edit().securityMode()==0,"security previous option uses right-click");tab(screen,0);for(int i=0;i<5;i++)click(screen,SpaceDoorDialog.MOTION);need(screen.edit().sliding()&&screen.edit().direction()==1,"real motion options select Sliding Up from X");click(screen,1);stage=14;wait=ticks;}
   case 14->{if(mc.screen!=null||tile.settings().securityMode()!=0||tile.settings().door().direction!=1||ticks<wait+20)return;mode(7);stage=15;}
   case 15->{if(!actor(mc,GameType.SURVIVAL,Items.AIR)||ticks<wait+25)return;if(NativeDoorSelection.update(1)==null)return;call(mc,"startUseItem");stage=16;wait=ticks;}
   case 16->{if(!allOpen(mc)||tile.largeVisual().geometry().bounds().maxY<root.getY()+5||ticks<wait+30)return;mode(8);stage=17;}
   case 17->{if(!actor(mc,GameType.SURVIVAL,Items.AIR)||mc.player.getY()<root.getY()+4||mc.player.getXRot()<89||ticks<wait+25)return;var target=NativeDoorSelection.update(1);if(target==null)return;need(target.hit().getLocation().y>root.getY()+4&&target.hit().getBlockPos().getY()==root.getY()+2,"actual client pick maps overhanging leaf to reserved top member");call(mc,"startUseItem");stage=18;wait=ticks;}
   case 18->{if(tile.getBlockState().getValue(NativeLargeDoorBlock.OPEN)||ticks<wait+20)return;mode(9);stage=19;}
   case 19->{if(!actor(mc,GameType.CREATIVE,Items.AIR)||ticks<wait+30)return;if(NativeDoorSelection.update(1)==null)return;call(mc,"pickBlock");stage=20;wait=ticks;}
   case 20->{if(!actor(mc,GameType.CREATIVE,LargeDoorWorldClientFixture.item())||ticks<wait+20)return;var tag=mc.player.getMainHandItem().getOrDefault(DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY).copyTag();need(tag.getCompound("SpaceDoorSettings").getInt("SpaceSlideDirection")==1&&!tag.toString().contains("InsertedToken"),"actual far-member configured pick keeps vertical choices and excludes inventory");var model=mc.getItemRenderer().getModel(mc.player.getMainHandItem(),mc.level,mc.player,0);need(model instanceof NativeDoorItemModel.Selected selected&&selected.modelId().contains("sliding"),"public Large configured icon follows measured sliding policy");mode(5);stage=21;}
   case 21->{if(!actor(mc,GameType.SURVIVAL,Items.STONE_PICKAXE)||ticks<wait+25)return;if(NativeDoorSelection.update(1)==null)return;mc.options.keyAttack.setDown(true);call(mc,"startAttack");stage=22;wait=ticks;}
   case 22->{if(!allAir(mc))return;mc.options.keyAttack.setDown(false);wait=ticks;stage=23;}
   case 23->{if(ticks<wait+25)return;need(mc.player.getInventory().getItem(4).is(NativeCredentialItems.ACCESS_CARD.get())&&mc.player.getInventory().getItem(4).getCount()==1,"returned credential survives actual all9 harvest");mode(6);stage=24;}
   case 24->{if(ticks<wait+30)return;mode(10);stage=40;}
   case 70->{
    if(mc.screen!=null || tile==null || !tile.settings().fullIris() || tile.settings().irisBlades()!=6)return;
    mode(23);stage=71;
   }
   case 71->{
    if(Math.abs(mc.player.getZ()-9.5)>.03 || ticks<wait+25)return;
    mc.options.hideGui=true;mc.options.fov().set(65);mc.options.bobView().set(false);
    mc.options.cloudStatus().set(CloudStatus.OFF);
    capture("iris-closed.png");stage=72;
   }
   case 72->{if(!captured)return;mode(24);stage=73;}
   case 73->{
    if(!allOpen(mc)||ticks<wait+80)return;
    capture("iris-open.png");stage=74;
   }
   case 74->{
    if(!captured)return;
    renderer(mc,false,tile);
    capture("iris-open-no-renderer.png");stage=75;
   }
   case 75->{
    if(!captured)return;
    renderer(mc,true,tile);
    mode(25);stage=76;
   }
   case 76,78->{
    var at=LargeDoorWorldClientFixture.IRIS_GROUP;
    if(!(mc.level.getBlockEntity(at) instanceof NativeLargeDoorEntity leader) ||
       leader.largeVisual().geometry()==null || leader.largeVisual().geometry().columns()!=2 ||
       leader.largeVisual().geometry().rows()!=2 || leader.settings().irisBlades()!=8 ||
       Math.abs(mc.player.getZ()-11.5)>.03 || ticks<wait+55)return;
    boolean open=stage==78;
    if(leader.getBlockState().getValue(NativeLargeDoorBlock.OPEN)!=open)return;
    capture(open?"iris-joined-open.png":"iris-joined-closed.png");stage++;
   }
   case 77->{if(!captured)return;mode(26);stage=78;}
   case 79->{if(!captured)return;
    mc.level.disconnect();mc.disconnect();stage=30;
   }
   case 50->{
    if(tile==null||tile.largeVisual().geometry()==null||tile.largeVisual().geometry().columns()!=2||ticks<80
            ||!actor(mc,GameType.SURVIVAL,VandorLabsBootstrap.CONFIGURIZER.get()))return;
    var target=NativeDoorSelection.update(1);
    if(target==null)return;
    need(target.root().equals(root.east(3)),"joined ray targets the clicked physical follower owner");
    call(mc,"startUseItem");stage=51;
   }
   case 51->{
    if(!(mc.screen instanceof NativeDoorScreen screen))return;
    need(screen.getMenu().tile.getBlockPos().equals(root.east(3)),"shared editor opens on the follower");
    need(screen.button(23).getMessage().getString().equals("Join: On"),"authoritative saved Join arrives in the editor");
    click(screen,23);stage=52;wait=ticks;
   }
   case 52->{
    if(!(mc.screen instanceof NativeDoorScreen screen)||!screen.button(23).getMessage().getString().equals("Join: Off")
            ||tile.largeVisual().geometry().columns()!=1)return;
    click(screen,23,1);stage=53;wait=ticks;
   }
   case 53->{
    if(!(mc.screen instanceof NativeDoorScreen screen)||!screen.button(23).getMessage().getString().equals("Join: On")
            ||tile.largeVisual().geometry().columns()!=2)return;
    click(screen,1);mode(17);stage=54;
   }
   case 54->{
    if(mc.screen!=null||mc.player.getZ()<8||ticks<wait+30)return;
    var geometry=tile.largeVisual().geometry();
    var follower=(NativeLargeDoorEntity)mc.level.getBlockEntity(root.east(3));
    need(geometry.columns()==2&&geometry.rows()==2&&follower.largeVisual().geometry()==geometry&&tile.rendersAssembly()
            &&!follower.rendersAssembly(),"all client parts use one joined renderer and collision snapshot");
    need(geometry.bounds().getXsize()>5.5&&geometry.bounds().getYsize()>5.5,"production bounds span the full 6 by 6 plane");
    mc.options.hideGui=true;mc.options.fov().set(62);mc.options.bobView().set(false);mc.options.cloudStatus().set(CloudStatus.OFF);
    capture("joined-large-positive.png");stage=55;
   }
   case 55->{
    if(!captured)return;
    renderer(mc,false,tile);
    capture("joined-large-negative.png");stage=56;
   }
   case 56->{
    if(!captured)return;
    renderer(mc,true,tile);
    // The anchor draws the whole opening, so it must render while its own section is out of view.
    try{var field=net.minecraft.client.renderer.LevelRenderer.class.getDeclaredField("globalBlockEntities");field.setAccessible(true);
     need(((java.util.Set<?>)field.get(mc.levelRenderer)).contains(tile),"joined Large Door anchor draws as a global block entity");}
    catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
    mode(18);stage=57;
   }
   case 57->{
    if(tile.settings().door().sliding||!tile.getBlockState().getValue(NativeLargeDoorBlock.OPEN)||ticks<wait+60)return;
    // From straight above the opening (posed by the server): opened hinged leaves must reach about half the group's width.
    if(mc.player.getXRot()<85||mc.player.getY()<root.getY()+10){need(ticks<wait+400,"camera above the opening: pitch="+mc.player.getXRot()+" pos="+mc.player.position());return;}
    mc.options.fov().set(70);
    capture("joined-rotating-top.png");stage=58;wait=ticks;
   }
   case 58->{
    if(!captured)return;
    // The shot is kept for review; the leaves must swing with the group's two columns (see DoorLeafSwingChecks for the reach).
    need(com.vandorlabs.neoforge.NativeDoorRenderer.lastLeafAcross==2,"opened joined leaves swing with the group's column count: "+com.vandorlabs.neoforge.NativeDoorRenderer.lastLeafAcross);
    com.vandorlabs.neoforge.NativeDoorRenderer.lastGlassScale=null;mode(19);stage=59;wait=ticks;
   }
   case 59->{
    if(tile.settings().door().design!=15||tile.settings().glass().material<0||ticks<wait+40)return;
    var scale=com.vandorlabs.neoforge.NativeDoorRenderer.lastGlassScale;
    if(scale==null)return;
    need(Math.abs(scale[0]-3)<1e-9&&Math.abs(scale[1]-3)<1e-9,"Tile glass is laid out for the joined 2x2 leaf (3x3), not one module: "+scale[0]+"x"+scale[1]);
    System.out.println("[vandorlabs][large-door-world-client] joined render PASS global anchor, full-width rotating leaves, group-sized Tile glass");
    mode(20);stage=60;
   }
   case 60,62->{
    int layout=stage==60?0:1;
    if(tile.settings().door().design!=23||tile.settings().textureLayout()!=layout||ticks<wait+35)return;
    capture(layout==0?"joined-art-stretch.png":"joined-art-tiled.png");stage++;
   }
   case 61->{if(!captured)return;mode(21);stage=62;}
   case 63->{if(!captured)return;mode(22);wait=ticks;stage=64;}
   case 64->{
    var at=LargeDoorWorldClientFixture.TERRAIN;
    if(!(mc.level.getBlockEntity(at) instanceof NativeLargeDoorEntity single)||!NativeDoorRenderer.terrainVisible(single))return;
    need(!single.joinEnabled(),"independent Large Door publishes its resting mesh");
    capture("independent-terrain.png");stage=65;
   }
   case 65->{if(!captured)return;mc.level.disconnect();mc.disconnect();stage=30;}
   case 40->{
    var front=net.minecraft.core.Direction.from2DDataValue(horizontal);
    if(ticks<wait+20||!actor(mc,GameType.SURVIVAL,LargeDoorWorldClientFixture.item()))return;
    if(!(mc.hitResult instanceof BlockHitResult hit)||!hit.getBlockPos().equals(HorizontalLargeDoorPlayerFixture.support(front))||hit.getDirection()!=front)return;
    call(mc,"startUseItem");stage=41;wait=ticks;
   }
   case 41->{
    var h=horizontalTile(mc);
    if(h==null||h.largeVisual().geometry()==null||!actor(mc,GameType.SURVIVAL,Items.AIR)||ticks<wait+25)return;
    need(h.isHorizontal()&&h.largeVisual().geometry().key().horizontal(),"horizontal role and immutable render geometry synchronized");
    mode(14);stage=42;
   }
   case 42->{
    if(!actor(mc,GameType.CREATIVE,Items.AIR)||mc.player.getY()<root.getY()+2||ticks<wait+35)return;
    var h=horizontalTile(mc);
    need(h!=null&&(Object)mc.getBlockEntityRenderDispatcher().getRenderer(h) instanceof NativeDoorRenderer,"production horizontal BER");
    if(LargeDoorWorldClientFixture.horizontalOnly() && !NativeDoorRenderer.terrainVisible(h))return;
    mc.options.hideGui=true;mc.options.fov().set(42);mc.options.bobView().set(false);
    capture("horizontal-large-"+horizontal+"-positive.png");stage=43;
   }
   case 43->{
    if(!captured)return;var h=horizontalTile(mc);renderer(mc,false,h);
    NativeDoorRenderer.clear(mc.level);
    need(mc.getBlockEntityRenderDispatcher().getRenderer(h)==null,"horizontal renderer-disabled control");
    capture("horizontal-large-"+horizontal+"-negative.png");stage=44;
   }
   case 44->{
    if(!captured||NativeDoorSelection.update(1)==null)return;
    renderer(mc,true,horizontalTile(mc));
    call(mc,"startUseItem");stage=45;wait=ticks;
   }
   case 45->{
    var h=horizontalTile(mc);
    if(h==null||!h.getBlockState().getValue(NativeLargeDoorBlock.OPEN)||ticks<wait+15)return;
    capture("horizontal-large-"+horizontal+"-open.png");stage=48;
   }
   case 48->{if(captured){mode(15);stage=46;}}
   case 46->{
    if(horizontalTile(mc)!=null||ticks<wait+15)return;
    if(++horizontal<4){mode(10+horizontal);stage=40;return;}
    mode(16);stage=47;
   }
   case 47->{
    if(!mc.player.getInventory().getItem(8).is(Items.EMERALD))return;
    mc.level.disconnect();mc.disconnect();stage=30;
   }
  }
 }
 private static NativeLargeDoorEntity horizontalTile(Minecraft mc){
  var front=net.minecraft.core.Direction.from2DDataValue(horizontal);
  return mc.level.getBlockEntity(HorizontalLargeDoorPlayerFixture.anchor(front)) instanceof NativeLargeDoorEntity tile?tile:null;
 }
 @SubscribeEvent public static void frame(RenderFrameEvent.Post event){if(!LargeDoorWorldClientFixture.enabled()||capture==null||++frames<8)return;String name=capture;capture=null;var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),message->{captured=true;});}
}
