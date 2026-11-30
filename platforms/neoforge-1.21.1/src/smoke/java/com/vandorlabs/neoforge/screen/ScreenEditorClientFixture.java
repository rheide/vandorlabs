package com.vandorlabs.neoforge.screen;
import com.vandorlabs.screen.ScreenFamily;
import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
/** Real vanilla interaction/menu/network focus using private production-class hosts. */
@EventBusSubscriber(modid="vandorlabs")
public final class ScreenEditorClientFixture {
 static final BlockPos ROOT=new BlockPos(0,96,0),ACK=ROOT.east(3);static final java.util.Map<ScreenFamily,NativeScreenBlock> BLOCKS=new java.util.EnumMap<>(ScreenFamily.class);static BlockEntityType<NativeScreenEntity> TYPE;static MenuType<NativeScreenMenu> MENU;private static java.util.UUID actorId;private static int stage,openedStage=-1,initialLayout;private static boolean probed;
 public static boolean canonical(){return Boolean.getBoolean("vandorlabs.screenCanonical");}
 public static boolean canonicalInstalled(){return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("vandorlabs",ScreenFamily.SCREEN.id)) instanceof NativeScreenBlock;}
 public static boolean enabled(){return "screen-editor-client".equals(System.getProperty("vandorlabs.transmitterPhase"));}
 public record Ack(int step) implements CustomPacketPayload{static final Type<Ack> TYPE=new Type<>(ResourceLocation.parse("vandorlabs:screen_editor_client_ack"));public Type<? extends CustomPacketPayload> type(){return TYPE;}}
 @EventBusSubscriber(modid="vandorlabs",bus=EventBusSubscriber.Bus.MOD)public static final class Registration {
  @SubscribeEvent public static void register(net.neoforged.neoforge.registries.RegisterEvent event){if(!enabled()||canonical())return;event.register(Registries.BLOCK,h->{for(var family:ScreenFamily.values()){var block=NativeScreenBlock.create(family,BlockBehaviour.Properties.of(),()->TYPE,()->MENU);BLOCKS.put(family,block);h.register(ResourceLocation.parse("vandorlabs:screen_editor_client_"+family.ordinal()),block);}});event.register(Registries.BLOCK_ENTITY_TYPE,h->{TYPE=BlockEntityType.Builder.<NativeScreenEntity>of((p,s)->new NativeScreenEntity(TYPE,p,s,((NativeScreenBlock)s.getBlock()).family(),NativeScreenCatalog.INSTANCE),BLOCKS.values().toArray(Block[]::new)).build(null);h.register(ResourceLocation.parse("vandorlabs:screen_editor_client"),TYPE);});event.register(Registries.MENU,h->{MENU=net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create((id,inventory,b)->new NativeScreenMenu(MENU,id,inventory,b.readBlockPos()));h.register(ResourceLocation.parse("vandorlabs:screen_editor_client"),MENU);});}
  @SubscribeEvent public static void payload(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event){if(!enabled())return;if(!canonicalInstalled())ScreenSettingsPayload.register(event);event.registrar("1").playToServer(Ack.TYPE,new StreamCodec<RegistryFriendlyByteBuf,Ack>(){public Ack decode(RegistryFriendlyByteBuf b){if(b.readableBytes()!=1)throw new IllegalArgumentException("Editor fixture ack length");int step=b.readUnsignedByte();if(step>=21)throw new IllegalArgumentException("Editor fixture ack step");return new Ack(step);}public void encode(RegistryFriendlyByteBuf b,Ack p){b.writeByte(p.step);}},(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer player)ack(player,p.step);}));}
 }
 @SubscribeEvent public static void opened(net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Open event){if(!enabled()||!(event.getEntity() instanceof ServerPlayer player)||!(event.getContainer() instanceof NativeScreenMenu))return;need(player.getUUID().equals(actorId),"menu actor");if(canonical())need(net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(event.getContainer().getType()).equals(ResourceLocation.fromNamespaceAndPath("vandorlabs",ScreenFamily.SCREEN.id)),"canonical dedicated menu identity");need(stage%2==0?player.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get())&&player.gameMode.getGameModeForPlayer()==GameType.SURVIVAL:player.isShiftKeyDown()&&player.getMainHandItem().isEmpty()&&player.gameMode.getGameModeForPlayer()==GameType.CREATIVE,"actual opening held item/mode/sneak");openedStage=stage;System.out.println("[vandorlabs][screen-editor-client] open stage="+stage);}
 private static void need(boolean value,String reason){if(!value)throw new AssertionError("Screen actual editor server stage="+stage+": "+reason);}
 @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event){if(!enabled()||!(event.getEntity() instanceof ServerPlayer player))return;if(canonical())for(var family:ScreenFamily.values()){var block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("vandorlabs",family.id));need(block instanceof NativeScreenBlock,"canonical registered role "+family);BLOCKS.put(family,(NativeScreenBlock)block);}actorId=player.getUUID();var world=player.serverLevel();world.getChunkAt(ROOT);for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){world.setBlock(new BlockPos(x,93,z),Blocks.STONE.defaultBlockState(),3);for(int y=94;y<=100;y++)world.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState(),3);}setup(player,0);System.out.println("[vandorlabs][screen-editor-client] setup PASS");}
 private static void setup(ServerPlayer player,int role){var world=player.serverLevel();probed=false;world.setBlock(ACK,Blocks.AIR.defaultBlockState(),3);world.setBlock(ROOT.east(),Blocks.AIR.defaultBlockState(),3);world.setBlock(ROOT,Blocks.AIR.defaultBlockState(),3);world.setBlock(ROOT,BLOCKS.get(ScreenFamily.values()[role]).defaultBlockState(),3);var tile=(NativeScreenEntity)world.getBlockEntity(ROOT);if(role==0||role==4)world.setBlock(ROOT.east(),BLOCKS.get(ScreenFamily.values()[role]).defaultBlockState(),3);tile.onLoad();NativeRedstoneChannels.flush(world);initialLayout=tile.screenSettings().surfaceLayout();player.setGameMode(GameType.SURVIVAL);player.getInventory().clearContent();player.getInventory().selected=0;player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(VandorLabsBootstrap.CONFIGURIZER.get()));player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);player.setShiftKeyDown(false);player.getAbilities().mayfly=true;player.getAbilities().flying=true;player.onUpdateAbilities();player.connection.teleport(.5,94.88,-3,0,0);player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));player.inventoryMenu.broadcastChanges();}
 private static void ack(ServerPlayer player,int step){need(enabled()&&player.getUUID().equals(actorId),"current actor");if(step>=14){need(!probed&&stage==(step-14)*2+1,"current stale-window probe");var tile=(NativeScreenEntity)player.serverLevel().getBlockEntity(ROOT);need(tile.screenSettings().surfaceLayout()==initialLayout&&tile.screenSettings().shallowDiagonal()==(tile.family()==ScreenFamily.DIAGONAL),"stale window payload left current state untouched");probed=true;player.serverLevel().setBlock(ACK,Blocks.GOLD_BLOCK.defaultBlockState(),3);return;}need(step==stage&&openedStage==stage,"ordered current actor/current opened menu");need(player.containerMenu instanceof NativeScreenMenu menu&&menu.tile==player.serverLevel().getBlockEntity(ROOT)&&menu.stillValid(player),"current installed menu");var tile=(NativeScreenEntity)player.serverLevel().getBlockEntity(ROOT);need(tile.family()==ScreenFamily.values()[stage/2],"current role");need(tile.screenSettings().activation().data().mode==1&&tile.transmission().local()&&tile.visual().frames().displayFit&&tile.controls(0).rows().size()==1&&tile.controls(0).rows().get(0).label().equals("Toggle")&&tile.screenSettings().channels().equals(com.vandorlabs.redstone.ChannelList.of(83102)),"real editor commands reached authority");if(stage%2==0){if(tile.family()==ScreenFamily.DIAGONAL)diagonalProfile(tile);else need(!tile.screenSettings().shallowDiagonal(),"other roles keep their own geometry");need(player.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&player.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get()),"tool mode synchronized");player.closeContainer();player.setGameMode(GameType.CREATIVE);player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);player.inventoryMenu.broadcastChanges();}else{need(probed&&player.gameMode.getGameModeForPlayer()==GameType.CREATIVE&&tile.screenSettings().surfaceLayout()==(initialLayout+1)%3,"ordinary creative-sneak same dialog and current layout");player.closeContainer();System.out.println("[vandorlabs][screen-editor-client] role PASS "+tile.family());if(stage<13)setup(player,stage/2+1);else player.serverLevel().setBlock(ACK,Blocks.STONE.defaultBlockState(),3);}stage++;}
 private static void diagonalProfile(NativeScreenEntity tile){
  var settings=tile.screenSettings();
  var key=com.vandorlabs.persistence.SaveSchema.Screen.SHALLOW_DIAGONAL;
  var access=tile.getLevel().registryAccess();
  var saved=tile.saveWithoutMetadata(access);
  var block=(NativeScreenBlock)tile.getBlockState().getBlock();
  need(settings.shallowDiagonal()&&saved.getBoolean(key)&&tile.getUpdateTag(access).getBoolean(key)
          &&NativeScreenItemSettings.choices(tile,access).getBoolean(key),"profile survives ordinary edits and reaches saved, public and picked-item data");
  var portable=new NativeScreenEntity(tile.getType(),ROOT,tile.getBlockState(),ScreenFamily.DIAGONAL,NativeScreenCatalog.INSTANCE);
  portable.loadWithComponents(saved,access);
  need(!portable.inert()&&portable.screenSettings().shallowDiagonal(),"saved profile reload");
  saved.remove(key);
  portable.loadWithComponents(saved,access);
  need(!portable.inert()&&!portable.screenSettings().shallowDiagonal(),"older diagonal save defaults Full");
  need(com.vandorlabs.neoforge.copifier.NativeCopifierScreenEdit.capture(tile).getBoolean(key),"profile included in the clipboard");
  need(block.geometry(tile.getBlockState(),tile.getLevel(),ROOT).collision().size()==13,"live loaded shape selects the shallow collision cache");
  for(int face=2;face<=5;face++)for(boolean inverted:new boolean[]{false,true}){
   var family=ScreenFamily.DIAGONAL;
   var state=new ScreenFamily.State(face,false,false,inverted);
   var shallow=NativeScreenGeometry.of(family,state,false,-1,false,-1,true,true);
   var full=NativeScreenGeometry.of(family,state,false,-1,false,-1,false,false);
   need(full.collision().size()==16&&shallow.collision().size()==13&&shallow.shallow(),"13 physical slices on either shallow face");
   var aim=switch(face){
    case 3->new net.minecraft.world.phys.Vec3(.5,2,.875);
    case 4->new net.minecraft.world.phys.Vec3(.125,2,.5);
    case 5->new net.minecraft.world.phys.Vec3(.875,2,.5);
    default->new net.minecraft.world.phys.Vec3(.5,2,.125);
   };
   var end=aim.add(0,-3,0);
   need(NativeScreenPicking.trace(family,state,full,aim,end)!=null
          &&NativeScreenPicking.trace(family,state,shallow,aim,end)==null,"profile removes the toe from mesh picking");
   var mesh=com.vandorlabs.screen.ScreenRenderGeometry.of(family,state,false,-1,false,-1,false,true);
   var control=com.vandorlabs.screen.ScreenControlLayout.of(family,state,0,false,-1,false,-1,false,true);
   need(mesh.bodies.getFirst().mesh==com.vandorlabs.render.ScreenHousingMesh.diagonal(inverted,true)
           &&mesh.surfaces.getFirst().quad==control.surface,"renderer and touch use the same shallow surface");
   var frame=com.vandorlabs.screen.ScreenChipMount.frame(family,face,inverted,false,1,true);
   need(frame.width==1D/16&&frame.normal.y==(inverted?-1:1)&&shallow.readerPick()!=null,"shallow chip tray mounts to the flat lip");
   need(com.vandorlabs.screen.ScreenJoinGeometry.basis(family,state,false,true).steps==2,"shallow profile can join across columns");
  }
  System.out.println("[vandorlabs][screen-editor-client] diagonal profile PASS mouse/packet/save/item/public/rays/collision/mount/mesh/join");
 }
 @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){if(enabled()&&event.getEntity().getUUID().equals(actorId)){need(stage==14,"all seven tool/ordinary dialogs completed");System.out.println("[vandorlabs][screen-editor-client] logout PASS");}}
}
