package com.vandorlabs.neoforge.screen;
import com.vandorlabs.screen.*;
import com.vandorlabs.persistence.*;
import com.vandorlabs.redstone.*;
import com.vandorlabs.neoforge.ModernHousingTags;
import com.vandorlabs.neoforge.redstone.*;
import com.vandorlabs.neoforge.shape.PanelPlayback;
import com.vandorlabs.neoforge.vehicle.NativeVehicleTransfer;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;
/** Standalone Screen authority. Saved envelopes stay private; visual/editor data is explicitly projected. */
public class NativeScreenEntity extends BlockEntity implements NativeScreenControlService.Host {
 public interface Catalog extends NativeScreenDisplayEdit.Catalog,ScreenArtworkMigration.Catalog {default boolean validSplitArtwork(int choice){return choice==FrameSettings.SPLIT_REDSTONE||com.vandorlabs.screen.VehicleInstrument.includes(choice)||validMaterial(choice);}
  int defaultHousing();boolean validFrame(int choice);boolean validFrameSurface(int choice);int screenArtwork(String id);int inputArtwork(String id);}
 public record Transmission(int range,boolean local,ChannelList channels){public Transmission{Objects.requireNonNull(channels);if(!TransmissionSettings.validRange(range))throw new IllegalArgumentException("Screen range");}}
 public record Visual(ScreenFamily family,NativeScreenSettings settings,FrameSettings frames,PanelPlayback glass,List<NativeScreenControls> controls,int effectivePower,int physicalPower,boolean inert,long geometryRevision,com.vandorlabs.screen.ScreenAppearance appearance,NativeScreenChipView chip,int chipPage){public Visual{controls=List.copyOf(controls);}public Visual(ScreenFamily family,NativeScreenSettings settings,FrameSettings frames,PanelPlayback glass,List<NativeScreenControls> controls,int effectivePower,int physicalPower,boolean inert,long geometryRevision,com.vandorlabs.screen.ScreenAppearance appearance){this(family,settings,frames,glass,controls,effectivePower,physicalPower,inert,geometryRevision,appearance,null,0);}}
 private record Snapshot(NativeScreenSettings settings,FrameSettings frames,PanelPlayback glass,List<NativeScreenControls> controls,int present,Transmission transmission){Snapshot{controls=List.copyOf(controls);}}
 private NativeDisplayArmData arm=NativeDisplayArmData.DEFAULT;
 private NativeDisplayArmShape armShape;
 private NativeScreenPowerView preparedPowerView;private volatile ScreenPowerQueries.Context preparedPowerQueries;
 NativeScreenJoinedPower.Group joinedPower;
 private final NativeScreenChipService chipService=new NativeScreenChipService(this);private final NativeScreenControlService controlService;private NativeScreenActivation savedActivation;private final ScreenFamily family;private final Catalog catalog;private final Snapshot defaults;private volatile Snapshot snapshot;private CompoundTag retained=new CompoundTag();private boolean inert,editingDisplay,copiedActivation;private int physicalPower,notifiedOutput;private long geometryRevision;private volatile Visual visual;
 public NativeScreenEntity(BlockEntityType<?> type,BlockPos pos,BlockState state,ScreenFamily family,Catalog catalog){super(type,pos,state);this.family=Objects.requireNonNull(family);this.catalog=Objects.requireNonNull(catalog);CompoundTag fresh=NativeScreenFactory.choices(family,catalog,catalog.defaultHousing(),catalog.defaultFrame());if(yoke())NativeYokeGeometry.initializeControls(fresh);defaults=decode(fresh);snapshot=defaults;savedActivation=snapshot.settings.activation();retained=fresh;publishLocal();controlService=new NativeScreenControlService(this);}
 /** Scalar/options projection only; never serialize the embedded chip or its journal page. */
 public final com.vandorlabs.neoforge.copifier.NativeCopifierScreenEdit.State copiedSettings(){serverThread();var current=snapshot;return com.vandorlabs.neoforge.copifier.NativeCopifierScreenEdit.state(family,current.settings,current.frames,current.controls.subList(0,2),current.transmission);}
 public final boolean configureCopied(CompoundTag values){
  if(!activationEditAllowed())return false;com.vandorlabs.neoforge.copifier.NativeCopifierScreenEdit.Plan plan;try{plan=com.vandorlabs.neoforge.copifier.NativeCopifierScreenEdit.prepare(copiedSettings(),values);}catch(IllegalArgumentException refused){return false;}if(!plan.applicable())return false;
  var before=snapshot;var result=plan.result();boolean transmit=!before.transmission.equals(result.transmission());boolean[] accepted={false};editingDisplay=true;
  try{NativeRedstoneChannels.batch((ServerLevel)level,()->{
   accepted[0]=controlService.applyCopied(plan,()->{snapshot=new Snapshot(plan.scalar().settings(),before.frames,before.glass,snapshot.controls,snapshot.present,before.transmission);},()->{snapshot=new Snapshot(result.settings(),result.frames(),before.glass,snapshot.controls,snapshot.present,before.transmission);if(!before.settings.channels().equals(result.settings().channels()))NativeRedstoneChannels.channelsChanged(this);},()->{snapshot=new Snapshot(snapshot.settings,snapshot.frames,snapshot.glass,snapshot.controls,snapshot.present,result.transmission());},transmit);
   if(accepted[0]){controlService.refreshPublication();if(plan.activation())copiedActivation=true;geometryRevision++;publishLocal();setChanged();NativeScreenPowerService.queueTopology(this);NativeSignalUpdateBatch.afterSignals(this,()->{NativeScreenPowerService.refresh(this);changed(false);});}
  });}finally{editingDisplay=false;}return accepted[0];
 }
 @Override public void stageCopiedControls(int slot,NativeScreenControls controls){replaceControls(slot,controls);}
 public final ScreenFamily family(){return family;}
 public boolean yoke(){return getBlockState().getBlock() instanceof NativeYokeScreenBlock;}
 public boolean displayArm(){return getBlockState().getBlock() instanceof NativeDisplayArmBlock;}
 public NativeDisplayArmData arm(){return arm;}
 public Direction displayFacing(){return getBlockState().getValue(NativeScreenBlock.HORIZONTAL_FACING);}
 public NativeDisplayArmShape armShape(){
  int mount=getBlockState().getValue(NativeDisplayArmBlock.MOUNT).get3DDataValue(), facing=displayFacing().get3DDataValue();
  if(armShape==null||armShape.geometry().mountFace!=mount||armShape.geometry().screenFacing!=facing)
   armShape=new NativeDisplayArmShape(arm.geometry(getBlockState()),worldPosition);
  return armShape;
 }
 public boolean setDisplayArm(NativeDisplayArmData next,Direction facing){
  if(!displayArm()||!activationEditAllowed()||!facing.getAxis().isHorizontal())return false;
  if(arm.equals(next)&&displayFacing()==facing)return true;
  if(displayFacing()!=facing&&!level.setBlock(worldPosition,getBlockState().setValue(NativeScreenBlock.HORIZONTAL_FACING,facing),2))return false;
  NativeRedstoneChannels.batch((ServerLevel)level,()->{arm=next;armShape=null;controlService.refreshPublication();changed(true);});
  return true;
 }
 @Override public int controlSlots(){return NativeScreenSplitRows.SLOTS;}
 public boolean supportsSplitRows(){return !yoke()&&NativeScreenSplitRows.supports(family,displayArm()&&arm.pose().half);}
 @Override public boolean supportsRowSlot(int slot){return NativeScreenSplitRows.half(slot)?supportsSplitRows():family.supportsSlot(slot);}
 @Override public boolean publishesRows(int slot){return NativeScreenSplitRows.publishes(snapshot.frames,snapshot.frames.split&&supportsSplitRows(),slot);}
 @Override public int rowTransmissionRange(){return transmission().range();}
 public int rowCapacity(int slot){return NativeScreenSplitRows.half(slot)?NativeScreenControls.HALF_ROWS:yoke()?(slot==0?6:3):family.standaloneControlRows(slot);}public final NativeScreenSettings screenSettings(){return snapshot.settings;}public final Transmission transmission(){return snapshot.transmission;}public final Visual visual(){return visual;}public final boolean inert(){return inert;}public final NativeScreenControls controls(int slot){if(slot<0||slot>=controlSlots())throw new IllegalArgumentException("Screen slot");return snapshot.controls.get(slot);}
 /** Fixed-size per-host query cache; stable frames allocate no getter context. */
 public final ScreenPowerQueries.Context preparedPowerQueries(){var v=visual;var s=v.settings();var d=s.scalar();var old=preparedPowerQueries;boolean r0=v.controls().get(0).enabled(),r1=v.controls().get(1).enabled(),split=v.frames().split,overrides=v.appearance().overrides;if(old!=null&&old.family==family&&old.mode==s.activation().data().mode&&old.playback==d.displayMode&&old.gated==d.redstoneEnabled&&old.primaryRows==r0&&old.secondaryRows==r1&&old.channelLevel==s.channelLevel()&&old.channelSignal==d.channelSignal&&old.split==split&&old.small==d.smallInput&&old.overrides==overrides&&old.primarySurface==s.primarySurface()&&old.secondarySurface==s.secondarySurface())return old;return preparedPowerQueries=new ScreenPowerQueries.Context(family,s.activation().data().mode,d.displayMode,d.redstoneEnabled,r0,r1,s.channelLevel(),d.channelSignal,split,d.smallInput,overrides,s.primarySurface(),s.secondarySurface());}
 public final NativeScreenPowerView preparedPowerView(){return preparedPowerView;}
 public final void preparedPowerView(NativeScreenPowerView view){preparedPowerView=view;}
 /** Cosmetic projection only; callers prepare on the owning client thread and never change saved authority. */
 public final boolean installPreparedClientPower(int value){if(level==null||!level.isClientSide||inert||value<0||value>15)throw new IllegalStateException("Client Screen power projection unavailable");if(physicalPower==value)return false;physicalPower=value;publishLocal();return true;}
 ScreenJoinSignature joinSignature(){var current=snapshot;return NativeScreenJoining.signature(family,current.settings,current.frames,current.controls,catalog);}
 private Snapshot decode(CompoundTag tag){NativeScreenSettings settings=NativeScreenSettings.read(tag,catalog);var access=new ModernHousingTags(tag);FrameSettings frames=FrameSettings.read(access,catalog::validFrame,catalog::validFrameSurface,catalog::validSplitArtwork);List<NativeScreenControls> controls=new ArrayList<>(controlSlots());int present=0;for(int slot=0;slot<controlSlots();slot++){String key=NativeScreenSplitRows.key(slot);if(tag.contains(key,Tag.TAG_COMPOUND))present|=1<<slot;controls.add(NativeScreenControls.read(tag.getCompound(key),rowCapacity(slot)));}CompoundTag main=tag.getCompound("ForgeData").getCompound(TransmissionSettings.SETTINGS).getCompound("main");Transmission transmission=new Transmission(TransmissionSettings.readRange(main.contains("Range",Tag.TAG_INT),main.getInt("Range"),true),TransmissionSettings.readLocal(main.contains("Local",Tag.TAG_BYTE),main.getBoolean("Local"),false),TransmissionSettings.readChannels(main.contains("Channels",Tag.TAG_INT_ARRAY),main.getIntArray("Channels"),ChannelList.EMPTY));return new Snapshot(settings,frames,PanelPlayback.read(tag),controls,present,transmission);}
 private void publishLocal(){
  int power=inert?0:Math.max(snapshot.settings.channelLevel(),physicalPower);Visual previous=visual;
  if(previous==null||previous.settings!=snapshot.settings||previous.frames!=snapshot.frames||previous.inert!=inert||previous.controls.get(0).enabled()!=snapshot.controls.get(0).enabled()||previous.controls.get(1).enabled()!=snapshot.controls.get(1).enabled())NativeScreenChipGroups.changed(level,worldPosition);
  com.vandorlabs.screen.ScreenAppearance appearance;
  if(inert)appearance=com.vandorlabs.screen.ScreenAppearance.DARK;
  else if(previous!=null&&!previous.inert&&previous.settings==snapshot.settings&&previous.frames==snapshot.frames&&previous.effectivePower==power&&(previous.physicalPower>0)==(physicalPower>0)&&previous.controls.get(0).enabled()==snapshot.controls.get(0).enabled()&&previous.controls.get(1).enabled()==snapshot.controls.get(1).enabled())appearance=previous.appearance;
  else appearance=NativeScreenAppearance.of(family,snapshot.settings,snapshot.frames,snapshot.controls,physicalPower,catalog);
  visual=new Visual(family,snapshot.settings,snapshot.frames,snapshot.glass,snapshot.controls,power,inert?0:physicalPower,inert,geometryRevision,appearance,chipService.view(),chipService.page());
 }
 public final NativeScreenChipView chipView(){return chipService.view();}
 public final NativeScreenChipView chipDisplay(NativeScreenChipView contents){return chipService.display(contents);}
 public final int chipPage(){return chipService.page();}
 /** Contents of this section's own reader, without consulting neighboring mounts. */
 public final net.minecraft.world.item.ItemStack storedChip(){return chipService.navigationChip();}
 final NativeScreenChipService chips(){return chipService;}
 void chipChanged(){changed(false);}
 private void notifyWorld(){if(level==null)return;setChanged();level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);if(!level.isClientSide){NativeScreenLight.publish(this);int output=localOutput();if(output!=notifiedOutput){notifiedOutput=output;notifyLocalOutput();}}}
 private void notifyLocalOutput(){var block=getBlockState().getBlock();for(var face:net.minecraft.core.Direction.values()){var neighbor=worldPosition.relative(face);if(!level.hasChunkAt(neighbor))continue;level.neighborChanged(neighbor,block,worldPosition);if(level.getBlockState(neighbor).isRedstoneConductor(level,neighbor))for(var side:net.minecraft.core.Direction.values()){var target=neighbor.relative(side);if(level.hasChunkAt(target))level.neighborChanged(target,block,neighbor);}}}
 private void changed(boolean geometry){if(geometry)geometryRevision++;publishLocal();setChanged();if(level instanceof ServerLevel&&NativeSignalUpdateBatch.isActive())NativeSignalUpdateBatch.afterSignals(this,this::notifyWorld);else notifyWorld();}
 @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries){CompoundTag original=tag.copy();copiedActivation=false;try{if(!NativeScreenOwnership.screenStorageInstallable(original,com.vandorlabs.neoforge.vehicle.NativeVehicleStatus.supports(getBlockState())))throw new IllegalArgumentException("Deferred Screen ownership or selected surface");com.vandorlabs.neoforge.NativePlatformComponents.requireSupported(original,registries);var transmission=NativeScreenTransmissionMigration.read(tag);CompoundTag migrated=NativeScreenArtworkMigration.normalize(transmission.install(),catalog);if(yoke())NativeYokeGeometry.initializeControls(migrated);Snapshot next=decode(migrated);var nextArm=displayArm()?NativeDisplayArmData.read(migrated):NativeDisplayArmData.DEFAULT;var nextChip=chipService.prepare(migrated,registries);try(var platform=com.vandorlabs.neoforge.NativePlatformComponents.guardLoad(this)){super.loadAdditional(migrated.copy(),registries);platform.requireSuccessful();}com.vandorlabs.neoforge.NativePlatformComponents.forgetLoadedFields(migrated);snapshot=next;arm=nextArm;armShape=null;chipService.install(nextChip);savedActivation=next.settings.activation();retained=migrated;inert=level!=null&&level.isClientSide&&tag.getBoolean("NativeScreenInert");}catch(RuntimeException failure){snapshot=defaults;arm=NativeDisplayArmData.DEFAULT;armShape=null;chipService.clear();retained=original;inert=true;}physicalPower=level!=null&&level.isClientSide?NativeScreenProjection.power(tag):0;geometryRevision=level!=null&&level.isClientSide&&tag.contains("NativeScreenGeometryRevision",Tag.TAG_LONG)?Math.max(0,tag.getLong("NativeScreenGeometryRevision")):geometryRevision+1;publishLocal();if(level!=null&&level.isClientSide)NativeScreenLight.publish(this);NativeScreenChipGroups.changed(level,worldPosition);NativeScreenPowerViews.changed(this);controlService.savedChanged();if(level instanceof ServerLevel){NativeScreenPowerService.queueTopology(this);if(inert)NativeRedstoneChannels.unregister(this);else NativeRedstoneChannels.queueRegistration(this);}}
 private void writeSnapshot(CompoundTag tag,boolean publicProjection,HolderLookup.Provider registries){chipService.write(tag,publicProjection,registries);if(displayArm())arm.write(tag,displayFacing());if(!publicProjection)for(String key:new String[]{"NativeScreenPower","NativeScreenGeometryRevision","NativeScreenInert"})tag.remove(key);snapshot.settings.write(tag);if(!publicProjection&&!copiedActivation&&snapshot.settings.activation().equals(savedActivation)){if(retained.contains("DisplayActivation"))tag.put("DisplayActivation",retained.get("DisplayActivation").copy());else tag.remove("DisplayActivation");}snapshot.frames.write(new ModernHousingTags(tag));snapshot.glass.write(tag);for(int slot=0;slot<controlSlots();slot++){String key=NativeScreenSplitRows.key(slot);if((snapshot.present&(1<<slot))!=0){CompoundTag row=publicProjection?new CompoundTag():tag.getCompound(key).copy();snapshot.controls.get(slot).write(row);tag.put(key,row);}else tag.remove(key);}CompoundTag forge=publicProjection?new CompoundTag():tag.getCompound("ForgeData").copy(),all=forge.getCompound(TransmissionSettings.SETTINGS).copy(),main=all.getCompound("main").copy();main.putInt("Range",snapshot.transmission.range);main.putBoolean("Local",snapshot.transmission.local);main.putIntArray("Channels",snapshot.transmission.channels.toArray());all.put("main",main);forge.put(TransmissionSettings.SETTINGS,all);tag.put("ForgeData",forge);}
 @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){tag.merge(retained.copy());if(inert){com.vandorlabs.neoforge.NativePlatformComponents.clearForInertSave(this);return;}super.saveAdditional(tag,registries);writeSnapshot(tag,false,registries);}
 @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){CompoundTag tag=new CompoundTag();writeSnapshot(tag,true,registries);tag.putInt("NativeScreenPower",visual.physicalPower);tag.putLong("NativeScreenGeometryRevision",geometryRevision);if(inert)tag.putBoolean("NativeScreenInert",true);return tag;}
 @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
 @Override public BlockEntity channelBlockEntity(){return this;}@Override public ChannelList getRedstoneChannels(){return inert?ChannelList.EMPTY:snapshot.settings.channels();}@Override public boolean isChannelMemberActive(){return !inert&&(!(level instanceof ServerLevel server)||!NativeVehicleTransfer.holdsScreenChannels(server,worldPosition)
  &&!com.vandorlabs.neoforge.copier.NativeCopyService.holdsScreenChannels(server,worldPosition))&&NativeScreenControlService.Host.super.isChannelMemberActive();}
 @Override public void setChannelLevel(int value){serverThread();if(inert||value<0||value>15||!(level instanceof ServerLevel)||!isChannelMemberActive()||snapshot.settings.channelLevel()==value)return;NativeScreenSettings old=snapshot.settings;ScreenData data=old.scalar();ScreenData scalar=new ScreenData(data.selectedScreen,data.redstoneEnabled,data.displayMode,data.framed,data.animationSpeedIndex,data.inputPanel,data.secondaryInputPanel,data.wallPosition,data.smallInput,data.redstoneChannel,value>0,data.housingTexture);NativeScreenSettings next=new NativeScreenSettings(scalar,old.housing(),old.activation(),old.channels(),value,old.inverted(),old.primarySurface(),old.secondarySurface(),old.ceilingMounted(),old.ceilingPosition(),old.surfaceLayout(),old.surfaceTileSides(),old.shallowDiagonal());snapshot=new Snapshot(next,snapshot.frames,snapshot.glass,snapshot.controls,snapshot.present,snapshot.transmission);changed(false);}
 @Override public void beforeChannelRegistration(){controlService.finishLoading();localInputChanged();}
 public final void localInputChanged(){serverThread();if(inert||!(level instanceof ServerLevel)||!isChannelMemberActive())return;NativeScreenPowerService.refresh(this);}
 @Override public void reconcileControlOutput(){if(level instanceof ServerLevel&&isChannelMemberActive()&&localOutput()!=notifiedOutput)changed(false);}
 NativeScreenSurfaceEdit.Result planSurface(NativeScreenSurfaceEdit edit){if(com.vandorlabs.screen.VehicleInstrument.includes(edit.choice())&&!com.vandorlabs.neoforge.vehicle.NativeVehicleStatus.supports(getBlockState()))return null;return edit.apply(family,snapshot.settings,catalog);}
 void installSurface(NativeScreenSurfaceEdit.Result next,int slot){if(next.settings()==snapshot.settings&&controls(slot).enabled()==next.rowsEnabled())return;geometryRevision++;snapshot=new Snapshot(next.settings(),snapshot.frames,snapshot.glass,snapshot.controls,snapshot.present,snapshot.transmission);publishLocal();controlService.setEnabled(slot,next.rowsEnabled());changed(false);}
 boolean applySurface(NativeScreenSurfaceEdit edit){
  serverThread();if(!activationEditAllowed()||edit==null)return false;
  if((edit.choice()==-4||edit.choice()==-5)&&!NativeScreenChipInteractions.available(this,edit.slot()))return false;
  var next=planSurface(edit);if(next==null)return false;
  NativeScreenPowerService.queueTopology(this);editingDisplay=true;try{NativeRedstoneChannels.batch((ServerLevel)level,()->{installSurface(next,edit.slot());NativeScreenPowerService.refresh(this);});}finally{editingDisplay=false;}return true;
 }

 boolean applyDisplay(NativeScreenDisplayEdit edit){
  serverThread();if(editing()||edit==null||inert||!(level instanceof ServerLevel server)||!NativeRedstoneChannels.open(server)||!isChannelMemberActive())return false;
  NativeScreenSettings old=snapshot.settings,next=edit.apply(family,old,catalog);if(next==null)return false;if(next==old)return true;
  var before=old.scalar();var after=next.scalar();boolean geometry=!before.selectedScreen.equals(after.selectedScreen)||!before.inputPanel.equals(after.inputPanel)||!before.secondaryInputPanel.equals(after.secondaryInputPanel)||before.smallInput!=after.smallInput||before.framed!=after.framed||old.housing()!=next.housing();
  NativeScreenPowerService.queueTopology(this);editingDisplay=true;try{NativeRedstoneChannels.batch(server,()->{if(geometry)geometryRevision++;snapshot=new Snapshot(next,snapshot.frames,snapshot.glass,snapshot.controls,snapshot.present,snapshot.transmission);publishLocal();NativeScreenPowerService.refresh(this);changed(false);if(!old.channels().equals(next.channels()))NativeRedstoneChannels.channelsChanged(this);});}finally{editingDisplay=false;}return true;
 }
 boolean applyTransmission(NativeScreenTransmissionEdit edit){serverThread();if(edit==null||!activationEditAllowed())return false;var next=edit.apply(snapshot.transmission);if(next==snapshot.transmission)return true;editingDisplay=true;try{NativeRedstoneChannels.batch((ServerLevel)level,()->{snapshot=new Snapshot(snapshot.settings,snapshot.frames,snapshot.glass,snapshot.controls,snapshot.present|3,next);publishLocal();controlService.transmissionChanged();changed(false);});}finally{editingDisplay=false;}return true;}
 boolean applyFrames(NativeScreenFrameEdit edit){serverThread();if(edit==null||!activationEditAllowed())return false;var next=edit.apply(snapshot.frames);if(next==snapshot.frames)return true;NativeScreenPowerService.queueTopology(this);editingDisplay=true;try{NativeRedstoneChannels.batch((ServerLevel)level,()->{geometryRevision++;snapshot=new Snapshot(snapshot.settings,next,snapshot.glass,snapshot.controls,snapshot.present,snapshot.transmission);publishLocal();controlService.refreshPublication();NativeScreenPowerService.refresh(this);changed(false);});}finally{editingDisplay=false;}return true;}
 boolean applyLayout(NativeScreenLayoutEdit edit){
  serverThread();
  return edit!=null&&activationEditAllowed()&&applyGeometry(edit.apply(snapshot.settings));
 }
 boolean applyProfile(boolean shallow){
  serverThread();
  return family==ScreenFamily.DIAGONAL&&activationEditAllowed()&&applyGeometry(snapshot.settings.withShallowDiagonal(shallow));
 }
 private boolean applyGeometry(NativeScreenSettings next){
  if(next==snapshot.settings)return true;
  NativeScreenPowerService.queueTopology(this);
  editingDisplay=true;
  try{NativeRedstoneChannels.batch((ServerLevel)level,()->{
   snapshot=new Snapshot(next,snapshot.frames,snapshot.glass,snapshot.controls,snapshot.present,snapshot.transmission);
   geometryRevision++;publishLocal();NativeScreenPowerService.refresh(this);changed(false);
  });}finally{editingDisplay=false;}
  return true;
 }

 boolean applyRows(int slot,NativeScreenRowEdit edit){
  serverThread();if(edit==null||!activationEditAllowed()||!supportsRowSlot(slot))return false;
  editingDisplay=true;
  try{
   boolean half=NativeScreenSplitRows.half(slot);
   NativeScreenPowerService.queryGetters(this,slot==1?ScreenPowerQueries.SURFACE_1:ScreenPowerQueries.SURFACE_0);
   boolean selected=half?publishesRows(slot):publishesRows(slot)&&visual.appearance.surface(slot)==-2;
   return selected&&controlService.configure(slot,edit);
  }finally{editingDisplay=false;}
 }
 boolean activationEditAllowed(){return !inert&&!editing()&&level instanceof ServerLevel server&&server.getServer().isSameThread()&&NativeRedstoneChannels.open(server)&&isChannelMemberActive();}
 NativeScreenSettings planActivation(NativeScreenActivationEdit edit){return edit.apply(family,snapshot.settings,joinSignature(),catalog);}
 void guardActivationGroup(boolean guard){editingDisplay=guard;}
 void installActivation(NativeScreenSettings settings){snapshot=new Snapshot(settings,snapshot.frames,snapshot.glass,snapshot.controls,snapshot.present,snapshot.transmission);publishLocal();}
 void publishActivation(){changed(false);}
 boolean installPhysicalPower(int value){if(physicalPower==value)return false;physicalPower=value;publishLocal();return true;}
 void publishPower(){changed(false);}
 boolean editing(){return editingDisplay||controlService!=null&&controlService.editing();}
 NativeScreenControlService controlService(){return controlService;}
 private void replaceControls(int slot,NativeScreenControls data){
  var controls=new ArrayList<>(snapshot.controls);controls.set(slot,data);
  snapshot=new Snapshot(snapshot.settings,snapshot.frames,snapshot.glass,controls,snapshot.present|1<<slot,snapshot.transmission);
 }
 @Override public void installControlData(int slot,NativeScreenControls data,boolean notify){replaceControls(slot,data);if(notify)changed(false);else{publishLocal();setChanged();}}
 public final int localOutput(){if(inert||!snapshot.transmission.local)return 0;
  if(level instanceof ServerLevel server && com.vandorlabs.neoforge.copier.NativeCopyService.holdsScreenChannels(server,worldPosition))return 0;
  int result=0;long now=level==null?0:level.getGameTime();for(int slot=0;slot<controlSlots();slot++)if(publishesRows(slot)&&controls(slot).enabled())for(var row:controls(slot).rows())if(!row.status())result=Math.max(result,row.slider()?row.level():row.active(now)?15:0);return result;}
 private void serverThread(){if(level instanceof ServerLevel server&&!server.getServer().isSameThread())throw new IllegalStateException("Screen authority requires the server thread");}
 @Override public void onLoad(){super.onLoad();if(displayArm())NativeDisplayArmTargets.add(this);if(level!=null&&level.isClientSide)NativeScreenLight.publish(this);NativeScreenChipGroups.changed(level,worldPosition);NativeScreenPowerViews.changed(this);if(level instanceof ServerLevel){NativeScreenPowerService.queueTopology(this);NativeRedstoneChannels.queueRegistration(this);}}
 @Override public void setRemoved(){if(displayArm())NativeDisplayArmTargets.remove(this);NativeScreenChipGroups.changed(level,worldPosition);NativeScreenPowerViews.changed(this);NativeScreenPowerService.queueTopology(this);if(level instanceof ServerLevel)NativeRedstoneChannels.unregister(this);controlService.stop();super.setRemoved();}
 @Override public void onChunkUnloaded(){if(displayArm())NativeDisplayArmTargets.remove(this);NativeScreenChipGroups.changed(level,worldPosition);NativeScreenPowerViews.changed(this);NativeScreenPowerService.queueTopology(this);if(level instanceof ServerLevel)NativeRedstoneChannels.unregister(this);controlService.stop();super.onChunkUnloaded();}
}
