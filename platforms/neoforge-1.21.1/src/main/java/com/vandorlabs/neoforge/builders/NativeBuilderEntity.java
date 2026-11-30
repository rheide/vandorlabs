package com.vandorlabs.neoforge.builders;
import com.vandorlabs.drives.MaxwellEngine;import com.vandorlabs.machines.CoreLayout;import com.vandorlabs.redstone.ChannelList;import com.vandorlabs.neoforge.redstone.*;import com.vandorlabs.neoforge.rack.NativeBatteryModule;
import net.minecraft.core.*;import net.minecraft.core.registries.BuiltInRegistries;import net.minecraft.nbt.*;import net.minecraft.world.*;import net.minecraft.world.entity.player.Player;import net.minecraft.world.item.ItemStack;import net.minecraft.world.level.block.entity.*;import net.minecraft.world.level.block.state.BlockState;import net.minecraft.server.level.ServerLevel;
public final class NativeBuilderEntity extends BlockEntity implements Container,NativeChannelMember {
 public record Visual(String design,Direction facing,BlockPos pivot,boolean formed,boolean processing,float progress,int selected,int building,boolean connected,ItemStack battery,ItemStack chip,java.util.List<ItemStack> batteries,java.util.List<Long> batterySequences,boolean working,int portConnections,int mode,ItemStack input,ItemStack template){
  public Visual(String design,Direction facing,BlockPos pivot,boolean formed,boolean processing,float progress,int selected,int building,boolean connected,ItemStack battery,ItemStack chip,java.util.List<ItemStack> batteries,java.util.List<Long> sequences,boolean working,int ports){this(design,facing,pivot,formed,processing,progress,selected,building,connected,battery,chip,batteries,sequences,working,ports,0,ItemStack.EMPTY,ItemStack.EMPTY);}
  public Visual(String design,Direction facing,BlockPos pivot,boolean formed,boolean processing,float progress,int selected,int building,boolean connected,ItemStack battery,ItemStack chip,java.util.List<ItemStack> batteries,java.util.List<Long> sequences,boolean working){this(design,facing,pivot,formed,processing,progress,selected,building,connected,battery,chip,batteries,sequences,working,connected?3:0);}
  public Visual(String design,Direction facing,BlockPos pivot,boolean formed,boolean processing,float progress,int selected,int building,boolean connected,ItemStack battery,ItemStack chip){this(design,facing,pivot,formed,processing,progress,selected,building,connected,battery,chip,java.util.List.of(battery,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY),java.util.List.of(0L,0L,0L,0L),processing);}
 }

 public static java.util.function.Consumer<NativeBuilderEntity> CLIENT_UPDATES=ignored->{};
 public static java.util.function.Consumer<NativeBuilderEntity> CLIENT_TICKS=ignored->{};
 private NativeDriveSettings driveSettings;
 private int drivePhysical,publicDriveLevel,driveActivity=2;
 private static final String MAXWELL_PUBLIC_FUEL="MaxwellFuelAmount";
 private static final String MAXWELL_VISUAL="MaxwellVisual";
 private NativeMaxwellTank maxwellTank=new NativeMaxwellTank();
 private int maxwellWidth=MaxwellEngine.BASE_WIDTH,publicMaxwellFuel,maxwellCarriedSignal;
 private boolean maxwellPowerDirty;
 public boolean maxwell(){return drive()==NativeDriveDesign.LONGBURN;}
 public int maxwellFuel(){return publicOnly?publicMaxwellFuel:maxwellTank.amount();}
 public int maxwellCapacity(){return MaxwellEngine.tankCapacity(maxwellWidth);}
 /** Update a detached public renderer proxy from its vehicle's tracked fuel and throttle. */
 public void updateCarriedMaxwellVisual(int fuel,int throttle){
  if(level==null||!level.isClientSide||!publicOnly||publicOriginal==null||!publicOriginal.getBoolean(MAXWELL_VISUAL)
      ||fuel<0||fuel>MaxwellEngine.maxSavedFuel()||throttle<0||throttle>15||fuel==0&&throttle!=0)return;
  if(publicMaxwellFuel!=fuel||publicDriveLevel!=throttle){
   publicMaxwellFuel=fuel;publicDriveLevel=throttle;cachedVisual=null;
  }
 }

