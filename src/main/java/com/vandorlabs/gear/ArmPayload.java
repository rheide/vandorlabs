package com.vandorlabs.gear;

import com.vandorlabs.tiles.TileEntityConstructor;
import com.vandorlabs.vehicle.*;
import java.util.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/** Bounded inert attachment snapshot. World cells are restored at integral translation endpoints. */
public final class ArmPayload {
    public static final int MAX_BLOCKS=32768,MAX_SPAN=80;
    private static final ThreadLocal<Integer> READ_DEPTH=ThreadLocal.withInitial(()->0);
    public final VehicleStructure blocks;
    /** Construction origin relative to the arm; cell positions are normalized. */
    public final BlockPos offset;
    /** Owned immutable opaque header fields; shared only between detached payload revisions. */
    private NBTTagCompound retainedHeader;
    private VehicleWorld view;
    private final com.vandorlabs.gear.core.CoreNativeOrientation.Cache coreEndpointAlignment;
    private com.vandorlabs.vehicle.VehicleArmCouplerPower couplerPower;
    private List<AxisAlignedBB> localCollision;
    private int[] collisionCellEnds;
    public int collisionBoxCount(GearTileEntity arm){return materialized?0:localCollision(arm).size();}
    private List<AxisAlignedBB> localCollision(GearTileEntity arm){if(localCollision==null){List<AxisAlignedBB> result=new ArrayList<>();int[] ends=new int[blocks.cells.size()];VehicleWorld view=view(arm);for(int i=0;i<blocks.cells.size();i++){VehicleStructure.Cell cell=blocks.cells.get(i);cell.state.addCollisionBoxToList(view,cell.pos,new AxisAlignedBB(cell.pos).grow(2),result,null,false);ends[i]=result.size();}collisionCellEnds=ends;localCollision=Collections.unmodifiableList(result);}return localCollision;}
    /** Original immutable cell for an existing collision-box index; no geometry/NBT is rebuilt on a hit. */
    public VehicleStructure.Cell collisionCell(GearTileEntity arm,int boxIndex){return blocks.cells.get(collisionCellIndex(arm,boxIndex));}
    /** Ordered original-cell index for correspondence with the last materialized endpoint. */
    public int collisionCellIndex(GearTileEntity arm,int boxIndex){
        if(materialized)throw new IllegalArgumentException("Native endpoint cells own their own collisions");
        List<AxisAlignedBB> boxes=localCollision(arm);if(boxIndex<0||boxIndex>=boxes.size())throw new IndexOutOfBoundsException("Attachment collision index");
        int low=0,high=collisionCellEnds.length;while(low<high){int middle=(low+high)>>>1;if(collisionCellEnds[middle]<=boxIndex)low=middle+1;else high=middle;}return low;
    }
    private boolean materialized;
    private boolean gridAligned=true;
    private BlockPos placedOffset;
    private VehicleStructure placedBlocks;
    private int[] gridTileBasis;
    private boolean couplerFrames=true;
    private VehicleStructure placed(){return placedBlocks==null?blocks:placedBlocks;}
    // Absolute cells that may still hold copied contents after a failed rollback.
    // These links deliberately do not translate with a dropped recovery item.
    private final Map<Integer,BlockPos> ownershipJournal=new LinkedHashMap<>();
    private int journalDimension;
    public boolean hasOwnershipJournal(){return !ownershipJournal.isEmpty();}
    public int ownershipJournalSize(){return ownershipJournal.size();}
    private void journal(World world,BlockPos origin,Collection<VehicleStructure.Cell> affected){
        journalDimension=world.provider.getDimension();
        for(VehicleStructure.Cell cell:affected){BlockPos at=origin.add(cell.pos);if(!world.isAirBlock(at))ownershipJournal.put(placed().cells.indexOf(cell),at.toImmutable());}
    }
    private boolean matchesCell(World world,BlockPos at,VehicleStructure.Cell cell){
        if(world.getBlockState(at)!=cell.state)return false;TileEntity tile=world.getTileEntity(at);
        if(!cell.hasTileData())return tile==null;
        return tile!=null&&VehicleTileData.translated(tile.writeToNBT(new NBTTagCompound()),BlockPos.ORIGIN.subtract(at).add(cell.pos)).equals(cell.tileData());
    }
    /** Reconcile exact copied cells before a recovery snapshot can move or materialize anywhere. */
    public boolean reconcileOwnership(World world,EntityPlayerMP actor){
        if(!hasOwnershipJournal())return true;
        if(world instanceof VehicleWorld||actor==null||world.provider.getDimension()!=journalDimension)return false;
        for(Map.Entry<Integer,BlockPos> entry:ownershipJournal.entrySet()){
            BlockPos at=entry.getValue();if(!GearAssembly.loaded(world,at)||!matchesCell(world,at,placed().cells.get(entry.getKey())))return false;
            VehicleService.permission(actor,at);
            if(com.vandorlabs.world.ProtectionProbe.refused(new net.minecraftforge.event.world.BlockEvent.BreakEvent(world,at,world.getBlockState(at),actor)))return false;
        }
        Iterator<Map.Entry<Integer,BlockPos>> entries=ownershipJournal.entrySet().iterator();
        while(entries.hasNext()){
            Map.Entry<Integer,BlockPos> entry=entries.next();BlockPos at=entry.getValue();
            try{retireTile(world,at);if(!world.setBlockState(at,Blocks.AIR.getDefaultState(),2)&&!world.isAirBlock(at))return false;entries.remove();}catch(RuntimeException | LinkageError failed){return false;}
        }
        materialized=false;return true;
    }

