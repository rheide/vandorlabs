package com.vandorlabs.neoforge.canopy;

import com.vandorlabs.neoforge.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;

/** Real client modes/inventory/look/use packets and dedicated Canopy editor transport. */
@EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)
public final class CanopyEditorWorldClientChecks {
 private static int step,phase,ticks,sent,window;private static boolean captured;private static String capture;
 @EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)public static final class Binding {
  @SubscribeEvent public static void screens(RegisterMenuScreensEvent event){if(CanopyEditorWorldFixture.enabled()&&!CanopyEditorWorldFixture.canonical())NativeCanopyScreen.register(event,CanopyEditorWorldFixture.menuType);}
 }
 private static void need(boolean yes,String why){if(!yes)throw new AssertionError("Canopy editor client step="+step+" phase="+phase+": "+why);}
 private static void ack(){PacketDistributor.sendToServer(new CanopyEditorWorldFixture.Ack(step));step++;phase=0;sent=ticks;}
 private static int lastHud=-1;
 private static void click(NativeCanopyScreen screen,int id,int button){var widget=screen.button(id);need(widget!=null&&widget.active,"available widget "+id);need(screen.mouseClicked(widget.getX()+widget.getWidth()/2D,widget.getY()+10,button),"actual button click "+id);}
 @SubscribeEvent public static void tick(ClientTickEvent.Post event){if(!CanopyEditorWorldFixture.enabled())return;var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.gameMode==null)return;ticks++;if(ticks%100==0)System.out.println("[vandorlabs][canopy-editor-world] waiting step="+step+" phase="+phase+" mode="+mc.gameMode.getPlayerMode()+" held="+mc.player.getMainHandItem()+" screen="+mc.screen);need(ticks<3000,"timeout mode="+mc.gameMode.getPlayerMode()+" held="+mc.player.getMainHandItem()+" slot="+mc.player.getInventory().selected+" position="+mc.player.position()+" screen="+mc.screen);var marker=mc.level.getBlockState(CanopyEditorWorldFixture.ACK);if(!marker.is(Blocks.NOTE_BLOCK)||marker.getValue(NoteBlock.NOTE)!=step)return;
  if(step==6){if(CanopyEditorWorldFixture.canonical()){
 var pos=CanopyEditorWorldFixture.ROOTS[0];
 if(mc.player.getZ()<pos.getZ()+2||mc.gameMode.getPlayerMode()!=net.minecraft.world.level.GameType.SPECTATOR)return;
 mc.options.hideGui=true;
 if(ticks<sent+30)return;
 if(lastHud!=6){
  if(!CanopyEditorWorldFixture.mainHud().isEmpty()||CanopyEditorWorldFixture.splitInstruments()){
   if(!(mc.level.getBlockEntity(pos) instanceof NativeCanopyEntity opened)||opened.links().progress()<.999)return;
   if(CanopyEditorWorldFixture.splitInstruments())com.vandorlabs.neoforge.NativeCanopyHudProof.verifySplit(opened.publication().visual());
   else com.vandorlabs.neoforge.NativeCanopyHudProof.verify(opened.publication().visual());
  }
  lastHud=6;capture=CanopyEditorWorldFixture.splitInstruments()?"long-canopy-split-open.png":
    CanopyEditorWorldFixture.mainHud().isEmpty()?"long-canopy-pilot-view.png":"main-hud-open.png";captured=false;return;
 }
 if(!captured)return;
 }if(Boolean.getBoolean("vandorlabs.canopyMotionPacketCheck"))CanopyMotionPacketClientChecks.run(mc);mc.options.keyShift.setDown(false);System.out.println("[vandorlabs][canopy-editor-world] client PASS ordinary/tool normal+sneak, live widgets, blocked ack, stale window; private editor only");mc.stop();return;}
  BlockPos root=CanopyEditorWorldFixture.root(step);var owner=mc.level.getBlockEntity(root) instanceof NativeCanopyEntity tile?tile:null;if(owner==null||owner.inert())return;
  if(phase==0){if(mc.screen!=null||mc.gameMode.getPlayerMode()!=CanopyEditorWorldFixture.mode(step)||mc.player.getInventory().selected!=0||!ItemStack.matches(mc.player.getMainHandItem(),CanopyEditorWorldFixture.held(step))||mc.player.position().distanceToSqr(root.getX()+.5,100,root.getZ()-3)>.02||ticks<sent+15)return;boolean sneak=CanopyEditorWorldFixture.sneak(step);mc.options.keyShift.setDown(sneak);mc.player.setShiftKeyDown(sneak);mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(mc.player,sneak?net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.PRESS_SHIFT_KEY:net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.RELEASE_SHIFT_KEY));sent=ticks;phase=10;return;}
  if(phase==10){if(ticks<sent+5)return;mc.gameRenderer.pick(1);need(mc.hitResult instanceof BlockHitResult,"real block ray="+mc.hitResult);var hit=(BlockHitResult)mc.hitResult;need(mc.level.getBlockEntity(hit.getBlockPos()) instanceof NativeCanopyEntity hitTile&&NativeCanopyLifecycle.owner(hitTile).getBlockPos().equals(root),"looked-at canopy owner="+hit.getBlockPos());var picked=com.vandorlabs.neoforge.client.NativeDoorSelection.update(1);need(picked!=null&&picked.root().equals(root),"actual external target dispatch");try{var use=Minecraft.class.getDeclaredMethod("startUseItem");use.setAccessible(true);use.invoke(mc);}catch(ReflectiveOperationException failed){throw new IllegalStateException("Actual Canopy use input",failed);}System.out.println("[vandorlabs][canopy-editor-world] action step="+step+" actual startUseItem target="+hit.getBlockPos());sent=ticks;phase=1;return;}
  if(step==3){if(ticks<sent+20)return;need(mc.screen==null,"Survival no-tool refuses editor");ack();return;}
  if(!(mc.screen instanceof NativeCanopyScreen screen)||!(mc.player.containerMenu instanceof NativeCanopyMenu menu))return;
  if(phase==1){need(menu.tile==owner&&menu.getType()==CanopyEditorWorldFixture.menu(),"same dedicated menu bound to actual owner");window=menu.containerId;if(step==4){var slider=screen.children().stream().filter(w->w instanceof NativeIntegerSlider).map(w->(NativeIntegerSlider)w).findFirst().orElseThrow();need(screen.mouseClicked(slider.getX()+slider.getWidth()-1,slider.getY()+10,0),"actual depth slider");screen.mouseDragged(slider.getX()+slider.getWidth()-1,slider.getY()+10,0,100,0);screen.mouseReleased(0,0,0);}else{if(CanopyEditorWorldFixture.canonical()&&step<2){
       int choice=step==0?-25:-26;
       screen.activePicker().searchField().setValue("HUD");
       need(screen.activePicker().rows().contains(choice),"HUD picker contains "+choice);
       screen.choose(choice);
       if(step==0&&CanopyEditorWorldFixture.splitInstruments()){
           click(screen,93,0);
           var picker=screen.activePicker();
           picker.searchField().setValue("Compass");
           int compass=com.vandorlabs.screen.VehicleInstrument.COMPASS.choice;
           int row=picker.rows().indexOf(compass)-picker.scroll();
           need(row>=0&&row<picker.visible(),"side compass is a visible selectable row");
           need(screen.mouseClicked(screen.panel().listX+10,picker.top()+22*row+11,0),"actual side compass row click");
           click(screen,2,1);
           click(screen,90,0);
       }
    }click(screen,2,0);}sent=ticks;phase=2;return;}
  if(phase==2){if(step==4){if(screen.error().isEmpty())return;need(screen.editingSettings().data().depth==16&&owner.settings().data().depth==16,"authoritative blocked reply restores draft and owner");}else if(owner.settings().data().tint!=(step<3?(step+2)%4:2))return;if(CanopyEditorWorldFixture.canonical()&&step<2&&owner.settings().data().material!=(step==0?-25:-26))return;if(CanopyEditorWorldFixture.splitInstruments()&&step<3){
 var side=owner.settings().data().side;
 if(side==null||side.material!=com.vandorlabs.screen.VehicleInstrument.COMPASS.choice||side.tint!=0)return;
 }if(step==0||step==4){capture="canopy-editor-player-"+step+".png";captured=false;phase=3;}else{screen.onClose();phase=4;}sent=ticks;return;}
  if(phase==3&&captured){screen.onClose();phase=4;sent=ticks;return;}
  if(phase==4){/* Closing changes mc.screen, handled below on the next tick. */}
 }
 @SubscribeEvent public static void closed(ClientTickEvent.Post event){if(!CanopyEditorWorldFixture.enabled()||phase!=4)return;var mc=Minecraft.getInstance();if(mc.player==null||mc.screen!=null||ticks<sent+5)return;if(CanopyEditorWorldFixture.canonical()&&step<2&&phase==4&&ticks<sent+25)return;
 if(CanopyEditorWorldFixture.canonical()&&step<2&&lastHud!=step){lastHud=step;capture=(CanopyEditorWorldFixture.mainHud().isEmpty()?"long-canopy-hud-":"main-hud-closed-")+step+".png";captured=false;return;}
 if(CanopyEditorWorldFixture.canonical()&&step<2&&!captured)return;
 if(step==5){var owner=(NativeCanopyEntity)mc.level.getBlockEntity(CanopyEditorWorldFixture.root(step));var tag=new net.minecraft.nbt.CompoundTag();owner.settings().write(tag);tag.putInt("CanopyShade",17);PacketDistributor.sendToServer(new CanopySettingsPayload(new NativeCanopyEdit(owner.getBlockPos(),window,999,NativeCanopySettings.read(tag))));}ack();}
 @SubscribeEvent public static void frame(RenderFrameEvent.Post event){if(!CanopyEditorWorldFixture.enabled()||capture==null)return;String name=capture;capture=null;var mc=Minecraft.getInstance();net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),ignored->captured=true);}
}
