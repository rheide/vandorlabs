package com.vandorlabs.vehicle;

import com.vandorlabs.coupler.*;
import java.util.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Loaded-only, bounded discovery. Input changes propose an ownership transfer, never a partial cut. */
@Mod.EventBusSubscriber(modid="vandorlabs")
public final class VehicleCouplings {
    private static final Map<EntityGroundVehicle,Job> JOBS=new IdentityHashMap<>();
    private static final Map<EntityGroundVehicle,BlockPos> RELEASE=new WeakHashMap<>();
    public static void requestRelease(EntityGroundVehicle craft,BlockPos at){if(craft!=null){if(VehicleArmReleaseRuntime.requestNative(craft,at))return;RELEASE.put(craft,at.toImmutable());wake(craft);}}
    public static void requestRelease(EntityGroundVehicle craft,VehicleArmCouplers.Address at){VehicleArmReleaseRuntime.request(craft,at);}
    public static boolean preparingArmRelease(EntityGroundVehicle craft){return VehicleArmReleaseRuntime.preparing(craft);}
    static void pollArmReleaseInputs(EntityGroundVehicle craft){VehicleArmReleaseRuntime.pollInputs(craft);}
    static void delayArmRelease(EntityGroundVehicle craft){NEXT.put(craft,craft.world.getTotalWorldTime()+20);}
    static void releaseControlsChanged(EntityGroundVehicle craft){VehicleArmReleaseRuntime.controlChanged(craft);}
    private static final Map<EntityGroundVehicle,Long> NEXT=new WeakHashMap<>();
    public static void wake(EntityGroundVehicle craft){if(craft!=null)NEXT.remove(craft);}
    private static final class Job {
        final EntityGroundVehicle craft;final EntityPlayerMP actor;final BlockPos primary;final VehicleStructure before,proposed;final VehicleScan scan;VehicleScan retainedVehicle,detachedVehicle;final boolean attach;final double x,y,z;final float yaw;
        Job(EntityGroundVehicle craft,EntityPlayerMP actor,BlockPos primary,VehicleStructure proposed,VehicleScan scan,boolean attach){this.craft=craft;this.actor=actor;this.primary=primary;before=craft.structure;this.proposed=proposed;this.scan=scan;this.attach=attach;x=craft.posX;y=craft.posY;z=craft.posZ;yaw=craft.rotationYaw;}
    }
    public static boolean matching(IBlockState a,IBlockState b){return a.getBlock() instanceof BlockCoupler&&b.getBlock() instanceof BlockCoupler&&a.getValue(BlockCoupler.FACING)==b.getValue(BlockCoupler.FACING).getOpposite()&&Math.abs(BlockCoupler.couplingHeight(a)-BlockCoupler.couplingHeight(b))<1e-6;}
    /** A carried pair stays physically latched until the parked-section transaction can commit. */
    public static boolean hasPair(EntityGroundVehicle craft,BlockPos pos){if(craft==null||craft.structure==null)return false;if(craft.articulation.capturedPair(pos))return true;VehicleStructure.Cell cell=craft.structure.at(pos);if(cell==null||!(cell.state.getBlock() instanceof BlockCoupler))return false;VehicleStructure.Cell other=craft.structure.at(pos.offset(cell.state.getValue(BlockCoupler.FACING)));return other!=null&&matching(cell.state,other.state);}
    public static boolean pairedClosed(EntityGroundVehicle craft,BlockPos at){if(craft==null||!hasPair(craft,at))return false;if(craft.articulation.capturedPair(at))return craft.articulation.capturedClosed(at);VehicleStructure.Cell cell=craft.structure.at(at);VehicleStructure.Cell other=cell==null?null:craft.structure.at(at.offset(cell.state.getValue(BlockCoupler.FACING)));return cell!=null&&other!=null&&cell.state.getValue(BlockCoupler.LOCKED)&&other.state.getValue(BlockCoupler.LOCKED);}
    private static TileCoupler tile(EntityGroundVehicle craft,BlockPos at){TileEntity raw=craft.view.getTileEntity(at);return raw instanceof TileCoupler?(TileCoupler)raw:null;}
    public static EntityPlayerMP authorizer(EntityGroundVehicle craft){
        VehicleCouplingPlan.require(craft!=null&&craft.world instanceof WorldServer&&!craft.isDead&&!craft.ownershipBlocked&&!craft.transferInProgress,"Vehicle automation is unavailable during transfer");WorldServer world=(WorldServer)craft.world;
        VehicleCouplingPlan.require(!craft.flying()&&!craft.takeoffRoll(),"Land the craft before changing its Coupler connections.");
        if(craft.getControllingPassenger() instanceof EntityPlayerMP){EntityPlayerMP driver=(EntityPlayerMP)craft.getControllingPassenger();if(active(driver,world)){craft.recordCouplingActor(driver);return driver;}}
        EntityPlayerMP actor=craft.couplingActor()==null?null:world.getMinecraftServer().getPlayerList().getPlayerByUUID(craft.couplingActor());
        VehicleCouplingPlan.require(active(actor,world),"Drive the vehicle or open its Coupler dialog to authorize automation in this dimension");return actor;
    }
    private static boolean active(EntityPlayerMP actor,WorldServer world){return actor!=null&&actor.world==world&&!actor.isDead&&!actor.isSpectator()&&actor.connection!=null&&actor.connection.netManager.isChannelOpen();}
    private static EntityPlayerMP actor(EntityGroundVehicle craft,TileCoupler ignored){return authorizer(craft);}
    private static void status(EntityGroundVehicle craft,BlockPos at,String text){TileCoupler tile=craft.view==null?null:tile(craft,at);if(tile!=null)tile.status(text);}
    private static void start(EntityGroundVehicle craft){
        if(craft.structure==null||craft.view==null||craft.isDead||craft.ownershipBlocked||craft.transferInProgress||VehicleCouplingTransfer.busy(craft)||craft.flying()||craft.takeoffRoll())return;
        if(craft.cruise.orbit()&&!craft.withinOrbitBuildBand()){
            BlockPos requested=RELEASE.remove(craft);
            if(requested!=null)status(craft,requested,"Bring the whole craft into orbit Y=0–255 before releasing a section");
            return;
        }
        if(VehicleArmReleaseRuntime.start(craft))return;
        BlockPos release=null;List<BlockPos> candidates=new ArrayList<>();
        for(VehicleStructure.Cell cell:craft.structure.couplers){TileCoupler tile=tile(craft,cell.pos);if(tile==null)continue;tile.sample();
            if(hasPair(craft,cell.pos)){TileCoupler other=tile(craft,cell.pos.offset(cell.state.getValue(BlockCoupler.FACING)));if(other!=null&&(!tile.requested()||!other.requested())&&(cell.state.getValue(BlockCoupler.LOCKED)&&craft.structure.at(other.getPos()).state.getValue(BlockCoupler.LOCKED)))release=cell.pos;}
            else if(tile.requested())candidates.add(cell.pos);
        }
        BlockPos selected=RELEASE.get(craft);if(selected!=null){if(hasPair(craft,selected)){TileCoupler a=tile(craft,selected),b=tile(craft,selected.offset(craft.structure.at(selected).state.getValue(BlockCoupler.FACING)));if(a!=null&&b!=null&&(!a.requested()||!b.requested()))release=selected;else RELEASE.remove(craft);}else RELEASE.remove(craft);}
        if(release!=null){try{
            TileCoupler source=tile(craft,release);EntityPlayerMP actor=actor(craft,source);VehicleCouplingPlan.require(craft.stopped(),"Stop the vehicle before detaching; section remains attached");status(craft,release,"Checking separated vehicle validity; section remains attached");craft.signals.persist();
            List<VehicleStructure.Cell> cells=new ArrayList<>();for(VehicleStructure.Cell cell:craft.structure.cells){IBlockState state=cell.state;net.minecraft.nbt.NBTTagCompound data=retainedReleaseInput(craft,release,cell);if(state.getBlock() instanceof BlockCoupler&&hasPair(craft,cell.pos)){TileCoupler coupler=tile(craft,cell.pos);VehicleStructure.Cell chosen=craft.structure.at(release);BlockPos other=release.offset(chosen.state.getValue(BlockCoupler.FACING));if(cell.pos.equals(release)||cell.pos.equals(other))state=state.withProperty(BlockCoupler.LOCKED,coupler!=null&&coupler.requested());}cells.add(new VehicleStructure.Cell(cell.pos,state,data));}
            VehicleStructure proposed=new VehicleStructure(cells,craft.structure.seat,craft.structure.facing,craft.structure.gearCount);VehicleWorld view=new VehicleWorld(craft.world,proposed,VehicleArmCouplerNativeRelease.scope(craft));view.hover=craft.hover;BlockPos controller=craft.structure.controller()==null?craft.structure.seat:craft.structure.controller().pos;
            JOBS.put(craft,new Job(craft,actor,release,proposed,VehicleScan.attachment(view,controller,Collections.emptySet()),false));
        }catch(Exception failure){status(craft,release,failure.getMessage());}return;}
        if(candidates.isEmpty())return;
        int turns;BlockPos origin;
        try{
            turns=VehicleRotation.turns(craft.rotationYaw);
            VehicleStructure source=craft.structure;
            int width=(int)source.bounds.maxX,depth=(int)source.bounds.maxZ;
            int turnedWidth=(turns&1)==0?width:depth,turnedDepth=(turns&1)==0?depth:width;
            origin=new BlockPos(Math.round(craft.posX+width/2D-turnedWidth/2D),Math.round(craft.posY),Math.round(craft.posZ+depth/2D-turnedDepth/2D));
        }catch(Exception unavailable){for(BlockPos at:candidates)status(craft,at,unavailable.getMessage());return;}
        for(BlockPos at:candidates)try{
            VehicleStructure source=craft.structure;VehicleStructure.Cell candidate=source.at(at);
            if(candidate==null||!(candidate.state.getBlock() instanceof BlockCoupler))continue;
            BlockPos local=VehicleRotation.cell(at,(int)source.bounds.maxX,(int)source.bounds.maxZ,turns);
            IBlockState probe=candidate.state.withProperty(BlockCoupler.FACING,net.minecraft.util.Rotation.values()[turns].rotate(candidate.state.getValue(BlockCoupler.FACING)));
            BlockPos neighbor=origin.add(local).offset(probe.getValue(BlockCoupler.FACING));WorldServer world=(WorldServer)craft.world;
            VehicleCouplingPlan.require(world.isBlockLoaded(neighbor,false),"Load the opposing coupler and world section");IBlockState other=world.getBlockState(neighbor);if(!(other.getBlock() instanceof BlockCoupler)){status(craft,at,"Waiting for an opposing world-block coupler");continue;}
            if(!matching(probe,other)){status(craft,at,"Align opposing coupler faces and slab heights");continue;}
            TileCoupler sourceTile=tile(craft,at);EntityPlayerMP actor=actor(craft,sourceTile);craft.signals.persist();VehicleCouplingPlan.Alignment alignment=new VehicleCouplingPlan.Alignment(craft,craft.structure);
            IBlockState state=alignment.placed.at(local).state;neighbor=alignment.origin.add(local).offset(state.getValue(BlockCoupler.FACING));
            VehicleCouplingPlan.require(world.isBlockLoaded(neighbor,false),"Load the opposing coupler and world section");other=world.getBlockState(neighbor);
            VehicleCouplingPlan.require(matching(state,other),"Align opposing coupler faces and slab heights");TileEntity raw=world.getTileEntity(neighbor);VehicleCouplingPlan.require(raw instanceof TileCoupler,"Opposing coupler data is unavailable");((TileCoupler)raw).sample();VehicleCouplingPlan.require(((TileCoupler)raw).requested(),"Activate both opposing couplers before joining");
            status(craft,at,"Scanning the opposing world section");craft.signals.persist();Set<BlockPos> excluded=new HashSet<>();for(VehicleStructure.Cell cell:craft.structure.cells)excluded.add(alignment.worldCell(craft.structure,cell.pos));
            JOBS.put(craft,new Job(craft,actor,at,null,VehicleScan.attachment(world,neighbor,excluded),true));return;
        }catch(Exception failure){status(craft,at,failure.getMessage());}
    }
    /** Replay only the existing authorized cleanup; never use arbitrary proposed fields as a preimage. */
    static VehicleStructure nativeReleasePreimage(EntityGroundVehicle craft,BlockPos release){
        List<VehicleStructure.Cell> cells=new ArrayList<>();for(VehicleStructure.Cell cell:craft.structure.cells)cells.add(new VehicleStructure.Cell(cell.pos,cell.state,retainedReleaseInput(craft,release,cell)));
        return new VehicleStructure(cells,craft.structure.seat,craft.structure.facing,craft.structure.gearCount);
    }
    static net.minecraft.nbt.NBTTagCompound retainedReleaseInput(EntityGroundVehicle craft,BlockPos release,VehicleStructure.Cell cell){
        net.minecraft.nbt.NBTTagCompound data=cell.tileData();
        if(!release.equals(RELEASE.get(craft))||!(cell.state.getBlock() instanceof BlockCoupler)||!hasPair(craft,cell.pos))return data;
        VehicleStructure.Cell chosen=craft.structure.at(release);if(chosen==null||!(chosen.state.getBlock() instanceof BlockCoupler))throw new IllegalArgumentException("Selected release preimage unavailable");
        BlockPos mate=release.offset(chosen.state.getValue(BlockCoupler.FACING));if(cell.pos.equals(release)||cell.pos.equals(mate))return data;
        TileCoupler coupler=tile(craft,cell.pos);VehicleStructure.Cell partner=craft.structure.at(cell.pos.offset(cell.state.getValue(BlockCoupler.FACING)));
        if(coupler!=null&&coupler.manualReleaseRequested()&&cell.state.getValue(BlockCoupler.LOCKED)&&partner!=null&&partner.state.getValue(BlockCoupler.LOCKED)){
            if(data==null)throw new IllegalArgumentException("Kept Coupler input preimage unavailable");
            data.setBoolean("CouplerManualRequested",true);data.setBoolean("CouplerRequested",true);data.setString("CouplerStatus","Ready");
        }
        return data;
    }
    private static void physical(EntityGroundVehicle craft,VehicleStructure proposed){for(VehicleStructure.Cell cell:proposed.cells)if(cell.state.getBlock() instanceof BlockCoupler){TileCoupler coupler=tile(craft,cell.pos);if(coupler!=null)craft.signals.couplerState(coupler,cell.state.getValue(BlockCoupler.LOCKED));}}
    public static void tick(WorldServer world){
        for(EntityGroundVehicle craft:new ArrayList<>(VehicleLookup.loaded(world))){if(JOBS.containsKey(craft)||VehicleArmReleaseRuntime.hasJob(craft)||world.getTotalWorldTime()<NEXT.getOrDefault(craft,0L))continue;NEXT.put(craft,world.getTotalWorldTime()+20);start(craft);}
        VehicleArmReleaseRuntime.tick(world);
        int budget=1024;Iterator<Map.Entry<EntityGroundVehicle,Job>> iterator=JOBS.entrySet().iterator();
        while(iterator.hasNext()&&budget>0){Job job=iterator.next().getValue();if(job.craft.world!=world)continue;budget-=256;
            try{
                EntityGroundVehicle craft=job.craft;VehicleCouplingPlan.require(!craft.isDead&&!craft.ownershipBlocked&&!craft.transferInProgress&&job.actor.world==world&&!job.actor.isDead&&!job.actor.isSpectator(),"Coupling authorization changed; section retained");craft.signals.persist();VehicleCouplingPlan.require(craft.structure.write().equals(job.before.write())&&craft.posX==job.x&&craft.posY==job.y&&craft.posZ==job.z&&craft.rotationYaw==job.yaw,"Vehicle moved or its blocks, inputs or inventory changed; retrying");
                if(!job.scan.step(256))continue;if(job.scan.error!=null)throw new IllegalArgumentException(job.scan.error);
                if(!job.attach&&job.scan.result.cells.size()==job.before.cells.size()){iterator.remove();physical(craft,job.proposed);RELEASE.remove(craft);status(craft,job.primary,"Released coupler; section remains joined through another connection");continue;}
                if(!job.attach&&job.retainedVehicle==null){Set<BlockPos> kept=new HashSet<>();for(VehicleStructure.Cell cell:job.scan.result.cells)kept.add(cell.pos.add(job.scan.origin));BlockPos seat=null,controller=null;for(VehicleStructure.Cell cell:job.proposed.cells)if(!kept.contains(cell.pos)){if(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockPilotSeat&&!cell.state.getValue(com.vandorlabs.blocks.BlockPilotSeat.UPPER)&&seat==null)seat=cell.pos;if(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockVehicleController&&controller==null)controller=cell.pos;}
                    if(seat!=null&&controller!=null&&!craft.cruise.orbit()){VehicleWorld view=new VehicleWorld(world,job.proposed,VehicleArmCouplerNativeRelease.scope(craft));view.hover=craft.hover;job.retainedVehicle=new VehicleScan(view,craft.structure.seat);job.detachedVehicle=new VehicleScan(view,controller);continue;}
                }
                if(job.retainedVehicle!=null){boolean left=job.retainedVehicle.step(128),right=job.detachedVehicle.step(128);if(!left||!right){continue;}VehicleCouplingPlan.require(job.retainedVehicle.result!=null&&job.detachedVehicle.result!=null,"Both halves must remain valid vehicles: "+(job.retainedVehicle.error!=null?job.retainedVehicle.error:job.detachedVehicle.error));}
                iterator.remove();VehicleCouplingPlan plan=job.attach?VehicleCouplingPlan.attach(craft,job.actor,job.primary,job.scan):job.retainedVehicle!=null?VehicleCouplingPlan.split(craft,job.actor,job.primary,job.proposed,job.retainedVehicle,job.detachedVehicle):VehicleCouplingPlan.detach(craft,job.actor,job.primary,job.proposed,job.scan);
                VehicleCouplingTransfer.submit(job.actor,plan,()->{RELEASE.remove(craft);status(craft,plan.afterPrimary,plan.attaching?"World section attached":plan.split!=null?"Separated into two vehicles":"Section safely restored as world blocks");},failure->{RELEASE.remove(craft);status(craft,job.primary,"Coupling recovery: "+failure.getMessage());});
            }catch(Exception failure){if(JOBS.get(job.craft)==job)iterator.remove();status(job.craft,job.primary,"Section retained: "+failure.getMessage());}
        }
    }
    @SubscribeEvent public static void tick(TickEvent.WorldTickEvent event){if(event.phase==TickEvent.Phase.END&&event.world instanceof WorldServer)tick((WorldServer)event.world);}
    @SubscribeEvent public static void unload(net.minecraftforge.event.world.WorldEvent.Unload event){VehicleArmReleaseRuntime.unload(event.getWorld());JOBS.entrySet().removeIf(e->e.getKey().world==event.getWorld());NEXT.keySet().removeIf(e->e.world==event.getWorld());RELEASE.keySet().removeIf(e->e.world==event.getWorld());}
    private VehicleCouplings(){}
}
