package com.vandorlabs.vehicle;

import com.vandorlabs.gear.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.*;
import java.util.*;

/** Captured gear uses the same local pose and source membership as stationary assemblies. */
public final class ModularGearVehicles {
    private ModularGearVehicles(){}
    private static final class Correction {final double progress;final int revision;final UUID generation;final long tick;final Object configuration;Correction(double p,int r,UUID generation,long tick,Object configuration){progress=p;revision=r;this.generation=generation;this.tick=tick;this.configuration=configuration;}boolean current(EntityGroundVehicle craft,BlockPos root){VehicleStructure.Cell cell=craft.structure==null?null:craft.structure.at(root);return cell!=null&&cell.gearConfigurationIdentity()==configuration&&craft.acceptsCouplerMotion(generation,tick);}}
    private static final Map<EntityGroundVehicle,Map<BlockPos,Correction>> corrections=new WeakHashMap<>();
    public static void correct(EntityGroundVehicle craft,Map<BlockPos,Double> desired){correct(craft,desired,null,Long.MIN_VALUE);}
    public static void correct(EntityGroundVehicle craft,Map<BlockPos,Double> desired,UUID generation,long serverTick){if(craft==null||craft.view==null||craft.structure==null||!craft.acceptsCouplerMotion(generation,serverTick)||craft.world.isRemote&&craft.articulation.coupledStateFrames())return;Map<BlockPos,Correction> pending=corrections.computeIfAbsent(craft,k->new LinkedHashMap<>());for(Map.Entry<BlockPos,Double> entry:desired.entrySet()){VehicleStructure.Cell cell=craft.structure.at(entry.getKey());TileEntity raw=craft.view.tiles.get(entry.getKey());Double phase=entry.getValue();if(cell!=null&&cell.gearConfigurationIdentity()!=null&&raw instanceof GearTileEntity&&phase!=null&&Double.isFinite(phase)&&phase>=0&&phase<=1)pending.put(entry.getKey().toImmutable(),new Correction(phase,((GearTileEntity)raw).motionRevision(),generation,serverTick,cell.gearConfigurationIdentity()));}}

