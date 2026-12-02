package com.vandorlabs.vehicle;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Write-ahead rollback record; chunk and entity writes are flushed before retiring it.
 * Transfers bypass break callbacks, which otherwise drop inventories and dismantle owned cells. */
public final class VehicleTransfer {
    @FunctionalInterface interface Action {void run()throws Exception;}
    private static final boolean REUSE_ASSEMBLY_PREFLIGHT=!Boolean.getBoolean("vandorlabs.legacyAssemblyPreflight");
    private static final ThreadPoolExecutor IO=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<Runnable>(16),r->{Thread t=new Thread(r,"Vandor transfer persistence");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    private static final Map<WorldServer,ArrayDeque<Work>> WORK=new WeakHashMap<>();
    private static final Map<TileEntity,Integer> PAUSED_TILES=new IdentityHashMap<>();
    private static final ThreadLocal<Work> ACTIVE=new ThreadLocal<>();
    private static final ThreadLocal<UpdateBatch> EXTERNAL_UPDATES=new ThreadLocal<>();
    /** Other durable transfers share the same bounded lighting and notification implementation. */
    public static final class UpdateBatch {
        private final ArrayDeque<BlockUpdates> updates=new ArrayDeque<>();
        public AutoCloseable collect(){UpdateBatch previous=EXTERNAL_UPDATES.get();EXTERNAL_UPDATES.set(this);return ()->{if(previous==null)EXTERNAL_UPDATES.remove();else EXTERNAL_UPDATES.set(previous);};}
        public void clear(){updates.clear();}
        public boolean step(){long deadline=System.nanoTime()+2_000_000L;while(!updates.isEmpty()){if(updates.peek().step(deadline))updates.remove();if(System.nanoTime()>=deadline)break;}return updates.isEmpty();}
    }
    /** A preflight pass yields before any mutation. The commit pass revalidates live state. */
    private static final class Deferred extends RuntimeException {private Deferred(){super(null,null,false,false);}}
    private static final Deferred DEFERRED=new Deferred();
    /** Inspection and receipt-bound installation have distinct immutable inputs. */
    private static final class GeometryWork {
        final VehicleStructure source;final VehicleWorld.CouplerScope scope;final VehiclePreparation preparation;
        VehicleCollision geometry;
        GeometryWork(World world,VehicleStructure source,VehicleWorld.CouplerScope scope,boolean explicit){this.source=source;this.scope=scope;preparation=new VehiclePreparation(explicit?new VehicleWorld(world,source,scope):new VehicleWorld(world,source));}
        boolean poll()throws Exception{if(geometry==null)geometry=preparation.poll();return geometry!=null;}
        void cancel(){preparation.cancel();}
    }
    private static final class Work {
        final WorldServer world;final Action action;final java.util.function.Consumer<Exception> failed;
        VehicleStructure validationSource;GeometryWork inspectionGeometry,assemblyGeometry;
        VehicleWorld validationView;boolean validationComplete;int validationBuilds,validationReuses;
        EntityGroundVehicle assembled,held;
        UUID assemblyOwner;VehicleArmCouplerNativeReceipt.Prepared assemblyReceipt;
        VehicleStructure assemblyOriginal;BlockPos assemblyOrigin;
        VehicleStructure beforeStructure;VehicleCollision beforeCollision;
        NBTTagCompound undo;VehicleOwnership.Update ownership;Path journal;
        Future<?> io;boolean journalReady,committed,retiring,aborting,rolledBack,rollbackNotice,mutated;
        TransferCheckpoint checkpoint;boolean checkpointReady;
        final ArrayDeque<BlockUpdates> updates=new ArrayDeque<>();
        final java.util.List<net.minecraft.entity.item.EntityPainting> paintings=new java.util.ArrayList<>();
        com.vandorlabs.tiles.TileEntityVehicleController indicator;
        final Set<TileEntity> pausedTiles=Collections.newSetFromMap(new IdentityHashMap<TileEntity,Boolean>());
        Work(WorldServer world,Action action,java.util.function.Consumer<Exception> failed){this.world=world;this.action=action;this.failed=failed;}
    }
    static void submit(WorldServer world,Action action,java.util.function.Consumer<Exception> failed){
        submit(world,null,null,action,failed);
    }
    /** Capture-time ticking is suspended only for this assembly's source tiles. */
    static void submit(WorldServer world,VehicleStructure source,BlockPos origin,Action action,java.util.function.Consumer<Exception> failed){
        ArrayDeque<Work> queue=WORK.computeIfAbsent(world,k->new ArrayDeque<>());
        if(queue.size()>=16){failed.accept(new IOException("Vehicle transfer queue is full; try again."));return;}
        Work work=new Work(world,action,failed);
        if(source!=null&&source.controller()!=null){BlockPos at=origin.add(source.controller().pos);if(world.isBlockLoaded(at)){TileEntity raw=world.getTileEntity(at);if(raw instanceof com.vandorlabs.tiles.TileEntityVehicleController){work.indicator=(com.vandorlabs.tiles.TileEntityVehicleController)raw;work.indicator.setConverting(true);}}}
        if(source!=null)for(VehicleStructure.Cell cell:source.cells){BlockPos pos=origin.add(cell.pos);
            if(!world.isBlockLoaded(pos))continue;TileEntity tile=world.getTileEntity(pos);
            if(tile instanceof net.minecraft.util.ITickable&&work.pausedTiles.add(tile))PAUSED_TILES.put(tile,PAUSED_TILES.getOrDefault(tile,0)+1);
        }
        if(!work.pausedTiles.isEmpty())world.tickableTileEntities.removeIf(work.pausedTiles::contains);
        queue.add(work);
    }
    /** Short-lived scan lease, handed over to the durable transfer before release. */
    static final class SourceHold implements AutoCloseable {
        private final World world;private final Set<TileEntity> tiles=Collections.newSetFromMap(new IdentityHashMap<TileEntity,Boolean>());
        SourceHold(World world,VehicleStructure source,BlockPos origin){
            this.world=world;
            // Discovery spans ticks: a source chunk may have unloaded since it
            // was scanned. Gather successfully before publishing any leases.
            for(VehicleStructure.Cell cell:source.cells){
                BlockPos at=origin.add(cell.pos);
                if(!world.isBlockLoaded(at))throw new IllegalArgumentException("Vehicle source chunk unloaded during inspection");
                TileEntity tile=world.getTileEntity(at);if(tile instanceof net.minecraft.util.ITickable)tiles.add(tile);
            }
            for(TileEntity tile:tiles)PAUSED_TILES.put(tile,PAUSED_TILES.getOrDefault(tile,0)+1);
            world.tickableTileEntities.removeIf(tiles::contains);
        }
        public void close(){for(TileEntity tile:tiles){int remaining=PAUSED_TILES.getOrDefault(tile,1)-1;if(remaining>0){PAUSED_TILES.put(tile,remaining);continue;}PAUSED_TILES.remove(tile);if(!tile.isInvalid()&&world.isBlockLoaded(tile.getPos())&&world.getTileEntity(tile.getPos())==tile&&!world.tickableTileEntities.contains(tile))world.tickableTileEntities.add(tile);}tiles.clear();}
    }
    private static final Map<WorldServer,List<VehicleRecoveryArea>> CONFLICTS=new WeakHashMap<>();
    private static final Set<WorldServer> UNKNOWN=Collections.newSetFromMap(new WeakHashMap<WorldServer,Boolean>());
    private static final Set<WorldServer> RECOVER_NEXT=Collections.newSetFromMap(new WeakHashMap<WorldServer,Boolean>());
    static void unload(WorldServer world){
        CONFLICTS.remove(world);UNKNOWN.remove(world);RECOVER_NEXT.remove(world);
        ArrayDeque<Work> queue=WORK.remove(world);if(queue==null)return;
        // Do not wait for disk on unload. An unfinished durable record is recovered
        // on the next load, including a write already queued on the I/O worker.
        for(Work work:queue)release(work);
    }
    static boolean busy(WorldServer world){ArrayDeque<Work> queue=WORK.get(world);return queue!=null&&!queue.isEmpty();}
    static boolean waitingForPersistence(WorldServer world){ArrayDeque<Work> queue=WORK.get(world);Work work=queue==null?null:queue.peek();return work!=null&&work.undo!=null&&work.io!=null&&!work.io.isDone();}
    static VehicleCollision geometry(World world,VehicleStructure structure){return geometry(world,structure,null,false);}
    private static VehicleCollision geometry(World world,VehicleStructure structure,VehicleWorld.CouplerScope scope){return geometry(world,structure,scope,true);}
    private static VehicleCollision geometry(World world,VehicleStructure structure,VehicleWorld.CouplerScope scope,boolean explicit){
        Work work=ACTIVE.get();if(work==null)return new VehicleCollision(explicit?new VehicleWorld(world,structure,scope):new VehicleWorld(world,structure));
        GeometryWork prepared=explicit?work.assemblyGeometry:work.inspectionGeometry;
        if(prepared==null){prepared=new GeometryWork(world,structure,scope,explicit);if(explicit)work.assemblyGeometry=prepared;else work.inspectionGeometry=prepared;}
        else if(!prepared.source.sameSnapshot(structure)||!VehicleWorld.CouplerScope.same(prepared.scope,scope))throw new IllegalArgumentException("Craft changed while preparing geometry; inspect it again.");
        try{if(!prepared.poll())throw DEFERRED;}catch(Deferred pending){throw pending;}catch(Exception failure){throw new IllegalStateException("Vehicle geometry preparation failed.",failure);}
        return prepared.geometry;
    }
    static Long preparedOwnership(WorldServer world,UUID id,boolean active)throws IOException{
        Work work=ACTIVE.get();if(work==null)return null;
        if(work.ownership==null||!work.journalReady||work.world!=world||!work.ownership.id.equals(id)||work.ownership.active!=active)throw new IOException("Transfer ownership does not match its durable preparation.");
        work.ownership.publish(world);return work.ownership.epoch;
    }
    private static void retire(WorldServer world)throws IOException{Work work=ACTIVE.get();if(work==null)deleteJournal(journal(world));else work.committed=true;}
    private static void hold(Work work,EntityGroundVehicle entity){if(work!=null){if(work.held==null){work.beforeStructure=entity.structure;work.beforeCollision=entity.collision;}work.held=entity;entity.setTransferInProgress(true);}}
    /** Keep a queued read-only parking preflight stable; release follows the existing queue lifecycle. */
    static void holdForPreflight(EntityGroundVehicle entity){Work work=ACTIVE.get();if(work==null)throw new IllegalStateException("Parking preflight requires a queued transfer");hold(work,entity);}
    static void holdForParkingGeometry(EntityGroundVehicle entity){
        Work work=ACTIVE.get();
        if(work!=null&&work.held!=entity){
            if(entity.transferInProgress)throw new IllegalArgumentException("Wait for the current vehicle transfer.");
            hold(work,entity);
        }
    }
    static void deferPreflight(){throw DEFERRED;}
    private static void release(Work work){
        TransferCoordinator.release(work.world,work);
        if(VehicleDiagnostics.ENABLED&&work.validationBuilds>0)System.out.println("[vandorlabs] vehicle-preflight views="+work.validationBuilds+" reused="+work.validationReuses+" cached="+REUSE_ASSEMBLY_PREFLIGHT);
        if(work.indicator!=null)work.indicator.setConverting(false);
        if(work.checkpoint!=null)work.checkpoint.close();if(work.held!=null)work.held.setTransferInProgress(false);if(work.inspectionGeometry!=null)work.inspectionGeometry.cancel();if(work.assemblyGeometry!=null)work.assemblyGeometry.cancel();
        for(TileEntity tile:work.pausedTiles){int remaining=PAUSED_TILES.getOrDefault(tile,1)-1;
            if(remaining>0){PAUSED_TILES.put(tile,remaining);continue;}PAUSED_TILES.remove(tile);
            if(!tile.isInvalid()&&work.world.isBlockLoaded(tile.getPos())&&work.world.getTileEntity(tile.getPos())==tile&&!work.world.tickableTileEntities.contains(tile))work.world.tickableTileEntities.add(tile);
        }
        work.pausedTiles.clear();VehiclePaintings.release(work.paintings);
    }
    /** At most one affected chunk is serialized per tick; disk waits never run on this thread. */
    static void tick(WorldServer world){
        if(RECOVER_NEXT.remove(world))try{recover(world);}catch(Exception failure){com.vandorlabs.VandorLabs.logger.error("Vehicle recovery retained after checkpoint failure",failure);}
        ArrayDeque<Work> queue=WORK.get(world);if(queue==null||queue.isEmpty())return;Work work=queue.peek();
        if(!TransferCoordinator.acquire(world,work))return;
        try{
            if(work.inspectionGeometry!=null&&!work.inspectionGeometry.poll())return;
            if(work.assemblyGeometry!=null&&!work.assemblyGeometry.poll())return;
            if(work.io!=null){if(!work.io.isDone())return;work.io.get();work.io=null;if(work.retiring||work.aborting){release(work);queue.remove();return;}work.journalReady=true;}
            if(work.aborting){try{work.io=IO.submit(()->{work.ownership.restore();deleteJournal(work.journal);return null;});}catch(RejectedExecutionException busy){}return;}
            if(work.committed){
                if(!work.updates.isEmpty()){
                    long deadline=System.nanoTime()+2_000_000L;
                    do{if(work.updates.peek().step(deadline))work.updates.remove();}
                    while(!work.updates.isEmpty()&&System.nanoTime()<deadline);
                    return;
                }
                if(work.checkpoint==null){
                    Set<Chunk> chunks=new LinkedHashSet<>();VehicleStructure affected=VehicleStructure.read(work.undo.getCompoundTag(work.undo.hasKey("ParkedCraft",10)?"ParkedCraft":work.undo.hasKey("AssemblyOriginal",10)?"AssemblyOriginal":"Craft"));
                    BlockPos origin=BlockPos.fromLong(work.undo.getLong(work.undo.hasKey("AssemblyOriginalOrigin",4)?"AssemblyOriginalOrigin":"Origin"));
                    for(VehicleStructure.Cell cell:affected.cells)chunks.add(world.getChunkFromBlockCoords(origin.add(cell.pos)));
                    VehiclePaintings.checkpoint(world,affected,origin,chunks);
                    if(work.held!=null)chunks.add(world.getChunkFromBlockCoords(work.held.getPosition()));
                    work.checkpoint=new TransferCheckpoint(world,chunks);
                }
                if(!work.checkpointReady){if(!work.checkpoint.step())return;work.checkpointReady=true;}
                try{work.io=IO.submit(()->{if(work.rolledBack)work.ownership.restore();deleteJournal(work.journal);return null;});work.retiring=true;}catch(RejectedExecutionException busy){}
                return;
            }
            ACTIVE.set(work);try{work.action.run();if(work.undo==null){release(work);queue.remove();}else work.committed=true;}finally{ACTIVE.remove();}
        }catch(Deferred waiting){
            if(work.undo!=null&&work.io==null&&!work.journalReady){
                try{work.io=IO.submit(()->{writeFile(work.journal,work.undo);work.ownership.write();return null;});}catch(RejectedExecutionException busy){}
            }
        }catch(Exception failure){
            ACTIVE.remove();
            if(work.rollbackNotice){work.rollbackNotice=false;work.failed.accept(failure);return;}
            if(work.aborting){com.vandorlabs.VandorLabs.logger.error("Vehicle transfer cleanup failed; recovery journal retained",failure);release(work);queue.remove();return;}
            if(work.committed||work.mutated){com.vandorlabs.VandorLabs.logger.error("Vehicle checkpoint failed; craft held and recovery journal retained",failure);work.failed.accept(new IOException("Vehicle checkpoint failed; craft held for recovery.",failure));release(work);if(work.held!=null)work.held.ownershipBlocked=true;queue.remove();RECOVER_NEXT.add(world);return;}
            work.failed.accept(failure);
            if(work.undo!=null&&work.ownership!=null){
                try{work.io=IO.submit(()->{work.ownership.restore();deleteJournal(work.journal);return null;});work.aborting=true;}catch(RejectedExecutionException busy){/* Retry cleanup without mutating the world. */work.aborting=true;}
            }else{release(work);queue.remove();}
        }
    }
    private static final ThreadLocal<WorldServer> MUTATING=new ThreadLocal<>();
    private static final class BlockUpdates {
        final WorldServer world;final ArrayDeque<Chunk> chunks;final List<Map.Entry<BlockPos,IBlockState>> cells;
        int index;boolean neighbors;
        BlockUpdates(WorldServer world,Set<Chunk> chunks,Map<BlockPos,IBlockState> cells){this.world=world;this.chunks=new ArrayDeque<>(chunks);this.cells=new ArrayList<>(cells.entrySet());}
        boolean step(){return step(System.nanoTime()+2_000_000L);}
        boolean step(long deadline){
            int remaining=64;
            try(Transaction transaction=new Transaction(world)){
                if(!chunks.isEmpty()){Chunk chunk=chunks.remove();chunk.generateSkylightMap();chunk.markDirty();return false;}
                while(index<cells.size()&&remaining-->0){Map.Entry<BlockPos,IBlockState> cell=cells.get(index++);BlockPos pos=cell.getKey();
                    if(neighbors)world.notifyNeighborsOfStateChange(pos,world.getBlockState(pos).getBlock(),false);
                    else{world.checkLight(pos);world.notifyBlockUpdate(pos,cell.getValue(),world.getBlockState(pos),3);}
                    if(System.nanoTime()>=deadline)return false;
                }
                if(index==cells.size()){if(neighbors)return true;neighbors=true;index=0;}
                return false;
            }
        }
    }
    /** Prevent ramp neighbour callbacks from deploying outside an atomic transfer footprint. */
    public static boolean isMutating(net.minecraft.world.World world){return MUTATING.get()==world;}
    /** Share the existing callback and neighbour barrier with another durable ownership transfer. */
    public static AutoCloseable atomic(WorldServer world){return new Transaction(world);}
    /** Callback delivery resumes only after the complete nested conversion or rollback is installed. */
    private static final class Transaction implements AutoCloseable {
        private final WorldServer world,previous;
        Transaction(WorldServer world){this.world=world;previous=MUTATING.get();com.vandorlabs.redstone.RedstoneChannels.beginTransfer(world);MUTATING.set(world);}
        public void close(){if(previous==null)MUTATING.remove();else MUTATING.set(previous);com.vandorlabs.redstone.RedstoneChannels.endTransfer(world);}
    }
    private static Path journal(WorldServer world) {
        return world.getSaveHandler().getWorldDirectory().toPath().resolve("data").resolve("vandorlabs-vehicle-"+world.provider.getDimension()+".nbt");
    }
    private static void write(WorldServer world,NBTTagCompound tag)throws Exception {
        long began=System.nanoTime();
        if(UNKNOWN.contains(world))throw new IOException("An unreadable vehicle transfer needs recovery.");
        List<VehicleRecoveryArea> conflicts=CONFLICTS.get(world);
        if(conflicts!=null&&!conflicts.isEmpty()){
            VehicleRecoveryArea next=new VehicleRecoveryArea(tag);
            for(VehicleRecoveryArea conflict:conflicts)if(conflict.overlaps(next))
                throw new IOException("This area overlaps a vehicle transfer awaiting recovery at "+conflict.origin+".");
        }
        if(world.disableLevelSaving)throw new IOException("World saving is disabled.");
        Work work=ACTIVE.get();
        if(work!=null){
            if(!(world.getChunkProvider().chunkLoader instanceof net.minecraft.world.chunk.storage.AnvilChunkLoader))throw new IOException("This chunk loader does not support deferred vehicle checkpoints.");
            if(work.undo==null){work.undo=tag.copy();work.journal=journal(world);work.ownership=VehicleOwnership.prepare(world,tag.getUniqueId("Entity"),1,!tag.getBoolean("Parking"));}
            else if(!work.undo.equals(tag))throw new IOException("Craft changed before the durable transfer could commit.");
            if(!work.journalReady)throw DEFERRED;return;
        }
        writeFile(journal(world),tag);
        timing("journal",began);
    }
    private static void deleteJournal(Path path)throws IOException{if(Files.deleteIfExists(path))com.vandorlabs.persistence.JournalFiles.syncDirectory(path.getParent());}
    private static void writeFile(Path path,NBTTagCompound tag)throws IOException{
        Path temp=path.resolveSibling(path.getFileName()+".tmp");Files.createDirectories(path.getParent());
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();CompressedStreamTools.writeCompressed(tag,bytes);
        try(FileOutputStream stream=new FileOutputStream(temp.toFile())) {stream.write(bytes.toByteArray());stream.getFD().sync();}
        Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        com.vandorlabs.persistence.JournalFiles.syncDirectory(path.getParent());
    }
    private static void flush(WorldServer world)throws Exception {
        if(ACTIVE.get()!=null)return;
        if(world.disableLevelSaving)throw new IOException("World saving is disabled; recovery journal retained.");
        long began=System.nanoTime();
        world.saveAllChunks(true,null);world.getChunkProvider().flushToDisk();
        timing("save-flush",began);
    }
    private static void timing(String phase,long began){if(VehicleDiagnostics.ENABLED)System.out.println("[vandorlabs] vehicle-transfer phase="+phase+" elapsed-us="+(System.nanoTime()-began)/1000);}
    public static boolean pending(WorldServer world){Work work=ACTIVE.get();return (work==null||work.world!=world||work.undo==null)&&Files.exists(journal(world));}
    private static NBTTagCompound record(VehicleStructure structure,BlockPos origin,EntityGroundVehicle entity,boolean park) {
        if(!Double.isFinite(entity.hoverTarget))throw new IllegalArgumentException("Invalid craft Hover target; parking refused.");
        NBTTagCompound tag=new NBTTagCompound();tag.setInteger("Schema",1);tag.setTag("Craft",structure.write());
        tag.setLong("Origin",origin.toLong());tag.setUniqueId("Entity",entity.getUniqueID());tag.setBoolean("Parking",park);
        tag.setBoolean("HoverMode",entity.hover);tag.setDouble("HoverTarget",entity.hoverTarget);
        entity.writeFlightMode(tag);
        tag.setTag("OccupiedPilotSeats",entity.occupiedSeatAssignments());if(entity.taxiReturnSeat!=null)tag.setLong("TaxiReturnSeat",entity.taxiReturnSeat.toLong());
        tag.setBoolean("TaxiReturnPending",entity.taxiReturnPending);if(entity.taxiReturnActor!=null)tag.setUniqueId("TaxiReturnActor",entity.taxiReturnActor);
        if(entity.couplingActor()!=null)tag.setUniqueId("CouplingActor",entity.couplingActor());tag.setTag("AutopilotNavigation",entity.autopilot.write());
        entity.articulation.write(tag);entity.writeCouplerOwnershipMetadata(tag);tag.setFloat("Yaw",entity.rotationYaw);tag.setDouble("X",entity.posX);tag.setDouble("Y",entity.posY);tag.setDouble("Z",entity.posZ);return tag;
    }
    static java.util.function.Consumer<String> testFault;
    private static void fault(String point){if(testFault!=null&&System.getProperty("vandorlabs.reprolab")!=null)testFault.accept(point);}
    private static VehicleWorld assemblyView(WorldServer world,VehicleStructure structure,VehicleWorld.CouplerScope scope){
        Work work=ACTIVE.get();
        if(REUSE_ASSEMBLY_PREFLIGHT&&work!=null&&work.validationView!=null){
            if(!work.validationSource.sameSnapshot(structure))throw new IllegalArgumentException("Craft changed while validating its prepared data; inspect it again.");
            return work.validationView;
        }
        VehicleWorld view=new VehicleWorld(world,structure,scope);
        if(work!=null){work.validationBuilds++;if(REUSE_ASSEMBLY_PREFLIGHT){work.validationView=view;work.validationSource=structure;}}
        return view;
    }
    private static void validateAssembly(VehicleStructure structure,VehicleWorld view){
        Work work=ACTIVE.get();
        if(REUSE_ASSEMBLY_PREFLIGHT&&work!=null&&work.validationComplete){
            // Hardness hooks may consult the physical parent world and change while disk I/O is pending.
            for(VehicleStructure.Cell cell:structure.cells)try{
                if(cell.state.getMaterial().isLiquid()||cell.state.getBlockHardness(view,cell.pos)<0&&!(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockControlledRamp))throw new IllegalArgumentException("Unsupported moving block: "+cell.state.getBlock().getRegistryName());
            }catch(LinkageError error){VehicleCompatibility.warn(cell.state.getBlock(),"prepared hardness preflight",error);throw new IllegalArgumentException("Cannot safely rotate "+cell.state.getBlock().getRegistryName(),error);}
            work.validationReuses++;fault("assembly-validation-reused");return;
        }
        VehicleRotation.validate(structure,view);
        if(structure.gearCount<3){
            VehicleScan supports=VehicleScan.attachment(view,structure.seat,Collections.emptySet());
            while(!supports.step(256)){}
            if(supports.error!=null||!supports.hasRequiredSupports())throw new IllegalArgumentException("A craft needs three landing gear or wheel supports, two skis, or two track blocks.");
        }
        if(work!=null&&REUSE_ASSEMBLY_PREFLIGHT)work.validationComplete=true;
        fault("assembly-validation-built");
    }
    private static EntityGroundVehicle newAssemblyEntity(WorldServer world,UUID owner,UUID generation){
        EntityGroundVehicle entity=new EntityGroundVehicle(world);entity.setUniqueId(owner);
        if(generation!=null){NBTTagCompound metadata=new NBTTagCompound();metadata.setUniqueId(EntityGroundVehicle.COUPLER_GENERATION,generation);entity.retainCouplerOwnershipMetadata(metadata);}
        return entity;
    }
    public static EntityGroundVehicle assemble(WorldServer world,VehicleStructure structure,BlockPos origin)throws Exception {return assemble(world,structure,origin,null);}
    public static EntityGroundVehicle assemble(WorldServer world,VehicleStructure structure,BlockPos origin,net.minecraft.entity.player.EntityPlayer actor)throws Exception {
        for(VehicleStructure.Cell cell:structure.cells)if(cell.hasTileData()&&MekanismTankCompat.reactorGlass(world.getTileEntity(origin.add(cell.pos))))MekanismTankCompat.required(world,origin.add(cell.pos));
        if(structure.cells.size()>com.vandorlabs.config.BlockAvailability.vehicleMaxBlocks())throw new IllegalArgumentException("Craft exceeds the configured vehicle block limit.");
        if(!structure.hasDedicatedController())throw new IllegalArgumentException("Vehicle Controller missing");
        VehicleMounts.requireAllowed(world,origin.add(structure.controller().pos));
        Work work=ACTIVE.get();VehicleStructure nativeOriginal=structure;
        boolean ownershipBoundary=VehicleArmCouplers.runtime();
        for(VehicleStructure.Cell cell:structure.cells)ownershipBoundary|=cell.hasCouplerClaims();
        UUID prospectiveOwner=work==null?UUID.randomUUID():work.assemblyOwner;
        if(prospectiveOwner==null)work.assemblyOwner=prospectiveOwner=UUID.randomUUID();
        VehicleArmCouplerNativeReceipt.Prepared receipt=null;
        if(ownershipBoundary){
            if(work!=null){
                if(work.assemblyOriginal==null){work.assemblyOriginal=nativeOriginal;work.assemblyOrigin=origin.toImmutable();}
                else if(!work.assemblyOrigin.equals(origin)||!work.assemblyOriginal.sameSnapshot(nativeOriginal))throw new IllegalArgumentException("Native craft changed while preparing Coupler ownership; inspect it again.");
            }
            receipt=work==null?null:work.assemblyReceipt;
            if(receipt==null){receipt=VehicleArmCouplerNativeReceipt.prepare(world,nativeOriginal,origin,prospectiveOwner,null);if(work!=null)work.assemblyReceipt=receipt;}
            receipt.recheck();structure=receipt.chosenSource();
        }
        UUID generation=receipt==null?null:receipt.generation();
        VehicleWorld.CouplerScope scope=generation==null?null:VehicleWorld.CouplerScope.external(prospectiveOwner,generation);
        // Paintings alter controller data but not the chosen native block geometry.
        VehicleStructure geometrySource=structure;
        List<net.minecraft.entity.item.EntityPainting> paintings=VehiclePaintings.attached(world,structure,origin);
        structure=VehiclePaintings.capture(structure,origin,paintings);
        VehicleWorld validationView=assemblyView(world,structure,scope);
        boolean forceHover=structure.activeNonWheeledGear()&&!VehicleSkiTraction.canStart(world,structure,origin);
        if(forceHover)VehicleFlight.requireThruster(structure);
        if(forceHover && !VehicleFlight.canHover(structure))throw new IllegalArgumentException("Taxi requires wheels or skis over ice. "+VehicleFlight.hoverRequirement(structure));
        validateAssembly(structure,validationView);
        VehicleArticulation.requireAssemblyLimit(structure);
        if(pending(world))throw new IOException("A previous vehicle transfer needs recovery.");
        if(work!=null)VehiclePaintings.hold(work.paintings,paintings);EntityGroundVehicle entity;
        if(work!=null&&work.assembled!=null&&!VehiclePaintings.entries(work.assembled.structure).equals(VehiclePaintings.entries(structure)))throw new IllegalArgumentException("Paintings changed while preparing the vehicle; source retained, please retry");
        if(work!=null){if(work.assembled==null){VehicleCollision prepared=geometry(world,geometrySource,scope);work.assembled=newAssemblyEntity(world,prospectiveOwner,generation);work.assembled.install(structure,prepared);}entity=work.assembled;}
        else{entity=newAssemblyEntity(world,prospectiveOwner,generation);entity.install(structure);}
        entity.recordCouplingActor(actor);entity.setPosition(origin.getX(),origin.getY(),origin.getZ());
        if(forceHover && !entity.setHover(true))throw new IllegalArgumentException("Unable to enter Hover for non-wheeled landing gear.");
        Map<net.minecraft.entity.Entity,BlockPos> seated=new LinkedHashMap<>();
        List<com.vandorlabs.entity.EntityChairSeat> oldSeats=new ArrayList<>();
        for(com.vandorlabs.entity.EntityChairSeat chair:world.getEntitiesWithinAABB(com.vandorlabs.entity.EntityChairSeat.class,structure.bounds.offset(origin).grow(1))){
            BlockPos local=chair.getChairPos().subtract(origin);
            if(structure.passengerSeats().contains(local) && !chair.getPassengers().isEmpty())oldSeats.add(chair);
        }
        oldSeats.sort(java.util.Comparator.comparingInt(net.minecraft.entity.Entity::getEntityId));
        for(com.vandorlabs.entity.EntityChairSeat chair:oldSeats)seated.put(chair.getPassengers().get(0),chair.getChairPos().subtract(origin));
        boolean expandedEscalator=VehicleEscalators.needsExpandedSnapshot(world,nativeOriginal,origin);
        VehicleEscalators.WorldSnapshot expanded=expandedEscalator?VehicleEscalators.expandedWorldSnapshot(world,nativeOriginal,origin):new VehicleEscalators.WorldSnapshot(nativeOriginal,origin);
        if(expandedEscalator||receipt!=null&&receipt.changed())expanded=new VehicleEscalators.WorldSnapshot(VehiclePaintings.capture(expanded.structure,expanded.origin,paintings),expanded.origin);
        if(actor!=null)for(VehicleStructure.Cell cell:expanded.structure.cells){BlockPos p=expanded.origin.add(cell.pos);VehicleService.permission((net.minecraft.entity.player.EntityPlayerMP)actor,p);}
        if(receipt!=null)receipt.recheck();
        NBTTagCompound undo=record(structure,origin,entity,false);if(expandedEscalator||receipt!=null&&receipt.changed()){undo.setTag("AssemblyOriginal",expanded.structure.write());undo.setLong("AssemblyOriginalOrigin",expanded.origin.toLong());}fault("painting-before-journal");write(world,undo);
        Transaction transaction=new Transaction(world);
        try {
            if(work!=null)work.mutated=true;
            for(net.minecraft.entity.Entity rider:seated.keySet())rider.dismountRidingEntity();
            VehiclePaintings.remove(world,structure,origin);fault("painting-detached");
            blocks(world,expanded.structure,expanded.origin,false);
            entity.transferEpoch=VehicleOwnership.update(world,entity.getUniqueID(),1,true);
            hold(work,entity); // Include the hold in the initial spawn, before clients can predict.
            if(!world.spawnEntity(entity))throw new IOException("Vehicle spawn was cancelled.");
            entity.signals.tick();
            for(Map.Entry<net.minecraft.entity.Entity,BlockPos> rider:seated.entrySet()){
                entity.assignSeat(rider.getKey(),rider.getValue());
                if(!rider.getKey().startRiding(entity,true))throw new IOException("Could not transfer a seated pilot to the vehicle.");
                entity.updatePassenger(rider.getKey());
            }
            for(com.vandorlabs.entity.EntityChairSeat chair:oldSeats)chair.setDead();
            hold(work,entity);flush(world);retire(world);return entity;
        }catch(Exception failure){
            entity.setDead();if(work==null)rollback(world,undo);else rollbackDeferred(work,undo);
            try{restoreAssemblyPassengers(world,origin,seated,oldSeats);}catch(Exception seatingFailure){failure.addSuppressed(seatingFailure);}
            throw failure;
        }finally{transaction.close();}
    }
    /** Failed assembly returns riders in their original seat order, including late failures after chair retirement. */
    private static void restoreAssemblyPassengers(WorldServer world,BlockPos origin,Map<net.minecraft.entity.Entity,BlockPos> seated,List<com.vandorlabs.entity.EntityChairSeat> originals)throws IOException{
        for(Map.Entry<net.minecraft.entity.Entity,BlockPos> entry:seated.entrySet()){
            net.minecraft.entity.Entity rider=entry.getKey();if(rider.isDead)continue;
            BlockPos at=origin.add(entry.getValue());com.vandorlabs.entity.EntityChairSeat chair=null;
            for(com.vandorlabs.entity.EntityChairSeat original:originals)if(!original.isDead&&original.getChairPos().equals(at)){chair=original;break;}
            if(chair==null){
                chair=new com.vandorlabs.entity.EntityChairSeat(world,at,VehicleSeats.height(world,at));
                chair.rotationYaw=world.getBlockState(at).getValue(com.vandorlabs.blocks.BlockPilotSeat.FACING).getHorizontalAngle();
                if(!world.spawnEntity(chair))throw new IOException("Could not restore the original pilot chair.");
            }
            rider.dismountRidingEntity();if(!rider.startRiding(chair,true))throw new IOException("Could not restore a seated pilot after failed assembly.");
            chair.updatePassenger(rider);
        }
    }
    public static void park(WorldServer world,EntityGroundVehicle entity,BlockPos origin,net.minecraft.entity.player.EntityPlayer player)throws Exception {
        park(world,entity,origin,player,true);
    }
    public static void park(WorldServer world,EntityGroundVehicle entity,BlockPos origin,net.minecraft.entity.player.EntityPlayer player,boolean keepSeated)throws Exception {
        if(entity.hover && !VehicleFlight.canParkHover(entity))throw new IOException("Extend the landing gear and descend within three blocks of ground before parking.");
        if(pending(world))throw new IOException("A previous vehicle transfer needs recovery.");
        VehicleRotation.Plan prepared=VehicleRotation.plan(entity);
        parkPrepared(world,entity,origin,player,keepSeated,prepared.structure,VehicleRotation.turns(entity.rotationYaw),prepared.seatPositions);
    }
    /** Same durable ownership transfer, with a separately validated immutable destination recipe. */
    static void parkPrepared(WorldServer world,EntityGroundVehicle entity,BlockPos origin,net.minecraft.entity.player.EntityPlayer player,boolean keepSeated,VehicleStructure placed,int parkingTurns)throws Exception {
        parkPrepared(world,entity,origin,player,keepSeated,placed,parkingTurns,Collections.emptyMap());
    }
    /** Exact seat locations are needed when independently translated sections are aligned. */
    static void parkPrepared(WorldServer world,EntityGroundVehicle entity,BlockPos origin,net.minecraft.entity.player.EntityPlayer player,boolean keepSeated,VehicleStructure placed,int parkingTurns,Map<BlockPos,BlockPos> seatPositions)throws Exception {
        if(pending(world))throw new IOException("A previous vehicle transfer needs recovery.");
        if(parkingTurns<0||parkingTurns>3)throw new IllegalArgumentException("Invalid parking rotation");
        // Include newly extended gear cells in the final check before journaling or writing.
        for(VehicleStructure.Cell cell:placed.cells){BlockPos target=origin.add(cell.pos);
            if(target.getY()<0 || target.getY()>=world.getHeight() || !world.getWorldBorder().contains(target)
                    || !world.isBlockLoaded(target) || !world.isAirBlock(target))throw new IOException("Parking is blocked at "+target);
        }
        Map<net.minecraft.entity.Entity,BlockPos> passengers=new LinkedHashMap<>();
        for(net.minecraft.entity.Entity rider:entity.getPassengers())passengers.put(rider,entity.seatForPassenger(rider));
        if(keepSeated&&!seatPositions.isEmpty()){
            validateParkedSeats(entity.structure,placed,seatPositions,passengers.values());
        }
        Work work=ACTIVE.get();hold(work,entity);
        NBTTagCompound undo=record(entity.structure,origin,entity,true);undo.setTag("ParkedCraft",placed.write());write(world,undo);
        entity.setTransferInProgress(true);Transaction transaction=new Transaction(world);
        try {
            if(work!=null)work.mutated=true;
            java.util.List<net.minecraftforge.common.util.BlockSnapshot> replaced=new ArrayList<>();
            for(VehicleStructure.Cell cell:placed.cells)replaced.add(net.minecraftforge.common.util.BlockSnapshot.getBlockSnapshot(world,origin.add(cell.pos)));
            blocks(world,placed,origin,true);
            // The native destination replaces this hull. Its unsnapped pose must not obstruct
            // its own paintings while both owners temporarily exist inside the transaction.
            try(com.vandorlabs.motion.PlatformRiders.CollisionScope ignored=new com.vandorlabs.motion.PlatformRiders.CollisionScope(java.util.Collections.singleton(entity))){VehiclePaintings.publish(world,placed,origin);}
            fault("painting-parked");com.vandorlabs.tiles.WorldActionAuthorization.installed(world,placed,origin,player!=null?player.getUniqueID():entity.couplingActor());
            if(player!=null && net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.world.BlockEvent.MultiPlaceEvent(replaced,
                    world.getBlockState(origin.down()),player,net.minecraft.util.EnumHand.MAIN_HAND)))throw new IOException("A protection rule prevented parking.");
            VehicleOwnership.update(world,entity.getUniqueID(),entity.transferEpoch+1,false);
            for(net.minecraft.entity.Entity rider:passengers.keySet())rider.dismountRidingEntity();
            entity.setDead();
            if(keepSeated)for(Map.Entry<net.minecraft.entity.Entity,BlockPos> rider:passengers.entrySet()){
                BlockPos local=seatPositions.get(rider.getValue());
                if(local==null){
                    local=VehicleRotation.cell(rider.getValue(),(int)entity.structure.bounds.maxX,(int)entity.structure.bounds.maxZ,parkingTurns);
                    // Parking can rebase the hull when extending landing gear.
                    local=local.add(placed.seat.subtract(VehicleRotation.cell(entity.structure.seat,(int)entity.structure.bounds.maxX,(int)entity.structure.bounds.maxZ,parkingTurns)));
                }
                BlockPos at=origin.add(local);
                com.vandorlabs.entity.EntityChairSeat seat=new com.vandorlabs.entity.EntityChairSeat(world,at,VehicleSeats.height(world,at));
                seat.rotationYaw=world.getBlockState(at).getValue(com.vandorlabs.blocks.BlockPilotSeat.FACING).getHorizontalAngle();
                if(!world.spawnEntity(seat) || !rider.getKey().startRiding(seat,true))throw new IOException("Could not transfer a pilot to the parked seat.");
                seat.updatePassenger(rider.getKey());
            }
            hold(work,entity);flush(world);retire(world);
        }catch(Exception failure){if(work==null)rollback(world,undo);else rollbackDeferred(work,undo);
            net.minecraft.entity.Entity restored=world.getEntityFromUuid(entity.getUniqueID());
            if(restored instanceof EntityGroundVehicle)for(Map.Entry<net.minecraft.entity.Entity,BlockPos> rider:passengers.entrySet()){
                ((EntityGroundVehicle)restored).assignSeat(rider.getKey(),rider.getValue());rider.getKey().startRiding(restored,true);
            }
            throw failure;}finally{entity.setTransferInProgress(work!=null&&!entity.isDead);transaction.close();}
    }
    /** Pure pre-journal check; every original seat must retain one distinct native destination. */
    static void validateParkedSeats(VehicleStructure source,VehicleStructure placed,Map<BlockPos,BlockPos> seatPositions,Collection<BlockPos> occupied){
        Set<BlockPos> originalSeats=new HashSet<>(source.passengerSeats()),nativeSeats=new HashSet<>(placed.passengerSeats());
        if(seatPositions.size()!=originalSeats.size()||!seatPositions.keySet().equals(originalSeats)||!nativeSeats.containsAll(seatPositions.values())||new HashSet<>(seatPositions.values()).size()!=seatPositions.size())throw new IllegalArgumentException("Prepared parking seat ownership changed");
        for(BlockPos seat:occupied)if(!seatPositions.containsKey(seat))throw new IllegalArgumentException("A passenger seat is missing from prepared parking");
    }
    public static void recover(WorldServer world)throws Exception {
        UNKNOWN.add(world);
        Path primary=journal(world);
        List<Path> records=new ArrayList<>();
        if(Files.exists(primary))records.add(primary);
        if(Files.isDirectory(primary.getParent()))try(DirectoryStream<Path> files=Files.newDirectoryStream(primary.getParent(),conflictPrefix(world)+"*.nbt")){
            for(Path path:files)records.add(path);
        }
        List<VehicleRecoveryArea> conflicts=new ArrayList<>();
        CONFLICTS.put(world,conflicts);
        Map<Path,NBTTagCompound> decoded=new LinkedHashMap<>();
        List<VehicleRecoveryArea> areas=new ArrayList<>();
        for(Path path:records){
            NBTTagCompound tag;
            try(InputStream in=Files.newInputStream(path)){tag=com.vandorlabs.persistence.RetiredCockpitGlass.itemData(CompressedStreamTools.readCompressed(in));}
            if(tag.getInteger("Schema")!=1)throw new IOException("Unknown vehicle recovery schema");
            EntityGroundVehicle.validateCouplerOwnershipMetadata(tag);
            VehicleRecoveryArea area=new VehicleRecoveryArea(tag);
            for(VehicleRecoveryArea previous:areas)if(previous.overlaps(area))
                throw new IOException("Overlapping saved vehicle recovery records; journals retained.");
            areas.add(area);
            decoded.put(path,tag);
        }
        if(!records.isEmpty()&&world.disableLevelSaving)throw new IOException("World saving is disabled; recovery journals retained.");
        for(Map.Entry<Path,NBTTagCompound> entry:decoded.entrySet()){
            Path path=entry.getKey();
            NBTTagCompound tag=entry.getValue();
            try{rollback(world,tag,path,true);}
            catch(RecoveryConflict changed){
                VehicleRecoveryArea claim=new VehicleRecoveryArea(tag);
                // Only classify a well-formed record after read-only conflict detection. Keep
                // its exact bytes and continue serializing other transfers through the primary WAL.
                if(path.equals(primary)){
                    Path retained=primary.resolveSibling(conflictPrefix(world)+claim.id+".nbt");
                    if(Files.exists(retained))throw new IOException("Duplicate vehicle recovery UUID "+claim.id,changed);
                    Files.move(primary,retained,StandardCopyOption.ATOMIC_MOVE);
                    com.vandorlabs.persistence.JournalFiles.syncDirectory(primary.getParent());
                }
                conflicts.add(claim);
                com.vandorlabs.VandorLabs.logger.warn("Vehicle transfer at {} retained for recovery; other transfer areas are available",claim.origin,changed);
            }
        }
        UNKNOWN.remove(world);
    }
    private static String conflictPrefix(WorldServer world){return "vandorlabs-vehicle-conflict-"+world.provider.getDimension()+"-";}
    private static final class RecoveryConflict extends IOException {RecoveryConflict(String message){super(message);}}
    /** Restore live state immediately; checkpoint and ownership persistence remain deferred. */
    private static void rollbackDeferred(Work work,NBTTagCompound undo)throws Exception{
        WorldServer world=work.world;work.updates.clear();work.ownership.restoreMemory(world);
        BlockPos origin=BlockPos.fromLong(undo.getLong("Origin"));
        if(undo.getBoolean("Parking")){
            EntityGroundVehicle entity=work.held;world.removeEntityDangerously(entity);
            VehicleStructure parked=VehicleStructure.read(undo.getCompoundTag("ParkedCraft"));
            // A publication failure can leave some paintings native. Remove them before their supports.
            VehiclePaintings.remove(world,parked,origin);blocks(world,parked,origin,false);
            entity.isDead=false;restoreParkingFlight(entity,undo);entity.retainCouplerOwnershipMetadata(undo);entity.install(work.beforeStructure,work.beforeCollision);entity.articulation.read(undo);entity.restoreCouplerOwnershipMetadata(undo);
            entity.restoreSeatAssignments(undo.getCompoundTag("OccupiedPilotSeats"));entity.taxiReturnPending=undo.getBoolean("TaxiReturnPending");entity.taxiReturnSeat=undo.hasKey("TaxiReturnSeat",4)?BlockPos.fromLong(undo.getLong("TaxiReturnSeat")):null;entity.taxiReturnActor=undo.hasUniqueId("TaxiReturnActor")?undo.getUniqueId("TaxiReturnActor"):null;
            entity.couplingActor=undo.hasUniqueId("CouplingActor")?undo.getUniqueId("CouplingActor"):null;entity.autopilot.read(undo.getCompoundTag("AutopilotNavigation"));entity.rotationYaw=undo.getFloat("Yaw");entity.setPosition(undo.getDouble("X"),undo.getDouble("Y"),undo.getDouble("Z"));
            if(!world.spawnEntity(entity))throw new IOException("Recovery vehicle spawn canceled; journal retained.");
        }else{
            if(work.assembled!=null)world.removeEntityDangerously(work.assembled);
            VehicleStructure source=VehicleStructure.read(undo.getCompoundTag(undo.hasKey("AssemblyOriginal",10)?"AssemblyOriginal":"Craft"));
            BlockPos sourceOrigin=undo.hasKey("AssemblyOriginalOrigin",4)?BlockPos.fromLong(undo.getLong("AssemblyOriginalOrigin")):origin;
            blocks(world,source,sourceOrigin,true);VehiclePaintings.publish(world,source,sourceOrigin);
            com.vandorlabs.tiles.WorldActionAuthorization.installed(world,source,sourceOrigin,undo.hasUniqueId("CouplingActor")?undo.getUniqueId("CouplingActor"):null);
        }
        work.rolledBack=true;work.rollbackNotice=true;work.committed=true;
    }
    private static void rollback(WorldServer world,NBTTagCompound undo)throws Exception {rollback(world,undo,journal(world),false);}
    private static void rollback(WorldServer world,NBTTagCompound undo,Path file,boolean recovering)throws Exception {
        try(Transaction transaction=new Transaction(world)){
        VehicleStructure structure=VehicleStructure.read(undo.getCompoundTag("Craft"));BlockPos origin=BlockPos.fromLong(undo.getLong("Origin"));
        // Recovery alone may load the affected chunks: no transfer can have moved before its journal was retired.
        Set<Long> chunks=new HashSet<>();
        VehicleStructure affected=undo.hasKey("ParkedCraft",10)?VehicleStructure.read(undo.getCompoundTag("ParkedCraft")):structure;
        for(VehicleStructure.Cell cell:affected.cells){BlockPos p=origin.add(cell.pos);long key=((long)(p.getX()>>4)<<32)^((p.getZ()>>4)&0xffffffffL);if(chunks.add(key))world.getChunkFromBlockCoords(p);}
        world.getChunkFromBlockCoords(new BlockPos(undo.getDouble("X"),undo.getDouble("Y"),undo.getDouble("Z")));
        VehicleStructure restoreSource=undo.hasKey("AssemblyOriginal",10)?VehicleStructure.read(undo.getCompoundTag("AssemblyOriginal")):structure;
        BlockPos restoreOrigin=undo.hasKey("AssemblyOriginalOrigin",4)?BlockPos.fromLong(undo.getLong("AssemblyOriginalOrigin")):origin;
        if(!undo.getBoolean("Parking"))for(VehicleStructure.Cell cell:restoreSource.cells)world.getChunkFromBlockCoords(restoreOrigin.add(cell.pos));
        UUID id=undo.getUniqueId("Entity");
        try{requireUnchangedRecovery(world,undo.getBoolean("Parking")?affected:restoreSource,undo.getBoolean("Parking")?origin:restoreOrigin,
                !undo.getBoolean("Parking")&&undo.hasKey("AssemblyOriginal",10));}
        catch(RecoveryConflict changed){
            if(!recovering||!undo.getBoolean("Parking")||!ParkedOwnership.complete(world,id,affected,origin))throw changed;
            flush(world);deleteJournal(file);
            com.vandorlabs.VandorLabs.logger.info("Confirmed complete parked vehicle {} at {}; retained current native contents",id,origin);
            return;
        }
        for(net.minecraft.entity.Entity entity:world.loadedEntityList)
            if(entity.getUniqueID().equals(id)&&!(entity instanceof EntityGroundVehicle))throw new IOException("Recovery entity UUID conflict; journal retained.");
        for(net.minecraft.entity.Entity entity:new ArrayList<>(world.loadedEntityList))
            if(entity.getUniqueID().equals(id)){entity.removePassengers();world.removeEntityDangerously(entity);}
        if(undo.getBoolean("Parking")) {
            VehicleStructure parked=undo.hasKey("ParkedCraft",10)?VehicleStructure.read(undo.getCompoundTag("ParkedCraft")):structure;VehiclePaintings.remove(world,parked,origin);
            blocks(world,parked,origin,false);
            EntityGroundVehicle restored=new EntityGroundVehicle(world);restored.setUniqueId(id);restoreParkingFlight(restored,undo);restored.retainCouplerOwnershipMetadata(undo);restored.install(structure);restored.articulation.read(undo);restored.restoreCouplerOwnershipMetadata(undo);
            restored.restoreSeatAssignments(undo.getCompoundTag("OccupiedPilotSeats"));restored.taxiReturnSeat=undo.hasKey("TaxiReturnSeat",4)?BlockPos.fromLong(undo.getLong("TaxiReturnSeat")):null;
            restored.taxiReturnPending=undo.getBoolean("TaxiReturnPending");restored.taxiReturnActor=undo.hasUniqueId("TaxiReturnActor")?undo.getUniqueId("TaxiReturnActor"):null;
            restored.couplingActor=undo.hasUniqueId("CouplingActor")?undo.getUniqueId("CouplingActor"):null;restored.autopilot.read(undo.getCompoundTag("AutopilotNavigation"));
            restored.transferEpoch=VehicleOwnership.update(world,id,1,true);
            restored.rotationYaw=undo.getFloat("Yaw");
            restored.setPosition(undo.getDouble("X"),undo.getDouble("Y"),undo.getDouble("Z"));
            if(!world.spawnEntity(restored))throw new IOException("Recovery vehicle spawn cancelled; journal retained.");
            restored.signals.tick();
        }else {VehicleOwnership.update(world,id,1,false);blocks(world,undo.hasKey("AssemblyOriginal",10)?VehicleStructure.read(undo.getCompoundTag("AssemblyOriginal")):structure,undo.hasKey("AssemblyOriginalOrigin",4)?BlockPos.fromLong(undo.getLong("AssemblyOriginalOrigin")):origin,true);VehiclePaintings.publish(world,restoreSource,restoreOrigin);com.vandorlabs.tiles.WorldActionAuthorization.installed(world,restoreSource,restoreOrigin,undo.hasUniqueId("CouplingActor")?undo.getUniqueId("CouplingActor"):null);}
        flush(world);deleteJournal(file);
        }
    }
    /** Optional fields retain the previous schema-one interpretation when reading older journals. */
    static void restoreParkingFlight(EntityGroundVehicle craft,NBTTagCompound tag)throws IOException {
        if(!tag.hasKey("HoverMode",1))return;
        double target=tag.hasKey("HoverTarget",99)?tag.getDouble("HoverTarget"):tag.getDouble("Y");
        if(!Double.isFinite(target))throw new IOException("Invalid recovered Hover target; journal retained.");
        craft.hover=tag.getBoolean("HoverMode");craft.hoverTarget=target;if(craft.view!=null)craft.view.hover=craft.hover;
        craft.readFlightMode(tag);
    }
    /** A retained journal must not overwrite edits made after the original interrupted transfer. */
    private static void requireUnchangedRecovery(net.minecraft.world.World world,VehicleStructure snapshot,BlockPos origin,boolean nativeOriginal)throws IOException {
        List<VehicleStructure.Cell> present=new ArrayList<>();
        for(VehicleStructure.Cell cell:snapshot.cells){
            BlockPos target=origin.add(cell.pos);
            if(!world.isBlockLoaded(target))throw new IOException("Recovery chunk unavailable; journal retained.");
            if(world.isAirBlock(target))continue;
            if(world.getBlockState(target)!=cell.state)throw new RecoveryConflict("Recovery blocked by changed blocks at "+target+"; journal retained.");
            present.add(new VehicleStructure.Cell(cell.pos,cell.state,VehiclePaintings.nativeTile(cell.tileData())));
        }
        VehicleStructure remaining=VehicleStructure.display(present);
        // A native undo image can contain the original, running ramp clocks. The
        // carried comparison freezes them. An exact native match is also safe to restore.
        if(!(nativeOriginal&&remaining.matchesExact(world,origin))&&!remaining.matches(world,origin))throw new RecoveryConflict("Recovery blocked by changed block contents; journal retained.");
    }
    private static java.lang.reflect.Field processingTiles,addedTiles;
    /**
     * World.removeTileEntity, for many positions at once. Each vanilla call scans the
     * world's loaded tile list, which made large crafts quadratic in loaded tiles.
     */
    private static void removeTiles(WorldServer world,Collection<BlockPos> positions){
        List<TileEntity> added=null;boolean processing=true;
        try{
            if(processingTiles==null){processingTiles=net.minecraftforge.fml.common.ObfuscationReflectionHelper.findField(net.minecraft.world.World.class,"field_147481_N");
                addedTiles=net.minecraftforge.fml.common.ObfuscationReflectionHelper.findField(net.minecraft.world.World.class,"field_147484_a");}
            processing=processingTiles.getBoolean(world);@SuppressWarnings("unchecked") List<TileEntity> list=(List<TileEntity>)addedTiles.get(world);added=list;
        }catch(ReflectiveOperationException|RuntimeException unavailable){processing=true;}
        if(processing||added==null||positions.size()<16){
            for(BlockPos p:positions){TileEntity detached=world.getTileEntity(p);world.removeTileEntity(p);VehicleForeignCompat.clearDetachedInventory(detached);}
            return;
        }
        Map<BlockPos,TileEntity> detached=new LinkedHashMap<>();Set<TileEntity> gone=Collections.newSetFromMap(new IdentityHashMap<>());
        for(BlockPos p:positions){TileEntity tile=world.getTileEntity(p);detached.put(p,tile);if(tile!=null)gone.add(tile);}
        if(!gone.isEmpty()){
            removeAll(added,gone,false);removeAll(world.loadedTileEntityList,gone,false);removeAll(world.tickableTileEntities,gone,true);
        }
        for(Map.Entry<BlockPos,TileEntity> entry:detached.entrySet()){
            BlockPos p=entry.getKey();
            world.getChunkFromBlockCoords(p).removeTileEntity(p);
            world.updateComparatorOutputLevel(p,world.getBlockState(p).getBlock());
            VehicleForeignCompat.clearDetachedInventory(entry.getValue());
        }
    }
    /** Plain lists take one identity pass. Replacement lists from other mods keep their own remove. */
    private static void removeAll(List<TileEntity> list,Set<TileEntity> gone,boolean tickableOnly){
        if(list.isEmpty())return;
        if(list.getClass()==ArrayList.class){list.removeIf(gone::contains);return;}
        for(TileEntity tile:gone)if(!tickableOnly||tile instanceof net.minecraft.util.ITickable)list.remove(tile);
    }
    public static void blocks(WorldServer world,VehicleStructure structure,BlockPos origin,boolean place) {
        long began=System.nanoTime();
        try(Transaction transaction=new Transaction(world)){
        Set<Chunk> chunks=new HashSet<>();Map<BlockPos,IBlockState> previous=new LinkedHashMap<>();
        for(VehicleStructure.Cell cell:structure.cells) {
            BlockPos p=origin.add(cell.pos);previous.put(p,world.getBlockState(p));
        }
        for(VehicleStructure.Cell cell:structure.cells) {
            BlockPos p=origin.add(cell.pos);Chunk chunk=world.getChunkFromBlockCoords(p);chunks.add(chunk);
            ExtendedBlockStorage[] sections=chunk.getBlockStorageArray();int section=p.getY()>>4;
            if(sections[section]==Chunk.NULL_BLOCK_STORAGE)sections[section]=new ExtendedBlockStorage(section<<4,world.provider.hasSkyLight());
            sections[section].set(p.getX()&15,p.getY()&15,p.getZ()&15,place?cell.state:Blocks.AIR.getDefaultState());
        }
        // Invalidation may inspect neighboring tile entities. Publish all final states
        // first, so an already removed tile cannot be recreated from its old block.
        // World.removeTileEntity also removes pending entries created during a tile tick.
        removeTiles(world,previous.keySet());
        if(place)for(VehicleStructure.Cell cell:structure.cells) if(cell.tileData()!=null) {
            BlockPos p=origin.add(cell.pos);NBTTagCompound restoredTag=VehicleEscalators.parked(VehicleTileData.translated(VehiclePaintings.nativeTile(cell.tileData()),origin),world.getTotalWorldTime());
            TileEntity tile=BuildingBlockCompat.createTile(cell,world,restoredTag);
            if(tile==null)throw new IllegalStateException("Cannot restore component at "+p);
            // TileEntity.create invokes readFromNBT before assigning its World.
            // Complete the ramp's live-clock restoration in this atomic context.
            if(tile instanceof com.vandorlabs.tiles.TileEntityRampController) {
                tile.setWorld(world);tile.readFromNBT(restoredTag);
            }
            world.setTileEntity(p,tile);tile.markDirty();
            RFToolsCompat.placed(world,p);
        }
        if(place)com.vandorlabs.tiles.DeferredTileLoad.flushInstalled(world,previous.keySet());
        Work work=ACTIVE.get();BlockUpdates updates=new BlockUpdates(world,chunks,previous);
        if(work!=null){for(Chunk chunk:chunks)chunk.markDirty();work.updates.add(updates);}
        else if(EXTERNAL_UPDATES.get()!=null){for(Chunk chunk:chunks)chunk.markDirty();EXTERNAL_UPDATES.get().updates.add(updates);}
        else while(!updates.step()){}
        timing(place?"restore-blocks-light-neighbors":"remove-blocks-light-neighbors",began);
        }
    }
}