    private ArmPayload(VehicleStructure blocks,BlockPos offset,boolean materialized,BlockPos placed){this.blocks=blocks;this.offset=offset;this.materialized=materialized;this.placedOffset=placed;coreEndpointAlignment=ArmCorePayload.contains(blocks)?new com.vandorlabs.gear.core.CoreNativeOrientation.Cache():null;}
    ArmPayload without(BlockPos removed){List<VehicleStructure.Cell> remaining=new ArrayList<>(),placedRemaining=new ArrayList<>();for(int i=0;i<blocks.cells.size();i++)if(!blocks.cells.get(i).pos.equals(removed)){remaining.add(blocks.cells.get(i));if(placedBlocks!=null)placedRemaining.add(placedBlocks.cells.get(i));}if(remaining.isEmpty())return null;ArmPayload next=preserveAlignment(new ArmPayload(VehicleStructure.display(remaining),offset,false,placedOffset));if(placedBlocks!=null)next.placedBlocks=VehicleStructure.display(placedRemaining);return next;}
    /** Only machine controls may change; inventory, opaque capabilities and all other cells remain exact. */
    ArmPayload withCoreData(BlockPos owner,NBTTagCompound data,boolean activityOnly){
        if(materialized||hasOwnershipJournal())throw new IllegalArgumentException("Carried machine is unavailable");ArmCorePayload.validate(blocks);VehicleStructure.Cell original=blocks.at(owner);
        if(original==null||!(original.state.getBlock() instanceof com.vandorlabs.blocks.BlockConstructorCore)||!original.state.getValue(com.vandorlabs.blocks.BlockConstructorCore.FORMED))throw new IllegalArgumentException("Carried machine owner changed");
        NBTTagCompound check=data.copy(),before=original.tileData();String[] fields=activityOnly?new String[]{"MachineActivity"}:ArmCoreUse.CONFIG;
        for(String field:fields){if(before.hasKey(field))check.setTag(field,before.getTag(field).copy());else check.removeTag(field);}if(!check.equals(before))throw new IllegalArgumentException("Machine edit changed immutable attachment data");
        if(activityOnly&&(!data.hasKey("MachineActivity",3)||data.getInteger("MachineActivity")<0||data.getInteger("MachineActivity")>2))throw new IllegalArgumentException("Invalid machine activity");
        List<VehicleStructure.Cell> cells=new ArrayList<>(blocks.cells),placed=placedBlocks==null?null:new ArrayList<>(placedBlocks.cells);for(int i=0;i<cells.size();i++)if(cells.get(i)==original){cells.set(i,new VehicleStructure.Cell(owner,original.state,data));if(placed!=null){VehicleStructure.Cell old=placed.get(i);NBTTagCompound mapped=old.tileData();for(String field:fields)if(data.hasKey(field))mapped.setTag(field,data.getTag(field).copy());else mapped.removeTag(field);placed.set(i,new VehicleStructure.Cell(old.pos,old.state,mapped));}break;}
        ArmPayload result=preserveAlignment(new ArmPayload(VehicleStructure.display(cells),offset,false,placedOffset));if(placed!=null)result.placedBlocks=VehicleStructure.display(placed);result.localCollision=localCollision;result.collisionCellEnds=collisionCellEnds;result.couplerPower=couplerPower;return result;
    }
    /** Read-only known-producer sampling, without constructing a nested tile/capability view. */
    public Boolean snapshotCouplerPower(GearTileEntity arm,BlockPos originalCell){
        VehicleStructure.Cell selected=blocks.at(originalCell);if(materialized||selected==null||!(selected.state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler))throw new IllegalArgumentException("Captured Coupler source unavailable");
        if(couplerPower==null)couplerPower=new com.vandorlabs.vehicle.VehicleArmCouplerPower(blocks);return couplerPower.powered(originalCell);
    }
    /** Typed captured Coupler edit; untouched cells, opaque data and endpoint correspondence remain retained. */
    public ArmPayload withCouplerData(BlockPos originalCell,NBTTagCompound data){return withCouplerData(originalCell,data,false);}
    /** Chosen authenticated ownership receipt only; UI edits cannot change this envelope. */
    public ArmPayload withCouplerAssociation(BlockPos originalCell,NBTTagCompound data){return withCouplerAssociations(Collections.singletonMap(originalCell,data));}
    /** Atomic proof-only chosen recipe; materialized ownership and endpoint correspondence do not change. */
    public ArmPayload withCouplerAssociations(Map<BlockPos,NBTTagCompound> patches){return withCouplerAssociations(patches,false);}
    /** Chosen native assembly/attach receipt only. A proven new pair may clear its old release marker. */
    public ArmPayload withRejoinedCouplerAssociations(Map<BlockPos,NBTTagCompound> patches){return withCouplerAssociations(patches,true);}
    private ArmPayload withCouplerAssociations(Map<BlockPos,NBTTagCompound> patches,boolean rejoined){
        if(hasOwnershipJournal()||patches==null||patches.size()>MAX_BLOCKS||patches.size()>blocks.cells.size())throw new IllegalArgumentException("Coupler association ownership is unavailable");
        if(patches.isEmpty())return this;
        Map<BlockPos,NBTTagCompound> chosen=new HashMap<>();
        for(Map.Entry<BlockPos,NBTTagCompound> patch:patches.entrySet()){
            if(patch.getKey()==null||patch.getValue()==null)throw new IllegalArgumentException("Missing Coupler association patch");BlockPos at=patch.getKey().toImmutable();VehicleStructure.Cell before=blocks.at(at);
            if(before==null||!(before.state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler)||chosen.containsKey(at))throw new IllegalArgumentException("Coupler association head changed");
            NBTTagCompound checked=patch.getValue();
            if(rejoined){
                NBTTagCompound old=before.tileData();
                if(old.getBoolean("VehicleArmCouplerReleased")&&!checked.hasKey("VehicleArmCouplerReleased")){
                    com.vandorlabs.coupler.CouplerAssociation proof=com.vandorlabs.coupler.CouplerAssociationData.read(checked);
                    if(proof==null||proof.state!=com.vandorlabs.coupler.CouplerAssociation.EXPECTED_PAIR)throw new IllegalArgumentException("A complete new pair is required to clear release state");
                    checked=checked.copy();checked.setTag("VehicleArmCouplerReleased",old.getTag("VehicleArmCouplerReleased").copy());
                    if("Released".equals(old.getString("CouplerStatus"))&&"Ready".equals(checked.getString("CouplerStatus")))checked.setTag("CouplerStatus",old.getTag("CouplerStatus").copy());
                }
            }
            validateCouplerData(before,checked,true);chosen.put(at,patch.getValue());
        }
        List<VehicleStructure.Cell> next=new ArrayList<>(blocks.cells),placedNext=placedBlocks==null?null:new ArrayList<>(placedBlocks.cells);
        for(int i=0;i<next.size();i++){
            VehicleStructure.Cell before=next.get(i);NBTTagCompound data=chosen.get(before.pos);if(data==null)continue;next.set(i,new VehicleStructure.Cell(before.pos,before.state,data));
            if(placedNext!=null){VehicleStructure.Cell placed=placedNext.get(i);NBTTagCompound mapped=data.copy();com.vandorlabs.coupler.CouplerFrameData.retain(placed.tileData(),mapped);mapped.setInteger("x",placed.pos.getX());mapped.setInteger("y",placed.pos.getY());mapped.setInteger("z",placed.pos.getZ());placedNext.set(i,new VehicleStructure.Cell(placed.pos,placed.state,mapped));}
        }
        ArmPayload result=preserveAlignment(new ArmPayload(VehicleStructure.display(next),offset,materialized,placedOffset));if(placedNext!=null)result.placedBlocks=VehicleStructure.display(placedNext);result.couplerPower=couplerPower;return result;
    }
    private static void validateCouplerData(VehicleStructure.Cell before,NBTTagCompound data,boolean association){
        NBTTagCompound old=before.tileData();if(data==null||old==null||!old.getString("id").equals(data.getString("id")))throw new IllegalArgumentException("Captured Coupler tile identity changed");
        String identity="CouplerControlIdentity";if((data.hasKey(identity+"Most")||data.hasKey(identity+"Least"))&&!data.hasUniqueId(identity))throw new IllegalArgumentException("Malformed captured Coupler identity");
        if((old.hasKey(identity+"Most")||old.hasKey(identity+"Least"))&&(!old.hasUniqueId(identity)||!data.hasUniqueId(identity)||!old.getUniqueId(identity).equals(data.getUniqueId(identity))))throw new IllegalArgumentException("Captured Coupler lifetime changed");
        if(association){com.vandorlabs.coupler.CouplerAssociation proof=com.vandorlabs.coupler.CouplerAssociationData.read(data);if(proof==null||!data.hasKey(identity+"Most",4)||!data.hasKey(identity+"Least",4)||!proof.head.equals(data.getUniqueId(identity)))throw new IllegalArgumentException("Chosen Coupler association proof required");}
        NBTTagCompound oldOpaque=old.copy(),nextOpaque=data.copy();for(String key:association?new String[]{com.vandorlabs.coupler.CouplerAssociationData.KEY,identity+"Most",identity+"Least"}:new String[]{"RedstoneChannels","CouplerArticulation","CouplerInverted","CouplerReceived","CouplerRequested","CouplerManualOverride","CouplerManualRequested","CouplerActorMost","CouplerActorLeast","CouplerStatus",identity+"Most",identity+"Least"}){oldOpaque.removeTag(key);nextOpaque.removeTag(key);}if(!oldOpaque.equals(nextOpaque))throw new IllegalArgumentException("Captured Coupler opaque data changed");
    }
    private ArmPayload withCouplerData(BlockPos originalCell,NBTTagCompound data,boolean association){
        if(materialized||hasOwnershipJournal())throw new IllegalArgumentException("Captured Coupler ownership is unavailable");
        List<VehicleStructure.Cell> next=new ArrayList<>(blocks.cells),placedNext=placedBlocks==null?null:new ArrayList<>(placedBlocks.cells);int found=-1;
        for(int i=0;i<next.size();i++)if(next.get(i).pos.equals(originalCell)){found=i;break;}
        if(found<0||!(next.get(found).state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler))throw new IllegalArgumentException("Captured Coupler changed");
        VehicleStructure.Cell before=next.get(found);validateCouplerData(before,data,association);
        next.set(found,new VehicleStructure.Cell(before.pos,before.state,data));
        if(placedNext!=null){VehicleStructure.Cell placed=placedNext.get(found);NBTTagCompound mapped=data.copy();com.vandorlabs.coupler.CouplerFrameData.retain(placed.tileData(),mapped);mapped.setInteger("x",placed.pos.getX());mapped.setInteger("y",placed.pos.getY());mapped.setInteger("z",placed.pos.getZ());placedNext.set(found,new VehicleStructure.Cell(placed.pos,placed.state,mapped));}
        ArmPayload result=preserveAlignment(new ArmPayload(VehicleStructure.display(next),offset,false,placedOffset));if(placedNext!=null)result.placedBlocks=VehicleStructure.display(placedNext);result.couplerPower=couplerPower;result.localCollision=localCollision;result.collisionCellEnds=collisionCellEnds;return result;
    }
    /** Authenticated native release stages its materialized header and native occurrence together. */
    public ArmPayload releaseMaterializedCoupler(BlockPos originalCell,boolean locked,NBTTagCompound knownFields){
        if(!materialized||hasOwnershipJournal())throw new IllegalArgumentException("Materialized Coupler ownership is unavailable");
        VehicleStructure.Cell prior=blocks.at(originalCell);if(prior==null||!(prior.state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler))throw new IllegalArgumentException("Materialized release head changed");validateCouplerData(prior,knownFields,false);
        List<VehicleStructure.Cell> next=new ArrayList<>(blocks.cells),placedNext=placedBlocks==null?null:new ArrayList<>(placedBlocks.cells);
        for(int i=0;i<next.size();i++)if(next.get(i).pos.equals(originalCell)){
            VehicleStructure.Cell cell=next.get(i);NBTTagCompound data=knownFields.copy();data.setBoolean("VehicleArmCouplerReleased",true);data.setString("CouplerStatus","Released");next.set(i,new VehicleStructure.Cell(cell.pos,cell.state.withProperty(com.vandorlabs.coupler.BlockCoupler.LOCKED,locked),data));
            if(placedNext!=null){VehicleStructure.Cell placed=placedNext.get(i);NBTTagCompound nativeData=data.copy();com.vandorlabs.coupler.CouplerFrameData.retain(placed.tileData(),nativeData);nativeData.setInteger("x",placed.pos.getX());nativeData.setInteger("y",placed.pos.getY());nativeData.setInteger("z",placed.pos.getZ());placedNext.set(i,new VehicleStructure.Cell(placed.pos,placed.state.withProperty(com.vandorlabs.coupler.BlockCoupler.LOCKED,locked),nativeData));}
        }
        ArmPayload result=preserveAlignment(new ArmPayload(VehicleStructure.display(next),offset,true,placedOffset));if(placedNext!=null)result.placedBlocks=VehicleStructure.display(placedNext);result.couplerPower=couplerPower;return result;
    }
    /** Detached release preparation only: preserve the requested/input fields while changing this head's latch. */
    public ArmPayload releaseCoupler(BlockPos originalCell,boolean locked,NBTTagCompound knownFields){return couplerLatch(originalCell,locked,knownFields,true);}
    /** A scoped unpaired control changes its own latch without fabricating release evidence. */
    public ArmPayload withUnpairedCouplerLatch(BlockPos originalCell,boolean locked,NBTTagCompound knownFields){
        com.vandorlabs.coupler.CouplerAssociation proof=com.vandorlabs.coupler.CouplerAssociationData.read(knownFields);if(proof==null||proof.state!=com.vandorlabs.coupler.CouplerAssociation.UNPAIRED)throw new IllegalArgumentException("Unpaired association required");return couplerLatch(originalCell,locked,knownFields,false);
    }
    private ArmPayload couplerLatch(BlockPos originalCell,boolean locked,NBTTagCompound knownFields,boolean released){
        ArmPayload edited=withCouplerData(originalCell,knownFields);
        List<VehicleStructure.Cell> next=new ArrayList<>(edited.blocks.cells),placedNext=edited.placedBlocks==null?null:new ArrayList<>(edited.placedBlocks.cells);
        for(int i=0;i<next.size();i++)if(next.get(i).pos.equals(originalCell)){
            VehicleStructure.Cell cell=next.get(i);NBTTagCompound retained=cell.tileData();if(released)retained.setBoolean("VehicleArmCouplerReleased",true);
            next.set(i,new VehicleStructure.Cell(cell.pos,cell.state.withProperty(com.vandorlabs.coupler.BlockCoupler.LOCKED,locked),retained));
            if(placedNext!=null){VehicleStructure.Cell placed=placedNext.get(i);NBTTagCompound mapped=retained.copy();com.vandorlabs.coupler.CouplerFrameData.retain(placed.tileData(),mapped);mapped.setInteger("x",placed.pos.getX());mapped.setInteger("y",placed.pos.getY());mapped.setInteger("z",placed.pos.getZ());placedNext.set(i,new VehicleStructure.Cell(placed.pos,placed.state.withProperty(com.vandorlabs.coupler.BlockCoupler.LOCKED,locked),mapped));}
        }
        ArmPayload result=edited.preserveAlignment(new ArmPayload(VehicleStructure.display(next),edited.offset,false,edited.placedOffset));if(placedNext!=null)result.placedBlocks=VehicleStructure.display(placedNext);
        if(edited.localCollision!=null&&edited.collisionCellEnds!=null){
            int index=0;while(index<next.size()&&!next.get(index).pos.equals(originalCell))index++;int begin=index==0?0:edited.collisionCellEnds[index-1],end=edited.collisionCellEnds[index];VehicleStructure.Cell changed=next.get(index);
            List<AxisAlignedBB> boxes=new ArrayList<>(edited.localCollision.subList(0,begin));((com.vandorlabs.coupler.BlockCoupler)changed.state.getBlock()).appendCollisionBoxes(changed.state,changed.pos,changed.tileData(),boxes);int delta=boxes.size()-end;boxes.addAll(edited.localCollision.subList(end,edited.localCollision.size()));result.localCollision=Collections.unmodifiableList(boxes);result.collisionCellEnds=edited.collisionCellEnds.clone();for(int i=index;i<result.collisionCellEnds.length;i++)result.collisionCellEnds[i]+=delta;
        }return result;
    }
    /** A standalone saved tank has one resource owner even while its mesh is rotated.
     * Work on a detached tile, then publish its NBT atomically; never tick/register
     * a foreign network in VehicleWorld or leave mutable contents outside the save. */
    <T,R> R transferCapturedTank(GearTileEntity arm,BlockPos contact,EnumFacing side,
            net.minecraftforge.common.capabilities.Capability<T> capability,R unavailable,
            java.util.function.Function<T,R> action){
        if(materialized||hasOwnershipJournal()||capability!=net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY)return unavailable;
        VehicleStructure.Cell cell=blocks.at(contact);
        TileEntity original=cell==null?null:view(arm).tiles.get(contact);
        if(original==null||!original.getClass().getName().equals("mekanism.common.tile.TileEntityFluidTank"))return unavailable;
        NBTTagCompound before=cell.tileData();
        TileEntity detached=TileEntity.create(null,before.copy());
        if(detached==null||detached.getClass()!=original.getClass())return unavailable;
        detached.setWorld(view(arm));detached.setPos(contact);
        T handler=detached.getCapability(capability,side);if(handler==null)return unavailable;
        R result=action.apply(handler);
        NBTTagCompound after=VehicleTileData.retainCapabilities(before,detached.writeToNBT(new NBTTagCompound()));
        if(!before.equals(after)){
            NBTTagCompound ownBefore=before.copy(),ownAfter=after.copy();ownBefore.removeTag("fluidTank");ownAfter.removeTag("fluidTank");
            if(!ownBefore.equals(ownAfter))throw new IllegalStateException("Carried tank altered non-fluid ownership data");
            List<VehicleStructure.Cell> rows=new ArrayList<>(blocks.cells);int index=rows.indexOf(cell);
            rows.set(index,new VehicleStructure.Cell(cell.pos,cell.state,after));
            ArmPayload next=preserveAlignment(new ArmPayload(VehicleStructure.display(rows),offset,false,placedOffset));
            next.localCollision=localCollision;next.collisionCellEnds=collisionCellEnds;
            arm.installCoreSettings(this,next);
        }
        return result;
    }

    /** Forward through the installed carried payload and publish only the tiles changed by the handler. */
    <T,R> R transferVehicleResource(GearTileEntity arm,BlockPos contact,EnumFacing side,
            net.minecraftforge.common.capabilities.Capability<T> capability,R unavailable,
            boolean mutating,java.util.function.Function<T,R> action){
        if(materialized||hasOwnershipJournal()||arm.payload()!=this)return unavailable;
        VehicleWorld current=view(arm);
        TileEntity tile=current.getTileEntity(contact);
        T handler=VehicleResources.endpoint(tile,side,capability);
        if(handler==null)return unavailable;
        if(!mutating)return action.apply(handler);
        Set<BlockPos> changed=new LinkedHashSet<>();
        changed.add(contact);
        java.util.function.Consumer<BlockPos> previous=current.controlUpdates;
        current.controlUpdates=changed::add;
        R result;
        try{result=action.apply(handler);}
        finally{current.controlUpdates=previous;}
        persistVehicleChanges(arm,current,changed,false);
        return result;
    }

    public List<TileEntityConstructor> vehicleObservers(GearTileEntity arm){
        if(materialized||hasOwnershipJournal()||coreEndpointAlignment==null||arm.payload()!=this)return Collections.emptyList();
        try{return navigationObservers(arm);}
        catch(RuntimeException|LinkageError unavailable){arm.quarantinePayload();return Collections.emptyList();}
    }

    /** The hull's resource tick also samples the observers which the Arm now owns. */
    public void sampleVehicleObservers(GearTileEntity arm){
        List<BlockPos> changed=Collections.emptyList();
        for(TileEntityConstructor observer:vehicleObservers(arm)){
            if(!VehicleResources.live(observer)||!observer.sampleCarriedObserver())continue;
            if(changed.isEmpty())changed=new ArrayList<>();
            changed.add(observer.getPos());
        }
        if(!changed.isEmpty())persistVehicleChanges(arm,view(arm),changed,true);
    }

    private void persistVehicleChanges(GearTileEntity arm,VehicleWorld current,Collection<BlockPos> changed,boolean observerStatusOnly){
        ArmPayload next=withVehicleChanges(current,changed,observerStatusOnly);
        if(next==this)return;
        arm.installCapturedCoupler(this,next);
        current.structure=next.blocks;
        arm.markDirty();
    }

    private ArmPayload withVehicleChanges(VehicleWorld current,Collection<BlockPos> changed,boolean observerStatusOnly){
        List<VehicleStructure.Cell> rows=new ArrayList<>(blocks.cells);
        List<VehicleStructure.Cell> positioned=placedBlocks==null?null:new ArrayList<>(placedBlocks.cells);
        boolean modified=false;
        for(BlockPos at:changed){
            VehicleStructure.Cell original=blocks.at(at);TileEntity installed=current.getTileEntity(at);
            if(original==null||installed==null)continue;
            NBTTagCompound before=original.tileData();
            NBTTagCompound after=observerStatusOnly?((TileEntityConstructor)installed).writeCarriedObserverState(before.copy())
                    :VehicleTileData.retainCapabilities(before,installed.writeToNBT(new NBTTagCompound()));
            if(after.equals(before))continue;
            modified=true;int i=rows.indexOf(original);rows.set(i,new VehicleStructure.Cell(at,original.state,after));
            if(positioned!=null){
                VehicleStructure.Cell nativeCell=positioned.get(i);NBTTagCompound mapped=nativeCell.tileData();
                Set<String> keys=new HashSet<>(before.getKeySet());keys.addAll(after.getKeySet());
                for(String key:keys){
                    net.minecraft.nbt.NBTBase value=after.getTag(key);
                    if(Objects.equals(before.getTag(key),value))continue;
                    if(value==null)mapped.removeTag(key);else mapped.setTag(key,value.copy());
                }
                positioned.set(i,new VehicleStructure.Cell(nativeCell.pos,nativeCell.state,mapped));
            }
        }
        if(!modified)return this;
        ArmPayload next=preserveAlignment(new ArmPayload(VehicleStructure.display(rows),offset,false,placedOffset));
        if(positioned!=null)next.placedBlocks=VehicleStructure.display(positioned);
        next.localCollision=localCollision;next.collisionCellEnds=collisionCellEnds;next.view=current;
        next.navigationObservers=navigationObservers;
        return next;
    }