 public double maxwellDryMass(){return MaxwellEngine.sizedDryMass(maxwellWidth);}
 public double maxwellThrustUnits(){return MaxwellEngine.thrustUnits(maxwellWidth);}
 public int maxwellThrustLevel(boolean flightDemand){
  if(!maxwell()||!formed()||!inputReady)return 0;
  int signal=Math.max(maxwellCarriedSignal,Math.max(drivePhysical,channelLevel));
  return maxwellTank.throttle(driveSettings,signal,flightDemand);
 }
 public void setMaxwellCarriedSignal(int signal){maxwellCarriedSignal=com.vandorlabs.drives.DriveControlPolicy.clampLevel(signal);}
 public void tickMaxwell(boolean flightDemand,long gameTime){
  if(!maxwell()||!formed()||!available()||!inputReady)return;
  if(maxwellPowerDirty){maxwellPowerDirty=false;samplePower();}
  if(maxwellTank.tick(maxwellThrustLevel(flightDemand),gameTime,1))changed();
  else if(maxwellTank.activeLevel()!=0)level.getChunkAt(worldPosition).setUnsaved(true);
 }
 boolean purgeMaxwell(){
  if(!maxwell()||!formed()||!available())return false;
  maxwellTank.purge();changed();publishVisual();return true;
 }
 public BlockPos maxwellPort(Direction side){
  if(!maxwell()||side==null||!side.getAxis().isHorizontal())return null;
  var shape=layout();int y=MaxwellEngine.faceCenter(shape.height),z=MaxwellEngine.faceCenter(shape.depth);
  if(side==facing())return cell(MaxwellEngine.faceCenter(shape.width),y,0);
  if(side==facing().getCounterClockWise())return cell(0,y,z);
  if(side==facing().getClockWise())return cell(shape.width-1,y,z);
  return null;
 }
 net.neoforged.neoforge.fluids.capability.IFluidHandler maxwellInlet(NativeBuilderPartEntity part,Direction side){
  if(!formed()||!available()||!part.getBlockPos().equals(maxwellPort(side)))return null;
  var tank=maxwellTank;
  return tank.inlet(()->maxwellTank==tank&&available()&&formed()&&part.root()==this
          &&part.getBlockPos().equals(maxwellPort(side))
          &&!com.vandorlabs.neoforge.transfer.NativeTransferHolds.reserved(level,part.getBlockPos())
          &&!com.vandorlabs.neoforge.gear.NativeGearHolds.reserved(level,part.getBlockPos())
          &&!com.vandorlabs.neoforge.ramp.NativeRampHeldOwners.blocked(level,part.getBlockPos()),this::changed);
 }

