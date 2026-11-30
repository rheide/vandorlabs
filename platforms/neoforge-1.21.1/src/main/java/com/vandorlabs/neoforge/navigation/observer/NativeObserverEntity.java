package com.vandorlabs.neoforge.navigation.observer;
import java.util.*;import com.vandorlabs.machines.CoreLayout;import com.vandorlabs.redstone.ChannelList;import com.vandorlabs.navigation.NavigationRange;import net.minecraft.core.*;import net.minecraft.nbt.*;import net.minecraft.world.level.*;import net.minecraft.world.level.block.*;import net.minecraft.world.level.block.entity.*;import net.minecraft.world.level.block.state.BlockState;import net.minecraft.world.entity.player.Player;import net.minecraft.world.phys.Vec3;
/** A chipless, loaded-only observer. Failed saves retain their original payload. */
public final class NativeObserverEntity extends BlockEntity implements com.vandorlabs.neoforge.redstone.NativeChannelMember {
 private UUID key=UUID.randomUUID();private int cornerX,cornerZ,range=16,observerWidth;private NativeObserverDesigns.Design cachedDesign;private boolean inverted,inert,pending,radar=true;private ChannelList channels=ChannelList.EMPTY,receiving;private CompoundTag retained=new CompoundTag();
 private final com.vandorlabs.navigation.ObserverPower power=new com.vandorlabs.navigation.ObserverPower();
 private boolean visualPower,visualScanning;
 private int wireless;
 private long requestTick=Long.MIN_VALUE;private boolean requested;
 private long connectionTick=Long.MIN_VALUE;private boolean connection;
 public BlockEntity channelBlockEntity(){return this;}
 public ChannelList getRedstoneChannels(){return inert?ChannelList.EMPTY:receiving==null?channels:receiving;}
 public void setChannelLevel(int value){wireless=Math.max(0,Math.min(15,value));requestTick=Long.MIN_VALUE;}

