package com.vandorlabs.neoforge.navigation;
import com.vandorlabs.neoforge.screen.*;import com.vandorlabs.neoforge.navigation.observer.*;import com.vandorlabs.redstone.ChannelList;
import net.minecraft.core.*;import net.minecraft.core.registries.BuiltInRegistries;import net.minecraft.resources.ResourceLocation;import net.minecraft.server.level.*;import net.minecraft.world.*;import net.minecraft.world.item.*;import net.minecraft.world.level.*;import net.minecraft.world.level.block.Blocks;import net.minecraft.network.*;import net.minecraft.network.codec.*;import net.minecraft.network.protocol.common.custom.CustomPacketPayload;import net.neoforged.bus.api.SubscribeEvent;import net.neoforged.fml.common.EventBusSubscriber;
@EventBusSubscriber(modid="vandorlabs")
public final class NativeNavigationClientFixture {
 public static final BlockPos TABLE=new BlockPos(0,96,2),HAIKU=new BlockPos(-3,96,2),SCREEN=new BlockPos(3,96,2),DISH=new BlockPos(-5,96,-6),ARRAY=new BlockPos(2,96,-6),ACK=new BlockPos(8,96,2);private static ServerPlayer actor;private static int stage;private static boolean ready;
 public static boolean fullBay(){return Boolean.getBoolean("vandorlabs.navigationFullBayChecks");}
 public static boolean enabled(){return Boolean.getBoolean("vandorlabs.navigationClientCheck");}
 public record Mode(int operation) implements CustomPacketPayload{public static final Type<Mode> TYPE=new Type<>(ResourceLocation.parse("vandorlabs:navigation_client_fixture"));public Type<? extends CustomPacketPayload> type(){return TYPE;}}
 @EventBusSubscriber(modid="vandorlabs",bus=EventBusSubscriber.Bus.MOD)public static class Packets{@SubscribeEvent public static void register(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent e){if(enabled())e.registrar("1").playToServer(Mode.TYPE,new StreamCodec<RegistryFriendlyByteBuf,Mode>(){public Mode decode(RegistryFriendlyByteBuf b){if(b.readableBytes()!=1)throw new IllegalArgumentException();return new Mode(b.readUnsignedByte());}public void encode(RegistryFriendlyByteBuf b,Mode p){b.writeByte(p.operation);}},(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer a)try{apply(a,p.operation);}catch(Throwable error){error.printStackTrace();System.out.println("[vandorlabs][navigation-client] FAIL "+error);a.getServer().halt(false);}}));}}
 private static void need(boolean value,String message){if(!value)throw new AssertionError("Navigation client server stage="+stage+": "+message);}
 private static void held(ItemStack stack){actor.getInventory().selected=0;actor.setItemInHand(InteractionHand.MAIN_HAND,stack);actor.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);actor.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));actor.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(-2,0,0,stack.copy()));actor.inventoryMenu.broadcastChanges();}
 @SubscribeEvent public static void login(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e){if(!enabled()||!(e.getEntity() instanceof ServerPlayer a))return;actor=a;var w=a.serverLevel();for(int x=-10;x<=10;x++)for(int z=-10;z<=10;z++){w.setBlock(new BlockPos(x,95,z),Blocks.STONE.defaultBlockState(),3);for(int y=96;y<109;y++)w.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState(),3);}a.setGameMode(GameType.SURVIVAL);a.getInventory().clearContent();held(ItemStack.EMPTY);a.connection.teleport(.5,96,-3,0,0);NativeObserverClientScene.begin(a,DISH,ARRAY);
  for(var p:new BlockPos[]{TABLE,TABLE.east(),HAIKU})w.setBlock(p,NativeNavigationTableBindings.ANGLED.defaultBlockState().setValue(NativeNavigationTableBlock.FACING,Direction.SOUTH),3);for(var p:new BlockPos[]{TABLE,TABLE.east()})((NativeNavigationTableEntity)w.getBlockEntity(p)).setRxChannels(ChannelList.of(71));
  var block=(NativeScreenBlock)BuiltInRegistries.BLOCK.get(ResourceLocation.parse("vandorlabs:programmable_diagonal_screen"));w.setBlock(SCREEN,block.defaultBlockState().setValue(NativeScreenBlock.HORIZONTAL_FACING,Direction.SOUTH),3);var screen=(NativeScreenEntity)w.getBlockEntity(SCREEN);var tag=screen.saveWithoutMetadata(w.registryAccess());tag.putInt("PrimarySurfaceTexture",-5);tag.putIntArray("RedstoneChannels",new int[]{71});screen.loadWithComponents(tag,w.registryAccess());w.sendBlockUpdated(SCREEN,screen.getBlockState(),screen.getBlockState(),2);var chip=com.vandorlabs.neoforge.credentials.NativeChipTypes.variant("navigation");NativeNavigationChip.write(chip,w,0,2);((NativeNavigationTableEntity)w.getBlockEntity(TABLE.east())).setChip(chip);System.out.println("[vandorlabs][navigation-client] setup PASS actualSurvival/realObserverJournals/table/screen");}
 @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){if(!enabled()||actor==null||ready)return;if(NativeObserverClientScene.ready(actor.serverLevel(),DISH,ARRAY)){ready=true;power(actor.serverLevel(),DISH);power(actor.serverLevel(),ARRAY);held(new ItemStack(NativeNavigationItems.MODULE));actor.connection.teleport(.5,96,5.5,180,18);actor.serverLevel().setBlock(ACK,Blocks.STONE.defaultBlockState(),3);}}
 private static BlockPos supply(ServerLevel world,BlockPos core){
  return ((com.vandorlabs.neoforge.navigation.observer.NativeObserverEntity)world.getBlockEntity(core)).powerPort().below();
 }
 private static void power(ServerLevel world,BlockPos core){
  var port=supply(world,core);
  var block=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("vandorlabs:power_port"));
  world.setBlock(port,block.defaultBlockState(),3);
  var source=(com.vandorlabs.neoforge.ports.NativePowerPortEntity)world.getBlockEntity(port);
  var saved=source.saveWithoutMetadata(world.registryAccess());
  saved.putInt("PortEnergy",1000000);
  source.loadWithComponents(saved,world.registryAccess());
  need(source.configure(com.vandorlabs.neoforge.ports.NativePortData.placed(Direction.DOWN.get3DDataValue())),"installed Power Port points up");
 }
 private static NativeNavigationTableEntity table(){return (NativeNavigationTableEntity)actor.level().getBlockEntity(TABLE);}
 private static void apply(ServerPlayer a,int operation){if(operation==10&&fullBay()&&a==actor&&stage==1){need(!table().moduleStack().isEmpty()&&a.getMainHandItem().is(NativeNavigationItems.MODULE)&&a.getMainHandItem().getCount()==1,"full bay refusal retains module and held item");held(ItemStack.EMPTY);a.serverLevel().setBlock(ACK.east(5),Blocks.STONE.defaultBlockState(),3);System.out.println("[vandorlabs][navigation-client] full-bay PASS actualSurvival/refusedInsert/soleModuleRetained/heldUnchanged");return;}need(a==actor&&operation==stage,"actor/order");var t=table();switch(operation){case 0->{surface(a,t);need(a.getMainHandItem().isEmpty()&&!t.moduleStack().isEmpty()&&NativeNavigationModuleData.count(t.moduleStack())>0,"real insertion consumes once and scans entire sources");if(fullBay())held(new ItemStack(NativeNavigationItems.MODULE));}case 1->{need(a.getMainHandItem().is(NativeNavigationItems.MODULE)&&a.getMainHandItem().getCount()==1&&t.moduleStack().isEmpty()&&NativeNavigationModuleData.count(a.getMainHandItem())>0,"real extraction retains full scanned data");var module=a.getMainHandItem().copy();a.getInventory().setItem(2,module);held(ItemStack.EMPTY);var owner=t.reader();var c=owner.canvas();var point=owner.plane().overlayPoint(c.buttonU(5),c.buttonV(5));double x=point.x-.5,y=point.y-(96+a.getEyeHeight()),z=point.z-5.5;float yaw=(float)Math.toDegrees(Math.atan2(-x,z)),pitch=(float)-Math.toDegrees(Math.atan2(y,Math.hypot(x,z)));a.connection.teleport(.5,96,5.5,yaw,pitch);}case 2->{for(var at:new BlockPos[]{DISH,ARRAY})a.serverLevel().removeBlock(supply(a.serverLevel(),at),false);need(a.containerMenu==a.inventoryMenu,"angled authored-plane action did not open config");a.connection.teleport(1.0,98,8,180,37);}case 3->{need(a.getInventory().getItem(2).is(NativeNavigationItems.MODULE)&&NativeNavigationModuleData.count(a.getInventory().getItem(2))>0,"sole extracted module owner");System.out.println("[vandorlabs][navigation-client] ownership PASS survivalInsert/extract/fullGeography/angledRay");
    held(new ItemStack(com.vandorlabs.neoforge.VandorLabsBootstrap.CONFIGURIZER.get()));
    a.connection.teleport(.5,96,5.5,180,18);
   }case 4->{
    var configured=new NativeNavigationTableDisplay(true,2,true);
    var root=t.reader();
    need(a.containerMenu==a.inventoryMenu&&t.rxChannels().equals(ChannelList.of(73))&&t.texture()==animatedArtwork()
            &&t.playback().equals(configured)&&!root.artworkOn(),"actual editor saves authored artwork, playback, speed and activation");
    var saved=root.saveWithoutMetadata(a.registryAccess());
    var member=t.saveWithoutMetadata(a.registryAccess());
    need(NativeNavigationTableDisplay.read(member).equals(configured),"playback follows every joined cell");
    var clone=new NativeNavigationTableEntity(root.getBlockPos(),root.getBlockState());
    clone.loadWithComponents(saved,a.registryAccess());
    need(!clone.inert()&&clone.playback().equals(configured)&&clone.texture()==animatedArtwork(),"artwork settings survive saved reload");
    saved.remove(NativeNavigationTableDisplay.ANIMATED);saved.remove(NativeNavigationTableDisplay.SPEED);
    saved.remove(NativeNavigationTableDisplay.REDSTONE);
    clone.loadWithComponents(saved,a.registryAccess());
    need(!clone.inert()&&clone.playback().equals(NativeNavigationTableDisplay.DEFAULT),"old saves use Animated, Normal and Manual");
    a.serverLevel().setBlock(TABLE.above(),Blocks.REDSTONE_BLOCK.defaultBlockState(),3);
    a.serverLevel().setBlock(ACK.east(6),Blocks.STONE.defaultBlockState(),3);
    System.out.println("[vandorlabs][navigation-client] editor PASS Configurizer/display playback/reverse speed/activation/receive/Done/saved defaults");
   }case 5->{
    need(t.reader().artworkOn(),"power at a joined member activates the artwork");
    a.serverLevel().removeBlock(TABLE.above(),false);
    power(a.serverLevel(),DISH);
    a.connection.teleport(DISH.getX()+.5,DISH.getY(),DISH.getZ()-2.5,0,15);
    a.serverLevel().setBlock(ACK.east(7),Blocks.STONE.defaultBlockState(),3);
   }case 6->{
    var observer=(NativeObserverEntity)a.serverLevel().getBlockEntity(DISH);
    need(a.containerMenu==a.inventoryMenu&&observer.radar()&&observer.redstoneActivation()&&observer.powered()
            &&!observer.scanning()&&observer.channels().equals(ChannelList.of(79))
            &&observer.getRedstoneChannels().equals(ChannelList.of(73)),"connected Observer UI edits independent banks and keeps RF-connected Idle");
    var saved=observer.saveWithoutMetadata(a.registryAccess());
    var clone=new NativeObserverEntity(DISH,observer.getBlockState());
    clone.loadWithComponents(saved,a.registryAccess());
    need(!clone.inert()&&clone.channels().equals(ChannelList.of(79))&&clone.getRedstoneChannels().equals(ChannelList.of(73)),
            "Observer separate banks survive loading");
    saved.remove("RedstoneChannels");
    clone.loadWithComponents(saved,a.registryAccess());
    need(!clone.inert()&&clone.getRedstoneChannels().equals(ChannelList.of(79)),"existing Observer serves the implicit receiver");
    a.serverLevel().setBlock(ACK.east(8),Blocks.STONE.defaultBlockState(),3);
    System.out.println("[vandorlabs][navigation-client] observer editor PASS RF/scan/Redstone/distinct Rx and Tx/saved and legacy banks");
   }default->throw new IllegalArgumentException();}a.serverLevel().setBlock(ACK.east(operation+1),Blocks.STONE.defaultBlockState(),3);stage++;}
 static int animatedArtwork(){
  var entries=com.vandorlabs.neoforge.ModernFinishCatalog.ENTRIES;
  for(int i=0;i<entries.size();i++){
   var entry=entries.get(i);
   if(i==entry.canonical()&&entry.visible()&&entry.playback()!=null&&entry.playback().frameCount()>1)return i;
  }
  throw new IllegalStateException("Navigation fixture requires authored animated artwork");
 }
 private static void surface(ServerPlayer actor,NativeNavigationTableEntity table){
  var world=actor.serverLevel();
  var data=NativeNavigationSurfaceData.get(world);
  int[] areas=NativeNavigationModuleData.surface(table.moduleStack(),world,data.atlas);
  need(areas.length>0&&data.atlas.tileCount()>0,"installed module records shared surface footprints");
  var tag=data.save(new net.minecraft.nbt.CompoundTag(),world.registryAccess());
  var restored=new com.vandorlabs.navigation.NavigationSurface.Atlas();
  restored.restore(tag.getByteArray("Tiles"));
  need(restored.tileCount()==data.atlas.tileCount(),"world atlas saved-data round trip");
  var pin=NativeNavigationChip.location(table.chipStack());
  var snapshot=com.vandorlabs.navigation.NavigationSurface.capture(restored,areas,pin.getInt("X"),pin.getInt("Z"));
  need(snapshot!=null,"area centered at the table has live pixels to store");
  var portable=table.chipStack().copy();
  NativeNavigationChip.writeSurface(portable,snapshot);
  need(snapshot.equals(NativeNavigationChip.surface(portable,world)),"portable surface chip codec round trip");
  System.out.println("[vandorlabs][navigation-client] surface PASS shared atlas/module/portable chip tiles="+restored.tileCount());
 }
 @SubscribeEvent public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){if(enabled()&&actor==e.getEntity()){need(stage==7,"complete player path");System.out.println("[vandorlabs][navigation-client] logout PASS");}}
 private NativeNavigationClientFixture(){}
}
