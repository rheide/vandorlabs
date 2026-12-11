package com.vandorlabs.vehicle;

import com.vandorlabs.VandorLabs;
import com.vandorlabs.network.MessageOrbit;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.orbit.OrbitMapping;
import com.vandorlabs.orbit.OrbitPlanet;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.*;
import net.minecraft.util.math.*;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.ITeleporter;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Future;

/** Both dimensions share one undo record until their chunk writes have reached Anvil. */
final class OrbitTransfer {
    private static final Map<UUID,OrbitTransfer> active=new LinkedHashMap<>();
    private static WorldServer loaded;
    private final UUID id;
    private final Path file;
    private final NBTTagCompound undo;
    private final WorldServer source,target;
    private final Set<Chunk> sourceChunks=new LinkedHashSet<>(),targetChunks=new LinkedHashSet<>();
    private final OrbitMapping mapping;
    private EntityGroundVehicle original,arrival,winner;
    private Future<?> prepare,playerWrites;
    private TransferCheckpoint left,right;
    private boolean rollback,installed,stamped;
    private long retry;
    private static final Map<EntityGroundVehicle,Long> cooldown=new WeakHashMap<>();

    private static Path directory(WorldServer world){
        return world.getSaveHandler().getWorldDirectory().toPath().resolve("data").resolve("vandorlabs-orbit-transfers");
    }
    static boolean pending(UUID id){return active.containsKey(id);}
    static boolean busy(EntityGroundVehicle craft){
        return active.containsKey(craft.getUniqueID()) || cooldown.getOrDefault(craft,Long.MIN_VALUE)>craft.world.getTotalWorldTime();
    }
    static void begin(EntityGroundVehicle craft,EntityGroundVehicle next,OrbitMapping map){
        if(!OrbitPlanet.enabled())return;
        WorldServer from=(WorldServer)craft.world,to=(WorldServer)next.world;
        if(from.disableLevelSaving||to.disableLevelSaving||craft.transferInProgress||craft.ownershipBlocked){next.setDead();return;}
        NBTTagCompound record=new NBTTagCompound();
        NBTTagCompound saved=craft.writeToNBT(new NBTTagCompound());
        saved.removeTag("Passengers");
        record.setTag("Hull",saved);
        record.setInteger("From",craft.dimension);record.setInteger("To",next.dimension);
        record.setUniqueId("Id",craft.getUniqueID());
        record.setLong("Start",craft.getPosition().toLong());record.setLong("End",next.getPosition().toLong());
        // BlockPos packs a limited Y range. Only X/Z are used to find saved chunks.
        record.setTag("Motion",vector(craft.motionX,craft.motionY,craft.motionZ));
        NBTTagList crew=new NBTTagList();record.setTag("Crew",crew);
        for(Entity rider:craft.getPassengers())if(!capture(crew,rider,craft)){
            next.setDead();cooldown.put(craft,from.getTotalWorldTime()+40);return;
        }
        OrbitTransfer job=new OrbitTransfer(from,to,record,map);
        if(!job.lock()){next.setDead();return;}
        try{
            if(Files.exists(job.file))throw new IOException("Pending orbit transfer "+job.id);
            job.original=craft;job.arrival=next;
            craft.setTransferInProgress(true);
            job.prepare=TransferJournalIO.submit(()->VehicleTransfer.writeFile(job.file,record));
            active.put(job.id,job);
        }catch(Exception failure){
            craft.setTransferInProgress(false);motion(craft,record.getCompoundTag("Motion"));
            job.unlock();next.setDead();VandorLabs.logger.error("Could not prepare orbit crossing",failure);
        }
    }
    private static NBTTagCompound vector(double x,double y,double z){
        NBTTagCompound v=new NBTTagCompound();v.setDouble("X",x);v.setDouble("Y",y);v.setDouble("Z",z);return v;
    }
    private static void motion(Entity e,NBTTagCompound v){e.motionX=v.getDouble("X");e.motionY=v.getDouble("Y");e.motionZ=v.getDouble("Z");}
    private static boolean capture(NBTTagList crew,Entity rider,Entity parent){
        NBTTagCompound r=new NBTTagCompound();r.setUniqueId("Id",rider.getUniqueID());r.setUniqueId("Mount",parent.getUniqueID());
        r.setBoolean("Player",rider instanceof EntityPlayerMP);
        if(!(rider instanceof EntityPlayerMP)){
            NBTTagCompound image=new NBTTagCompound();
            if(!rider.writeToNBTAtomically(image))return false;
            image.removeTag("Passengers");r.setTag("Entity",image);
        }
        if(parent instanceof EntityGroundVehicle)r.setLong("Seat",((EntityGroundVehicle)parent).seatForPassenger(rider).toLong());
        r.setFloat("Yaw",rider.rotationYaw);r.setFloat("Pitch",rider.rotationPitch);
        r.setTag("Motion",vector(rider.motionX,rider.motionY,rider.motionZ));
        crew.appendTag(r);
        for(Entity child:rider.getPassengers())if(!capture(crew,child,rider))return false;
        return true;
    }
    private OrbitTransfer(WorldServer source,WorldServer target,NBTTagCompound record,OrbitMapping mapping){
        this.source=source;this.target=target;undo=record;this.mapping=mapping;
        id=record.getUniqueId("Id");file=directory(source).resolve(id+".nbt");
    }
    private boolean lock(){
        if(!TransferCoordinator.acquire(source,this))return false;
        if(TransferCoordinator.acquire(target,this))return true;
        TransferCoordinator.release(source,this);return false;
    }
    private void unlock(){TransferCoordinator.release(source,this);TransferCoordinator.release(target,this);}
    private static Chunk load(WorldServer world,BlockPos p){
        return world.getChunkProvider().provideChunk(p.getX()>>4,p.getZ()>>4);
    }
    static void tick(WorldServer overworld){
        if(!OrbitPlanet.enabled())return;
        if(overworld.provider.getDimension()!=0)return;
        if(loaded!=overworld){
            loaded=overworld;
            Path dir=directory(overworld);
            if(Files.isDirectory(dir))try(DirectoryStream<Path> files=Files.newDirectoryStream(dir,"*.nbt")){
                for(Path path:files)try(InputStream input=Files.newInputStream(path)){
                    NBTTagCompound data=CompressedStreamTools.readCompressed(input);
                    WorldServer from=overworld.getMinecraftServer().getWorld(data.getInteger("From")),to=overworld.getMinecraftServer().getWorld(data.getInteger("To"));
                    OrbitTransfer job=new OrbitTransfer(from,to,data,OrbitPlanet.mapping(overworld));
                    if(!job.file.equals(path)||!data.hasKey("Hull",10)||!data.hasKey("Crew",9))throw new IOException("Invalid orbit transfer "+path);
                    job.rollback=true;active.put(job.id,job);
                }
            }catch(IOException failure){throw new IllegalStateException("Cannot recover orbit transfers",failure);}
        }
        Iterator<OrbitTransfer> jobs=active.values().iterator();
        while(jobs.hasNext()){
            OrbitTransfer job=jobs.next();
            if(overworld.getTotalWorldTime()<job.retry || !job.lock())continue;
            try{if(job.step()){job.unlock();jobs.remove();}}
            catch(Exception failure){
                job.closeCheckpoints();job.rollback=true;job.installed=false;job.stamped=false;
                job.retry=overworld.getTotalWorldTime()+20;job.unlock();
                VandorLabs.logger.error("Orbit crossing interrupted; recovering the departure crew and hull",failure);
            }
        }
    }
    static void unload(WorldServer world){
        if(world!=loaded)return;
        for(OrbitTransfer job:active.values()){job.closeCheckpoints();job.unlock();}
        active.clear();cooldown.clear();loaded=null;
    }
    private boolean step()throws Exception{
        if(prepare!=null){
            if(!prepare.isDone())return false;
            Future<?> io=prepare;prepare=null;
            try{io.get();}catch(Exception unavailable){
                if(Files.exists(file))throw unavailable;
                original.setTransferInProgress(false);motion(original,undo.getCompoundTag("Motion"));
                cooldown.put(original,source.getTotalWorldTime()+40);arrival.setDead();
                VandorLabs.logger.error("Orbit crossing canceled before publication",unavailable);return true;
            }
        }
        if(source.disableLevelSaving||target.disableLevelSaving)return false;
        if(!installed){
            sourceChunks.add(load(source,BlockPos.fromLong(undo.getLong("Start"))));
            targetChunks.add(load(target,BlockPos.fromLong(undo.getLong("End"))));
            if(rollback)restore();else publish();
            installed=true;
        }
        if(!stamped){
            WorldServer losing=rollback?target:source;
            VehicleOwnership.update(losing,id,winner.transferEpoch+1,false);
            EntityGroundVehicle loser=rollback?arrival:original;
            if(loser!=null && !loser.isDead)loser.setDead();
            playerWrites=saveCrew();
            left=checkpoint(source,sourceChunks);right=checkpoint(target,targetChunks);
            stamped=true;return false;
        }
        if(left!=null&&left.step())left=null;
        if(right!=null&&right.step())right=null;
        if(left!=null||right!=null||playerWrites!=null&&!playerWrites.isDone())return false;
        if(playerWrites!=null){playerWrites.get();playerWrites=null;}
        VehicleTransfer.deleteJournal(file);
        winner.setTransferInProgress(false);motion(winner,undo.getCompoundTag("Motion"));
        if(rollback)cooldown.put(winner,winner.world.getTotalWorldTime()+40);
        VehicleNetwork.state(winner,true);return true;
    }
    private TransferCheckpoint checkpoint(WorldServer world,Set<Chunk> chunks)throws IOException{
        final boolean ownsHull=winner.world==world;
        final long epoch=winner.transferEpoch;
        return new TransferCheckpoint(world,chunks,(at,level)->{
            NBTTagList entities=level.getTagList("Entities",10);
            int matching=0;
            for(int i=0;i<entities.tagCount();i++){
                NBTTagCompound entity=entities.getCompoundTagAt(i);
                if(id.equals(entity.getUniqueId("UUID"))){
                    if(!ownsHull||entity.getLong("TransferEpoch")!=epoch||!entity.hasKey("Craft",10))return false;
                    matching++;
                }
            }
            return matching==(ownsHull?1:0);
        });
    }
    static void leavePreparedForColdCheck(EntityGroundVehicle craft)throws Exception{
        OrbitTransfer job=active.get(craft.getUniqueID());
        if(job==null||job.prepare==null)throw new IllegalStateException("Missing live orbit preparation");
        job.prepare.get();
        if(!Files.isRegularFile(job.file))throw new IOException("Missing durable departure image");
        active.remove(job.id);job.unlock();
    }
    private void closeCheckpoints(){if(left!=null)left.close();if(right!=null)right.close();left=null;right=null;}
    private void publish()throws IOException{
        if(original.isDead || source.getEntityFromUuid(id)!=original || target.getEntityFromUuid(id)!=null)
            throw new IOException("Orbit ownership changed during preparation");
        // A join event can veto a rider. Keep the departure hull until every mount has succeeded.
        arrival.transferEpoch=VehicleOwnership.update(target,id,original.transferEpoch+1,true);
        arrival.setTransferInProgress(true);
        if(!target.spawnEntity(arrival))throw new IOException("Orbit destination rejected the hull");
        winner=arrival;
        restoreCrew(target,arrival,false);
    }
    private void restore()throws IOException{
        original=hull(source);arrival=hull(target);
        if(arrival!=null)arrival.setTransferInProgress(true);
        boolean spawn=original==null;
        if(spawn)original=new EntityGroundVehicle(source);
        // A surviving departure chunk can predate the transfer by an autosave interval.
        // Its cargo and seating must come from the durable preimage in either case.
        original.readFromNBT(undo.getCompoundTag("Hull"));
        if(original.structure==null)throw new IOException("Saved departure hull could not be reconstructed");
        original.transferEpoch=VehicleOwnership.update(source,id,original.transferEpoch+1,true);
        original.setTransferInProgress(true);
        if(spawn&&!source.spawnEntity(original))throw new IOException("Source world rejected restored craft");
        winner=original;
        restoreCrew(source,original,true);
    }
    private EntityGroundVehicle hull(WorldServer w)throws IOException{
        Entity e=w.getEntityFromUuid(id);
        if(e==null||e.isDead)return null;
        if(!(e instanceof EntityGroundVehicle))throw new IOException("Conflicting orbit craft UUID");
        return (EntityGroundVehicle)e;
    }
    private void restoreCrew(WorldServer destination,EntityGroundVehicle mount,boolean restoring)throws IOException{
        Map<UUID,Entity> aboard=new HashMap<>();aboard.put(id,mount);
        NBTTagList crew=undo.getTagList("Crew",10);
        for(int i=0;i<crew.tagCount();i++){
            NBTTagCompound r=crew.getCompoundTagAt(i);UUID uid=r.getUniqueId("Id");
            Entity parent=aboard.get(r.getUniqueId("Mount"));
            if(parent==null)throw new IOException("Missing orbit passenger parent");
            Entity e;
            if(r.getBoolean("Player")){
                e=source.getMinecraftServer().getPlayerList().getPlayerByUUID(uid);
                if(e==null){
                    if(!restoring)throw new IOException("Passenger disconnected during orbit crossing");
                    saveReturnTicket(uid,mount,r);
                    continue;
                }
            }else{
                WorldServer other=destination==source?target:source;
                e=destination.getEntityFromUuid(uid);
                Entity remote=other.getEntityFromUuid(uid);
                if(e!=null && !e.isDead && remote!=null && !remote.isDead){
                    if(!restoring)throw new IOException("Conflicting passenger UUID");
                    remote.setDead();
                }
                if(e==null||e.isDead)e=remote;
                if((e==null||e.isDead)&&restoring){
                    e=EntityList.createEntityFromNBT(r.getCompoundTag("Entity"),destination);
                    if(e==null||!destination.spawnEntity(e))throw new IOException("Cannot restore saved orbit passenger");
                }
            }
            if(e==null||e.isDead)throw new IOException("Missing orbit passenger");
            e=moveRider(e,parent,mount,destination,r,mapping);aboard.put(uid,e);
        }
    }
    private static Entity moveRider(Entity e,Entity parent,EntityGroundVehicle hull,WorldServer world,NBTTagCompound r,OrbitMapping map)throws IOException{
        if(e.getRidingEntity()!=parent){
            Entity previous=e.getRidingEntity();
            if(previous instanceof EntityGroundVehicle)((EntityGroundVehicle)previous).teleportingPassenger=e;
            try{if(previous!=null)e.dismountRidingEntity();}
            finally{if(previous instanceof EntityGroundVehicle)((EntityGroundVehicle)previous).teleportingPassenger=null;}
            if(e.isRiding())throw new IOException("Passenger dismount refused");
            if(e.world!=world){
                ITeleporter place=(w,entity,angle)->entity.setLocationAndAngles(hull.posX,hull.posY,hull.posZ,r.getFloat("Yaw"),r.getFloat("Pitch"));
                if(e instanceof EntityPlayerMP){
                    EntityPlayerMP player=(EntityPlayerMP)e;
                    if(!net.minecraftforge.common.ForgeHooks.onTravelToDimension(player,hull.dimension))throw new IOException("Player dimension change refused");
                    PacketHandler.INSTANCE.sendTo(new MessageOrbit(map,true),player);
                    world.getMinecraftServer().getPlayerList().transferPlayerToDimension(player,hull.dimension,place);
                }else e=e.changeDimension(hull.dimension,place);
                if(e==null||e.world!=world||e.isDead)throw new IOException("Passenger dimension change refused");
            }
            if(parent==hull)hull.assignSeat(e,BlockPos.fromLong(r.getLong("Seat")));
            if(!e.startRiding(parent,true)||e.getRidingEntity()!=parent)throw new IOException("Passenger mount refused");
        }
        parent.updatePassenger(e);motion(e,r.getCompoundTag("Motion"));
        e.rotationYaw=r.getFloat("Yaw");e.rotationPitch=r.getFloat("Pitch");
        if(e instanceof EntityPlayerMP){
            EntityPlayerMP player=(EntityPlayerMP)e;
            player.connection.setPlayerLocation(e.posX,e.posY,e.posZ,e.rotationYaw,e.rotationPitch);
            world.getPlayerChunkMap().updateMovingPlayer(player);
        }
        return e;
    }
    private Future<?> saveCrew(){
        NBTTagList crew=undo.getTagList("Crew",10);
        List<EntityPlayerMP> players=new ArrayList<>();
        for(int i=0;i<crew.tagCount();i++){
            EntityPlayerMP p=source.getMinecraftServer().getPlayerList().getPlayerByUUID(crew.getCompoundTagAt(i).getUniqueId("Id"));
            if(p!=null)players.add(p);
        }
        return saveCrew(source,players);
    }
    private static Future<?> saveCrew(WorldServer world,List<EntityPlayerMP> players){
        if(players.isEmpty())return null;
        net.minecraft.server.MinecraftServer server=world.getMinecraftServer();
        WorldServer surface=server.getWorld(0);
        if(server.isSinglePlayer()){
            // IntegratedPlayerList also refreshes the host's authoritative level.dat snapshot.
            server.getPlayerList().saveAllPlayerData();
            NBTTagCompound host=server.getPlayerList().getHostPlayerData();
            if(host!=null)surface.getSaveHandler().saveWorldInfoWithPlayer(surface.getWorldInfo(),host);
        }else for(EntityPlayerMP p:players)surface.getSaveHandler().getPlayerNBTManager().writePlayerData(p);
        Path root=surface.getSaveHandler().getWorldDirectory().toPath();
        List<TransferJournalIO.Write> checks=new ArrayList<>();
        for(EntityPlayerMP player:players){
            UUID who=player.getUniqueID();int dimension=player.dimension;
            Vec3d position=player.getPositionVector();
            boolean host=server.isSinglePlayer()&&player.getName().equals(server.getServerOwner());
            Path file=host?root.resolve("level.dat"):root.resolve("playerdata").resolve(player.getCachedUniqueIdString()+".dat");
            Entity ride=player.getLowestRidingEntity();
            UUID hullId=ride instanceof EntityGroundVehicle && ride.getRecursivePassengersByType(EntityPlayerMP.class).size()==1?ride.getUniqueID():null;
            long epoch=hullId==null?0:((EntityGroundVehicle)ride).transferEpoch;
            checks.add(()->{
                try(InputStream input=Files.newInputStream(file)){
                    NBTTagCompound data=CompressedStreamTools.readCompressed(input);
                    if(host)data=data.getCompoundTag("Data").getCompoundTag("Player");
                    NBTTagList pos=data.getTagList("Pos",6);
                    if(!who.equals(data.getUniqueId("UUID"))||!data.hasKey("Dimension",3)||data.getInteger("Dimension")!=dimension
                            ||pos.tagCount()!=3||position.squareDistanceTo(pos.getDoubleAt(0),pos.getDoubleAt(1),pos.getDoubleAt(2))>1.e-8)
                        throw new IOException("Orbit passenger location was not saved");
                    NBTTagCompound hull=data.getCompoundTag("RootVehicle").getCompoundTag("Entity");
                    if(hullId==null?!hull.hasNoTags():!hullId.equals(hull.getUniqueId("UUID"))||hull.getLong("TransferEpoch")!=epoch)
                        throw new IOException("Orbit passenger mount was not saved");
                }
            });
        }
        return TransferJournalIO.submit(()->{for(TransferJournalIO.Write verify:checks)verify.run();});
    }
    private void saveReturnTicket(UUID player,EntityGroundVehicle hull,NBTTagCompound rider)throws IOException{
        NBTTagCompound ticket=rider.copy();ticket.setUniqueId("Hull",id);ticket.setInteger("Dimension",hull.dimension);
        ticket.setDouble("X",hull.posX);ticket.setDouble("Y",hull.posY);ticket.setDouble("Z",hull.posZ);
        VehicleTransfer.writeFile(directory(source).resolve("rider-"+player+".return"),ticket);
    }
    static void login(EntityPlayerMP player){
        if(!OrbitPlanet.enabled())return;
        Path file=directory(player.getServerWorld()).resolve("rider-"+player.getUniqueID()+".return");
        if(!Files.isRegularFile(file))return;
        try(InputStream in=Files.newInputStream(file)){
            NBTTagCompound r=CompressedStreamTools.readCompressed(in);
            WorldServer world=player.getServer().getWorld(r.getInteger("Dimension"));
            double x=r.getDouble("X"),y=r.getDouble("Y"),z=r.getDouble("Z");
            load(world,new BlockPos(x,y,z));
            Entity hull=world.getEntityFromUuid(r.getUniqueId("Hull"));
            if(hull instanceof EntityGroundVehicle){
                moveRider(player,hull,(EntityGroundVehicle)hull,world,r,OrbitPlanet.mapping(world));
            }else{
                if(player.world!=world)player.getServer().getPlayerList().transferPlayerToDimension(player,world.provider.getDimension(),
                        (w,e,a)->e.setLocationAndAngles(x,y,z,r.getFloat("Yaw"),r.getFloat("Pitch")));
                player.connection.setPlayerLocation(x,y,z,r.getFloat("Yaw"),r.getFloat("Pitch"));
            }
        }catch(Exception e){VandorLabs.logger.error("Orbit passenger return retained for next login",e);return;}
        try{saveCrew(player.getServerWorld(),Collections.singletonList(player)).get();VehicleTransfer.deleteJournal(file);}
        catch(Exception e){VandorLabs.logger.error("Orbit passenger return ticket retained",e);}
    }
}
