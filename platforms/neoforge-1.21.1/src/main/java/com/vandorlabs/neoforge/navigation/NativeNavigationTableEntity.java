package com.vandorlabs.neoforge.navigation;
import com.vandorlabs.navigation.*;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.neoforge.redstone.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
/** Inventories remain anchored in their physical cell when the joined surface changes. */
public final class NativeNavigationTableEntity extends BlockEntity implements NativeChannelMember {
 private boolean publicVisual;private long visualPosition;private boolean explicit;private boolean inert;private CompoundTag retained=new CompoundTag();
 private ItemStack chip=ItemStack.EMPTY,module=ItemStack.EMPTY;
 private BlockPos owner=BlockPos.ZERO,origin=BlockPos.ZERO,chipStorage=BlockPos.ZERO,moduleStorage=BlockPos.ZERO;
 private boolean formed=true,bay;private int width=1,depth=1,texture=NavigationMap.SURFACE,sequence,levelSignal;
 private NativeNavigationTableDisplay playback=NativeNavigationTableDisplay.DEFAULT;
 private boolean artworkPowered;
 private Direction display=Direction.NORTH,moduleFacing=Direction.NORTH;private ChannelList channels=ChannelList.EMPTY;
 private NavigationLayout.Screen cachedPlane;
 public NativeNavigationTableEntity(BlockPos pos,BlockState state){super(NativeNavigationTableBindings.ENTITY,pos,state);display=state.getValue(NativeNavigationTableBlock.FACING);}
 public NavigationLayout.Kind kind(){return ((NativeNavigationTableBlock)getBlockState().getBlock()).kind;}
 public boolean inert(){return inert;}public boolean publicVisual(){return publicVisual;}public BlockPos visualPosition(){return publicVisual?BlockPos.of(visualPosition):worldPosition;}
 public boolean mutable(){return !inert&&!publicVisual&&!isRemoved()&&level instanceof net.minecraft.server.level.ServerLevel server&&server.getServer().isSameThread()&&level.hasChunkAt(worldPosition)&&level.getBlockEntity(worldPosition)==this&&!com.vandorlabs.neoforge.gear.NativeGearHolds.reserved(level,worldPosition)&&!com.vandorlabs.neoforge.transfer.NativeTransferHolds.reserved(level,worldPosition)&&!com.vandorlabs.neoforge.ramp.NativeRampHeldOwners.blocked(level,worldPosition); }public boolean formed(){return !inert&&formed;}public boolean ownsReader(){return owner.equals(BlockPos.ZERO);}public boolean hasMount(){return !inert&&formed&&ownsReader();}public boolean hasModuleBay(){return !inert&&formed&&bay;}
 private NativeNavigationTableEntity at(BlockPos offset){if(publicVisual)return offset.equals(BlockPos.ZERO)?this:null;if(inert||level==null||!level.hasChunkAt(worldPosition.offset(offset)))return null;return level.getBlockEntity(worldPosition.offset(offset)) instanceof NativeNavigationTableEntity t?t:null;}
 public NativeNavigationTableEntity reader(){return at(owner);}public NativeNavigationTableEntity moduleStorage(){return at(moduleStorage);}public ItemStack storedModule(){return module;}public ItemStack storedChip(){return chip;}
 public ItemStack moduleStack(){if(publicVisual)return module;var t=moduleStorage();return t==null?ItemStack.EMPTY:t.module;}public ItemStack chipStack(){if(publicVisual)return chip;var t=at(chipStorage);return t==null?ItemStack.EMPTY:t.chip;}
 public boolean installModule(ItemStack stack){var t=moduleStorage();if(!mutable()||!hasModuleBay()||t==null||!t.mutable()||!t.module.isEmpty()||!NativeNavigationTableHooks.TABLE.moduleItem(stack))return false;t.module=stack.copyWithCount(1);t.sequence++;t.changed();changed();return true;}
 public ItemStack takeModule(){var t=moduleStorage();if(!mutable()||!hasModuleBay()||t==null||!t.mutable())return ItemStack.EMPTY;var result=t.module;t.module=ItemStack.EMPTY;t.sequence++;t.changed();changed();return result;}
 /** A successful receipt is required before transferring the player's physical chip. */
 public boolean setChip(ItemStack stack){if(!stack.isEmpty()&&(stack.getCount()!=1||!NativeNavigationTableHooks.TABLE.chipItem(stack)))return false;var t=at(chipStorage);if(!mutable()||t==null||!t.mutable())return false;t.chip=stack.copy();t.changed();changed();return true;}
 public Direction moduleFacing(){return moduleFacing;}public int moduleSequence(){var t=moduleStorage();return t==null?sequence:t.sequence;}
 public int texture(){var t=reader();return t!=null&&t!=this?t.texture:texture;}public boolean selectedNavigation(){return texture()==NavigationMap.SURFACE;}
 public void setTexture(int value){configure(value,playback(),rxChannels());}
 public ChannelList rxChannels(){var t=reader();return t!=null&&t!=this?t.channels:channels;}
 public void setRxChannels(ChannelList value){configure(texture(),playback(),value);}
 public NativeNavigationTableDisplay playback(){var t=reader();return t!=null&&t!=this?t.playback:playback;}
 public boolean artworkOn(){
  var root=reader();
  var t=root==null?this:root;
  return t.formed()&&NavigationScreenPolicy.visible(t.playback.redstone(),false,t.artworkPowered,false);
 }
 void configure(int choice,NativeNavigationTableDisplay settings,ChannelList receiving){
  if(!mutable())return;
  var t=reader();
  if(t!=null&&t!=this){t.configure(choice,settings,receiving);return;}
  if(explicit&&texture==choice&&playback.equals(settings)&&channels.equals(receiving))return;
  boolean channelsChanged=!channels.equals(receiving);
  if(channelsChanged)NativeRedstoneChannels.unregister(this);
  texture=choice;playback=settings;channels=receiving;explicit=true;
  settingsMembers(member->{member.inheritSettings(this);member.changed();});
  updateArtworkPower();
  changed();
  if(channelsChanged)NativeRedstoneChannels.queueRegistration(this);
 }
 int settingsPriority(){return (explicit?100000:0)+width*depth;}
 void inheritSettings(NativeNavigationTableEntity previous){texture=previous.texture;channels=previous.channels;playback=previous.playback;explicit=previous.explicit;}
 void tickArtworkPower(){
  if((artworkPowered||texture>=0&&playback.redstone())&&mutable()&&updateArtworkPower())
   level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
 }
 private boolean updateArtworkPower(){
  boolean powered=formed&&ownsReader()&&texture>=0&&playback.redstone()&&(levelSignal>0||memberPower());
  if(powered==artworkPowered)return false;
  artworkPowered=powered;
  return true;
 }
 private boolean memberPower(){
  BlockPos start=origin();
  for(int x=0;x<width;x++)for(int z=0;z<depth;z++){
   BlockPos pos=start.relative(display.getClockWise(),x).relative(display.getOpposite(),z);
   if(level.hasChunkAt(pos)&&level.getBlockEntity(pos) instanceof NativeNavigationTableEntity member
           &&member.owner.equals(worldPosition.subtract(pos))&&NativeLoadedRedstonePower.level(level,pos)>0)return true;
  }
  return false;
 }
 private void settingsMembers(java.util.function.Consumer<NativeNavigationTableEntity> consumer){if(level==null||level.isClientSide)return;var origin=origin();for(int x=0;x<width;x++)for(int z=0;z<depth;z++){var pos=origin.relative(display.getClockWise(),x).relative(display.getOpposite(),z);if(level.hasChunkAt(pos)&&level.getBlockEntity(pos) instanceof NativeNavigationTableEntity t&&t!=this&&t.reader()==this)consumer.accept(t);}}
 public int assemblyWidth(){return width;}public int assemblyDepth(){return depth;}public Direction displayFacing(){return display;}
 public BlockPos origin(){return worldPosition.offset(origin);}public int connections(){return getBlockState().getValue(NativeNavigationTableBlock.CONNECTIONS);}
 public NavigationLayout.Screen plane(){if(cachedPlane==null)cachedPlane=NavigationLayout.mapScreen(kind(),facing(display),cell(origin()),width,depth);return cachedPlane;}
 public NavigationCanvas canvas(){var p=plane();return new NavigationCanvas(p.widthBlocks,p.heightBlocks,!chipStack().isEmpty(),true);}
 static NavigationLayout.Cell cell(BlockPos p){return new NavigationLayout.Cell(p.getX(),p.getY(),p.getZ());}static NavigationLayout.Facing facing(Direction d){return NavigationLayout.Facing.valueOf(d.name());}
 void layout(NavigationLayout.Layout layout,NavigationLayout.Tile assignment,BlockPos chipPos,BlockPos modulePos,BlockPos bayPos,Direction bayFace){formed=true;width=layout.width;depth=layout.depth;display=Direction.valueOf(layout.facing.name());owner=pos(layout.chipOwner).subtract(worldPosition);origin=pos(layout.originCell).subtract(worldPosition);chipStorage=chipPos.subtract(worldPosition);moduleStorage=modulePos.subtract(worldPosition);bay=worldPosition.equals(bayPos);moduleFacing=bayFace;cachedPlane=null;var state=getBlockState().setValue(NativeNavigationTableBlock.CONNECTIONS,assignment.connections);if(state!=getBlockState())level.setBlock(worldPosition,state,2);changed();}
 void invalid(boolean complete){formed=false;bay=false;owner=origin=chipStorage=moduleStorage=BlockPos.ZERO;width=depth=1;cachedPlane=null;if(complete)ejectModule();var state=getBlockState().setValue(NativeNavigationTableBlock.CONNECTIONS,0);if(state!=getBlockState())level.setBlock(worldPosition,state,2);changed();}
 static BlockPos pos(NavigationLayout.Cell c){return new BlockPos(c.x,c.y,c.z);}
 void ejectModule(){if(!inert&&!com.vandorlabs.neoforge.placement.NativeStationaryPlacement.mutating(level,worldPosition)&&!com.vandorlabs.neoforge.gear.NativeGearHolds.publicationAdmitted(level,worldPosition)&&!module.isEmpty()){net.minecraft.world.Containers.dropItemStack(level,worldPosition.getX()+.5,worldPosition.getY()+.3,worldPosition.getZ()+.5,module);module=ItemStack.EMPTY;sequence++;changed();}}
 void ejectChip(){if(!inert&&!com.vandorlabs.neoforge.placement.NativeStationaryPlacement.mutating(level,worldPosition)&&!com.vandorlabs.neoforge.gear.NativeGearHolds.publicationAdmitted(level,worldPosition)&&!chip.isEmpty()){net.minecraft.world.Containers.dropItemStack(level,worldPosition.getX()+.5,worldPosition.getY()+.6,worldPosition.getZ()+.5,chip);chip=ItemStack.EMPTY;changed();}}
 public void changed(){setChanged();if(level!=null&&!level.isClientSide){level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);NativeNavigationTableHooks.TABLE.changed(this);}}
 @Override public void onLoad(){super.onLoad();if(!inert&&level!=null&&!level.isClientSide){NativeNavigationTableAssemblies.queue(this);NativeRedstoneChannels.queueRegistration(this);}}
 @Override public void setRemoved(){if(level!=null&&!level.isClientSide)NativeRedstoneChannels.unregister(this);super.setRemoved();}
 @Override public void onChunkUnloaded(){if(level!=null&&!level.isClientSide)NativeRedstoneChannels.unregister(this);super.onChunkUnloaded();}
 @Override public BlockEntity channelBlockEntity(){return this;}@Override public ChannelList getRedstoneChannels(){return !inert&&ownsReader()?channels:ChannelList.EMPTY;}@Override public void setChannelLevel(int value){levelSignal=value;}
 @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){if(inert){tag.merge(retained.copy());return;}super.saveAdditional(tag,registries);writeFields(tag,registries,true);}
 private void writeFields(CompoundTag tag,HolderLookup.Provider registries,boolean privateInventory){
  if(!chip.isEmpty())tag.put("NavigationChip",(privateInventory?chip:NativeNavigationChip.summary(chip)).save(registries));
  if(!module.isEmpty())tag.put("NavigationModule",(privateInventory?module:NativeNavigationTableHooks.TABLE.moduleSummary(module)).save(registries));
  tag.putLong("NavigationOwner",owner.asLong());tag.putLong("NavigationOrigin",origin.asLong());
  tag.putLong("NavigationChipStorage",chipStorage.asLong());tag.putLong("NavigationModuleStorage",moduleStorage.asLong());
  tag.putBoolean("NavigationFormed",formed);if(explicit)tag.putBoolean("NavigationExplicit",true);
  tag.putBoolean("NavigationBay",bay);tag.putInt("NavigationWidth",width);tag.putInt("NavigationDepth",depth);
  tag.putInt("NavigationFacing",display.get3DDataValue());tag.putInt("NavigationModuleFacing",moduleFacing.get3DDataValue());
  tag.putInt("NavigationSequence",sequence);tag.putInt("NavigationTexture",texture);tag.putIntArray("NavigationChannels",channels.toArray());
  playback.write(tag);
 }
 @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries){
  super.loadAdditional(tag,registries);
  boolean client=level!=null&&level.isClientSide;
  try{
   validate(tag,registries);
   playback=NativeNavigationTableDisplay.read(tag);
   publicVisual=client&&tag.getBoolean("NativeNavigationVisual");
   artworkPowered=client&&!publicVisual&&tag.getBoolean("NativeNavigationArtworkPowered");
   visualPosition=tag.getLong("NativeNavigationVisualPos");inert=false;
   explicit=tag.getBoolean("NavigationExplicit");retained=new CompoundTag();
   chip=ItemStack.parseOptional(registries,tag.getCompound("NavigationChip"));
   module=ItemStack.parseOptional(registries,tag.getCompound("NavigationModule"));
   owner=BlockPos.of(tag.getLong("NavigationOwner"));origin=BlockPos.of(tag.getLong("NavigationOrigin"));
   chipStorage=BlockPos.of(tag.getLong("NavigationChipStorage"));moduleStorage=BlockPos.of(tag.getLong("NavigationModuleStorage"));
   formed=!tag.contains("NavigationFormed")||tag.getBoolean("NavigationFormed");bay=tag.getBoolean("NavigationBay");
   width=Math.clamp(tag.getInt("NavigationWidth"),1,256);depth=Math.clamp(tag.getInt("NavigationDepth"),1,256);
   display=horizontal(tag.getInt("NavigationFacing"));moduleFacing=horizontal(tag.getInt("NavigationModuleFacing"));
   sequence=tag.getInt("NavigationSequence");texture=tag.contains("NavigationTexture")?tag.getInt("NavigationTexture"):NavigationMap.SURFACE;
   channels=ChannelList.of(tag.getIntArray("NavigationChannels"));
   cachedPlane=null;
  }catch(RuntimeException failure){
   inert=true;publicVisual=false;artworkPowered=false;playback=NativeNavigationTableDisplay.DEFAULT;
   retained=tag.copy();chip=module=ItemStack.EMPTY;formed=bay=false;channels=ChannelList.EMPTY;cachedPlane=null;
  }
 }


 private static void validate(CompoundTag tag,HolderLookup.Provider registries){
  if(tag.getBoolean("NativeNavigationInert"))throw new IllegalArgumentException("Inert projection");
  for(String key:java.util.List.of("NavigationChip","NavigationModule"))if(tag.contains(key)){if(!tag.contains(key,10))throw new IllegalArgumentException("Table inventory envelope");var stack=ItemStack.parse(registries,tag.getCompound(key)).orElseThrow(()->new IllegalArgumentException("Unresolved table inventory"));if(stack.getCount()!=1||key.equals("NavigationModule")&&!NativeNavigationTableHooks.TABLE.moduleItem(stack)||key.equals("NavigationChip")&&!NativeNavigationTableHooks.TABLE.chipItem(stack))throw new IllegalArgumentException("Unsupported table inventory");}
  for(String key:java.util.List.of("NavigationOwner","NavigationOrigin","NavigationChipStorage","NavigationModuleStorage"))if(tag.contains(key)){if(!tag.contains(key,4))throw new IllegalArgumentException("Table owner offset type");var p=BlockPos.of(tag.getLong(key));if(Math.abs((long)p.getX())>256||Math.abs((long)p.getY())>256||Math.abs((long)p.getZ())>256)throw new IllegalArgumentException("Table owner offset bound");}
  for(String key:java.util.List.of("NavigationWidth","NavigationDepth"))if(tag.contains(key)&&(!tag.contains(key,3)||tag.getInt(key)<1||tag.getInt(key)>256))throw new IllegalArgumentException("Table layout bound");
  if(tag.contains("NavigationWidth")&&tag.contains("NavigationDepth")&&(long)tag.getInt("NavigationWidth")*tag.getInt("NavigationDepth")>256)throw new IllegalArgumentException("Table area bound");
  for(String key:java.util.List.of("NavigationFacing","NavigationModuleFacing"))if(tag.contains(key)&&(!tag.contains(key,3)||tag.getInt(key)<2||tag.getInt(key)>5))throw new IllegalArgumentException("Table facing");
  for(String key:java.util.List.of("NavigationFormed","NavigationBay","NavigationExplicit"))if(tag.contains(key)&&(!tag.contains(key,1)||tag.getByte(key)<0||tag.getByte(key)>1))throw new IllegalArgumentException("Table boolean");
  if(tag.contains("NavigationSequence")&&(!tag.contains("NavigationSequence",3)||tag.getInt("NavigationSequence")<0))throw new IllegalArgumentException("Table sequence");
  if(tag.contains("NavigationChannels")){if(!tag.contains("NavigationChannels",11))throw new IllegalArgumentException("Table channels type");int[] values=tag.getIntArray("NavigationChannels");if(values.length>ChannelList.MAX_CHANNELS)throw new IllegalArgumentException("Table channel bound");for(int channel:values)if(channel<0)throw new IllegalArgumentException("Table channel");}
  if(tag.contains("NavigationTexture")){int t=tag.getInt("NavigationTexture");if(!tag.contains("NavigationTexture",3)||t!=-5&&t!=-2&&t!=-1&&!com.vandorlabs.neoforge.ModernFinishCatalog.validChoice(t))throw new IllegalArgumentException("Table artwork");}
  for(String key:tag.getAllKeys())if(key.startsWith("Navigation")&&!java.util.Set.of("NavigationChip","NavigationModule","NavigationOwner","NavigationOrigin","NavigationChipStorage","NavigationModuleStorage","NavigationFormed","NavigationBay","NavigationWidth","NavigationDepth","NavigationFacing","NavigationModuleFacing","NavigationSequence","NavigationTexture","NavigationChannels","NavigationExplicit",NativeNavigationTableDisplay.ANIMATED,NativeNavigationTableDisplay.SPEED,NativeNavigationTableDisplay.REDSTONE).contains(key))throw new IllegalArgumentException("Future table ownership field");
 }
 public static void rotateTag(CompoundTag tag,com.vandorlabs.neoforge.gear.NativeGearPayload.Transform transform){
  for(String key:java.util.List.of("NavigationOwner","NavigationOrigin","NavigationChipStorage","NavigationModuleStorage"))if(tag.contains(key)){var p=BlockPos.of(tag.getLong(key));var v=transform.vector(p.getX(),p.getY(),p.getZ());tag.putLong(key,new BlockPos((int)Math.round(v.x),(int)Math.round(v.y),(int)Math.round(v.z)).asLong());}
  for(String key:java.util.List.of("NavigationFacing","NavigationModuleFacing"))if(tag.contains(key)){var d=Direction.from3DDataValue(tag.getInt(key));var v=transform.vector(d.getStepX(),d.getStepY(),d.getStepZ());var mapped=Direction.getNearest(v.x,v.y,v.z);if(!mapped.getAxis().isHorizontal())throw new IllegalArgumentException("Table endpoint needs a horizontal surface");tag.putInt(key,mapped.get3DDataValue());}
 }
 private static Direction horizontal(int id){var d=Direction.from3DDataValue(id);return d.getAxis().isHorizontal()?d:Direction.NORTH;}
 @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){
  if(inert){var projection=new CompoundTag();projection.putBoolean("NativeNavigationInert",true);return projection;}
  var tag=new CompoundTag();
  writeFields(tag,registries,false);
  if(artworkPowered)tag.putBoolean("NativeNavigationArtworkPowered",true);
  return tag;
 }
 @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
}