    public static boolean extended(EntityGroundVehicle craft){
        if(craft.view==null)return false;
        for(TileEntity tile:craft.view.tiles.values()){
            if(!(tile instanceof GearTileEntity)||!craft.structure.isActive(tile.getPos()))continue;
            GearTileEntity gear=(GearTileEntity)tile;
            if(gear.isController()&&gear.isLandingAssembly()&&!gear.landingDeployed()
                    &&!gear.foldedWheelSupport(gear.progress()))return false;
        }
        return true;
    }
    /** Move ordinary craft cells into the arm's retained snapshot once, before its first animated step. */
    private static boolean captureAttachment(EntityGroundVehicle craft){
        for(TileEntity raw:new ArrayList<TileEntity>(craft.view.tiles.values()))if(raw instanceof GearTileEntity&&craft.structure.isActive(raw.getPos())){
            GearTileEntity arm=(GearTileEntity)raw;if(!arm.isOperational()||arm.isLandingAssembly()||arm.isFixedMount())continue;
            if(!arm.validateParkingHoldInstalled())continue;arm.input();if(arm.parkingHeld())continue;if(arm.latchRetractionStroke())craft.signals.persist();if(arm.nextProgress()==arm.progress())continue;
            com.vandorlabs.gear.ArmPayload payload=arm.payload();
            if(payload!=null&&!payload.materialized())continue;
            try{
                craft.signals.persist();VehicleStructure source=craft.structure;
                if(payload==null)payload=com.vandorlabs.gear.ArmPayload.discover(arm,null);
                if(payload!=null&&payload.materialized())payload=payload.snapshotPlaced(arm,source);
                if(payload==null&&arm.hasStoredSections()){
                    if(arm.storedSectionCells().isEmpty())throw new IllegalArgumentException("Stored arm sections are unavailable");
                    List<VehicleStructure.Cell> next=new ArrayList<>();for(VehicleStructure.Cell cell:craft.structure.cells){if(cell.pos.equals(arm.getPos())){NBTTagCompound data=arm.currentData(cell.tileData());data.removeTag("ArmStoredSections");next.add(new VehicleStructure.Cell(cell.pos,cell.state,data));}else next.add(cell);}
                    for(VehicleStructure.Cell cell:arm.storedSectionCells()){BlockPos at=arm.getPos().add(cell.pos);if(craft.structure.at(at)!=null)throw new IllegalArgumentException("Clear the arm section before extending");next.add(new VehicleStructure.Cell(at,cell.state,VehicleTileData.translated(cell.tileData(),arm.getPos())));}
                    VehicleStructureEdits.install(craft,next,"Arm sections");return true;
                }
                if(payload==null||!payload.materialized())continue;
                if(VehicleArmCouplers.runtime()&&!payload.blocks.couplers.isEmpty()&&capturePeers(craft,arm.getPos()))return true;
                ArmPayload captured=payload.capturedCopy();UUID firstScope=null;
                if(VehicleArmCouplers.runtime()&&!payload.blocks.couplers.isEmpty()){
                    VehicleArmCouplers.Snapshot observed=VehicleArmCouplers.observe(craft);VehicleArmCouplerPairs.Snapshot pairs=VehicleArmCouplerPairs.discoverForParking(observed);
                    if(pairs.pairs.isEmpty()){
                        if(craft.couplerAssociationGeneration()!=null)VehicleArmOrphanCapture.require(craft,arm,captured,observed);
                        else {craft.structure.requireCouplerScope(null);firstScope=UUID.randomUUID();Map<BlockPos,NBTTagCompound> proofs=new LinkedHashMap<>();
                            for(VehicleStructure.Cell head:captured.blocks.couplers)proofs.put(head.pos,com.vandorlabs.coupler.CouplerAssociationData.chosenPatch(head.tileData(),craft.getUniqueID(),firstScope,com.vandorlabs.coupler.CouplerAssociation.Boundary.NEW_HEAD_INSTALLATION,true,false));
                            captured=captured.withCouplerAssociations(proofs);
                        }
                    }
                }
                Set<BlockPos> removed=payload.placedCells(arm);List<VehicleStructure.Cell> next=new ArrayList<>();
                for(VehicleStructure.Cell cell:craft.structure.cells){
                    if(removed.contains(cell.pos))continue;
                    if(cell.pos.equals(arm.getPos())){NBTTagCompound tag=arm.currentData(cell.tileData());tag.setTag("ArmPayload",captured.write());tag.removeTag("ArmStoredSections");next.add(new VehicleStructure.Cell(cell.pos,cell.state,tag));}
                    else next.add(cell);
                }
                for(VehicleStructure.Cell cell:arm.storedSectionCells()){BlockPos at=arm.getPos().add(cell.pos);if(craft.structure.at(at)!=null&&!removed.contains(at))throw new IllegalArgumentException("Clear the arm section before extending");next.add(new VehicleStructure.Cell(at,cell.state,VehicleTileData.translated(cell.tileData(),arm.getPos())));}
                if(firstScope==null)VehicleStructureEdits.install(craft,next,"Arm attachment");else VehicleStructureEdits.installFirstCouplerScope(craft,next,"Unpaired arm attachment",firstScope);return true;
            }catch(IllegalArgumentException denied){TileEntity installed=craft.view==null?null:craft.view.tiles.get(arm.getPos());if(installed instanceof GearTileEntity)((GearTileEntity)installed).captureBlocked(true);return true;}
        }
        return false;
    }
    /** Native peers leave Source together; a restart still owns the complete prior or complete captured snapshot. */
    private static boolean capturePeers(EntityGroundVehicle craft,BlockPos selected){
        VehicleArmCouplerPairs.Snapshot pairs=VehicleArmCouplerPairs.discoverForParking(VehicleArmCouplers.observe(craft));
        if(pairs.pairs.isEmpty())return false;
        VehicleArmCouplerPeers.Prepared prepared=VehicleArmCouplerPeers.prepare(craft,pairs);
        if(prepared.peers().isEmpty()||prepared.peers().size()==1&&!VehicleArmCouplers.hasPayloadHeads(craft.view))return false;
        boolean selectedPeer=false;for(VehicleArmCouplerPeers.Peer peer:prepared.peers())selectedPeer|=peer.root().equals(selected);if(!selectedPeer)return false;
        Map<BlockPos,ArmPayload> captures=new LinkedHashMap<>();Set<BlockPos> removed=new HashSet<>();
        for(VehicleArmCouplerPeers.Peer peer:prepared.peers()){
            GearTileEntity owner=(GearTileEntity)craft.view.tiles.get(peer.root());ArmPayload payload=peer.payload();
            for(BlockPos cell:payload.placedCells(owner))if(!removed.add(cell))throw new IllegalArgumentException("Peer capture ownership overlaps");
            captures.put(peer.root(),payload.capturedCopy());
        }
        List<VehicleStructure.Cell> cells=new ArrayList<>();
        for(VehicleStructure.Cell cell:craft.structure.cells){
            if(removed.contains(cell.pos))continue;ArmPayload payload=captures.get(cell.pos);
            if(payload==null)cells.add(cell);else {GearTileEntity owner=(GearTileEntity)craft.view.tiles.get(cell.pos);NBTTagCompound data=owner.currentData(cell.tileData());data.setTag("ArmPayload",payload.write());if(owner.progress()==1&&owner.assembly().kind()==com.vandorlabs.gear.core.GearTopology.FootKind.NONE)data.setBoolean("ArmRetractingStroke",true);data.removeTag("ArmStoredSections");cells.add(new VehicleStructure.Cell(cell.pos,cell.state,data));}
        }
        if(!prepared.recheck())throw new IllegalArgumentException("Peer capture Source changed before batch publication");
        VehicleStructureEdits.install(craft,cells,"Coupled arm attachments");return true;
    }
    public static void tick(EntityGroundVehicle craft){
        if(craft.view==null||craft.transferInProgress||craft.ownershipBlocked||!craft.couplerScopeReady()||VehicleCouplings.preparingArmRelease(craft))return;
        if(!craft.world.isRemote&&TaxiModularGear.tick(craft))return;
        if(!craft.world.isRemote&&captureAttachment(craft))return;
        Map<BlockPos,Double> desired=new LinkedHashMap<>();Set<BlockPos> notify=new LinkedHashSet<>();VehiclePose pose=new VehiclePose(craft.posX,craft.posY,craft.posZ,craft.rotationYaw);
        Map<BlockPos,Correction> corrected=craft.world.isRemote?corrections.get(craft):null;
        for(TileEntity raw:craft.view.tiles.values())if(raw instanceof GearTileEntity&&craft.structure.isActive(raw.getPos())){GearTileEntity gear=(GearTileEntity)raw;if(!gear.isOperational()||gear.taxiPhase()==1)continue;double before=gear.progress();
            if(!gear.validateParkingHoldInstalled())continue;if(!craft.world.isRemote)gear.input();if(gear.parkingHeld())continue;
            if(!craft.world.isRemote&&!craft.hover&&!craft.flying()&&gear.isLandingAssembly()&&gear.isSwingArmController()&&gear.landingAnglesVersion()==1){int safe=gear.taxiSafeTarget();if(safe>=0&&gear.target()!=(safe==1)){gear.target(safe==1);notify.add(gear.getPos());}}if(!craft.world.isRemote&&gear.latchRetractionStroke())craft.signals.persist();// Carried motion packets publish the actual phase, not a predicted analog endpoint.
            boolean authoritativeOnly=craft.world.isRemote&&gear.analogDeployment()&&gear.triggerMode!=0&&gear.supportsAnalogDeployment();
            double next=gear.couplerPassive()||authoritativeOnly?before:gear.nextProgress();
            if(craft.world.isRemote&&craft.articulation.constrainsArm(gear.getPos()))next=before;
            if(craft.world.isRemote){Correction correction=corrected==null?null:corrected.get(gear.getPos());if(correction!=null&&correction.revision==gear.motionRevision()&&correction.current(craft,gear.getPos()))next=correction.progress;else if(gear.motionBlocked())next=before;}
            if(gear.isLandingAssembly()&&!craft.hover&&!craft.flying()){
                if(gear.uprightSideWheelAt(before)){
                    if(!craft.world.isRemote&&gear.target()!=(before==1))gear.target(before==1);
                    next=before;
                }
                else if(gear.isSwingArmController()&&gear.landingAnglesVersion()==1){if(!gear.landingEndpoints().uprightAt(gear.target()?1:0))next=before;}
                else if(next<before&&(!craft.world.isRemote||gear.taxiPhase()<0))next=before;
            }
            if(craft.world.isRemote&&gear.taxiPhase()>=0&&!gear.target()){double maximum=gear.pose(0).footOffsetY(),rise=gear.taxiAmount();if(maximum>0){double smooth=Math.max(0,Math.min(1,1-rise/maximum));double endpoint=.5-Math.sin(Math.asin(1-2*smooth)/3);next=Math.max(endpoint,next);}}
            if(next==before){gear.captureProgress(before);continue;}
            if(!craft.world.isRemote){List<AxisAlignedBB> old=GearGeometry.boxes(gear,before),after=GearGeometry.boxes(gear,next);boolean blocked=false,constrained=craft.articulation.constrainsArm(gear.getPos());
                for(int i=0;i<after.size()&&!blocked;i++){if(old.get(i).equals(after.get(i))||after.get(i).getAverageEdgeLength()==0)continue;AxisAlignedBB swept=GearGeometry.swept(gear,i,old.get(i),after.get(i),before,next);
                    if(!constrained&&!GearGeometry.foreign(craft.view,gear,swept).isEmpty()){blocked=true;break;}
                    AxisAlignedBB at=pose.world(swept,craft.structure.bounds.maxX/2,craft.structure.bounds.maxZ/2);
                    if(!craft.world.isAreaLoaded(new BlockPos(at.minX,at.minY,at.minZ),new BlockPos(at.maxX,at.maxY,at.maxZ),false)||!craft.world.getCollisionBoxes(craft,at).isEmpty())blocked=true;
                }if(gear.captureBlocked(blocked))notify.add(gear.getPos());
                if(blocked){gear.captureProgress(before);continue;}
            }
            desired.put(gear.getPos(),next);
        }
        if(!notify.isEmpty())com.vandorlabs.network.MessageGearMotion.send(craft,notify);
        if(desired.isEmpty())return;if(!craft.articulation.fitArmPoses(desired))return;Map<BlockPos,Double> geometry=new LinkedHashMap<>(desired);
        if(!craft.collisionCache.readyForCanopyPose(craft.view,geometry))return;
        if(!craft.world.isRemote)for(Map.Entry<BlockPos,Double> entry:desired.entrySet()){GearTileEntity gear=(GearTileEntity)craft.view.getTileEntity(entry.getKey());List<AxisAlignedBB> before=new ArrayList<>(),after=new ArrayList<>();for(AxisAlignedBB box:GearGeometry.boxes(gear,gear.progress()))before.add(pose.world(box,craft.structure.bounds.maxX/2,craft.structure.bounds.maxZ/2));for(AxisAlignedBB box:GearGeometry.boxes(gear,entry.getValue()))after.add(pose.world(box,craft.structure.bounds.maxX/2,craft.structure.bounds.maxZ/2));GearGeometry.pushEntities(craft.world,before,after,craft);}
        for(Map.Entry<BlockPos,Double> entry:desired.entrySet())((GearTileEntity)craft.view.getTileEntity(entry.getKey())).captureProgress(entry.getValue());
        Set<BlockPos> reconfigured=Collections.emptySet();for(BlockPos at:desired.keySet()){GearTileEntity gear=(GearTileEntity)craft.view.getTileEntity(at);if(gear.finishCapturedAngleAdjustment()){if(reconfigured.isEmpty())reconfigured=new HashSet<>();reconfigured.add(at);reconfigured.addAll(gear.members());}}
        craft.articulation.armPosesCommitted();
        if(craft.world.isRemote)corrections.remove(craft);
        List<VehicleStructure.Cell> cells=new ArrayList<>();for(VehicleStructure.Cell cell:craft.structure.cells)cells.add(reconfigured.contains(cell.pos)?new VehicleStructure.Cell(cell.pos,cell.state,((GearTileEntity)craft.view.getTileEntity(cell.pos)).currentData(cell.tileData())):desired.containsKey(cell.pos)?cell.withGearPose((GearTileEntity)craft.view.getTileEntity(cell.pos)):cell);
        craft.updateCanopies(new VehicleStructure(cells,craft.structure.seat,craft.structure.facing,craft.structure.gearCount),true);
        if(!craft.world.isRemote)com.vandorlabs.network.MessageGearMotion.send(craft,desired.keySet());
    }
}