 private boolean redstoneActivation;
 public boolean redstoneActivation(){return redstoneActivation;}
 public boolean usesLegacyReceiving(){return receiving==null;}
 public void setRedstoneActivation(boolean value){if(available()&&redstoneActivation!=value){redstoneActivation=value;changed();}}
 private final Input input=new Input(this,null);
 static final class Input implements net.neoforged.neoforge.energy.IEnergyStorage {
  private final NativeObserverEntity observer;
  private final NativeObserverPartEntity part;
  Input(NativeObserverEntity observer,NativeObserverPartEntity part){this.observer=observer;this.part=part;}
  public int receiveEnergy(int maximum,boolean simulate){
   return canReceive()&&observer.scanRequested()?observer.power.receive(observer.level.getGameTime(),maximum,simulate):0;
  }
  public int extractEnergy(int maximum,boolean simulate){return 0;}
  public int getEnergyStored(){return canReceive()&&observer.scanRequested()?observer.power.received(observer.level.getGameTime()):0;}
  public int getMaxEnergyStored(){return com.vandorlabs.navigation.ObserverPower.RF_PER_TICK;}
  public boolean canExtract(){return false;}
  public boolean canReceive(){return observer.acceptsPower(part);}
 }
 /** The only RF inlet: the centre cell of the bottom layer, marked by the Power Port artwork. */
 public BlockPos powerPort(){var d=design();return cell(d.width()/2,inverted?d.height()-1:0,d.depth()/2);}
 private boolean acceptsPower(NativeObserverPartEntity part){
  if(!available()||!formed()||!powerPort().equals(part==null?worldPosition:part.getBlockPos())
          ||com.vandorlabs.neoforge.gear.NativeGearHolds.reserved(level,worldPosition))return false;
  return part==null||part.root()==this
         &&!com.vandorlabs.neoforge.gear.NativeGearHolds.reserved(level,part.getBlockPos())
         &&!com.vandorlabs.neoforge.transfer.NativeTransferHolds.reserved(level,part.getBlockPos());
 }
 net.neoforged.neoforge.energy.IEnergyStorage powerInput(Direction side){
  return side==Direction.DOWN&&formed()&&!inert&&powerPort().equals(worldPosition)?input:null;
 }
 public boolean powered(){return level!=null&&(level.isClientSide?visualPower:connectedPower());}
 private boolean connectedPower(){
  long tick=level.getGameTime();
  if(connectionTick==tick)return connection||power.powered(tick);
  connectionTick=tick;connection=findConnectedPower();return connection;
 }
 private boolean findConnectedPower(){
  if(!formed()||inert)return false;
  var at=powerPort().below();
  if(NativeObserverFormation.loaded(level,at)){
   if(level.getBlockEntity(at) instanceof com.vandorlabs.neoforge.gear.NativeGearEntity source&&source.powerInputConnected())return true;
   var energy=level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,at,Direction.UP);
   if(energy!=null&&energy.canExtract())return true;
  }
  return power.powered(level.getGameTime());
 }
 public boolean scanning(){return level!=null&&(level.isClientSide?visualScanning:scanRequested()&&powered()&&power.powered(level.getGameTime()));}
 private boolean scanRequested(){
  if(!radar())return false;
  if(!redstoneActivation||wireless>0)return true;
  long tick=level.getGameTime();if(requestTick==tick)return requested;
  requestTick=tick;requested=false;var d=design();var frame=layout();
  for(int x=0;x<d.width();x++)for(int y=0;y<d.height();y++)for(int z=0;z<d.depth();z++){
   if(!frame.frame(x,y,z))continue;var at=cell(x,y,z);
   if(NativeObserverFormation.loaded(level,at)&&level.hasNeighborSignal(at)){requested=true;return true;}
  }
  return requested;
 }
 public NativeObserverEntity(BlockPos p,BlockState s){super(NativeObserverBindings.ENTITY,p,s);}
 public NativeObserverDesigns.Design design(){if(cachedDesign==null)cachedDesign=NativeObserverDesigns.scaled(((NativeObserverCoreBlock)getBlockState().getBlock()).design.id(),observerWidth);return cachedDesign;}public int observerWidth(){return design().width();}
 public UUID key(){return key;}public boolean inert(){return inert;}public boolean formed(){return getBlockState().getValue(NativeObserverCoreBlock.FORMED);}public Direction facing(){return getBlockState().getValue(NativeObserverCoreBlock.FACING);}public boolean inverted(){return inverted;}public int range(){return range;}public boolean radar(){return radar;}public ChannelList channels(){return channels;}
 public CoreLayout layout(){var d=design();return new CoreLayout(d.width(),d.height(),d.depth(),facing().get3DDataValue(),cornerX,cornerZ);}public BlockPos cell(int x,int y,int z){var l=layout();return worldPosition.offset(l.x(x,z),inverted?-y:y,l.z(x,z));}
 public void corner(int x,int z,boolean upsideDown,int width){observerWidth=com.vandorlabs.navigation.ObserverScale.width(((NativeObserverCoreBlock)getBlockState().getBlock()).design.id(),width);cachedDesign=null;cornerX=x;cornerZ=z;inverted=upsideDown;}public boolean available(){return !inert&&!transactionBlocked()&&level instanceof net.minecraft.server.level.ServerLevel w&&w.getServer().isSameThread()&&NativeObserverFormation.loaded(w,worldPosition)&&w.getBlockEntity(worldPosition)==this&&!com.vandorlabs.neoforge.ramp.NativeRampHeldOwners.blocked(w,worldPosition);}public boolean ownsRecovery(){return inert||pending||level instanceof net.minecraft.server.level.ServerLevel w&&com.vandorlabs.neoforge.transfer.NativeTransferHolds.reserved(w,worldPosition);}public boolean transactionBlocked(){return ownsRecovery();}public boolean pendingFormation(){return pending;}public void pending(boolean value){pending=value;}
 public boolean canUse(Player p){return NativeObserverAccess.canUse(p,this,NativeObserverAccess.nearest(p,this));}
 public Vec3 center(){return new Vec3(worldPosition.getX()+.5,worldPosition.getY(),worldPosition.getZ()+.5);}
 public int radius(){if(inert)return 0;return NavigationRange.radius(design().maximum(),center().y,com.vandorlabs.navigation.ObserverScale.linearScale(design().id(),design().width()));}
 public void configure(ChannelList selected,int distance){if(!available()||!validRange(distance))throw new IllegalArgumentException("Observer configuration unavailable");channels=Objects.requireNonNull(selected);range=distance;if(receiving==null)queueChannels();changed();}
 /** Saves a dedicated receiver. Older saves used the transmitted bank for both roles. */
 public void configureReceiving(ChannelList next){
  if(!available())throw new IllegalArgumentException("Observer configuration unavailable");
  if(Objects.requireNonNull(next).equals(receiving))return;
  receiving=next;queueChannels();changed();
 }
 private void queueChannels(){com.vandorlabs.neoforge.redstone.NativeRedstoneChannels.queueRegistration(this);}
 public static ChannelList decodeReceiving(CompoundTag tag,ChannelList fallback){
  if(!tag.contains("RedstoneChannels"))return fallback;
  if(!tag.contains("RedstoneChannels",Tag.TAG_INT_ARRAY))throw new IllegalArgumentException("Observer receiving channels type");
  return ChannelList.of(tag.getIntArray("RedstoneChannels"));
 }
 public void setRadar(boolean enabled){if(available()&&radar!=enabled){radar=enabled;changed();}}
 public static boolean validRange(int value){return value>=4&&value<=256&&(value&(value-1))==0;}
 public void changed(){setChanged();if(level!=null&&!level.isClientSide){var s=getBlockState();level.sendBlockUpdated(worldPosition,s,s,Block.UPDATE_CLIENTS);}}
 @Override public void onLoad(){super.onLoad();NativeNavigationSources.add(this);if(level instanceof net.minecraft.server.level.ServerLevel)com.vandorlabs.neoforge.redstone.NativeRedstoneChannels.queueRegistration(this);}@Override public void setRemoved(){NativeNavigationSources.remove(this);if(level instanceof net.minecraft.server.level.ServerLevel)com.vandorlabs.neoforge.redstone.NativeRedstoneChannels.unregister(this);super.setRemoved();}
 public static void tick(Level l,BlockPos p,BlockState s,NativeObserverEntity t){
  boolean active=t.formed()&&t.powered(),scanning=t.scanning();
  if(active!=t.visualPower||scanning!=t.visualScanning){t.visualPower=active;t.visualScanning=scanning;l.sendBlockUpdated(p,s,s,Block.UPDATE_CLIENTS);}
 }
 @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider regs){if(inert){tag.merge(retained.copy());com.vandorlabs.neoforge.NativePlatformComponents.clearForInertSave(this);return;}super.saveAdditional(tag,regs);tag.merge(retained.copy());tag.putBoolean("ObserverRedstone",redstoneActivation);if(radar)tag.remove("ObserverRadar");else tag.putBoolean("ObserverRadar",false);tag.putUUID("ObserverKey",key);tag.putInt("ConstructorCoreX",cornerX);tag.putInt("ConstructorCoreZ",cornerZ);tag.putBoolean("ObserverInverted",inverted);tag.putIntArray("TransmittedChannels",channels.toArray());if(receiving!=null)tag.putIntArray("RedstoneChannels",receiving.toArray());tag.putInt("TransmissionRange",range);if(design().width()!=com.vandorlabs.navigation.ObserverScale.baseWidth(design().id()))tag.putInt("ObserverWidth",design().width());}
 @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider regs){redstoneActivation=tag.getBoolean("ObserverRedstone");if(level!=null&&level.isClientSide&&tag.getBoolean("ObserverPublic")){readPublic(tag,regs);return;}var original=tag.copy();try{radar=readRadar(tag);if(tag.contains("ObserverRedstone")&&(!tag.contains("ObserverRedstone",Tag.TAG_BYTE)||tag.getByte("ObserverRedstone")<0||tag.getByte("ObserverRedstone")>1))throw new IllegalArgumentException("Observer activation value");if(tag.contains("ObserverPublic")||tag.contains("ObserverInert"))throw new IllegalArgumentException("Public observer data cannot become private saved state");com.vandorlabs.neoforge.NativePlatformComponents.requireSupported(original,regs);for(var field:List.of("ConstructorCoreX","ConstructorCoreZ","TransmissionRange","ObserverWidth"))if(tag.contains(field)&&!tag.contains(field,3))throw new IllegalArgumentException("Observer scalar type");if(tag.contains("TransmittedChannels")&&!tag.contains("TransmittedChannels",11)||tag.contains("ObserverInverted")&&(!tag.contains("ObserverInverted",1)||tag.getByte("ObserverInverted")<0||tag.getByte("ObserverInverted")>1)||tag.contains("ForgeCaps")&&(!tag.contains("ForgeCaps",10)||!tag.getCompound("ForgeCaps").isEmpty()))throw new IllegalArgumentException("Observer saved schema");int x=tag.getInt("ConstructorCoreX"),z=tag.getInt("ConstructorCoreZ");String designId=((NativeObserverCoreBlock)getBlockState().getBlock()).design.id();int width=com.vandorlabs.navigation.ObserverScale.width(designId,tag.getInt("ObserverWidth"));var d=NativeObserverDesigns.scaled(designId,width);if(x!=0&&x!=d.width()-1||z!=0&&z!=d.depth()-1)throw new IllegalArgumentException("Observer corner");int r=tag.contains("TransmissionRange")?tag.getInt("TransmissionRange"):16;if(!validRange(r))throw new IllegalArgumentException("Observer range");var selected=ChannelList.of(tag.getIntArray("TransmittedChannels"));var nextReceiving=decodeReceiving(tag,null);if(tag.contains("ObserverKey")&&!tag.hasUUID("ObserverKey"))throw new IllegalArgumentException("Observer identity");try(var guard=com.vandorlabs.neoforge.NativePlatformComponents.guardLoad(this)){super.loadAdditional(original,regs);guard.requireSuccessful();}key=tag.hasUUID("ObserverKey")?tag.getUUID("ObserverKey"):UUID.randomUUID();observerWidth=width;cachedDesign=null;cornerX=x;cornerZ=z;inverted=tag.getBoolean("ObserverInverted");range=r;channels=selected;receiving=nextReceiving;retained=original;for(var k:List.of("id","x","y","z","ObserverKey","ConstructorCoreX","ConstructorCoreZ","ObserverInverted","ObserverWidth","TransmittedChannels","TransmissionRange","RedstoneChannels"))retained.remove(k);com.vandorlabs.neoforge.NativePlatformComponents.forgetLoadedFields(retained);inert=false;}catch(RuntimeException invalid){inert=true;retained=original;}}
 @Override public CompoundTag getUpdateTag(HolderLookup.Provider regs){var tag=new CompoundTag();tag.putBoolean("ObserverPublic",true);tag.putBoolean("ObserverInert",inert);if(inert)return tag;if(redstoneActivation)tag.putBoolean("ObserverRedstone",true);if(powered())tag.putBoolean("ObserverPowered",true);if(scanning())tag.putBoolean("ObserverScanning",true);if(!radar)tag.putBoolean("ObserverRadar",false);tag.putUUID("ObserverKey",key);tag.putInt("ConstructorCoreX",cornerX);tag.putInt("ConstructorCoreZ",cornerZ);tag.putBoolean("ObserverInverted",inverted);tag.putIntArray("TransmittedChannels",channels.toArray());if(receiving!=null)tag.putIntArray("RedstoneChannels",receiving.toArray());tag.putInt("TransmissionRange",range);if(design().width()!=com.vandorlabs.navigation.ObserverScale.baseWidth(design().id()))tag.putInt("ObserverWidth",design().width());return tag;}
 private void readPublic(CompoundTag tag,HolderLookup.Provider regs){try{redstoneActivation=tag.getBoolean("ObserverRedstone");if(!tag.contains("ObserverPublic",1)||tag.getByte("ObserverPublic")!=1||!tag.contains("ObserverInert",1)||tag.getByte("ObserverInert")<0||tag.getByte("ObserverInert")>1)throw new IllegalArgumentException("Observer public envelope");if(tag.getBoolean("ObserverInert")){if(!tag.getAllKeys().equals(Set.of("ObserverPublic","ObserverInert")))throw new IllegalArgumentException("Observer inert projection fields");clearPublicFailure();return;}var keys=new HashSet<>(Set.of("ObserverPublic","ObserverInert","ObserverKey","ConstructorCoreX","ConstructorCoreZ","ObserverInverted","TransmittedChannels","TransmissionRange"));if(tag.contains("ObserverScanning",Tag.TAG_BYTE)&&tag.getBoolean("ObserverScanning"))keys.add("ObserverScanning");if(tag.contains("ObserverRedstone"))keys.add("ObserverRedstone");if(tag.contains("RedstoneChannels"))keys.add("RedstoneChannels");if(tag.contains("ObserverWidth"))keys.add("ObserverWidth");if(tag.contains("ObserverRadar"))keys.add("ObserverRadar");if(tag.contains("ObserverPowered",Tag.TAG_BYTE)&&tag.getBoolean("ObserverPowered"))keys.add("ObserverPowered");if(!tag.getAllKeys().equals(keys)||!tag.hasUUID("ObserverKey")||!tag.contains("ConstructorCoreX",3)||!tag.contains("ConstructorCoreZ",3)||!tag.contains("ObserverInverted",1)||!tag.contains("TransmittedChannels",11)||!tag.contains("TransmissionRange",3))throw new IllegalArgumentException("Observer public fields");var clean=tag.copy();clean.remove("ObserverPublic");clean.remove("ObserverInert");clean.remove("ObserverPowered");clean.remove("ObserverScanning");visualScanning=tag.getBoolean("ObserverScanning");visualPower=tag.getBoolean("ObserverPowered");loadAdditional(clean,regs);if(inert)clearPublicFailure();}catch(RuntimeException bad){clearPublicFailure();}}
 private static boolean readRadar(CompoundTag tag){
  if(!tag.contains("ObserverRadar"))return true;
  if(!tag.contains("ObserverRadar",Tag.TAG_BYTE)||tag.getByte("ObserverRadar")<0||tag.getByte("ObserverRadar")>1)
   throw new IllegalArgumentException("Observer radar value");
  return tag.getBoolean("ObserverRadar");
 }
 private void clearPublicFailure(){visualPower=false;visualScanning=false;inert=true;retained=new CompoundTag();observerWidth=cornerX=cornerZ=0;cachedDesign=null;inverted=false;channels=ChannelList.EMPTY;receiving=null;range=16;}
 @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider regs){readPublic(tag,regs);}
 @Override public void onDataPacket(net.minecraft.network.Connection connection,net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,HolderLookup.Provider regs){readPublic(packet.getTag(),regs);}
@Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);}
}