 public NativeDriveDesign drive(){return design().drive();}
 public int driveActivity(){return driveActivity;}
 boolean cycleActivity(){
  if(!available()||!formed()||drive()==null||!drive().manualActivity())return false;
  driveActivity=(driveActivity+1)%3;changed();publishVisual();return true;
 }
 private static int activity(CompoundTag tag,NativeDriveDesign drive){
  if(!tag.contains("MachineActivity"))return drive.defaultActivity();
  int activity=tag.getInt("MachineActivity");
  if(!tag.contains("MachineActivity",Tag.TAG_INT)||activity<0||activity>2)throw new IllegalArgumentException("Drive activity");
  return activity;
 }
 public NativeDriveSettings driveSettings(){return driveSettings;}
 public void updateCarriedMaxwellEngine(NativeDriveSettings.Engine engine){
  if(publicOnly&&publicOriginal!=null&&publicOriginal.getBoolean(MAXWELL_VISUAL)&&!driveSettings.engine().equals(engine))
   driveSettings=driveSettings.withEngine(engine);
 }
 public int driveLevel(){
  if(drive()==null||!formed())return 0;
  if(publicOnly)return publicDriveLevel;
  if(maxwell())return inputReady?maxwellTank.activeLevel():0;
  if(!inputReady)return 0;
  int signal=com.vandorlabs.drives.DriveControlPolicy.activation(driveSettings.redstone(),driveSettings.inverted(),Math.max(drivePhysical,channelLevel));
  return !drive().engine()&&signal>0?15:signal;
 }
 public boolean configureDrive(NativeDriveSettings settings,ChannelList bank){
  var drive=drive();
  if(!available()||!formed()||drive==null||settings==null||bank==null||!drive.accepts(settings))return false;
  driveSettings=maxwell()?NativeDriveSettings.maxwell(settings.redstone(),settings.inverted(),settings.levels(),settings.engine()):settings;channels=bank;NativeRedstoneChannels.channelsChanged(this);samplePower();changed();publishVisual();
  return true;
 }
 public static CompoundTag maxwellAppearance(NativeBuilderDesigns.Design design,Direction facing,CompoundTag raw,HolderLookup.Provider registries){
  var shape=NativeBuilderFormation.savedLayout(design,facing,raw);
  var projected=new CompoundTag();
  projected.putBoolean(MAXWELL_VISUAL,true);
  projected.putInt("ConstructorCoreX",shape.cornerX);
  projected.putInt("ConstructorCoreZ",shape.cornerZ);
  NativeBuilderFormation.writeWidth(projected,shape.width);
  if(raw.contains(MAXWELL_VISUAL)){
   if(!raw.contains(MAXWELL_VISUAL,Tag.TAG_BYTE)||raw.getByte(MAXWELL_VISUAL)!=1)
    throw new IllegalArgumentException("Invalid Maxwell appearance marker");
   projected.putInt(MAXWELL_PUBLIC_FUEL,maxwellVisualInt(raw,MAXWELL_PUBLIC_FUEL,MaxwellEngine.maxSavedFuel()));
   projected.putInt("DriveLevel",maxwellVisualInt(raw,"DriveLevel",15));
  }else{
   var tank=NativeMaxwellTank.read(raw,registries);
   projected.putInt(MAXWELL_PUBLIC_FUEL,tank.amount());
   projected.putInt("DriveLevel",tank.activeLevel());
  }
  if(projected.getInt(MAXWELL_PUBLIC_FUEL)==0&&projected.getInt("DriveLevel")!=0)
   throw new IllegalArgumentException("Empty Maxwell appearance cannot burn");
  return projected;
 }
 private static int maxwellVisualInt(CompoundTag tag,String key,int maximum){
  int value=tag.getInt(key);
  if(!tag.contains(key,Tag.TAG_INT)||value<0||value>maximum)
   throw new IllegalArgumentException("Invalid Maxwell appearance " + key);
  return value;
 }
 private void readMaxwellAppearance(CompoundTag tag,HolderLookup.Provider registries){
  publicOriginal=tag.copy();
  retained=publicOriginal;
  items=emptyItems();
  cachedVisual=null;
  inputReady=false;
  inert=true;
  if(!maxwell()||!formed()||level instanceof ServerLevel)return;
  try{
   if(!maxwellAppearance(design(),facing(),tag,registries).equals(tag))
    throw new IllegalArgumentException("Unexpected Maxwell appearance fields");
   maxwellWidth=NativeBuilderFormation.width(design(),tag);
   cornerX=tag.getInt("ConstructorCoreX");
   cornerZ=tag.getInt("ConstructorCoreZ");
   publicMaxwellFuel=tag.getInt(MAXWELL_PUBLIC_FUEL);
   publicDriveLevel=tag.getInt("DriveLevel");
   publicOnly=true;
   inert=false;
  }catch(IllegalArgumentException malformed){publicOnly=false;}
 }
 private static ItemStack[] emptyItems(){var result=new ItemStack[7];java.util.Arrays.fill(result,ItemStack.EMPTY);return result;}private ItemStack[] items=emptyItems();private long[] batterySequences=new long[4];private int portConnections;private java.util.UUID key=java.util.UUID.randomUUID();private int cornerX,cornerZ,activation,channelLevel;private ChannelList channels=ChannelList.EMPTY;private boolean physical,inert,pending,dirty,inputReady;private volatile Visual cachedVisual;private CompoundTag retained=new CompoundTag(),publicOriginal;private boolean publicOnly;private ItemStack publicRecipe=ItemStack.EMPTY,publicTemplate=ItemStack.EMPTY;
 final NativeSynthesisRuntime runtime=new NativeSynthesisRuntime(this);
 public NativeBuilderEntity(BlockPos pos,BlockState state){super(NativeBuilderBindings.ENTITY,pos,state);if(drive()!=null){driveSettings=NativeDriveSettings.defaults(drive().exhaust&&!maxwell());driveActivity=drive().defaultActivity();}}
 public java.util.UUID key(){return key;}public NativeBuilderDesigns.Design design(){return ((NativeBuilderCoreBlock)getBlockState().getBlock()).design;}
 public boolean production(){return synthesis()||press()||gantry()&&com.vandorlabs.neoforge.gear.NativeGearBindings.enabled();}public boolean press(){return design().id().equals("assembly_press");}public boolean gantry(){return design().id().equals("enclosed_gantry");}public boolean synthesis(){return design().id().equals("synthesis_tower");}public Direction facing(){return getBlockState().getValue(NativeBuilderCoreBlock.FACING);}public boolean formed(){return getBlockState().getValue(NativeBuilderCoreBlock.FORMED);}
 public CoreLayout layout(){var d=design();return NativeBuilderFormation.layout(d,maxwellWidth,facing().get3DDataValue(),cornerX,cornerZ);}public BlockPos pivot(){var l=layout();return new BlockPos(l.pivotX(),0,l.pivotZ());}public BlockPos cell(int x,int y,int z){var l=layout();return worldPosition.offset(l.x(x,z),y,l.z(x,z));}public BlockPos powerPort(){return cell(design().width()-1,0,design().depth()-1);}
 public BlockPos itemPort(){return cell(0,0,design().depth()-1);}
 private BlockPos legacyPressPowerPort(){return cell(2,0,2);}
 boolean powerPort(BlockPos pos){return powerPort().equals(pos)||press()&&legacyPressPowerPort().equals(pos);}
 private boolean powerConnected(Direction side){return endpoint(powerPort(),side,true)||press()&&endpoint(legacyPressPowerPort(),side,true);}
 public boolean pendingFormation(){return pending;}
 public boolean ownsRecovery(){return inert||!isEmpty()||processing()||maxwellFuel()!=0;}public boolean inert(){return inert;}public boolean transactionBlocked(){return pending||level!=null&&(com.vandorlabs.neoforge.ramp.NativeRampHeldOwners.blocked(level,worldPosition)||com.vandorlabs.neoforge.gear.NativeGearHolds.reserved(level,worldPosition)||com.vandorlabs.neoforge.transfer.NativeTransferHolds.reserved(level,worldPosition));}public boolean available(){return !publicOnly&&!inert&&!isRemoved()&&!transactionBlocked()&&level instanceof ServerLevel s&&s.getServer().isSameThread()&&NativeBuilderFormation.loaded(level,worldPosition)&&level.getBlockEntity(worldPosition)==this;}
 public int mode(){return runtime.mode();}public boolean digitizing(){return runtime.digitizing();}public boolean setMode(int value){if(!available()||!formed()||!runtime.mode(value))return false;publishVisual();return true;}public boolean dynamicAvailable(){return publicOnly?!publicRecipe.isEmpty():runtime.dynamicAvailable();}public ItemStack recipeTemplate(){return publicOnly?publicRecipe.copy():runtime.dynamicTemplate();}
 public int pressChoices(){return runtime.pressChoices();}
 public int choices(){return runtime.choices();}
 private int outputIndexLimit(){return synthesis()?NativeBuilderProducts.MAX_TOWER_PRODUCT+1:NativeBuilderProducts.parts(design().id()).size();}
 private boolean fixedOutput(int index){return index>=0&&index<outputIndexLimit()&&!(synthesis()&&index==NativeSynthesisRuntime.DYNAMIC);}
 int selectedRecipeCost(){return runtime.selectedCost();}
 public int selectedDesign(){return runtime.selected();}public int buildDesign(){return runtime.building();}public float buildProgress(){return runtime.progress();}public boolean processing(){return runtime.active();}public boolean connected(){return runtime.connected();}public int portConnections(){return portConnections;}public static int batterySlot(int bay){if(bay<0||bay>=4)throw new IllegalArgumentException("Battery bay");return bay==0?2:3+bay;}public ItemStack batteryStack(int bay){return items[batterySlot(bay)];}public long batterySequence(int bay){return batterySequences[bay];}public int batteryEnergy(int bay){return NativeBatteryModule.energy(batteryStack(bay));}public int batteryEnergy(){int total=0;for(int bay=0;bay<4;bay++)total+=batteryEnergy(bay);return total;}public int batteryCapacity(){int total=0;for(int bay=0;bay<4;bay++)if(NativeBatteryModule.valid(batteryStack(bay)))total+=NativeBatteryModule.CAPACITY;return total;}public int receiveBatteryEnergy(int amount,boolean simulate){return transferBatteryEnergy(amount,simulate,true);}public int extractBatteryEnergy(int amount,boolean simulate){return transferBatteryEnergy(amount,simulate,false);}private int batteryPixels(){int packed=0;for(int bay=0;bay<4;bay++)packed=com.vandorlabs.rack.BatteryChargeBar.pack(packed,bay,batteryEnergy(bay),NativeBatteryModule.CAPACITY);return packed;}private int transferBatteryEnergy(int amount,boolean simulate,boolean receive){int before=simulate?0:batteryPixels(),total=0;for(int bay=0;bay<4&&total<amount;bay++)total+=NativeBatteryModule.transfer(batteryStack(bay),amount-total,simulate,receive);if(total>0&&!simulate){changed();if(before!=batteryPixels())publishVisual();}return total;}public boolean synthesisReady(){return inputReady;}public boolean working(){return runtime.working();}public int activation(){return activation;}public ChannelList channels(){return channels;}public boolean enabled(){return inputReady&&(activation==0||activation==1&&(physical||channelLevel>0)||activation==2&&!physical&&channelLevel==0);}
 public void selectDesign(int choice){if(available()&&formed()&&production())runtime.select(choice);}public void configureRedstone(int mode,ChannelList bank){if(!available()||mode<0||mode>2||bank==null)return;activation=mode;channels=bank;NativeRedstoneChannels.channelsChanged(this);samplePower();changed();}
 public Visual visual(){var existing=cachedVisual;if(existing!=null)return existing;return cachedVisual=new Visual(design().id(),facing(),pivot(),formed(),processing(),buildProgress(),selectedDesign(),buildDesign(),connected(),stack(2),stack(3),java.util.List.of(stack(2),stack(4),stack(5),stack(6)),java.util.List.of(batterySequences[0],batterySequences[1],batterySequences[2],batterySequences[3]),working(),portConnections,mode(),runtime.previewInput(),publicOnly?publicTemplate.copy():runtime.previewTemplate());}public ItemStack stack(int slot){return getItem(slot).copy();}
 void formation(int width,int x,int z,boolean form){
  cornerX=x;cornerZ=z;
  if(maxwell()){maxwellWidth=width;maxwellTank.resize(width);if(!form)maxwellTank.stop();}
 }void pending(boolean value){pending=value;}ItemStack owned(int slot){return items[slot];}void own(int slot,ItemStack stack){if(slot==2||slot>=4)batterySequences[slot==2?0:slot-3]++;items[slot]=stack;changed();if(slot==2||slot>=4)publishVisual();}
 private void publishVisual(){if(available()){dirty=false;level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);}}
 public void refreshConnections(){if(!available()||!formed()||!production())return;int mask=0;if(powerConnected(facing().getOpposite()))mask|=1;if(powerConnected(Direction.DOWN))mask|=2;if(endpoint(itemPort(),facing().getOpposite(),false))mask|=4;if(endpoint(itemPort(),facing().getCounterClockWise(),false))mask|=8;if(endpoint(itemPort(),Direction.DOWN,false))mask|=16;boolean connected=com.vandorlabs.machines.SynthesisConnections.power(mask);if(mask!=portConnections||connected!=runtime.connected()){portConnections=mask;runtime.connection(connected);changed();publishVisual();}}
 private boolean endpoint(BlockPos port,Direction side,boolean energy){var at=port.relative(side);if(!NativeBuilderFormation.loaded(level,at))return false;return energy?level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,at,side.getOpposite())!=null:level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,at,side.getOpposite())!=null;}
 @Override public void setChanged(){if(available())runtime.inventoryChanged();super.setChanged();}
 public void changed(){cachedVisual=null;setChanged();dirty=true;}
 public void neighborChanged(){if(maxwell())maxwellPowerDirty=true;else samplePower();}
 public void samplePower(){
  if(!(level instanceof ServerLevel)||!NativeBuilderFormation.loaded(level,worldPosition))return;
  int signal=0;var shape=layout();
  if(formed()&&(!maxwell()||driveSettings.redstone()))for(int x=0;x<shape.width;x++)for(int y=0;y<shape.height;y++)for(int z=0;z<shape.depth;z++){
   if(maxwell()&&y!=0&&y!=shape.height-1&&x!=0&&x!=shape.width-1&&z!=0&&z!=shape.depth-1)continue;
   var position=worldPosition.offset(shape.x(x,z),y,shape.z(x,z));
   if(!NativeBuilderFormation.loaded(level,position))continue;
   if(drive()==null){
    if(level.hasNeighborSignal(position))signal=15;
   }else signal=Math.max(signal,NativeLoadedRedstonePower.level(level,position));
  }
  if((signal>0)!=physical||drive()!=null&&signal!=drivePhysical){
   physical=signal>0;drivePhysical=signal;changed();
  }
  refreshConnections();
 }
 public static void clientTick(net.minecraft.world.level.Level level,BlockPos pos,BlockState state,NativeBuilderEntity tile){
  if(tile.drive()!=null&&!tile.inert()&&tile.formed())CLIENT_TICKS.accept(tile);
 }
 public static void tick(net.minecraft.world.level.Level l,BlockPos p,BlockState s,NativeBuilderEntity t){if(!t.available())return;if(t.maxwell())t.tickMaxwell(false,l.getGameTime());else t.runtime.tick();if(t.dirty&&l.getGameTime()%5==0){t.dirty=false;l.sendBlockUpdated(p,s,s,2);}}
 @Override public boolean isChannelMemberActive(){return !inert&&NativeChannelMember.super.isChannelMemberActive();}@Override public BlockEntity channelBlockEntity(){return this;}@Override public ChannelList getRedstoneChannels(){return channels;}@Override public void setChannelLevel(int value){if(channelLevel!=value){channelLevel=value;changed();}}@Override public void beforeChannelRegistration(){Runnable ready=()->{samplePower();inputReady=true;if(drive()!=null)changed();};if(NativeSignalUpdateBatch.isActive())NativeSignalUpdateBatch.afterSignals(this,ready);else ready.run();}@Override public void onLoad(){inputReady=false;super.onLoad();if(level instanceof ServerLevel)NativeRedstoneChannels.queueRegistration(this);}@Override public void setRemoved(){if(level instanceof ServerLevel)NativeRedstoneChannels.unregister(this);super.setRemoved();}@Override public void onChunkUnloaded(){if(level instanceof ServerLevel)NativeRedstoneChannels.unregister(this);super.onChunkUnloaded();}
 public boolean canUse(Player p){return !transactionBlocked()&&canKeepUse(p);}
 public boolean canKeepUse(Player p){if(inert||isRemoved()||level==null||p.level()!=level||!p.isAlive()||p.isSpectator()||!NativeBuilderFormation.loaded(level,worldPosition)||level.getBlockEntity(worldPosition)!=this||!level.mayInteract(p,worldPosition)||!p.mayUseItemAt(worldPosition,Direction.UP,p.getMainHandItem()))return false;if(p.distanceToSqr(worldPosition.getCenter())<=64)return true;if(!formed())return false;var shape=layout();for(int x=0;x<shape.width;x++)for(int y=0;y<shape.height;y++)for(int z=0;z<shape.depth;z++){var at=worldPosition.offset(shape.x(x,z),y,shape.z(x,z));if(p.distanceToSqr(at.getCenter())<=64&&NativeBuilderFormation.loaded(level,at)&&level.getBlockEntity(at) instanceof NativeBuilderPartEntity part&&part.owner().equals(worldPosition)&&level.mayInteract(p,at)&&p.mayUseItemAt(at,Direction.UP,p.getMainHandItem()))return true;}return false;}
 @Override public int getContainerSize(){return 7;}@Override public boolean isEmpty(){for(var i:items)if(!i.isEmpty())return false;return true;}@Override public ItemStack getItem(int slot){return slot>=0&&slot<7?items[slot]:ItemStack.EMPTY;}@Override public ItemStack removeItem(int slot,int count){if(!available()||slot<0||slot>6||slot==1&&runtime.exporting())return ItemStack.EMPTY;var out=items[slot].split(Math.max(0,count));if(!out.isEmpty()){if(slot==2||slot>=4)batterySequences[slot==2?0:slot-3]++;changed();if(slot==2||slot>=4)publishVisual();}return out;}@Override public ItemStack removeItemNoUpdate(int slot){if(!available()||slot<0||slot>6||slot==1&&runtime.exporting())return ItemStack.EMPTY;var out=items[slot];items[slot]=ItemStack.EMPTY;if(slot==2||slot>=4)batterySequences[slot==2?0:slot-3]++;changed();if(slot==2||slot>=4)publishVisual();return out;}@Override public void setItem(int slot,ItemStack stack){if(!available()||slot<0||slot>6)return;if(drive()!=null&&!stack.isEmpty()&&(stack.getCount()!=1||!canPlaceItem(slot,stack)))return;if(slot==0&&digitizing()&&!stack.isEmpty()&&(stack.getCount()!=1||!NativeBlockRecipeData.eligible(stack)))return;if(slot==2||slot>=4)batterySequences[slot==2?0:slot-3]++;items[slot]=stack;changed();if(slot==2||slot>=4)publishVisual();}@Override public boolean stillValid(Player p){return formed()&&canUse(p);}@Override public void clearContent(){if(!available())return;java.util.Arrays.fill(items,ItemStack.EMPTY);changed();}
 @Override public boolean canPlaceItem(int slot,ItemStack stack){if(stack.isEmpty())return false;
 if(drive()!=null)return drive().hasChip()&&slot==3&&com.vandorlabs.neoforge.credentials.NativeCredentialItems.accepts(stack,true);
 var id=BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();return slot==0?digitizing()?NativeBlockRecipeData.eligible(stack):NativeSynthesisRuntime.ingredient(design().id(),stack):(slot==2||slot>=4&&slot<7)?NativeBatteryModule.valid(stack):slot==3&&com.vandorlabs.neoforge.credentials.NativeCredentialItems.accepts(stack,true);}
 @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider r){tag.merge(retained.copy());if(inert){com.vandorlabs.neoforge.NativePlatformComponents.clearForInertSave(this);return;}super.saveAdditional(tag,r);tag.putUUID("BuilderKey",key);tag.putInt("ConstructorCoreX",cornerX);tag.putInt("ConstructorCoreZ",cornerZ);tag.putInt("Activation",activation);tag.putIntArray("Channels",channels.toArray());tag.put("Inventory",NativeBuilderData.save(items,r));tag.putLongArray("BatterySequences",batterySequences.clone());var work=new CompoundTag();runtime.save(work,r);tag.put("Synthesis",work);if(drive()!=null)tag.put("Drive",driveSettings.save());if(maxwell()){NativeBuilderFormation.writeWidth(tag,maxwellWidth);maxwellTank.write(tag,r);}if(drive()!=null&&drive().manualActivity())tag.putInt("MachineActivity",driveActivity);}
 @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider r){if(tag.contains(MAXWELL_VISUAL)){readMaxwellAppearance(tag,r);return;}if(tag.getBoolean("BuilderPublic")){if(level==null||level.isClientSide){readPublic(tag,r);return;}inert=true;retained=tag.copy();items=emptyItems();return;}inputReady=false;portConnections=0;cachedVisual=null;var original=tag.copy();try{
  if(tag.contains("BuilderInput")||tag.contains("BuilderTemplate")||tag.contains("BuilderRecipe")||tag.contains(MAXWELL_PUBLIC_FUEL))throw new IllegalArgumentException("Public builder data cannot own inventories");com.vandorlabs.neoforge.NativePlatformComponents.requireSupported(original,r);if(tag.contains("ForgeCaps")&&(!tag.contains("ForgeCaps",Tag.TAG_COMPOUND)||!tag.getCompound("ForgeCaps").isEmpty()))throw new IllegalArgumentException("Unsupported legacy Builder capabilities");
  tag=NativeLegacyBuilderData.convert(original,design(),formed(),r);
  if(tag.contains("Inventory")&&!tag.contains("Inventory",Tag.TAG_COMPOUND)||tag.contains("Synthesis")&&!tag.contains("Synthesis",Tag.TAG_COMPOUND)||tag.contains("Channels")&&!tag.contains("Channels",Tag.TAG_INT_ARRAY)||tag.contains("BuilderKey")&&!tag.hasUUID("BuilderKey"))throw new IllegalArgumentException("Builder saved field types");for(var k:java.util.List.of("ConstructorCoreX","ConstructorCoreZ","Activation"))if(tag.contains(k)&&!tag.contains(k,Tag.TAG_INT))throw new IllegalArgumentException("Builder coordinate/settings types");
  var drive=drive();
  if(tag.contains("Drive")&&(drive==null||!tag.contains("Drive",Tag.TAG_COMPOUND)))throw new IllegalArgumentException("Unexpected drive state");
  int parsedActivity=drive!=null&&drive.manualActivity()?activity(tag,drive):2;
  NativeDriveSettings parsedDrive=drive==null?null:tag.contains("Drive")
          ?NativeDriveSettings.read(tag.getCompound("Drive"),drive.exhaust,maxwell()):NativeDriveSettings.defaults(drive.exhaust&&!maxwell());
  if(drive!=null&&!drive.accepts(parsedDrive))throw new IllegalArgumentException("Unsupported drive control");
  long[] sequences=tag.contains("BatterySequences")?tag.getLongArray("BatterySequences"):new long[4];if(sequences.length!=4||tag.contains("BatterySequences")&&!tag.contains("BatterySequences",Tag.TAG_LONG_ARRAY))throw new IllegalArgumentException("Builder battery sequences");for(long sequence:sequences)if(sequence<0)throw new IllegalArgumentException("Builder battery sequence");var stagedWork=new NativeSynthesisRuntime(this);stagedWork.read(tag.getCompound("Synthesis"),r);var next=NativeBuilderData.read(tag.getCompound("Inventory"),r,design().id(),stagedWork.digitizing());if(stagedWork.digitizing()&&!next[1].isEmpty())throw new IllegalArgumentException("Digitize output ownership");if(synthesis()&&tag.getCompound("Synthesis").getInt("Building")==NativeSynthesisRuntime.DYNAMIC&&!next[1].isEmpty()&&(next[1].getCount()!=1||!NativeBlockRecipeData.eligible(next[1])))throw new IllegalArgumentException("Dynamic output ownership");int x=tag.getInt("ConstructorCoreX"),z=tag.getInt("ConstructorCoreZ"),mode=tag.getInt("Activation");
  int width=NativeBuilderFormation.savedLayout(design(),facing(),tag).width;
  NativeMaxwellTank tank=maxwell()?NativeMaxwellTank.read(tag,r):new NativeMaxwellTank();
  if(!maxwell()&&(tag.contains(NativeMaxwellTank.FUEL_TAG)||tag.contains(NativeMaxwellTank.ACTIVE_TAG)||tag.contains(NativeMaxwellTank.BURN_TAG)||tag.contains(NativeMaxwellTank.LEGACY_BURN_TAG)))throw new IllegalArgumentException("Unexpected Maxwell fuel data");
  if(mode<0||mode>2)throw new IllegalArgumentException("Builder activation snapshot");var nextChannels=ChannelList.of(tag.getIntArray("Channels"));
  try(var guard=com.vandorlabs.neoforge.NativePlatformComponents.guardLoad(this)){super.loadAdditional(original,r);guard.requireSuccessful();}
  runtime.read(tag.getCompound("Synthesis"),r);driveSettings=parsedDrive;maxwellWidth=width;maxwellTank=tank;maxwellCarriedSignal=0;drivePhysical=0;driveActivity=parsedActivity;items=next;runtime.restoreInventory(r);publicOnly=false;publicOriginal=null;publicRecipe=publicTemplate=ItemStack.EMPTY;batterySequences=sequences.clone();cornerX=x;cornerZ=z;activation=mode;channels=nextChannels;if(tag.hasUUID("BuilderKey"))key=tag.getUUID("BuilderKey");inert=false;retained=tag.copy();for(var k:java.util.List.of("id","x","y","z","BuilderKey","ConstructorCoreX","ConstructorCoreZ","Activation","Channels","Inventory","Synthesis","BuilderPublic","BuilderInert","BatterySequences","Working","PortConnections","Drive",MaxwellEngine.WIDTH_TAG,NativeMaxwellTank.FUEL_TAG,NativeMaxwellTank.ACTIVE_TAG,NativeMaxwellTank.BURN_TAG,NativeMaxwellTank.LEGACY_BURN_TAG))retained.remove(k);com.vandorlabs.neoforge.NativePlatformComponents.forgetLoadedFields(retained);
 }catch(RuntimeException bad){inert=true;retained=original;java.util.Arrays.fill(items,ItemStack.EMPTY);runtime.read(new CompoundTag());}}
 @Override public CompoundTag getUpdateTag(HolderLookup.Provider r){var tag=new CompoundTag();tag.putBoolean("BuilderPublic",true);tag.putUUID("BuilderKey",key);tag.putBoolean("BuilderInert",inert);tag.putInt("ConstructorCoreX",cornerX);tag.putInt("ConstructorCoreZ",cornerZ);tag.putInt("Activation",activation);tag.putIntArray("Channels",channels.toArray());tag.putInt("BatteryCharge",batteryEnergy(0));tag.putBoolean("BatteryPresent",!items[2].isEmpty());int[] charges=new int[4];int mask=0;for(int bay=0;bay<4;bay++){charges[bay]=batteryEnergy(bay);if(!batteryStack(bay).isEmpty())mask|=1<<bay;}tag.putIntArray("BatteryCharges",charges);tag.putInt("BatteryMask",mask);tag.putLongArray("BatterySequences",batterySequences.clone());tag.putInt("PortConnections",portConnections);tag.putBoolean("Working",working());tag.putInt("ChipCompany",items[3].isEmpty()?-1:com.vandorlabs.neoforge.credentials.NativeCredentialItems.company(items[3]));int output=-1;if(!items[1].isEmpty())for(int i=0;i<outputIndexLimit();i++)if(fixedOutput(i)&&items[1].is(runtime.product(i).getItem()))output=i;if(synthesis()&&runtime.building()==NativeSynthesisRuntime.DYNAMIC&&!items[1].isEmpty())output=NativeSynthesisRuntime.DYNAMIC;tag.putInt("Output",output);var work=new CompoundTag();runtime.saveVisual(work);tag.put("Synthesis",work);if(synthesis()){var input=runtime.previewInput();var template=runtime.previewTemplate();var recipe=runtime.dynamicTemplate();if(!input.isEmpty())tag.put("BuilderInput",input.save(r));if(!template.isEmpty())tag.put("BuilderTemplate",template.save(r));if(!recipe.isEmpty())tag.put("BuilderRecipe",recipe.save(r));}
 if(maxwell()){NativeBuilderFormation.writeWidth(tag,maxwellWidth);tag.putInt(MAXWELL_PUBLIC_FUEL,maxwellFuel());}
 if(drive()!=null){tag.put("Drive",driveSettings.save());tag.putInt("DriveLevel",driveLevel());if(drive()!=null&&drive().manualActivity())tag.putInt("MachineActivity",driveActivity);}
 return tag;}
 private ItemStack preview(CompoundTag tag,String key,HolderLookup.Provider r){if(!tag.contains(key))return ItemStack.EMPTY;if(!tag.contains(key,Tag.TAG_COMPOUND))throw new IllegalArgumentException("Builder preview type");return NativeSynthesisRuntime.template(tag.getCompound(key),r);}
 private void readPublic(CompoundTag tag,HolderLookup.Provider r){cachedVisual=null;if(level instanceof ServerLevel){inert=true;retained=tag.copy();items=emptyItems();publicOnly=false;return;}publicOnly=true;publicOriginal=tag.copy();try{if(tag.sizeInBytes()>64*1024)throw new IllegalArgumentException("Builder public bound");if(tag.hasUUID("BuilderKey"))key=tag.getUUID("BuilderKey");cornerX=tag.getInt("ConstructorCoreX");cornerZ=tag.getInt("ConstructorCoreZ");maxwellWidth=NativeBuilderFormation.savedLayout(design(),facing(),tag).width;activation=Math.max(0,Math.min(2,tag.getInt("Activation")));channels=ChannelList.of(tag.getIntArray("Channels"));
 if(maxwell()){
  publicMaxwellFuel=tag.getInt(MAXWELL_PUBLIC_FUEL);
  if(tag.contains(MAXWELL_PUBLIC_FUEL)&&(!tag.contains(MAXWELL_PUBLIC_FUEL,Tag.TAG_INT)||publicMaxwellFuel<0||publicMaxwellFuel>MaxwellEngine.maxSavedFuel()))
   throw new IllegalArgumentException("Maxwell public fuel amount");
 }
 if(drive()!=null){
  driveSettings=NativeDriveSettings.read(tag.getCompound("Drive"),drive().exhaust,maxwell());
  if(!drive().accepts(driveSettings))throw new IllegalArgumentException("Unsupported public drive control");
  publicDriveLevel=tag.getInt("DriveLevel");driveActivity=drive().manualActivity()?activity(tag,drive()):2;
  if(!tag.contains("DriveLevel",Tag.TAG_INT)||publicDriveLevel<0||publicDriveLevel>15)throw new IllegalArgumentException("Drive visual level");
 }
 publicRecipe=preview(tag,"BuilderRecipe",r);publicTemplate=preview(tag,"BuilderTemplate",r);
 runtime.readVisual(tag.getCompound("Synthesis"),publicTemplate);items=emptyItems();runtime.visualWorking(tag.getBoolean("Working"));portConnections=tag.contains("PortConnections")?tag.getInt("PortConnections")&31:(runtime.connected()?3:0);long[] sequences=tag.getLongArray("BatterySequences");batterySequences=sequences.length==4?sequences.clone():new long[4];var input=preview(tag,"BuilderInput",r);if(!input.isEmpty()&&!digitizing()||digitizing()&&processing()&&input.isEmpty())throw new IllegalArgumentException("Digitize public input");items[0]=input;int output=tag.getInt("Output");if(fixedOutput(output))items[1]=runtime.product(output);else if(output==NativeSynthesisRuntime.DYNAMIC&&synthesis()&&!publicTemplate.isEmpty())items[1]=publicTemplate.copy();else if(output!=-1)throw new IllegalArgumentException("Builder public output");int[] charges=tag.getIntArray("BatteryCharges");int mask=tag.contains("BatteryMask")?tag.getInt("BatteryMask"):(tag.getBoolean("BatteryPresent")?1:0);for(int bay=0;bay<4;bay++)if((mask&(1<<bay))!=0){int slot=batterySlot(bay);items[slot]=new ItemStack(com.vandorlabs.neoforge.rack.NativeRackBindings.BATTERY);int energy=charges.length==4?charges[bay]:bay==0?tag.getInt("BatteryCharge"):0;NativeBatteryModule.transfer(items[slot],Math.max(0,Math.min(NativeBatteryModule.CAPACITY,energy)),false,true);}int company=tag.getInt("ChipCompany");if(company>=0&&company<7)items[3]=com.vandorlabs.neoforge.credentials.NativeCredentialItems.dataChip(company);inert=tag.getBoolean("BuilderInert");}catch(RuntimeException malformed){inert=true;items=emptyItems();publicRecipe=publicTemplate=ItemStack.EMPTY;}CLIENT_UPDATES.accept(this);}
 @Override public void setLevel(net.minecraft.world.level.Level next){super.setLevel(next);if(publicOnly&&!next.isClientSide){inert=true;retained=publicOriginal==null?new CompoundTag():publicOriginal.copy();publicOnly=false;items=emptyItems();runtime.read(new CompoundTag());}}
 @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider r){readPublic(tag,r);}
 @Override public void onDataPacket(net.minecraft.network.Connection connection,net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,HolderLookup.Provider r){readPublic(packet.getTag(),r);}
 @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);}
}