    private static final String[] OBSERVER_STATUS={"CarriedObserverPowered","CarriedObserverScanning","NavigationScreenOn"};

    /** Prove the incoming payload differs only in observer telemetry before touching the live view. */
    ArmPayload observerVisualUpdate(GearTileEntity arm,NBTTagCompound incoming){
        if(materialized||hasOwnershipJournal()||coreEndpointAlignment==null||arm.payload()!=this)return null;
        NBTTagCompound before=write(),checked=incoming.copy();
        Map<BlockPos,NBTTagCompound> updates=new LinkedHashMap<>();
        if(!checkObserverVisuals(before,checked,"Blocks",updates)
                ||placedBlocks!=null&&!checkObserverVisuals(before,checked,"PlacedBlocks",null)
                ||updates.isEmpty()||!before.equals(checked))return null;
        VehicleWorld current=view(arm);
        for(BlockPos at:updates.keySet()){
            TileEntity raw=current.getTileEntity(at);
            if(!(raw instanceof TileEntityConstructor)||!((TileEntityConstructor)raw).observer())return null;
        }
        for(Map.Entry<BlockPos,NBTTagCompound> update:updates.entrySet())
            ((TileEntityConstructor)current.getTileEntity(update.getKey())).readCarriedObserverState(update.getValue());
        ArmPayload next=withVehicleChanges(current,updates.keySet(),true);
        current.structure=next.blocks;
        return next;
    }

