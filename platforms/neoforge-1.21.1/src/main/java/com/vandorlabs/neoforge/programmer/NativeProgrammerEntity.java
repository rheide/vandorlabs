package com.vandorlabs.neoforge.programmer;

import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.neoforge.NativePlatformComponents;
import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.programmer.ProgrammerStatus;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

/** Private unregistered root host. Platform load, inventory adoption and safe publication are separate. */
public class NativeProgrammerEntity extends BlockEntity implements Container {
 public record SlotVisual(int kind,int company){}
 public record Visual(Direction facing,ProgrammerStatus status,boolean inert,List<SlotVisual> slots,long sequence,NativeProgrammerDraft draft,NativeProgrammerJournalView journal){
  public Visual{slots=List.copyOf(slots);java.util.Objects.requireNonNull(draft);if(!draft.available())throw new IllegalArgumentException("Invalid Programmer type");}
  public Visual(Direction facing,ProgrammerStatus status,boolean inert,List<SlotVisual> slots,long sequence,NativeProgrammerDraft draft){this(facing,status,inert,slots,sequence,draft,null);}
  public Visual(Direction facing,ProgrammerStatus status,boolean inert,List<SlotVisual> slots,long sequence){this(facing,status,inert,slots,sequence,NativeProgrammerDraft.empty(),null);}
 }
 public static final String QUARANTINE="NativeProgrammerQuarantine";
 private static final AtomicLong SEQUENCES=new AtomicLong();
 private final NativeProgrammerService service;
 private CompoundTag original=new CompoundTag(),retained=new CompoundTag();
 private boolean inert,projectionOnly,removing,pendingLoad;
 private boolean pendingFull=true;
 private volatile Visual visual;
 private com.vandorlabs.vehicle.VehiclePreviewShape vehicleShape;
 private String previewName;
 private int previewCompany;
 public com.vandorlabs.vehicle.VehiclePreviewShape vehiclePreview(){return inert ? null : vehicleShape;}
 public String vehiclePreviewName(){return inert ? null : previewName;}
 public int vehiclePreviewCompany(){return previewCompany;}
 private void updateVehiclePreview() {
  ItemStack chip = service.localItem(1);
  if (!com.vandorlabs.neoforge.screen.NativeChipJournal.vehicle(chip)) chip = service.localItem(2);
  vehicleShape = com.vandorlabs.neoforge.screen.NativeChipJournal.vehiclePreview(chip);
  previewName = com.vandorlabs.neoforge.screen.NativeChipJournal.vehicleName(chip);
  previewCompany = previewName==null ? 0 : NativeCredentialItems.company(chip);
 }
 private NativeProgrammerJournalView journal;private boolean journalDirty=true;
 public NativeProgrammerEntity(BlockEntityType<?> type,BlockPos pos,BlockState state){super(type,pos,state);service=new NativeProgrammerService(new NativeProgrammerService.Host(){public boolean current(){return NativeProgrammerEntity.this.current();}public boolean removing(){return removalAccess();}public void changed(boolean full){if(full)journalDirty=true;publish(full);}});visual=emptyVisual(false,0);}
 private Direction facing(){return getBlockState().hasProperty(NativeProgrammerBlock.FACING)?getBlockState().getValue(NativeProgrammerBlock.FACING):Direction.NORTH;}
 private Visual emptyVisual(boolean failed,long sequence){return new Visual(facing(),failed?ProgrammerStatus.BLANK:ProgrammerStatus.READY,failed,List.of(new SlotVisual(0,-1),new SlotVisual(0,-1),new SlotVisual(0,-1)),sequence);}
 private boolean serverThread(){return level instanceof ServerLevel server&&server.getServer().isSameThread();}
 private boolean current(){return serverThread()&&!NativeProgrammerItem.mutating(level,worldPosition)&&!inert&&!projectionOnly&&!removing&&!isRemoved()&&NativeRedstoneChannels.open((ServerLevel)level)&&level.hasChunkAt(worldPosition)&&level.getBlockEntity(worldPosition)==this&&getBlockState().getBlock() instanceof NativeProgrammerBlock&&getBlockState().getValue(NativeProgrammerBlock.PART)==0;}
 private boolean removalAccess(){return serverThread()&&removing&&!isRemoved();}
 public boolean inert(){return inert||projectionOnly&&level instanceof ServerLevel;}
 public NativeProgrammerJournalView journalView(){return visual.journal();}
 public boolean hasJournal(){return current()&&journal!=null;}
 public boolean turnJournalPage(ServerPlayer player,int direction){if(!usable(player)||direction!=1&&direction!=-1||journal==null)return false;var next=journal.withPage(journal.page+direction);if(next!=journal){journal=next;publish(false);}return true;}
 public boolean usable(Player player){return current()&&NativeConfigurationAccess.canEditDialog(player,level,worldPosition);}
 public Visual visual(){return visual;}
 public NativeProgrammerDraft draft(){return projectionOnly?visual.draft():service.draft();}
 public ProgrammerStatus status(){return projectionOnly?visual.status():service.status();}
 public int writing(){return service.writing();}
 public int complete(){return service.complete();}
 public String problem(){return current()?service.problem():"Programmer is unavailable";}
 public String copyProblem(){return current()?service.copyProblem():"Programmer is unavailable";}
 public boolean configure(ServerPlayer player,NativeProgrammerDraft draft){return usable(player)&&service.configure(draft);}
 public boolean program(ServerPlayer player){return usable(player)&&service.program();}
 public boolean copy(ServerPlayer player){return usable(player)&&service.copy();}
 public boolean socket(ServerPlayer player,InteractionHand hand,int slot){if(!usable(player))return false;boolean result=service.socket(slot,player.getItemInHand(hand),stack->player.setItemInHand(hand,stack));if(result)player.getInventory().setChanged();return result;}
 @Override public void onLoad(){super.onLoad();pendingLoad=true;if(projectionOnly&&level instanceof ServerLevel){inert=true;visual=emptyVisual(true,SEQUENCES.incrementAndGet());}}
 public void tick(){if(!serverThread())return;if(pendingLoad){pendingLoad=false;if(current())publish();}if(current())service.tick();}
 private void rebuild(){if(inert||projectionOnly){journal=null;journalDirty=true;visual=emptyVisual(true,SEQUENCES.incrementAndGet());return;}if(journalDirty){updateVehiclePreview();var prepared=NativeProgrammerJournalView.prepare(service.localItem(1),service.localItem(2),service.draft());journal=prepared!=null&&journal!=null&&prepared.journal.key.equals(journal.journal.key)?journal:prepared;journalDirty=false;}var slots=new ArrayList<SlotVisual>(3);for(int slot=0;slot<3;slot++){var item=service.localItem(slot);slots.add(new SlotVisual(NativeProgrammerRules.kind(item),item.isEmpty()?-1:NativeCredentialItems.company(item)));}visual=new Visual(facing(),service.status(),false,slots,SEQUENCES.incrementAndGet(),service.draft(),journal);}
 private void publish(){publish(true);}
 private void publish(boolean full){if(!current())return;pendingFull|=full;rebuild();super.setChanged();level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
 @Override public void setChanged(){if(!current())return;super.setChanged();pendingFull=true;journalDirty=true;rebuild();}
 @Override protected void loadAdditional(CompoundTag raw,HolderLookup.Provider registries){
  if(level instanceof ServerLevel server&&!server.getServer().isSameThread())throw new IllegalStateException("Programmer live load requires server thread");
  var incoming=raw.copy();if(incoming.getBoolean("ProgrammerProjection")&&!(level instanceof ServerLevel)){readProjection(incoming);return;}
  CompoundTag previous=null;boolean priorInert=inert&&!original.isEmpty();if(priorInert){if(containsSnapshot(original,incoming))return;previous=original.copy();}else{for(int slot=0;slot<3;slot++)if(!service.localItem(slot).isEmpty()){previous=saveWithoutMetadata(registries);break;}}
  pendingFull=true;original=incoming;inert=true;projectionOnly=false;service.reset();journal=null;journalDirty=true;
  try{if(priorInert)throw new IllegalArgumentException("Existing programmer recovery must remain quarantined");if(!(getBlockState().getBlock() instanceof NativeProgrammerBlock)||getBlockState().getValue(NativeProgrammerBlock.PART)!=0)throw new IllegalArgumentException("Programmer inventory requires controller part");var prepared=NativeProgrammerSnapshot.prepare(incoming,registries);try(var scope=NativePlatformComponents.guardLoad(this)){super.loadAdditional(incoming,registries);scope.requireSuccessful();}retained=incoming.copy();NativePlatformComponents.forgetLoadedFields(retained);service.install(prepared);inert=false;rebuild();if(journal!=null){var restoredPage=journal.withPage(incoming.getInt("JournalDisplayPage"));if(restoredPage!=journal){journal=restoredPage;rebuild();}}}
  catch(RuntimeException failure){if(previous!=null){var capsule=new CompoundTag();capsule.put("Previous",previous);capsule.put("Incoming",incoming);original=new CompoundTag();original.put(QUARANTINE,capsule);}inert=true;retained=new CompoundTag();service.reset();rebuild();}
 }
 /** Repeated saved/update data cannot duplicate a previously quarantined physical owner. */
 private static boolean containsSnapshot(CompoundTag owner,CompoundTag incoming){for(int depth=0;depth<128;depth++){if(owner.equals(incoming))return true;if(!owner.contains(QUARANTINE,Tag.TAG_COMPOUND))return false;var capsule=owner.getCompound(QUARANTINE);if(capsule.getCompound("Incoming").equals(incoming))return true;if(!capsule.contains("Previous",Tag.TAG_COMPOUND))return false;owner=capsule.getCompound("Previous");}throw new IllegalArgumentException("Programmer recovery snapshot nesting exceeds safe reread bound");
 }
 @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){if(inert||projectionOnly){NativePlatformComponents.clearForInertSave(this);tag.merge(original.copy());return;}super.saveAdditional(tag,registries);tag.merge(retained.copy());service.writeKnownInto(tag,registries);}
 private void readProjection(CompoundTag tag){if(tag.getBoolean("PhaseOnly")){readPhase(tag);return;}var kinds=tag.getIntArray("Kinds");var companies=tag.getIntArray("Companies");int status=tag.getInt("Status");long sequence=tag.getLong("Sequence");if(sequence<visual.sequence())return;try{if(tag.getInt("ProgrammerProjectionVersion")!=1||kinds.length!=3||companies.length!=3||status<0||status>=ProgrammerStatus.values().length)throw new IllegalArgumentException("Programmer projection bounds");var slots=new ArrayList<SlotVisual>(3);boolean failed=tag.getBoolean("Inert")||level instanceof ServerLevel;for(int slot=0;slot<3;slot++){if(kinds[slot]<0||kinds[slot]>2||kinds[slot]==0&&companies[slot]!=-1||kinds[slot]!=0&&(companies[slot]<0||companies[slot]>6)||failed&&kinds[slot]!=0)throw new IllegalArgumentException("Programmer projection credential");slots.add(new SlotVisual(kinds[slot],companies[slot]));}service.reset();projectionOnly=true;inert=failed;original=tag.copy();
 previewName=tag.contains("VehicleName",Tag.TAG_STRING)?com.vandorlabs.programmer.JournalText.bounded(tag.getString("VehicleName"),40):null;
 int company=tag.getInt("VehicleCompany");
 previewCompany=previewName!=null&&company>=0&&company<=6?company:0;
 int[] shape=tag.getIntArray("VehicleShape");
 vehicleShape=previewName!=null && shape.length==com.vandorlabs.vehicle.VehiclePreviewShape.WORDS?new com.vandorlabs.vehicle.VehiclePreviewShape(shape):null;
 var draft=NativeProgrammerDraft.empty();if(tag.contains("Draft")){if(!(tag.get("Draft") instanceof CompoundTag edit)||!edit.contains("Title",Tag.TAG_STRING)||edit.getString("Title").length()>40||!(edit.get("Pages") instanceof ListTag pages)||pages.size()!=8||pages.getElementType()!=Tag.TAG_STRING)throw new IllegalArgumentException("Programmer draft projection bounds");for(int page=0;page<8;page++)if(pages.getString(page).length()>512)throw new IllegalArgumentException("Programmer projected page bounds");draft=NativeProgrammerDraft.read(edit,kinds[1]==2);if(!draft.available())throw new IllegalArgumentException("Invalid Programmer draft projection");}NativeProgrammerJournalView view=null;if(tag.contains("Journal")){if(!(tag.get("Journal") instanceof CompoundTag text))throw new IllegalArgumentException("Programmer journal projection type");view=NativeProgrammerJournalView.read(text);if(failed||view.journal.source.equals("Input")&&(kinds[1]!=2||!draft.journal())||view.journal.source.equals("Output")&&kinds[2]!=2)throw new IllegalArgumentException("Programmer journal projection owner");var previous=visual.journal();if(previous!=null&&previous.journal.key.equals(view.journal.key))view=previous.withPage(view.page);}visual=new Visual(facing(),ProgrammerStatus.values()[status],failed,slots,sequence,failed?NativeProgrammerDraft.empty():draft,view);}catch(RuntimeException failure){projectionOnly=true;inert=true;original=tag.copy();service.reset();visual=emptyVisual(true,sequence);}}
 /** Compact updates require an established full projection and never adopt physical ownership. */
 private void readPhase(CompoundTag tag){
  if(!projectionOnly||inert||tag.getLong("Sequence")<=visual.sequence())return;
  int status=tag.getInt("Status"),page=tag.getInt("JournalDisplayPage");
  if(tag.getInt("ProgrammerProjectionVersion")!=1||status<0||status>=ProgrammerStatus.values().length||page<0||visual.journal()==null&&page!=0||visual.journal()!=null&&page>=visual.journal().journal.pages.size())return;
  var view=visual.journal();if(view!=null)view=view.withPage(page);
  visual=new Visual(facing(),ProgrammerStatus.values()[status],false,visual.slots(),tag.getLong("Sequence"),visual.draft(),view);
 }
 private CompoundTag phaseTag(){var current=visual;var tag=new CompoundTag();tag.putBoolean("ProgrammerProjection",true);tag.putInt("ProgrammerProjectionVersion",1);tag.putBoolean("PhaseOnly",true);tag.putInt("Status",current.status().ordinal());tag.putLong("Sequence",current.sequence());tag.putInt("JournalDisplayPage",current.journal()==null?0:current.journal().page);return tag;}
 @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){var current=visual;var tag=new CompoundTag();tag.putBoolean("ProgrammerProjection",true);tag.putInt("ProgrammerProjectionVersion",1);tag.putBoolean("Inert",current.inert());tag.putInt("Status",current.status().ordinal());tag.putLong("Sequence",current.sequence());var kinds=new int[3];var companies=new int[3];for(int slot=0;slot<3;slot++){kinds[slot]=current.slots().get(slot).kind();companies[slot]=current.slots().get(slot).company();}tag.putIntArray("Kinds",kinds);tag.putIntArray("Companies",companies);var draft=new CompoundTag();current.draft().write(draft);tag.put("Draft",draft);if(current.journal()!=null)tag.put("Journal",current.journal().write());
 if(vehiclePreviewName()!=null){tag.putString("VehicleName",previewName);tag.putInt("VehicleCompany",previewCompany);if(vehicleShape!=null)tag.putIntArray("VehicleShape",vehicleShape.words());}
 return tag;}
 @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this,(owner,registries)->{var tag=pendingFull||inert?getUpdateTag(registries):phaseTag();pendingFull=false;return tag;});}
 @Override public void saveToItem(ItemStack stack,HolderLookup.Provider registries){stack.remove(DataComponents.BLOCK_ENTITY_DATA);}
 void beginRemoval(){if(serverThread())removing=true;}
 List<ItemStack> takeForDrop(){return service.takeForDrop();}
 CompoundTag recovery(){return removalAccess()&&(inert||projectionOnly)&&!original.isEmpty()?original.copy():null;}
 @Override public int getContainerSize(){return 3;}
 @Override public int getMaxStackSize(){return 1;}
 @Override public boolean isEmpty(){for(int slot=0;slot<3;slot++)if(!getItem(slot).isEmpty())return false;return true;}
 @Override public ItemStack getItem(int slot){return service.item(slot);}
 @Override public ItemStack removeItem(int slot,int count){return service.remove(slot,count);}
 @Override public ItemStack removeItemNoUpdate(int slot){return service.removeWhole(slot);}
 @Override public void setItem(int slot,ItemStack stack){service.set(slot,stack);}
 @Override public boolean canPlaceItem(int slot,ItemStack stack){return current()&&service.valid(slot,stack);}
 @Override public void clearContent(){service.clear();}
 @Override public boolean stillValid(Player player){return usable(player);}
}