    private boolean checkObserverVisuals(NBTTagCompound before,NBTTagCompound checked,String key,Map<BlockPos,NBTTagCompound> updates){
        NBTTagList old=before.getCompoundTag(key).getTagList("Blocks",10), incoming=checked.getCompoundTag(key).getTagList("Blocks",10);
        if(old.tagCount()!=blocks.cells.size()||incoming.tagCount()!=old.tagCount())return false;
        for(int i=0;i<blocks.cells.size();i++){
            VehicleStructure.Cell cell=blocks.cells.get(i);
            if(!(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockConstructorCore)
                    ||!com.vandorlabs.navigation.ObserverScale.observer(((com.vandorlabs.blocks.BlockConstructorCore)cell.state.getBlock()).design))continue;
            NBTTagCompound original=old.getCompoundTagAt(i).getCompoundTag("Tile"), next=incoming.getCompoundTagAt(i).getCompoundTag("Tile");
            boolean changed=false;
            for(String flag:OBSERVER_STATUS)changed|=!Objects.equals(original.getTag(flag),next.getTag(flag));
            if(!changed)continue;
            NBTTagCompound status=new NBTTagCompound();
            for(String flag:OBSERVER_STATUS){
                if(!next.hasKey(flag,1)||next.getByte(flag)<0||next.getByte(flag)>1)return false;
                status.setTag(flag,next.getTag(flag).copy());
                if(original.hasKey(flag))next.setTag(flag,original.getTag(flag).copy());else next.removeTag(flag);
            }
            if(status.getBoolean(OBSERVER_STATUS[1])&&!status.getBoolean(OBSERVER_STATUS[0]))return false;
            if(updates!=null)updates.put(cell.pos,status);
        }
        return true;
    }
    private ArmPayload preserveAlignment(ArmPayload next){next.retainedHeader=retainedHeader;next.gridAligned=gridAligned;next.placedBlocks=placedBlocks;next.gridTileBasis=gridTileBasis==null?null:gridTileBasis.clone();next.couplerFrames=couplerFrames;return next;}
    private java.util.List<com.vandorlabs.tiles.TileEntityConstructor> navigationObservers;
    public java.util.List<com.vandorlabs.tiles.TileEntityConstructor> navigationObservers(GearTileEntity arm){
        VehicleWorld current=view(arm);if(navigationObservers==null){java.util.List<com.vandorlabs.tiles.TileEntityConstructor> found=new java.util.ArrayList<>();for(TileEntity tile:current.tiles.values())if(tile instanceof com.vandorlabs.tiles.TileEntityConstructor&&((com.vandorlabs.tiles.TileEntityConstructor)tile).observer())found.add((com.vandorlabs.tiles.TileEntityConstructor)tile);navigationObservers=java.util.Collections.unmodifiableList(found);}return navigationObservers;
    }
    public VehicleWorld view(GearTileEntity arm){if(view==null||view.parent!=arm.getWorld()){VehicleWorld installed=new VehicleWorld(arm.getWorld(),blocks);for(VehicleStructure.Cell cell:blocks.cells)if(cell.hasTileData()&&!installed.tiles.containsKey(cell.pos))throw new IllegalArgumentException("Attachment tile cannot be installed; snapshot retained");view=installed;view.navigationArm=arm;navigationObservers=null;view.origin=arm.getPos().add(offset);for(TileEntity tile:view.tiles.values()){if(tile instanceof com.vandorlabs.tiles.TileEntityTurntableSurface)((com.vandorlabs.tiles.TileEntityTurntableSurface)tile).carriedArm=arm;if(tile instanceof com.vandorlabs.tiles.TileEntityConstructor)((com.vandorlabs.tiles.TileEntityConstructor)tile).carriedArm=arm;}}view.navigationArm=arm;return view;}
    /** Chosen published bytes for journal proxies; foreign onLoad/network callbacks may not have run yet. */
    NBTTagCompound nativeSnapshotAt(GearTileEntity arm,BlockPos at){
        if(!materialized)return null;BlockPos origin=materializedOrigin(arm);VehicleStructure.Cell cell=placed().at(at.subtract(origin));
        if(cell==null||!cell.hasTileData()||arm.getWorld().getBlockState(at)!=cell.state)return null;
        return VehicleTileData.translated(cell.tileData(),origin);
    }
    BlockPos materializedOrigin(GearTileEntity arm){return arm.getPos().add(placedOffset);}
    Set<BlockPos> placedSurfaceCells(GearTileEntity arm){Set<BlockPos> result=new HashSet<>();BlockPos origin=materializedOrigin(arm);for(VehicleStructure.Cell cell:placed().cells)if(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockTurntableSurface)result.add(origin.add(cell.pos));return result;}
    public Set<BlockPos> surfaceEndpointCells(GearTileEntity arm){
        if(materialized)return placedSurfaceCells(arm);
        return surfaceCellsAt(arm,arm.progress());
    }
    Set<BlockPos> surfaceHandoffCells(GearTileEntity arm){
        Set<BlockPos> result=surfaceCellsAt(arm,0);result.addAll(surfaceCellsAt(arm,1));return result;
    }
    private Set<BlockPos> surfaceCellsAt(GearTileEntity arm,double progress){
        Endpoint endpoint=endpoint(arm,progress);Set<BlockPos> result=new HashSet<>();if(endpoint==null)return result;
        for(VehicleStructure.Cell cell:blocks.cells)if(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockTurntableSurface)result.add(endpoint.placed(arm.getPos().add(offset).add(cell.pos)));return result;
    }
    /** Last authenticated native tile orientation, relative to the immutable original payload. */
    public int[] placedTileBasis(){if(placedBlocks!=null&&gridTileBasis==null)throw new IllegalArgumentException("Saved native tile orientation is unavailable");return gridTileBasis==null?new int[]{1,0,0,0,1,0,0,0,1}:gridTileBasis.clone();}
    /** Geometry only: intermediate grid alignment does not bypass ownership/state validation. */
    public ArmGridMapping gridMapping(GearTileEntity arm,double progress){return ArmGridMapping.resolve(this,arm,progress);}
    /** Detached representable grid publication candidate; never restores or retires world cells. */
    public ArmGridPlacement gridPlacement(GearTileEntity arm,double progress){
        if(hasOwnershipJournal())throw new IllegalArgumentException("Reconcile attachment ownership before grid publication");
        ArmGridMapping mapping=gridMapping(arm,progress);
        if(mapping==null)return null;
        List<VehicleStructure.Cell> mapped=new ArrayList<>(blocks.cells.size());
        int minX=Integer.MAX_VALUE,minY=minX,minZ=minX;
        for(VehicleStructure.Cell cell:blocks.cells){
            IBlockState state=mapping.state(cell);if(state==null)return null;
            BlockPos at=mapping.cell(cell.pos);NBTTagCompound data=mapping.rotates()?ArmGridTiles.data(cell,mapping.basis()):cell.tileData();
            if(data!=null)data=VehicleTileData.translated(data,at.subtract(cell.pos));
            mapped.add(new VehicleStructure.Cell(at,state,data));minX=Math.min(minX,at.getX());minY=Math.min(minY,at.getY());minZ=Math.min(minZ,at.getZ());
        }
        BlockPos origin=mapping.rotates()?new BlockPos(minX,minY,minZ):mapping.cell(BlockPos.ORIGIN),relative=origin.subtract(arm.getPos());
        if(Math.abs((long)relative.getX())>80||Math.abs((long)relative.getY())>80||Math.abs((long)relative.getZ())>80)return null;
        ArmPayload detached=new ArmPayload(blocks,offset,true,relative);detached.retainedHeader=retainedHeader;detached.gridAligned=gridAligned;
        if(mapping.rotates()){
            List<VehicleStructure.Cell> normalized=new ArrayList<>(mapped.size());
            for(VehicleStructure.Cell cell:mapped){NBTTagCompound data=cell.tileData();normalized.add(new VehicleStructure.Cell(cell.pos.subtract(origin),cell.state,data==null?null:VehicleTileData.translated(data,BlockPos.ORIGIN.subtract(origin))));}
            detached.placedBlocks=VehicleStructure.display(normalized);detached.gridTileBasis=mapping.basis();ArmGridTiles.validate(blocks,detached.placedBlocks,detached.gridTileBasis);
        }
        return new ArmGridPlacement(mapped,detached.write());
    }
    /** Ordered saved endpoint correspondence; read-only even while its native cells are captured. */
    public BlockPos placedCellPosition(GearTileEntity arm,int originalIndex){return placedCellPosition(arm.getPos(),originalIndex);}
    /** Source-local detached mapping; no synthetic gear or world is needed. */
    public BlockPos placedCellPosition(BlockPos root,int originalIndex){return root.add(placedOffset).add(placed().cells.get(originalIndex).pos);}
    public IBlockState placedCellState(int originalIndex){return placed().cells.get(originalIndex).state;}
    public boolean materialized(){return materialized;}
    /** A mismatched foot plane remains ordinary typed cargo until it is placed in the arm mounting plane. */
    EnumFacing singleLandingMount(){if(blocks.cells.size()!=1||!ArmLooseGearData.admitted(blocks.cells.get(0)))return null;return EnumFacing.valueOf(blocks.cells.get(0).tileString("ArmMountDirection"));}
    public boolean isSurfaceLayer(){for(VehicleStructure.Cell cell:blocks.cells)if(!(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockTurntableSurface))return false;return !blocks.cells.isEmpty();}
    static void validateSyncBudget(byte[] encoded)throws java.io.IOException{
        try(java.io.DataInputStream input=new java.io.DataInputStream(new java.io.ByteArrayInputStream(encoded))){CompressedStreamTools.read(input,new NBTSizeTracker(2L*1024*1024-65536));}
        catch(RuntimeException tooLarge){throw new java.io.IOException("Attachment exceeds tile-update capacity",tooLarge);}
    }
    /** Complete chosen root must fit the existing tile update budget before publication. */
    static void validateRootSyncBudget(NBTTagCompound root){
        try{
            final java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
            java.io.OutputStream bounded=new java.io.OutputStream(){int size;public void write(int value)throws java.io.IOException{if(++size>VehicleStructure.MAX_NBT_BYTES)throw new java.io.IOException("Arm root exceeds snapshot budget");bytes.write(value);}public void write(byte[] data,int offset,int length)throws java.io.IOException{if(length>VehicleStructure.MAX_NBT_BYTES-size)throw new java.io.IOException("Arm root exceeds snapshot budget");size+=length;bytes.write(data,offset,length);}};
            CompressedStreamTools.write(root,new java.io.DataOutputStream(bounded));validateSyncBudget(bytes.toByteArray());
        }catch(java.io.IOException failure){throw new IllegalArgumentException("Arm root exceeds tile-update capacity",failure);}
    }
    /** Integer endpoint mapping; discovery is bounded by the original tip/platform plane. */
    static final class Endpoint {
        private final GearTileEntity arm;
        private final ArmPayload mapping;
        private final double progress;
        private final Vec3d zero;
        private final Vec3d[] axes;
        private final ArmEndpointTiles states;
        private final boolean turns;
        private Endpoint(GearTileEntity arm,ArmPayload mapping,double progress,Vec3d zero,Vec3d[] axes){
            this.arm=arm;this.mapping=mapping;this.progress=progress;this.zero=zero;this.axes=axes;
            states=new ArmEndpointTiles(axes);
            turns=axes[0].squareDistanceTo(new Vec3d(1,0,0))+axes[1].squareDistanceTo(new Vec3d(0,1,0))+axes[2].squareDistanceTo(new Vec3d(0,0,1))>1e-12;
        }
        BlockPos placed(BlockPos construction){
            BlockPos relative=construction.subtract(arm.getPos()).subtract(mapping.offset);
            Vec3d center=mapping.transform(arm,progress,relative.getX()+.5,relative.getY()+.5,relative.getZ()+.5);
            return arm.getPos().add(new BlockPos(center));
        }
        BlockPos construction(BlockPos placed){
            Vec3d center=new Vec3d(placed.subtract(arm.getPos())).addVector(.5,.5,.5).subtract(zero);
            return arm.getPos().add(mapping.offset).add(new BlockPos(center.dotProduct(axes[0]),center.dotProduct(axes[1]),center.dotProduct(axes[2])));
        }
        EnumFacing mappedFacing(EnumFacing facing){return ArmLooseGearData.mapFacing(facing,states.basis());}
        IBlockState placedState(VehicleStructure.Cell cell){return ArmLooseGearData.state(cell,states.basis());}
        IBlockState constructionState(VehicleStructure.Cell cell){return states.constructionState(cell);}
        NBTTagCompound constructionData(VehicleStructure.Cell cell){return states.constructionData(cell);}
        ArmPayload capture(EntityPlayerMP actor){
            World world=arm.getWorld();boolean joined=arm.joinEnabled()&&arm.columns().size()>1;
            VehicleWorld sourceView=world instanceof VehicleWorld?(VehicleWorld)world:null;VehicleStructure source=sourceView==null?null:sourceView.structure;
            if(sourceView!=null&&(!ArmParkingSource.serverThread(world)||sourceView.tiles.get(arm.getPos())!=arm))throw new IllegalArgumentException("Prepared server attachment source required");
            ArmPayload previous=arm.payload();int revision=arm.motionRevision();double phase=arm.progress();List<TileEntity> sourceTiles=sourceView==null?null:new ArrayList<>();
            ArmCorePayload.Discovery cores=new ArmCorePayload.Discovery(world);Set<BlockPos> positions;
            if(joined){
                if(arm.carryLoad())throw new IllegalArgumentException("Carry load requires vertical movement");
                positions=expandSurfaceLayers(arm,JoinedArms.platform(arm,this::placed));if(sourceView==null)for(BlockPos member:arm.members())VehicleService.permission(actor,member);
            }
            else{
                BlockPos tip=placed(arm.localCell(0,-arm.assembly().columnHeight(),0));
                if(!GearAssembly.loaded(world,tip))throw new IllegalArgumentException("Load the attachment first");
                ArmCorePayload.Group core=world.isAirBlock(tip)?null:cores.at(tip);positions=core!=null?core.cells:world.isAirBlock(tip)?Collections.emptySet():surfaceLayer(arm,tip);
            }
            if(positions.isEmpty())return null;
            if(joined){
                // A contacted Core owns its complete, validated reservation just as it
                // does on one Rotating Arm. A rotating platform has no vertical load
                // selector; retaining only its contact row would split that owner.
                Set<BlockPos> expandedCoreOwners=new HashSet<>();
                for(BlockPos at:new ArrayList<>(positions)){
                    ArmCorePayload.Group core=cores.at(at);if(core==null||!expandedCoreOwners.add(core.owner))continue;
                    for(BlockPos member:core.cells){if(physicalMember(arm,member))throw new IllegalArgumentException("Core footprint overlaps the arm");positions.add(member);if(positions.size()>MAX_BLOCKS)throw new IllegalArgumentException("Connected Core footprint exceeds the arm attachment limit");}
                }
            }
            requireJoinedSurfaceSupports(arm,positions);
            Set<BlockPos> connected=new HashSet<>();ArrayDeque<BlockPos> pending=new ArrayDeque<>();pending.add(positions.iterator().next());
            while(!pending.isEmpty()){
                BlockPos at=pending.removeFirst();if(!connected.add(at))continue;
                for(EnumFacing side:EnumFacing.values()){BlockPos next=at.offset(side);if(positions.contains(next)&&!connected.contains(next)&&VehicleScan.touches(world,at,world.getBlockState(at),side))pending.add(next);}
            }
            if(connected.size()!=positions.size())throw new IllegalArgumentException("Every corner needs a connected platform surface");
            List<VehicleStructure.Cell> original=new ArrayList<>(),nativeCells=new ArrayList<>();
            BlockPos origin=null,installed=null;
            for(BlockPos at:positions){
                if(physicalMember(arm,at))throw new IllegalArgumentException("The attachment overlaps an arm section");
                IBlockState state=world.getBlockState(at);
                if(state.getMaterial().isLiquid()||state.getBlockHardness(world,at)<0)throw new IllegalArgumentException("Unsupported arm attachment: "+state.getBlock().getLocalizedName());
                if(sourceView==null){if(actor==null)throw new IllegalArgumentException("Use the Configurizer before moving the attachment");VehicleService.permission(actor,at);
                    if(com.vandorlabs.world.ProtectionProbe.refused(new net.minecraftforge.event.world.BlockEvent.BreakEvent(world,at,state,actor)))throw new IllegalArgumentException("A protection rule prevented moving the attachment");}
                TileEntity tile=sourceView==null?world.getTileEntity(at):sourceView.tiles.get(at);
                if(tile instanceof net.minecraft.tileentity.TileEntityPiston||state.getBlock().hasTileEntity(state)&&tile==null||tile!=null&&(tile.isInvalid()||tile.getWorld()!=world||!tile.getPos().equals(at)))throw new IllegalArgumentException("Attachment block data is unavailable or moving");
                NBTTagCompound data;
                if(sourceView!=null){VehicleStructure.Cell authoritative=source.at(at);if(authoritative==null||authoritative.state!=state||authoritative.hasTileData()!=(tile!=null))throw new IllegalArgumentException("Attachment source state or identity changed");data=authoritative.tileData();sourceTiles.add(tile);}
                else data=tile==null?null:tile.writeToNBT(new NBTTagCompound());
                VehicleStructure.Cell nativeCell=new VehicleStructure.Cell(at,state,data);
                if(turns&&tile!=null&&!ArmLooseGearData.foot(state)&&!ArmCorePayload.typed(nativeCell)&&(!(state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler)||!(tile instanceof com.vandorlabs.coupler.TileCoupler)))throw new IllegalArgumentException("This block cannot rotate back from the attachment endpoint");
                IBlockState rest=turns?states.constructionState(nativeCell):state;
                if(rest==null)throw new IllegalArgumentException("This block cannot rotate back from the attachment endpoint");
                BlockPos construction=construction(at);
                NBTTagCompound restored=states.constructionData(nativeCell);original.add(new VehicleStructure.Cell(construction,rest,restored==null?null:VehicleTileData.translated(restored,construction.subtract(at))));nativeCells.add(nativeCell);
                origin=minimum(origin,construction);installed=minimum(installed,at);
            }
            List<VehicleStructure.Cell> normalized=new ArrayList<>(),placed=new ArrayList<>();
            for(int i=0;i<original.size();i++){
                VehicleStructure.Cell cell=original.get(i),nativeCell=nativeCells.get(i);
                normalized.add(new VehicleStructure.Cell(cell.pos.subtract(origin),cell.state,cell.hasTileData()?VehicleTileData.translated(cell.tileData(),BlockPos.ORIGIN.subtract(origin)):null));
                placed.add(new VehicleStructure.Cell(nativeCell.pos.subtract(installed),nativeCell.state,nativeCell.hasTileData()?VehicleTileData.translated(nativeCell.tileData(),BlockPos.ORIGIN.subtract(installed)):null));
            }
            VehicleStructure structure=VehicleStructure.display(normalized);ArmCorePayload.validate(structure);
            try{validateSyncBudget(structure.encode());}catch(java.io.IOException tooLarge){throw new IllegalArgumentException("Attachment too large; reduce platform size",tooLarge);}
            ArmPayload result=new ArmPayload(structure,origin.subtract(arm.getPos()),true,installed.subtract(arm.getPos()));
            result.gridAligned=mapping.gridAligned;result.retainedHeader=previous==null?null:previous.retainedHeader;
            if(turns){result.placedBlocks=VehicleStructure.display(placed);result.gridTileBasis=states.basis();ArmGridTiles.validate(result.blocks,result.placedBlocks,result.gridTileBasis);}
            if(arm.payload()!=previous||arm.motionRevision()!=revision||arm.progress()!=phase)throw new IllegalArgumentException("Attachment owner changed before capture");
            if(sourceView!=null){if(sourceView.structure!=source||sourceView.tiles.get(arm.getPos())!=arm)throw new IllegalArgumentException("Attachment source changed before capture");for(int i=0;i<nativeCells.size();i++)if(sourceView.tiles.get(nativeCells.get(i).pos)!=sourceTiles.get(i))throw new IllegalArgumentException("Attachment cached tile changed before capture");}
            else if(!result.matchesPlaced(arm))throw new IllegalArgumentException("Attachment endpoint changed before capture");
            return result;
        }
        private static BlockPos minimum(BlockPos a,BlockPos b){return a==null?b:new BlockPos(Math.min(a.getX(),b.getX()),Math.min(a.getY(),b.getY()),Math.min(a.getZ(),b.getZ()));}
    }
    static Endpoint endpoint(GearTileEntity arm,double progress){
        if(progress!=0&&progress!=1&&(progress!=arm.progress()||arm.payload()==null||!arm.payload().materialized()))return null;
        BlockPos tip=arm.localCell(0,-arm.assembly().columnHeight(),0).subtract(arm.getPos());
        ArmPayload mapping=new ArmPayload(VehicleStructure.display(Collections.singletonList(new VehicleStructure.Cell(BlockPos.ORIGIN,Blocks.STONE.getDefaultState(),null))),tip,false,tip);
        if(arm.payload()!=null)mapping.gridAligned=arm.payload().gridAligned;
        Vec3d zero=mapping.transform(arm,progress,0,0,0);
        if(Math.abs(zero.x-Math.rint(zero.x))+Math.abs(zero.y-Math.rint(zero.y))+Math.abs(zero.z-Math.rint(zero.z))>1e-8)return null;
        Vec3d[] axes={mapping.transform(arm,progress,1,0,0).subtract(zero),mapping.transform(arm,progress,0,1,0).subtract(zero),mapping.transform(arm,progress,0,0,1).subtract(zero)};
        for(Vec3d axis:axes)if(Math.abs(Math.abs(axis.x)+Math.abs(axis.y)+Math.abs(axis.z)-1)>1e-8||Math.abs(axis.lengthSquared()-1)>1e-8)return null;
        return new Endpoint(arm,mapping,progress,zero,axes);
    }
    public static ArmPayload discover(GearTileEntity arm,EntityPlayerMP actor){
        return discover(arm,actor,BlockPos.ORIGIN);
    }
    static ArmPayload discover(GearTileEntity arm,EntityPlayerMP actor,BlockPos shift){
        World world=arm.getWorld();VehicleWorld sourceView=world instanceof VehicleWorld?(VehicleWorld)world:null;VehicleStructure source=sourceView==null?null:sourceView.structure;if(sourceView!=null&&(!ArmParkingSource.serverThread(world)||sourceView.tiles.get(arm.getPos())!=arm))throw new IllegalArgumentException("Prepared server attachment source required");BlockPos start=arm.localCell(0,-arm.assembly().columnHeight(),0).add(shift);
        if(!GearAssembly.loaded(world,start))throw new IllegalArgumentException("Load the complete arm attachment first");
        Set<BlockPos> platform=arm.joinEnabled()&&arm.columns().size()>1?JoinedArms.platform(arm,shift):null;
        if(platform!=null)platform=expandSurfaceLayers(arm,platform);
        if(platform==null&&world.getBlockState(start).getBlock() instanceof com.vandorlabs.blocks.BlockTurntableSurface)
            platform=surfaceLayer(arm,start);
        if(platform!=null&&platform.isEmpty())return null;
        if(platform!=null)requireJoinedSurfaceSupports(arm,platform);
        JoinedArms.Volume volume=platform==null?null:new JoinedArms.Volume(arm,platform,shift);
        // An unjoined arm selects its tip block. Face contact with a wall or
        // floor does not opt the surrounding structure into the moving payload.
        boolean tipOnly=platform==null&&!arm.isLandingAssembly()&&!arm.isExtendedTrackStroke()
                &&arm.getBlockType() instanceof GearBlock&&GearAssembly.isExtender(world.getBlockState(arm.getPos()));
        if(platform!=null){if(sourceView==null)for(BlockPos member:arm.members())VehicleService.permission(actor,member);if(arm.carryLoad()&&!arm.canCarryLoad())throw new IllegalArgumentException("Carry load requires vertical movement");}
        if(world.isAirBlock(start)||com.vandorlabs.blocks.BlockLargeProgrammableDoor.isOpenPassage(world,start,world.getBlockState(start)))return null;
        // Ducts and pipes on the tip are resource connections, never cargo.
        if(conduit(world,sourceView,start))return null;
        ArmCorePayload.Discovery cores=new ArmCorePayload.Discovery(world);ArmCorePayload.Group exactCore=platform==null?cores.at(start):null;Set<ArmCorePayload.Group> queuedCores=new HashSet<>();
        ArrayDeque<BlockPos> pending=new ArrayDeque<>();Set<BlockPos> visited=new LinkedHashSet<>();if(exactCore==null)pending.add(start);else{pending.addAll(exactCore.cells);queuedCores.add(exactCore);}
        int minX=start.getX(),minY=start.getY(),minZ=start.getZ(),maxX=minX,maxY=minY,maxZ=minZ;
        List<VehicleStructure.Cell> captured=new ArrayList<>();
        while(!pending.isEmpty()){
            BlockPos at=pending.removeFirst();if(!visited.add(at))continue;
            if(!GearAssembly.loaded(world,at))throw new IllegalArgumentException("Load the complete arm attachment first");
            IBlockState state=world.getBlockState(at);if(state.getBlock().isAir(state,world,at)||physicalMember(arm,at)){if(exactCore!=null)throw new IllegalArgumentException("Core footprint overlaps the arm or changed");continue;}
            ArmCorePayload.Group core=cores.at(at);if(core!=null&&queuedCores.add(core)){for(BlockPos member:core.cells){if(physicalMember(arm,member))throw new IllegalArgumentException("Core footprint overlaps the arm");if(volume!=null&&!volume.contains(member))throw new IllegalArgumentException("Select the complete Core footprint and height on the platform");}pending.addAll(core.cells);}
            BlockPos canonical=ArmOrientation.inverse(arm.mountDirection(),at.subtract(arm.getPos()).subtract(shift));
            if(platform==null&&core==null&&canonical.getY()>-arm.assembly().columnHeight())throw new IllegalArgumentException("Separate the attachment from the arm's mounting structure");
            if(state.getMaterial().isLiquid()||state.getBlockHardness(world,at)<0)throw new IllegalArgumentException("Unsupported arm attachment: "+state.getBlock().getLocalizedName());
            if(!(world instanceof VehicleWorld)){
                if(actor==null)throw new IllegalArgumentException("Use the Configurizer before moving the attachment");
                VehicleService.permission(actor,at);
                if(com.vandorlabs.world.ProtectionProbe.refused(new net.minecraftforge.event.world.BlockEvent.BreakEvent(world,at,state,actor)))throw new IllegalArgumentException("A protection rule prevented moving the attachment");
            }
            TileEntity tile=sourceView==null?world.getTileEntity(at):sourceView.tiles.get(at);
            if(tile!=null&&(tile.isInvalid()||tile.getWorld()!=world||!tile.getPos().equals(at)))throw new IllegalArgumentException("Attachment tile identity changed");
            if(tile instanceof net.minecraft.tileentity.TileEntityPiston)throw new IllegalArgumentException("Wait for the piston to stop before moving it");
            if(state.getBlock().hasTileEntity(state)&&tile==null)throw new IllegalArgumentException("Attachment block data is still loading");
            minX=Math.min(minX,at.getX());minY=Math.min(minY,at.getY());minZ=Math.min(minZ,at.getZ());maxX=Math.max(maxX,at.getX());maxY=Math.max(maxY,at.getY());maxZ=Math.max(maxZ,at.getZ());
            int limit=platform==null?exactCore==null?64:com.vandorlabs.machines.CoreLayout.MAX_CELLS:MAX_BLOCKS,span=platform==null?16:MAX_SPAN;
            if(captured.size()>=limit||maxX-minX>=span||maxY-minY>=span||maxZ-minZ>=span)throw new IllegalArgumentException("Arm attachment exceeds "+limit+" blocks or a "+span+"-block span");
            if(sourceView!=null){VehicleStructure.Cell current=source.at(at);if(sourceView.structure!=source||current==null||current.state!=state||current.hasTileData()!=(tile!=null))throw new IllegalArgumentException("Attachment source changed");captured.add(new VehicleStructure.Cell(at,state,current.tileData()));}
            else captured.add(new VehicleStructure.Cell(at,state,tile==null?null:tile.writeToNBT(new NBTTagCompound())));
            if(tipOnly||exactCore!=null)continue;
            // A landing foot terminates its own outward branch, allowing nested gear above it.
            boolean foot=GearAssembly.isFoot(state);
            for(EnumFacing side:EnumFacing.values()){
                if(foot&&side==arm.mountDirection())continue;
                BlockPos next=at.offset(side);if(physicalMember(arm,next))continue;
                if(GearAssembly.loaded(world,next)&&com.vandorlabs.blocks.BlockLargeProgrammableDoor.isOpenPassage(world,next,world.getBlockState(next)))continue;
                if(GearAssembly.loaded(world,next)&&conduit(world,sourceView,next))continue;
                if(platform!=null&&!volume.contains(next)){if(arm.carryLoad()&&!platform.contains(at)&&GearAssembly.loaded(world,next)&&!world.isAirBlock(next)&&VehicleScan.touches(world,at,state,side))throw new IllegalArgumentException("Load extends beyond the selected platform or height");continue;}
                if(VehicleScan.touches(world,at,state,side))pending.add(next);
            }
        }
        if(platform!=null){Set<BlockPos> capturedPositions=new HashSet<>();for(VehicleStructure.Cell cell:captured)capturedPositions.add(cell.pos);if(!capturedPositions.containsAll(platform))throw new IllegalArgumentException("Every corner needs a connected platform surface");}
        if(captured.isEmpty())return null;
        BlockPos origin=new BlockPos(minX,minY,minZ);List<VehicleStructure.Cell> normalized=new ArrayList<>();
        for(VehicleStructure.Cell cell:captured)normalized.add(new VehicleStructure.Cell(cell.pos.subtract(origin),cell.state,cell.hasTileData()?VehicleTileData.translated(cell.tileData(),BlockPos.ORIGIN.subtract(origin)):null));
        VehicleStructure snapshot=VehicleStructure.display(normalized);ArmCorePayload.validate(snapshot);try{validateSyncBudget(snapshot.encode());}catch(java.io.IOException tooLarge){throw new IllegalArgumentException("Attachment too large; reduce platform or load height",tooLarge);}
        return new ArmPayload(snapshot,origin.subtract(arm.getPos()).subtract(shift),true,origin.subtract(arm.getPos()));
    }
    private static void requireJoinedSurfaceSupports(GearTileEntity arm,Set<BlockPos> platform){
        World world=arm.getWorld();if(world instanceof VehicleWorld)return;
        Set<GearTileEntity> checked=Collections.newSetFromMap(new IdentityHashMap<>());
        for(BlockPos cell:platform){
            if(!(world.getBlockState(cell).getBlock() instanceof com.vandorlabs.blocks.BlockTurntableSurface))continue;
            for(EnumFacing side:EnumFacing.values()){
                BlockPos adjacent=cell.offset(side);if(!GearAssembly.loaded(world,adjacent))continue;
                TileEntity tile=world.getTileEntity(adjacent);if(!(tile instanceof GearTileEntity))continue;
                GearTileEntity support=((GearTileEntity)tile).loadedController();
                if(support==null||support==arm||!checked.add(support)||support.assembly()==null)continue;
                for(BlockPos column:support.columns()){
                    BlockPos tip=support.getPos().add(column).offset(support.mountDirection(),support.assembly().columnHeight());
                    if(platform.contains(tip))throw new IllegalArgumentException("Enable Join Arms with matching settings on every arm supporting this Surface pad");
                }
            }
        }
    }
    /** Read-only appearance discovery reuses the same bounded attachment-plane rule. */
    /** Thermal Dynamics ducts and Mekanism transmitters connect to a moving arm but are never carried. */
    static boolean conduit(World world,VehicleWorld view,BlockPos at){
        return TransferNetworkCompat.component(view==null?world.getTileEntity(at):view.tiles.get(at));
    }
    static Set<BlockPos> attachedSurfaceCells(GearTileEntity arm){
        if(arm.getWorld()==null||!arm.isController())return Collections.emptySet();
        ArmPayload payload=arm.payload();Set<BlockPos> seeds=new LinkedHashSet<>();
        if(payload!=null){if(!payload.materialized())return seeds;for(BlockPos at:payload.placedCells(arm))if(GearAssembly.loaded(arm.getWorld(),at))seeds.add(at);}
        else {if(arm.progress()!=1)return seeds;if(arm.joinEnabled()&&arm.columns().size()>1){try{seeds.addAll(JoinedArms.platform(arm));}catch(IllegalArgumentException unavailable){return Collections.emptySet();}}else for(BlockPos column:arm.columns()){BlockPos tip=arm.getPos().add(column).offset(arm.mountDirection(),arm.assembly().columnHeight());if(!GearAssembly.loaded(arm.getWorld(),tip))continue;if(arm.getWorld().getBlockState(tip).getBlock() instanceof com.vandorlabs.blocks.BlockTurntableSurface)seeds.add(tip);}}
        Set<BlockPos> result;try{result=expandSurfaceLayers(arm,seeds);}catch(IllegalArgumentException incomplete){result=seeds;}result.removeIf(at->!GearAssembly.loaded(arm.getWorld(),at)||!(arm.getWorld().getBlockState(at).getBlock() instanceof com.vandorlabs.blocks.BlockTurntableSurface));return result;
    }
    private static Set<BlockPos> expandSurfaceLayers(GearTileEntity arm,Set<BlockPos> seeds){
        Set<BlockPos> result=new LinkedHashSet<>(seeds);
        Set<BlockPos> expanded=new HashSet<>();
        for(BlockPos seed:seeds)if(!expanded.contains(seed)&&arm.getWorld().getBlockState(seed).getBlock() instanceof com.vandorlabs.blocks.BlockTurntableSurface){
            Set<BlockPos> layer=surfaceLayer(arm,seed);expanded.addAll(layer);result.addAll(layer);
            if(result.size()>MAX_BLOCKS)throw new IllegalArgumentException("Connected surface layer exceeds the arm attachment limit");
        }
        return result;
    }
    /** Only the tip's surface layer joins implicitly; surrounding floors and stacked layers stay native. */
    private static Set<BlockPos> surfaceLayer(GearTileEntity arm,BlockPos tip){
        World world=arm.getWorld();
        if(!(world.getBlockState(tip).getBlock() instanceof com.vandorlabs.blocks.BlockTurntableSurface))return Collections.singleton(tip);
        Set<BlockPos> layer=new LinkedHashSet<>();ArrayDeque<BlockPos> pending=new ArrayDeque<>();pending.add(tip);
        EnumFacing facing=world.getBlockState(tip).getValue(com.vandorlabs.blocks.BlockTurntableSurface.FACING);
        while(!pending.isEmpty()){
            BlockPos at=pending.removeFirst();if(layer.contains(at))continue;
            if(!GearAssembly.loaded(world,at))throw new IllegalArgumentException("Load the complete surface layer first");
            if(!(world.getBlockState(at).getBlock() instanceof com.vandorlabs.blocks.BlockTurntableSurface))continue;
            if(world.getBlockState(at).getValue(com.vandorlabs.blocks.BlockTurntableSurface.FACING)!=facing)continue;
            if(layer.size()>=MAX_BLOCKS||Math.abs(at.getX()-tip.getX())>=MAX_SPAN||Math.abs(at.getY()-tip.getY())>=MAX_SPAN||Math.abs(at.getZ()-tip.getZ())>=MAX_SPAN)
                throw new IllegalArgumentException("Connected surface layer exceeds the arm attachment limit");
            layer.add(at);
            for(EnumFacing side:EnumFacing.values()){
                BlockPos next=at.offset(side);
                if(side.getAxis()!=facing.getAxis()&&!layer.contains(next))pending.add(next);
            }
        }
        return layer;
    }
    private static boolean physicalMember(GearTileEntity arm,BlockPos at){return arm.members().contains(at)&&(arm.storedSections==null||arm.storedSections.at(at.subtract(arm.getPos()))==null);}
    /** Captured vehicle cells have already passed assembly authorization. */
    public Set<BlockPos> placedCells(GearTileEntity arm){Set<BlockPos> result=new HashSet<>();for(VehicleStructure.Cell cell:placed().cells)result.add(arm.getPos().add(placedOffset).add(cell.pos));return result;}
    public ArmPayload capturedCopy(){if(hasOwnershipJournal())throw new IllegalArgumentException("Reconcile original attachment cells before moving this snapshot");return preserveAlignment(new ArmPayload(blocks,offset,false,placedOffset));}
    interface FailureInjector {void check(String stage,BlockPos at);}
    static FailureInjector failureInjector;
    private static void failure(String stage,BlockPos at){if(failureInjector!=null&&System.getProperty("vandorlabs.reprolab")!=null)failureInjector.check(stage,at);}
    /** Adopt edits to the already materialized cells without expanding their authorized footprint. */
    /** Chosen-only refresh from the authoritative detached snapshot; never serializes a live tile. */
    public ArmPayload snapshotPlaced(GearTileEntity arm,VehicleStructure source){return snapshotPlaced(arm.getPos(),source);}
    /** The same authoritative refresh for a detached source-local controller position. */
    public ArmPayload snapshotPlaced(BlockPos root,VehicleStructure source){
        if(!materialized)return this;if(hasOwnershipJournal())throw new IllegalArgumentException("Attachment recovery pending");
        // No owner data exists to refresh when every immutable tile-free row is unchanged.
        // One mutable lookup key avoids rebuilding a second Cell/index tree for ordinary cargo.
        BlockPos origin=root.add(placedOffset);BlockPos.MutableBlockPos probe=new BlockPos.MutableBlockPos();boolean unchanged=true;
        for(int i=0;i<blocks.cells.size();i++){
            VehicleStructure.Cell before=placed().cells.get(i);probe.setPos(origin.getX()+before.pos.getX(),origin.getY()+before.pos.getY(),origin.getZ()+before.pos.getZ());VehicleStructure.Cell current=source.at(probe);
            if(current==null||current.state.getMaterial().isLiquid()||current.state.getMaterial()==net.minecraft.block.material.Material.AIR)throw new IllegalArgumentException("Native attachment snapshot unavailable");
            if(current.state!=before.state||current.hasTileData()||before.hasTileData()||blocks.cells.get(i).hasTileData()){unchanged=false;break;}
        }
        if(unchanged)return this;
        List<VehicleStructure.Cell> original=new ArrayList<>(),nativeRows=new ArrayList<>();
        for(int i=0;i<blocks.cells.size();i++){
            VehicleStructure.Cell old=blocks.cells.get(i),placed=placed().cells.get(i);BlockPos at=placedCellPosition(root,i);VehicleStructure.Cell current=source.at(at);IBlockState expected=placed.state;
            if(current!=null&&expected.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler&&current.state.getBlock()==expected.getBlock())expected=expected.withProperty(com.vandorlabs.coupler.BlockCoupler.LOCKED,current.state.getValue(com.vandorlabs.coupler.BlockCoupler.LOCKED));
            if(current==null||placedBlocks!=null&&(current.state!=expected||current.hasTileData()!=old.hasTileData())||current.state.getMaterial().isLiquid()||current.state.getMaterial()==net.minecraft.block.material.Material.AIR)throw new IllegalArgumentException("Native attachment snapshot changed orientation or ownership");
            IBlockState originalState=placedBlocks==null?current.state:old.state;if(originalState.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler)originalState=originalState.withProperty(com.vandorlabs.coupler.BlockCoupler.LOCKED,current.state.getValue(com.vandorlabs.coupler.BlockCoupler.LOCKED));
            NBTTagCompound data=current.tileData(),restored=gridTileBasis!=null&&(ArmLooseGearData.foot(current.state)||ArmCorePayload.typed(current)||couplerFrames&&current.state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler)?ArmGridTiles.data(current,ArmLooseGearData.inverse(gridTileBasis)):data;original.add(new VehicleStructure.Cell(old.pos,originalState,restored==null?null:VehicleTileData.translated(restored,old.pos.subtract(at))));
            if(placedBlocks!=null)nativeRows.add(new VehicleStructure.Cell(placed.pos,current.state,data==null?null:VehicleTileData.translated(data,placed.pos.subtract(at))));
        }
        ArmPayload next=preserveAlignment(new ArmPayload(VehicleStructure.display(original),offset,true,placedOffset));if(placedBlocks!=null)next.placedBlocks=VehicleStructure.display(nativeRows);return next;
    }
    public ArmPayload refreshPlaced(GearTileEntity arm,EntityPlayerMP actor){
        if(hasOwnershipJournal())throw new IllegalArgumentException("Original attachment cells need recovery");
        if(!materialized)return this;if(placedBlocks!=null){if(matchesPlaced(arm))return this;if(ArmCorePayload.contains(blocks)&&ArmCorePayload.yaw(gridTileBasis))return refreshCorePlaced(arm,actor);throw new IllegalArgumentException("Restore the rotated attachment before replacing its blocks");}World world=arm.getWorld();BlockPos origin=arm.getPos().add(placedOffset);List<VehicleStructure.Cell> refreshed=new ArrayList<>();
        for(VehicleStructure.Cell old:blocks.cells){
            BlockPos at=origin.add(old.pos);if(!GearAssembly.loaded(world,at))throw new IllegalArgumentException("Load every attachment cell before moving it");IBlockState state=world.getBlockState(at);
            if(state.getBlock().isAir(state,world,at)||state.getMaterial().isLiquid()||state.getBlockHardness(world,at)<0)throw new IllegalArgumentException("Restore the complete attachment before moving it");
            if(!(world instanceof VehicleWorld)){
                if(actor==null)throw new IllegalArgumentException("Use the Configurizer before moving the changed attachment");VehicleService.permission(actor,at);
                if(com.vandorlabs.world.ProtectionProbe.refused(new net.minecraftforge.event.world.BlockEvent.BreakEvent(world,at,state,actor)))throw new IllegalArgumentException("A protection rule prevented moving the changed attachment");
            }
            TileEntity tile=world.getTileEntity(at);if(state.getBlock().hasTileEntity(state)&&tile==null||tile instanceof net.minecraft.tileentity.TileEntityPiston)throw new IllegalArgumentException("Attachment tile is unavailable or moving");
            refreshed.add(new VehicleStructure.Cell(old.pos,state,tile==null?null:VehicleTileData.translated(tile.writeToNBT(new NBTTagCompound()),BlockPos.ORIGIN.subtract(origin))));
        }
        return preserveAlignment(new ArmPayload(VehicleStructure.display(refreshed),offset,true,placedOffset));
    }
    private ArmPayload refreshCorePlaced(GearTileEntity arm,EntityPlayerMP actor){
        World world=arm.getWorld();BlockPos origin=arm.getPos().add(placedOffset);List<VehicleStructure.Cell> nativeRows=new ArrayList<>();
        for(VehicleStructure.Cell before:placedBlocks.cells){
            BlockPos at=origin.add(before.pos);if(!GearAssembly.loaded(world,at))throw new IllegalArgumentException("Load every Core cell before moving it");IBlockState state=world.getBlockState(at);
            if(state.getBlock().isAir(state,world,at)||state.getMaterial().isLiquid()||state.getBlockHardness(world,at)<0)throw new IllegalArgumentException("Restore the complete Core attachment before moving it");
            if(!(world instanceof VehicleWorld)){
                if(actor==null)throw new IllegalArgumentException("Use the Configurizer before moving the changed Core");VehicleService.permission(actor,at);
                if(com.vandorlabs.world.ProtectionProbe.refused(new net.minecraftforge.event.world.BlockEvent.BreakEvent(world,at,state,actor)))throw new IllegalArgumentException("A protection rule prevented moving the changed Core");
            }
            TileEntity tile=world.getTileEntity(at);if(state.getBlock().hasTileEntity(state)&&tile==null||tile instanceof net.minecraft.tileentity.TileEntityPiston||tile!=null&&(tile.isInvalid()||tile.getWorld()!=world||!tile.getPos().equals(at)))throw new IllegalArgumentException("Core block data is unavailable or moving");
            nativeRows.add(new VehicleStructure.Cell(before.pos,state,tile==null?null:VehicleTileData.translated(tile.writeToNBT(new NBTTagCompound()),BlockPos.ORIGIN.subtract(origin))));
        }
        VehicleStructure[] refreshed=ArmCorePayload.refreshed(blocks,placedBlocks,VehicleStructure.display(nativeRows),gridTileBasis);
        try{validateSyncBudget(refreshed[0].encode());}catch(java.io.IOException tooLarge){throw new IllegalArgumentException("Core attachment data is too large",tooLarge);}
        ArmPayload next=preserveAlignment(new ArmPayload(refreshed[0],offset,true,placedOffset));next.placedBlocks=refreshed[1];return next;
    }
    public boolean matchesPlaced(GearTileEntity arm){return materialized&&placed().matches(arm.getWorld(),arm.getPos().add(placedOffset));}
    /** Materialized cells belong to the world. Mining them must not leave a second retained owner. */
    public ArmPayload pruneRemoved(GearTileEntity arm){
        if(!materialized||hasOwnershipJournal())return this;World world=arm.getWorld();BlockPos origin=arm.getPos().add(placedOffset);
        for(VehicleStructure.Cell cell:placed().cells)if(!GearAssembly.loaded(world,origin.add(cell.pos)))return this;
        List<VehicleStructure.Cell> retained=new ArrayList<>(),positions=new ArrayList<>();for(int i=0;i<blocks.cells.size();i++)if(!world.isAirBlock(origin.add(placed().cells.get(i).pos))){retained.add(blocks.cells.get(i));positions.add(placed().cells.get(i));}
        if(retained.size()==blocks.cells.size())return this;if(retained.isEmpty())return null;
        ArmPayload next=preserveAlignment(new ArmPayload(VehicleStructure.display(retained),offset,true,placedOffset));if(placedBlocks!=null)next.placedBlocks=VehicleStructure.display(positions);return next;
    }
    public boolean detach(GearTileEntity arm){try(ArmTransactions.Scope scope=ArmTransactions.authorizing(arm)){return detachAuthorized(arm);}catch(RuntimeException|LinkageError failure){ArmTransactions.failed(arm);throw failure;}}
    private boolean detachAuthorized(GearTileEntity arm){
        if(hasOwnershipJournal())return false;
        if(!materialized)return true;World world=arm.getWorld();BlockPos origin=arm.getPos().add(placedOffset);
        if(!matchesPlaced(arm))throw new IllegalArgumentException("The arm attachment changed; return to its construction pose before replacing it");
        EntityPlayerMP authorizer=com.vandorlabs.tiles.WorldActionAuthorization.actor(arm);for(VehicleStructure.Cell cell:placed().cells){BlockPos at=origin.add(cell.pos);VehicleService.permission(authorizer,at);if(com.vandorlabs.world.ProtectionProbe.refused(new net.minecraftforge.event.world.BlockEvent.BreakEvent(world,at,world.getBlockState(at),authorizer)))throw new IllegalArgumentException("A protection rule prevented moving the attachment");}
        Map<VehicleStructure.Cell,TileEntity> rollback=prepareTiles(world,origin,placed());
        MovingBlockSupport.validate(blocks,view(arm));
        ArmStoredSections stored=arm.storedSections;
        Map<BlockPos,TileEntity> sections=ArmStoredSections.prepare(arm,placedCells(arm));
        Set<BlockPos> changed=placedCells(arm);changed.addAll(sections.keySet());
        if(!ArmTransactions.ready(arm,"detach",changed)){arm.awaitPayloadJournal();return false;}
        List<VehicleStructure.Cell> removed=new ArrayList<>();
        try{
            for(VehicleStructure.Cell cell:placed().cells){
                removed.add(cell);BlockPos at=origin.add(cell.pos);retireTile(world,at);
                if(!world.setBlockState(at,Blocks.AIR.getDefaultState(),2)&&!world.isAirBlock(at))throw new IllegalArgumentException("Attachment source could not be cleared");failure("clear",at);
            }
            ArmStoredSections.install(arm,stored,sections);arm.storedSections=null;
            materialized=false;ArmTransactions.applied(arm);return true;
        }catch(RuntimeException | LinkageError failure){
            ArmTransactions.failed(arm);
            materialized=false;boolean restored=true;arm.storedSections=stored;
            for(BlockPos at:sections.keySet())try{retireTile(world,at);world.setBlockState(at,Blocks.AIR.getDefaultState(),2);}catch(RuntimeException|LinkageError rollbackFailure){restored=false;failure.addSuppressed(rollbackFailure);}
            for(VehicleStructure.Cell cell:removed)try{install(world,origin,cell,rollback.get(cell));}catch(RuntimeException | LinkageError rollbackFailure){restored=false;failure.addSuppressed(rollbackFailure);}
            if(restored)materialized=true;else journal(world,origin,placed().cells);
            throw failure;
        }
    }
    private Map<VehicleStructure.Cell,TileEntity> prepareTiles(World world,BlockPos origin,VehicleStructure structure){
        Map<VehicleStructure.Cell,TileEntity> prepared=new IdentityHashMap<>();
        for(VehicleStructure.Cell cell:structure.cells)if(cell.hasTileData()){
            NBTTagCompound tag=VehicleTileData.translated(cell.tileData(),origin);failure("prepare-tile",origin.add(cell.pos));TileEntity tile=world instanceof WorldServer?com.vandorlabs.copier.PhysicalTileFactory.create((WorldServer)world,cell.state,tag):TileEntity.create(null,tag);
            if(tile==null)throw new IllegalArgumentException("Cannot restore attachment block data");
            prepared.put(cell,tile);
        }
        return prepared;
    }
    private static void retireTile(World world,BlockPos at){TileEntity tile=world.getTileEntity(at);com.vandorlabs.vehicle.RFToolsCompat.lifted(world,at,tile);com.vandorlabs.vehicle.VehicleForeignCompat.clearDetachedInventory(tile);world.removeTileEntity(at);}
    private static void install(World world,BlockPos origin,VehicleStructure.Cell cell,TileEntity prepared){
        BlockPos at=origin.add(cell.pos);
        if(world.getBlockState(at)!=cell.state&&!world.setBlockState(at,cell.state,2))throw new IllegalArgumentException("Attachment target could not be installed");
        if(cell.hasTileData()){
            if(prepared==null)throw new IllegalArgumentException("Attachment tile was not prepared");
            retireTile(world,at);prepared.setWorld(world);prepared.validate();world.setTileEntity(at,prepared);
            if(world.getTileEntity(at)!=prepared)throw new IllegalArgumentException("Attachment tile installation failed");
            com.vandorlabs.vehicle.RFToolsCompat.placed(world,at);
        }
        failure("install",at);
    }
    /** Restore only exact translation endpoints; arbitrary rotations remain an inert captured snapshot. */
    public boolean restore(GearTileEntity arm,double progress){try(ArmTransactions.Scope scope=ArmTransactions.authorizing(arm)){return restoreAuthorized(arm,progress);}catch(RuntimeException|LinkageError failure){ArmTransactions.failed(arm);throw failure;}}
    private boolean restoreAuthorized(GearTileEntity arm,double progress){
        if(hasOwnershipJournal())return false;
        if(materialized)return true;
        com.vandorlabs.gear.core.GearMotion.Pose pose=arm.pose(progress);
        VehicleStructure destination=blocks;BlockPos target;int[] placementBasis=null;
        if(Math.abs(pose.angleDegrees())>1e-8&&pose.mode()!=com.vandorlabs.gear.core.GearMotion.Mode.ROTATE_LEVEL){
            Placement placement=rotatedPlacement(arm,progress);if(placement==null)return false;destination=placement.blocks;target=placement.origin;placementBasis=placement.basis;
        }else{
            Vec3d displacement=transform(arm,progress,0,0,0).subtract(new Vec3d(offset));
            if(Math.abs(displacement.x-Math.rint(displacement.x))>1e-8||Math.abs(displacement.y-Math.rint(displacement.y))>1e-8||Math.abs(displacement.z-Math.rint(displacement.z))>1e-8)return false;
            target=offset.add(Math.round(displacement.x),Math.round(displacement.y),Math.round(displacement.z));
        }
        World world=arm.getWorld();BlockPos origin=arm.getPos().add(target);
        List<BlockPos> displaced=new ArrayList<>();
        for(VehicleStructure.Cell cell:destination.cells){BlockPos at=origin.add(cell.pos);if(!GearAssembly.loaded(world,at)||!world.getWorldBorder().contains(at))return false;
            if(!world.isAirBlock(at)){if(arm.storedSections==null&&ArmStoredSections.canStore(arm,at))displaced.add(at);else return false;}}
        ArmStoredSections stored=ArmStoredSections.capture(arm,displaced);
        Map<BlockPos,TileEntity> originalSections=new LinkedHashMap<>();for(BlockPos at:displaced)originalSections.put(at,world.getTileEntity(at));
        EntityPlayerMP authorizer=com.vandorlabs.tiles.WorldActionAuthorization.actor(arm);
        for(VehicleStructure.Cell cell:destination.cells)VehicleService.permission(authorizer,origin.add(cell.pos));
        Map<VehicleStructure.Cell,TileEntity> prepared=prepareTiles(world,origin,destination);
        MovingBlockSupport.validate(blocks,view(arm));java.util.List<BlockPos> targets=new java.util.ArrayList<>();for(VehicleStructure.Cell cell:destination.cells)targets.add(origin.add(cell.pos));if(!ArmTransactions.ready(arm,"restore",targets))return false;
        VehicleStructure previousPlaced=placedBlocks;int[] previousBasis=gridTileBasis;boolean previousFrames=couplerFrames;
        placedBlocks=destination==blocks?null:destination;gridTileBasis=placementBasis;couplerFrames=true;
        arm.storedSections=stored;
        List<VehicleStructure.Cell> installed=new ArrayList<>();
        try{ArmCoreRenderTransfer.publishing(arm,this,origin,destination,prepared);for(VehicleStructure.Cell cell:destination.cells){installed.add(cell);BlockPos at=origin.add(cell.pos);if(originalSections.containsKey(at))retireTile(world,at);install(world,origin,cell,prepared.get(cell));}}
        catch(RuntimeException | LinkageError failure){
            ArmTransactions.failed(arm);
            for(VehicleStructure.Cell cell:installed)try{BlockPos at=origin.add(cell.pos);failure("restore-cleanup",at);retireTile(world,at);if(!world.setBlockState(at,Blocks.AIR.getDefaultState(),2)&&!world.isAirBlock(at))failure.addSuppressed(new IllegalStateException("Attachment rollback blocked"));}catch(RuntimeException | LinkageError rollbackFailure){failure.addSuppressed(rollbackFailure);}
            try{ArmStoredSections.install(arm,stored,originalSections);arm.storedSections=null;}catch(RuntimeException|LinkageError rollbackFailure){failure.addSuppressed(rollbackFailure);}
            journal(world,origin,installed);
            if(!hasOwnershipJournal()){placedBlocks=previousPlaced;gridTileBasis=previousBasis;couplerFrames=previousFrames;}
            throw failure;
        }
        ArmCoreRenderTransfer.published(arm);
        if(world instanceof net.minecraft.world.WorldServer)com.vandorlabs.tiles.WorldActionAuthorization.installed((net.minecraft.world.WorldServer)world,destination,origin,authorizer.getUniqueID());
        placedOffset=target;materialized=true;ArmTransactions.applied(arm);return true;
    }
    private static final class Placement {final VehicleStructure blocks;final BlockPos origin;final int[] basis;Placement(VehicleStructure blocks,BlockPos origin){this(blocks,origin,null);}Placement(VehicleStructure blocks,BlockPos origin,int[] basis){this.blocks=blocks;this.origin=origin;this.basis=basis;}}
    /** General quarter-turn placement for representable, tile-free full blocks. Other payloads stay retained. */
    @SuppressWarnings({"rawtypes","unchecked"}) private Placement rotatedPlacement(GearTileEntity arm,double progress){
        boolean typed=false;for(VehicleStructure.Cell cell:blocks.cells)if(cell.hasTileData()){if(!(cell.state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler)&&!ArmLooseGearData.admitted(cell)&&!ArmCorePayload.typed(cell))return null;typed=true;}
        if(typed){ArmGridPlacement mapped=gridPlacement(arm,progress);if(mapped==null)return null;int x=Integer.MAX_VALUE,y=x,z=x;for(VehicleStructure.Cell cell:mapped.cells){x=Math.min(x,cell.pos.getX());y=Math.min(y,cell.pos.getY());z=Math.min(z,cell.pos.getZ());}BlockPos origin=new BlockPos(x,y,z);List<VehicleStructure.Cell> normalized=new ArrayList<>();for(VehicleStructure.Cell cell:mapped.cells)normalized.add(new VehicleStructure.Cell(cell.pos.subtract(origin),cell.state,cell.hasTileData()?VehicleTileData.translated(cell.tileData(),BlockPos.ORIGIN.subtract(origin)):null));return new Placement(VehicleStructure.display(normalized),origin.subtract(arm.getPos()),gridMapping(arm,progress).basis());}
        Vec3d zero=transform(arm,progress,0,0,0);Vec3d[] axes={transform(arm,progress,1,0,0).subtract(zero),transform(arm,progress,0,1,0).subtract(zero),transform(arm,progress,0,0,1).subtract(zero)};
        for(Vec3d axis:axes)if(Math.abs(Math.abs(axis.x)+Math.abs(axis.y)+Math.abs(axis.z)-1)>1e-8)return null;
        List<VehicleStructure.Cell> transformed=new ArrayList<>();int minX=Integer.MAX_VALUE,minY=minX,minZ=minX;
        for(VehicleStructure.Cell cell:blocks.cells){if(cell.hasTileData()||!cell.state.isFullCube())return null;IBlockState state=cell.state;
            state=rotateState(state,axes);if(state==null)return null;
            double x=Double.POSITIVE_INFINITY,y=x,z=x;for(int corner=0;corner<8;corner++){Vec3d v=transform(arm,progress,cell.pos.getX()+(corner&1),cell.pos.getY()+((corner>>1)&1),cell.pos.getZ()+((corner>>2)&1));x=Math.min(x,v.x);y=Math.min(y,v.y);z=Math.min(z,v.z);}
            if(Math.abs(x-Math.rint(x))+Math.abs(y-Math.rint(y))+Math.abs(z-Math.rint(z))>1e-8)return null;BlockPos at=new BlockPos(Math.rint(x),Math.rint(y),Math.rint(z));minX=Math.min(minX,at.getX());minY=Math.min(minY,at.getY());minZ=Math.min(minZ,at.getZ());transformed.add(new VehicleStructure.Cell(at,state,null));
        }
        BlockPos origin=new BlockPos(minX,minY,minZ);List<VehicleStructure.Cell> normalized=new ArrayList<>();for(VehicleStructure.Cell cell:transformed)normalized.add(new VehicleStructure.Cell(cell.pos.subtract(origin),cell.state,null));return new Placement(VehicleStructure.display(normalized),origin);
    }
    /** The same representable block-state rotation is used for publication and endpoint edits. */
    @SuppressWarnings({"rawtypes","unchecked"})
    static IBlockState rotateState(IBlockState state,Vec3d[] axes){
        for(net.minecraft.block.properties.IProperty property:state.getPropertyKeys()){
            Comparable value=state.getValue(property),next=value;
            if(value instanceof EnumFacing){net.minecraft.util.math.Vec3i vector=((EnumFacing)value).getDirectionVec();Vec3d out=axes[0].scale(vector.getX()).add(axes[1].scale(vector.getY())).add(axes[2].scale(vector.getZ()));next=EnumFacing.getFacingFromVector((float)out.x,(float)out.y,(float)out.z);}
            else if(value instanceof EnumFacing.Axis){Vec3d out=axes[value==EnumFacing.Axis.X?0:value==EnumFacing.Axis.Y?1:2];next=EnumFacing.getFacingFromVector((float)out.x,(float)out.y,(float)out.z).getAxis();}
            else if(!java.util.Arrays.asList("variant","type","color","decayable","check_decay","snowy","wet").contains(property.getName()))return null;
            if(!property.getAllowedValues().contains(next))return null;state=state.withProperty(property,next);
        }
        if(state.getBlock().getStateFromMeta(state.getBlock().getMetaFromState(state))!=state)return null;
        return state;
    }
    /** A tilted Core has no native endpoint: preserve its raw contact instead of rounding it off the socket. */
    private boolean coreCanSnap(GearTileEntity arm,boolean active){return coreEndpointAlignment==null||coreEndpointAlignment.allows(arm.mode(),arm.mountDirection().ordinal(),arm.direction(),arm.physicalStartAngle(),arm.activeAngle(),active);}
    public Vec3d transform(GearTileEntity arm,double progress,double x,double y,double z){
        Vec3d result=rawTransform(arm,progress,x,y,z);
        if(gridAligned&&arm.mode()!=com.vandorlabs.gear.core.GearMotion.Mode.ROTATE_LEVEL&&arm.isSwingArmController()&&coreCanSnap(arm,true)&&Math.abs(arm.activeAngle()/90-Math.rint(arm.activeAngle()/90))<1e-8){
            Vec3d endpoint=rawTransform(arm,0,0,0,0);double blend=1-progress;blend=blend*blend*(3-2*blend);
            result=result.addVector((Math.rint(endpoint.x)-endpoint.x)*blend,(Math.rint(endpoint.y)-endpoint.y)*blend,(Math.rint(endpoint.z)-endpoint.z)*blend);
        }
        if(gridAligned&&arm.mode()!=com.vandorlabs.gear.core.GearMotion.Mode.ROTATE_LEVEL&&arm.isSwingArmController()&&coreCanSnap(arm,false)&&Math.abs(arm.physicalStartAngle()/90-Math.rint(arm.physicalStartAngle()/90))<1e-8){
            Vec3d endpoint=rawTransform(arm,1,0,0,0);double blend=progress*progress*(3-2*progress);
            result=result.addVector((Math.rint(endpoint.x)-endpoint.x)*blend,(Math.rint(endpoint.y)-endpoint.y)*blend,(Math.rint(endpoint.z)-endpoint.z)*blend);
        }
        return result;
    }
    private Vec3d rawTransform(GearTileEntity arm,double progress,double x,double y,double z){
        return rawTransform(arm,arm.pose(progress),x,y,z);
    }
    /** Read-only geometry query; does not install a view or inspect tile data. */
    Vec3d rawTransform(GearTileEntity arm,com.vandorlabs.gear.core.GearMotion.Pose pose,double x,double y,double z){
        Vec3d local=ArmOrientation.vector(inverseFace(arm.mountDirection()),x+offset.getX()-.5,y+offset.getY()-.5,z+offset.getZ()-.5).addVector(.5,.5,.5);
        com.vandorlabs.gear.core.GearMotion.Vec moved=pose.transformFootVertex(local.x,local.y,local.z);
        return ArmOrientation.point(arm.mountDirection(),moved.x,moved.y,moved.z);
    }
    private static EnumFacing inverseFace(EnumFacing face){switch(face){case EAST:return EnumFacing.WEST;case WEST:return EnumFacing.EAST;case NORTH:return EnumFacing.SOUTH;case SOUTH:return EnumFacing.NORTH;default:return face;}}
    public List<AxisAlignedBB> boxes(GearTileEntity arm,double progress){
        // At an installed endpoint vanilla owns these actual blocks, including
        // their normal hit identity and immediate removal/collision lifecycle.
        if(materialized)return Collections.emptyList();
        List<AxisAlignedBB> boxes=new ArrayList<>();
        for(AxisAlignedBB b:localCollision(arm)){double lx=Double.POSITIVE_INFINITY,ly=lx,lz=lx,hx=Double.NEGATIVE_INFINITY,hy=hx,hz=hx;for(int n=0;n<8;n++){Vec3d v=transform(arm,progress,(n&1)==0?b.minX:b.maxX,(n&2)==0?b.minY:b.maxY,(n&4)==0?b.minZ:b.maxZ);lx=Math.min(lx,v.x);ly=Math.min(ly,v.y);lz=Math.min(lz,v.z);hx=Math.max(hx,v.x);hy=Math.max(hy,v.y);hz=Math.max(hz,v.z);}boxes.add(new AxisAlignedBB(lx,ly,lz,hx,hy,hz).offset(arm.getPos()));}
        return boxes;
    }
    private Vec3d atAngle(GearTileEntity arm,double angle,double x,double y,double z){
        Vec3d local=ArmOrientation.vector(inverseFace(arm.mountDirection()),x+offset.getX()-.5,y+offset.getY()-.5,z+offset.getZ()-.5).addVector(.5,.5,.5);
        com.vandorlabs.gear.core.GearMotion.Pose pose=arm.poseAtAngle(angle);
        com.vandorlabs.gear.core.GearMotion.Vec moved=pose.transformFootVertex(local.x,local.y,local.z);return ArmOrientation.point(arm.mountDirection(),moved.x,moved.y,moved.z);
    }
    /** Exact coordinate extrema of each rotating corner, including the grid-alignment translation. */
    public AxisAlignedBB sweptBox(GearTileEntity arm,int index,double before,double after){
        if(arm.hingeMode()==com.vandorlabs.gear.core.ArmHinge.Mode.DOUBLE)return doubleHingeSweep(arm,index,before,after);
        AxisAlignedBB box=localCollision(arm).get(index);double lo=Math.toRadians(Math.min(arm.pose(before).angleDegrees(),arm.pose(after).angleDegrees())),hi=Math.toRadians(Math.max(arm.pose(before).angleDegrees(),arm.pose(after).angleDegrees()));
        Vec3d rawStart=rawTransform(arm,1,0,0,0),start=transform(arm,1,0,0,0),rawEnd=rawTransform(arm,0,0,0,0),end=transform(arm,0,0,0,0);
        double base=Math.toRadians(arm.physicalStartAngle()),span=Math.toRadians(arm.activeAngle()-arm.physicalStartAngle());
        Vec3d initial=start.subtract(rawStart),delta=end.subtract(rawEnd).subtract(initial),slope=span==0?Vec3d.ZERO:delta.scale(1/span),constant=initial.subtract(slope.scale(base));
        double[] min={Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY},max={Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY};
        for(int corner=0;corner<8;corner++){
            double x=(corner&1)==0?box.minX:box.maxX,y=(corner&2)==0?box.minY:box.maxY,z=(corner&4)==0?box.minZ:box.maxZ;
            Vec3d f0=atAngle(arm,0,x,y,z),f90=atAngle(arm,90,x,y,z),f180=atAngle(arm,180,x,y,z);
            double[] zero={f0.x,f0.y,f0.z},quarter={f90.x,f90.y,f90.z},half={f180.x,f180.y,f180.z},linear={slope.x,slope.y,slope.z};
            for(int axis=0;axis<3;axis++){
                double d=(zero[axis]+half[axis])/2+(axis==0?constant.x:axis==1?constant.y:constant.z),a=(zero[axis]-half[axis])/2,b=quarter[axis]-(zero[axis]+half[axis])/2,c=linear[axis];
                for(double t:new double[]{lo,hi}){double value=a*Math.cos(t)+b*Math.sin(t)+c*t+d;min[axis]=Math.min(min[axis],value);max[axis]=Math.max(max[axis],value);}
                double radius=Math.hypot(a,b);if(radius>1e-12&&Math.abs(c)<=radius){double phase=Math.atan2(a,b),turn=Math.acos(-c/radius);for(int sign:new int[]{-1,1})for(int k=-2;k<=2;k++){double t=sign*turn-phase+k*2*Math.PI;if(t>lo&&t<hi){double value=a*Math.cos(t)+b*Math.sin(t)+c*t+d;min[axis]=Math.min(min[axis],value);max[axis]=Math.max(max[axis],value);}}}
            }
        }
        return new AxisAlignedBB(min[0],min[1],min[2],max[0],max[1],max[2]).offset(arm.getPos()).shrink(.0001);
    }
    /** Bound each corner chord by the shared full-angle curvature; grid correction is linear in angle. */
    private AxisAlignedBB doubleHingeSweep(GearTileEntity arm,int index,double before,double after){
        AxisAlignedBB b=localCollision(arm).get(index);com.vandorlabs.gear.core.GearMotion.Pose first=arm.pose(before),last=arm.pose(after);
        double radians=Math.toRadians(Math.abs(first.angleDegrees()-last.angleDegrees())),curvature=0;
        double lx=Double.POSITIVE_INFINITY,ly=lx,lz=lx,hx=Double.NEGATIVE_INFINITY,hy=hx,hz=hx;
        for(int n=0;n<8;n++){
            double x=(n&1)==0?b.minX:b.maxX,y=(n&2)==0?b.minY:b.maxY,z=(n&4)==0?b.minZ:b.maxZ;
            Vec3d local=ArmOrientation.vector(inverseFace(arm.mountDirection()),x+offset.getX()-.5,y+offset.getY()-.5,z+offset.getZ()-.5).addVector(.5,.5,.5);
            curvature=Math.max(curvature,first.footCurvatureBound(local.x,local.y,local.z,arm.footMountOffset()));
            Vec3d a=transform(arm,before,x,y,z),c=transform(arm,after,x,y,z);
            lx=Math.min(lx,Math.min(a.x,c.x));ly=Math.min(ly,Math.min(a.y,c.y));lz=Math.min(lz,Math.min(a.z,c.z));hx=Math.max(hx,Math.max(a.x,c.x));hy=Math.max(hy,Math.max(a.y,c.y));hz=Math.max(hz,Math.max(a.z,c.z));
        }
        double pad=curvature*radians*radians/8;Vec3d axis=ArmOrientation.vector(arm.mountDirection(),first.direction().axisX(),0,first.direction().axisZ());
        return new AxisAlignedBB(lx-(axis.x==0?pad:0),ly-(axis.y==0?pad:0),lz-(axis.z==0?pad:0),hx+(axis.x==0?pad:0),hy+(axis.y==0?pad:0),hz+(axis.z==0?pad:0)).offset(arm.getPos()).shrink(.0001);
    }
    private static BlockPos yaw(BlockPos p,int turns){switch(Math.floorMod(turns,4)){case 1:return new BlockPos(-p.getZ(),p.getY(),p.getX());case 2:return new BlockPos(-p.getX(),p.getY(),-p.getZ());case 3:return new BlockPos(p.getZ(),p.getY(),-p.getX());default:return p;}}
    /** Copies only the newly typed frame from the authoritative occurrence during an actual yaw handoff. */
    private static VehicleStructure framedGeometry(VehicleStructure target,VehicleStructure source,int[] basis){
        List<VehicleStructure.Cell> cells=new ArrayList<>(target.cells);
        for(int i=0;i<cells.size();i++){
            VehicleStructure.Cell cell=cells.get(i),from=source.cells.get(i);if(!(cell.state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler))continue;
            NBTTagCompound data=cell.tileData(),mapped=com.vandorlabs.coupler.CouplerFrameData.mapped(from.state,from.tileData(),basis);com.vandorlabs.coupler.CouplerFrameData.retain(mapped,data);cells.set(i,new VehicleStructure.Cell(cell.pos,cell.state,data));
        }
        return VehicleStructure.display(cells);
    }
    public static NBTTagCompound rotate(NBTTagCompound tag,int turns,World parent){
        ArmPayload before=read(tag);if(before.hasOwnershipJournal())throw new IllegalArgumentException("Reconcile attachment ownership before rotating the craft");
        VehicleStructure after=VehicleRotation.rotate(before.blocks,new VehicleWorld(parent,before.blocks),turns);
        BlockPos zero=VehicleRotation.cell(BlockPos.ORIGIN,(int)before.blocks.bounds.maxX,(int)before.blocks.bounds.maxZ,turns),placedZero=before.placedOffset;
        VehicleStructure nativeAfter=null;int[] basis=before.gridTileBasis==null?null:ArmGridTiles.yawBasis(before.gridTileBasis,turns);boolean framed=before.couplerFrames;
        if(before.placedBlocks!=null){placedZero=VehicleRotation.cell(BlockPos.ORIGIN,(int)before.placedBlocks.bounds.maxX,(int)before.placedBlocks.bounds.maxZ,turns);nativeAfter=VehicleRotation.rotate(before.placedBlocks,new VehicleWorld(parent,before.placedBlocks),turns);}
        if(!framed){for(VehicleStructure.Cell cell:after.cells)if(cell.state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler){
            if(basis!=null){if(before.materialized)after=framedGeometry(after,nativeAfter,ArmLooseGearData.inverse(basis));else nativeAfter=framedGeometry(nativeAfter,after,basis);}
            framed=true;break;
        }}
        ArmPayload result=before.preserveAlignment(new ArmPayload(after,yaw(before.offset,turns).subtract(zero),before.materialized,yaw(before.placedOffset,turns).subtract(zero)));result.couplerFrames=framed;
        if(nativeAfter!=null){result.placedBlocks=nativeAfter;result.placedOffset=yaw(before.placedOffset,turns).subtract(placedZero);}
        if(basis!=null){result.gridTileBasis=basis;ArmGridTiles.validate(result.blocks,result.placedBlocks,basis,framed);}return result.write();
    }
    public NBTTagCompound write(){NBTTagCompound tag=retainedHeader==null?new NBTTagCompound():retainedHeader.copy();tag.setTag("Blocks",blocks.write());tag.setLong("Offset",offset.toLong());tag.setLong("PlacedOffset",placedOffset.toLong());tag.setBoolean("Materialized",materialized);if(couplerFrames)tag.setInteger("CouplerFrameMapping",1);else tag.removeTag("CouplerFrameMapping");if(gridAligned)tag.setBoolean("GridAligned",true);if(placedBlocks!=null)tag.setTag("PlacedBlocks",placedBlocks.write());if(gridTileBasis!=null){tag.setInteger("GridTileMapping",1);tag.setIntArray("GridTileBasis",gridTileBasis.clone());}
        if(hasOwnershipJournal()){tag.setInteger("OwnershipDimension",journalDimension);net.minecraft.nbt.NBTTagList list=new net.minecraft.nbt.NBTTagList();for(Map.Entry<Integer,BlockPos> entry:ownershipJournal.entrySet()){NBTTagCompound cell=new NBTTagCompound();cell.setInteger("Cell",entry.getKey());cell.setLong("Pos",entry.getValue().toLong());list.appendTag(cell);}tag.setTag("OwnershipJournal",list);}
        return tag;}
    public static ArmPayload read(NBTTagCompound tag){
        return read(tag,true);
    }
    /** Detached chosen-recipe editing only. This parses the same bounded ownership/mapping
     * envelope without constructing tile capabilities. It does not admit a live payload:
     * the completed recipe must still pass the ordinary installed-world preflight. */
    public static ArmPayload readForCouplerReceipt(NBTTagCompound tag){
        return read(tag,false);
    }
    private static ArmPayload read(NBTTagCompound tag,boolean validateTiles){
        int depth=READ_DEPTH.get();if(depth>=8)throw new IllegalArgumentException("Arm payload nesting exceeds eight snapshots");READ_DEPTH.set(depth+1);
        try{return readBounded(tag,validateTiles);}finally{READ_DEPTH.set(depth);}
    }
    private static void headerType(NBTTagCompound tag,String key,int type){if(tag.hasKey(key)&&!tag.hasKey(key,type))throw new IllegalArgumentException("Invalid attachment header type: "+key);}
    private static ArmPayload readBounded(NBTTagCompound tag,boolean validateTiles){
        headerType(tag,"CouplerFrameMapping",3);if(tag.hasKey("CouplerFrameMapping")&&tag.getInteger("CouplerFrameMapping")!=1)throw new IllegalArgumentException("Unsupported Coupler frame mapping");
        headerType(tag,"Materialized",1);headerType(tag,"GridAligned",1);headerType(tag,"Offset",4);headerType(tag,"PlacedOffset",4);headerType(tag,"PlacedBlocks",10);headerType(tag,"OwnershipDimension",3);headerType(tag,"OwnershipJournal",9);
        if(tag.hasKey("OwnershipJournal",9)){net.minecraft.nbt.NBTTagList entries=(net.minecraft.nbt.NBTTagList)tag.getTag("OwnershipJournal");if(entries.tagCount()>0&&entries.getTagType()!=10)throw new IllegalArgumentException("Invalid attachment journal entry type");}
        VehicleStructure structure=VehicleStructure.readDisplay(tag.getCompoundTag("Blocks"));if(structure.cells.isEmpty()||structure.cells.size()>MAX_BLOCKS)throw new IllegalArgumentException("Oversized arm payload");
        if(!tag.getBoolean("Materialized")||tag.hasKey("OwnershipJournal",9))ArmCorePayload.validate(structure);
        if(validateTiles)for(VehicleStructure.Cell cell:structure.cells)if(cell.hasTileData()&&TileEntity.create(null,cell.tileData())==null)throw new IllegalArgumentException("Attachment tile cannot be loaded; original snapshot retained");
        BlockPos offset=BlockPos.fromLong(tag.getLong("Offset")),placed=BlockPos.fromLong(tag.getLong("PlacedOffset"));
        for(BlockPos p:new BlockPos[]{offset,placed})if(Math.abs((long)p.getX())>80||Math.abs((long)p.getY())>80||Math.abs((long)p.getZ())>80)throw new IllegalArgumentException("Arm payload is too far from its controller");
        ArmPayload payload=new ArmPayload(structure,offset,tag.getBoolean("Materialized"),placed);payload.couplerFrames=tag.hasKey("CouplerFrameMapping");
        net.minecraft.nbt.NBTTagList journal=tag.getTagList("OwnershipJournal",10);if(journal.tagCount()>structure.cells.size())throw new IllegalArgumentException("Invalid attachment ownership journal");
        payload.journalDimension=tag.getInteger("OwnershipDimension");
        for(int i=0;i<journal.tagCount();i++){NBTTagCompound entry=journal.getCompoundTagAt(i);for(String key:entry.getKeySet())if(!key.equals("Cell")&&!key.equals("Pos"))throw new IllegalArgumentException("Unknown attachment ownership entry field");if(!entry.hasKey("Cell",3))throw new IllegalArgumentException("Invalid attachment ownership index");int cell=entry.getInteger("Cell");if(cell<0||cell>=structure.cells.size()||!entry.hasKey("Pos",4)||payload.ownershipJournal.put(cell,BlockPos.fromLong(entry.getLong("Pos")))!=null)throw new IllegalArgumentException("Invalid attachment ownership entry");}
        if(tag.hasKey("PlacedBlocks",10)){payload.placedBlocks=VehicleStructure.readDisplay(tag.getCompoundTag("PlacedBlocks"));if(payload.placedBlocks.cells.size()!=structure.cells.size())throw new IllegalArgumentException("Invalid rotated attachment mapping");if(!tag.hasKey("GridTileMapping"))for(VehicleStructure.Cell cell:payload.placedBlocks.cells)if(cell.hasTileData())throw new IllegalArgumentException("Unsupported rotated attachment tile");}
        if(tag.hasKey("GridTileMapping")||tag.hasKey("GridTileBasis")){
            if(!tag.hasKey("GridTileMapping",3)||tag.getInteger("GridTileMapping")!=1||!tag.hasKey("GridTileBasis",11)||payload.placedBlocks==null)throw new IllegalArgumentException("Invalid typed attachment mapping");
            payload.gridTileBasis=tag.getIntArray("GridTileBasis").clone();ArmGridTiles.validate(structure,payload.placedBlocks,payload.gridTileBasis,payload.couplerFrames);
        }
        for(VehicleStructure typed:payload.placedBlocks==null?new VehicleStructure[]{structure}:new VehicleStructure[]{structure,payload.placedBlocks})for(VehicleStructure.Cell cell:typed.cells)if(cell.state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler){
            if(!payload.couplerFrames&&cell.hasTileKey(com.vandorlabs.coupler.CouplerFrameData.KEY))throw new IllegalArgumentException("Coupler frame requires versioned mapping");com.vandorlabs.coupler.CouplerFrameData.up(cell);
        }
        payload.gridAligned=tag.getBoolean("GridAligned");
        if(payload.hasOwnershipJournal())payload.materialized=false;
        // Copy extras only: cloning the complete Blocks/PlacedBlocks trees a second time here
        // would multiply admission costs for large attachments. Never interpret opaque subtrees.
        for(String key:tag.getKeySet())if(!knownHeader(key)){
            if(payload.retainedHeader==null)payload.retainedHeader=new NBTTagCompound();payload.retainedHeader.setTag(key,tag.getTag(key).copy());
        }
        return payload;
    }
    private static boolean knownHeader(String key){switch(key){
        case "Blocks":case "Offset":case "PlacedOffset":case "Materialized":case "GridAligned":case "PlacedBlocks":case "GridTileMapping":case "GridTileBasis":case "CouplerFrameMapping":case "OwnershipDimension":case "OwnershipJournal":return true;
        default:return false;
    }}
}
