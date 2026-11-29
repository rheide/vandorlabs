package com.vandorlabs.vehicle;

import com.vandorlabs.gear.*;
import com.vandorlabs.tiles.TileEntityCockpit;
import java.io.InputStream;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.*;
import net.minecraft.world.WorldServer;

/** Compact, unchanged native block/NBT excerpts from the reported saved layouts. */
public final class SavedTaxiFollowupChecks {
    private SavedTaxiFollowupChecks(){}
    /** Opt-in check against an unchanged disposable copy of the reported world. */
    public static void currentGeometry(WorldServer world,EntityPlayerMP actor)throws Exception{
        BlockPos controller=new BlockPos(-114,84,184);
        for(int x=-9;x<=-6;x++)for(int z=9;z<=13;z++)world.getChunkFromChunkCoords(x,z);
        actor.setGameType(net.minecraft.world.GameType.CREATIVE);
        require(world.getTileEntity(controller) instanceof com.vandorlabs.tiles.TileEntityVehicleController,"reported saved controller exists");
        System.out.println("[vandorlabs][saved-taxi-geometry] begin controller="+controller+" seat="+world.getBlockState(controller.west()).getBlock().getRegistryName());
        EntityGroundVehicle craft=assemble(world,actor,controller);
        require(craft!=null&&craft.structure.hasDedicatedController(),"reported craft assembled through inspected Taxi path");
        int cells=craft.structure.cells.size();
        park(world,actor,craft);require(craft.isDead,"reported craft parks as native blocks");
        craft=assemble(world,actor,controller);require(craft.structure.cells.size()==cells,"reported craft recaptures complete material");
        park(world,actor,craft);require(craft.isDead,"recaptured craft parks without duplicate ownership");
        com.vandorlabs.tiles.TileEntityVehicleController nativeController=(com.vandorlabs.tiles.TileEntityVehicleController)world.getTileEntity(controller);
        String name=nativeController.vehicleName;
        assemble(world,actor,controller,()->nativeController.vehicleName="Edited during preparation");
        require("Edited during preparation".equals(nativeController.vehicleName),"refusal preserves the actual controller edit");
        nativeController.vehicleName=name;
        craft=assemble(world,actor,controller);require(craft.structure.cells.size()==cells,"unchanged retry after refusal keeps complete material");park(world,actor,craft);
        System.out.println("[vandorlabs][saved-taxi-geometry] PASS cells="+cells+" actualSavedWorld/queuedInspection/asyncGeometry/Taxi/park/recapture/editedSourceRefused/retry");
    }

    /** These fixtures predate the receiver block's deliberate registry rename (no legacy remap in worlds). */
    private static String fixtureName(String name){return "vandorlabs:redstone_receiver".equals(name)?"vandorlabs:redstone_receiver_block":name;}
    private static void require(boolean ok,String why){if(!ok)throw new IllegalStateException("Saved Taxi followup: "+why);}
    private static NBTTagCompound load(WorldServer world,String name)throws Exception{
        return loadResource(world,"followups3-"+name);
    }
    private static NBTTagCompound loadResource(WorldServer world,String name)throws Exception{
        NBTTagCompound fixture;
        try(InputStream in=SavedTaxiFollowupChecks.class.getResourceAsStream("/assets/vandorlabs/fixtures/"+name+".nbt")){
            require(in!=null,"saved fixture exists");fixture=CompressedStreamTools.readCompressed(in);
        }
        NBTTagList cells=fixture.getTagList("Cells",10);
        int minX=30000000,minY=256,minZ=30000000,maxX=-30000000,maxY=0,maxZ=-30000000;
        for(int n=0;n<cells.tagCount();n++){NBTTagCompound cell=cells.getCompoundTagAt(n);int x=cell.getInteger("X"),y=cell.getInteger("Y"),z=cell.getInteger("Z");minX=Math.min(minX,x);minY=Math.min(minY,y);minZ=Math.min(minZ,z);maxX=Math.max(maxX,x);maxY=Math.max(maxY,y);maxZ=Math.max(maxZ,z);}
        for(BlockPos at:BlockPos.getAllInBox(new BlockPos(minX-2,minY,maxZ+2),new BlockPos(maxX+2,maxY+3,minZ-2))){world.getChunkFromBlockCoords(at);world.setBlockToAir(at);}
        // Install the entire palette before loading any native tile's saved topology.
        for(int n=0;n<cells.tagCount();n++){NBTTagCompound cell=cells.getCompoundTagAt(n);Block block=Block.getBlockFromName(fixtureName(cell.getString("Name")));require(block!=null,"saved registry "+cell.getString("Name"));world.setBlockState(position(cell),block.getStateFromMeta(cell.getInteger("Meta")),2);}
        for(int n=0;n<cells.tagCount();n++){NBTTagCompound cell=cells.getCompoundTagAt(n);if(cell.hasKey("Tile",10)){TileEntity tile=TileEntity.create(world,cell.getCompoundTag("Tile").copy());require(tile!=null,"saved tile factory");world.setTileEntity(position(cell),tile);}}
        for(EntityPainting old:world.getEntitiesWithinAABB(EntityPainting.class,new AxisAlignedBB(minX,minY,minZ,maxX+1,maxY+4,maxZ+1)))world.removeEntityDangerously(old);
        NBTTagList entities=fixture.getTagList("Entities",10);
        for(int n=0;n<entities.tagCount();n++){EntityPainting painting=new EntityPainting(world);painting.readFromNBT(entities.getCompoundTagAt(n).copy());require(painting.onValidSurface()&&world.spawnEntity(painting),"exact saved native painting support");}
        return fixture;
    }
    private static BlockPos position(NBTTagCompound cell){return new BlockPos(cell.getInteger("X"),cell.getInteger("Y"),cell.getInteger("Z"));}
    /** Invoke the same inspected-screen job action as VehicleService, including raw geometry preflight. */
    private static EntityGroundVehicle assemble(WorldServer world,EntityPlayerMP actor,BlockPos controller)throws Exception{
        return assemble(world,actor,controller,null);
    }
    private static EntityGroundVehicle assemble(WorldServer world,EntityPlayerMP actor,BlockPos controller,Runnable change)throws Exception{
        return assemble(world,actor,controller,change,1);
    }
    static EntityGroundVehicle assemble(WorldServer world,EntityPlayerMP actor,BlockPos controller,Runnable change,int requestedMode)throws Exception{
        actor.setPosition(controller.getX()+3.5,controller.getY()+3,controller.getZ()+3.5);
        Class<?> type=Class.forName("com.vandorlabs.vehicle.VehicleService$Job");Constructor<?> constructor=type.getDeclaredConstructor(EntityPlayerMP.class,BlockPos.class);constructor.setAccessible(true);Object job=constructor.newInstance(actor,controller);
        Field scanField=type.getDeclaredField("scan");scanField.setAccessible(true);VehicleScan scan=(VehicleScan)scanField.get(job);
        while(!scan.step(256)){}require(scan.error==null&&scan.result!=null,"exact saved scan: "+scan.error);
        for(String field:new String[]{"signal","screen"}){Field value=type.getDeclaredField(field);value.setAccessible(true);value.setBoolean(job,true);}
        Field mode=type.getDeclaredField("requestedMode");mode.setAccessible(true);mode.setInt(job,requestedMode);
        Method action=VehicleService.class.getDeclaredMethod("assembleSignal",type);action.setAccessible(true);Exception[] error={null};
        NBTTagCompound[] changedSource={null};boolean[] changed={false};NBTTagCompound before=scan.result.write();List<EntityPainting> paintings=VehiclePaintings.attached(world,scan.result,scan.origin);
        try{VehicleTransferRuntimeChecks.slowDisk(world,()->VehicleTransfer.submit(world,scan.result,scan.origin,()->{
            try{action.invoke(null,job);}catch(InvocationTargetException failure){Throwable cause=failure.getCause();if(cause instanceof Exception)throw (Exception)cause;if(cause instanceof Error)throw (Error)cause;throw failure;}
        },failure->error[0]=failure),()->{if(change!=null&&!changed[0]){changed[0]=true;change.run();changedSource[0]=nativeSource(world,scan.result,scan.origin);}return (change!=null||scan.result.matches(world,scan.origin))&&before.equals(scan.result.write())&&world.getTileEntity(controller)!=null&&paintings.stream().allMatch(p->!p.isDead&&world.getEntityFromUuid(p.getUniqueID())==p);});}catch(Exception preparation){throw new IllegalStateException("Queued player service preparation failed: "+(error[0]==null?preparation:error[0]),error[0]==null?preparation:error[0]);}
        if(change!=null){require(changed[0]&&error[0]!=null,"queued source change must refuse");require(world.getTileEntity(controller)!=null&&paintings.stream().allMatch(p->world.getEntityFromUuid(p.getUniqueID())==p&&!p.isDead),"source blocks and painting retain ownership after refusal");require(changedSource[0].equals(nativeSource(world,scan.result,scan.origin)),"refusal preserves every native block, own-tile field, opaque capability and edited painting");require(!VehicleTransfer.pending(world),"refused transfer retires its unused ownership journal");return null;}
        require(error[0]==null,"queued player service assembly: "+error[0]);
        for(Entity entity:world.loadedEntityList)if(entity instanceof EntityGroundVehicle&&!entity.isDead&&world.getEntityFromUuid(entity.getUniqueID())==entity&&((EntityGroundVehicle)entity).structure!=null&&Math.abs(entity.posX-scan.origin.getX())<.01&&Math.abs(entity.posY-scan.origin.getY())<.01&&Math.abs(entity.posZ-scan.origin.getZ())<.01)return (EntityGroundVehicle)entity;
        throw new IllegalStateException("Saved Taxi service did not publish its vehicle");
    }
    private static NBTTagCompound nativeSource(WorldServer world,VehicleStructure source,BlockPos origin){
        NBTTagCompound snapshot=new NBTTagCompound();NBTTagList cells=new NBTTagList();
        for(VehicleStructure.Cell cell:source.cells){BlockPos pos=origin.add(cell.pos);NBTTagCompound data=new NBTTagCompound();net.minecraft.block.state.IBlockState state=world.getBlockState(pos);data.setString("Block",state.getBlock().getRegistryName().toString());data.setInteger("Meta",state.getBlock().getMetaFromState(state));TileEntity tile=world.getTileEntity(pos);if(tile!=null)data.setTag("Tile",tile.writeToNBT(new NBTTagCompound()));cells.appendTag(data);}
        snapshot.setTag("Blocks",cells);snapshot.setTag("Paintings",VehiclePaintings.entries(VehiclePaintings.capture(source,origin,VehiclePaintings.attached(world,source,origin))));return snapshot;
    }
    private static void park(WorldServer world,EntityPlayerMP actor,EntityGroundVehicle craft)throws Exception{
        Exception[] failure={null};VehicleTransfer.submit(world,()->{VehicleRotation.Plan plan=VehicleRotation.plan(craft);VehicleTransfer.park(world,craft,plan.origin,actor,false);},error->failure[0]=error);VehicleTransferRuntimeChecks.drain(world);require(failure[0]==null,"queued native parking: "+failure[0]);
    }
    private static List<GearTileEntity> roots(EntityGroundVehicle craft){List<GearTileEntity> result=new ArrayList<>();for(TileEntity raw:craft.view.tiles.values())if(raw instanceof GearTileEntity&&((GearTileEntity)raw).isController()&&((GearTileEntity)raw).isLandingAssembly())result.add((GearTileEntity)raw);return result;}
    private static double[] feet(EntityGroundVehicle craft){return roots(craft).stream().mapToDouble(g->{double low=Double.POSITIVE_INFINITY;for(AxisAlignedBB box:GearGeometry.boxes(g,g.progress()))low=Math.min(low,box.minY);return Math.rint((low+craft.posY)*100000)/100000;}).sorted().toArray();}
    private static TileEntityCockpit cockpit(EntityGroundVehicle craft){for(TileEntity raw:craft.view.tiles.values())if(raw instanceof TileEntityCockpit)return (TileEntityCockpit)raw;throw new IllegalStateException("Saved cockpit missing");}
    private static void taxiRoundTrips(EntityGroundVehicle craft){
        for(GearTileEntity root:roots(craft))for(int phase:new int[]{0,1}){
            VehicleStructure.Cell source=craft.structure.at(root.getPos());NBTTagCompound data=root.writeToNBT(new NBTTagCompound()),original=source.tileData();
            if(original.hasKey("ForgeCaps"))data.setTag("ForgeCaps",original.getTag("ForgeCaps").copy());
            NBTTagCompound motion=new NBTTagCompound();motion.setInteger("Schema",1);motion.setInteger("Phase",phase);motion.setInteger("Height",2);motion.setInteger("Amount",1);motion.setDouble("Level",phase);motion.setBoolean("Expand",false);
            if(phase==1){
                VehicleStructure.Cell section=craft.structure.at(root.getPos().down());require(section!=null,"actual saved retained arm section");
                motion.setTag("Sections",ArmStoredSections.retain(Collections.singletonList(new VehicleStructure.Cell(section.pos.subtract(root.getPos()),section.state,VehicleTileData.translated(section.tileData(),BlockPos.ORIGIN.subtract(root.getPos()))))));
                data.setInteger("GearHeight",1);data.setBoolean("GearTargetDeployed",false);NBTTagList feet=data.getTagList("GearFeet",11),moved=new NBTTagList();for(int n=0;n<feet.tagCount();n++){int[] foot=feet.getIntArrayAt(n);moved.appendTag(new NBTTagIntArray(new int[]{foot[0],foot[1]+1,foot[2]}));}data.setTag("GearFeet",moved);
            }
            data.setTag(GearTaxiState.KEY,motion);GearTileEntity loaded=(GearTileEntity)TileEntity.create(craft.view,data.copy());require(loaded!=null,"retained TRACK factory");
            NBTTagCompound after=loaded.writeToNBT(new NBTTagCompound());StringBuilder difference=new StringBuilder();Set<String> keys=new TreeSet<>(data.getKeySet());keys.addAll(after.getKeySet());for(String key:keys)if(!Objects.equals(data.getTag(key),after.getTag(key)))difference.append(key).append(':').append(data.getTag(key)).append(" -> ").append(after.getTag(key)).append(';');
            require(loaded.validTaxiState(),"retained TRACK phase "+phase+" rejected: "+difference);
            MovingBlockSupport.requireExactTileData(new VehicleStructure.Cell(source.pos,source.state,data),loaded);
            for(String corruption:new String[]{"kind","feet","columns"}){
                NBTTagCompound invalid=data.copy();if(corruption.equals("kind"))invalid.setString("GearKind","NONE");else if(corruption.equals("feet"))invalid.setTag("GearFeet",new NBTTagList());else{NBTTagList columns=invalid.getTagList("GearColumns",11).copy();columns.appendTag(new NBTTagIntArray(new int[]{1,0,0}));invalid.setTag("GearColumns",columns);}
                GearTileEntity refused=(GearTileEntity)TileEntity.create(craft.view,invalid);require(refused!=null&&!refused.validTaxiState()&&!refused.isOperational(),"malformed retained TRACK "+corruption+" stays inert in phase "+phase);
                boolean rejected=false;try{MovingBlockSupport.requireExactTileData(new VehicleStructure.Cell(source.pos,source.state,invalid),refused);}catch(IllegalArgumentException expected){rejected=true;}require(rejected,"malformed TRACK own-field rewrite remains refused: "+corruption);
            }
        }
        System.out.println("[vandorlabs][reprolab] saved-track-taxi-nbt PASS original-one-three-three-footprints phase0 phase1 strict-own-fields invalid-kind-feet-columns inert");
    }
    private static void control(EntityGroundVehicle craft,boolean on){require(!craft.isDead&&craft.world.getEntityByID(craft.getEntityId())==craft,"control targets the live recaptured entity");craft.signals.tick();TileEntityCockpit.Control control=cockpit(craft).control("screen_left/0");require(control!=null&&control.getRedstoneChannels().contains(776),"saved Gear control uses channel 776");craft.signals.activateCockpit(control,on?15:0);craft.signals.tick();for(GearTileEntity gear:roots(craft))gear.input();}
    private static void settle(EntityGroundVehicle craft,boolean expanded)throws Exception{
        for(int tick=0;tick<1000;tick++){craft.signals.tick();ModularGearVehicles.tick(craft);boolean done=true;for(GearTileEntity gear:roots(craft)){int phase=gear.taxiPhase();done&=expanded?phase<0:phase==1;}if(done)return;if(tick==249)System.out.println("[vandorlabs][reprolab] saved-track-motion pending expanded="+expanded+" "+motionStatus(craft));Thread.sleep(2);}
        throw new IllegalStateException("Exact saved track motion timed out expanded="+expanded+" "+motionStatus(craft));
    }
    private static String motionStatus(EntityGroundVehicle craft){
        StringBuilder status=new StringBuilder("pos=").append(craft.posX).append(',').append(craft.posY).append(',').append(craft.posZ).append(" yaw=").append(craft.rotationYaw).append(" stopped=").append(craft.stopped()).append(" dead=").append(craft.isDead).append(" transfer=").append(craft.transferInProgress).append(" worldTick=").append(craft.world.getTotalWorldTime()).append(" cacheWaits=").append(craft.collisionCache.waits()).append(" cacheGeneration=").append(craft.collisionCache.generation()).append(" cacheWarming=").append(craft.collisionCache.warming()).append(" cacheFailure=").append(craft.collisionCache.failure()).append(" cacheBypass=").append(craft.collisionCache.bypass());
        for(GearTileEntity gear:roots(craft))status.append(" root=").append(gear.getPos()).append(" progress=").append(gear.progress()).append(" target=").append(gear.target()).append(" operational=").append(gear.isOperational()).append(" phase=").append(gear.taxiPhase()).append(" level=").append(gear.taxiLevel()).append(" amount=").append(gear.taxiAmount()).append(" signal776=").append(com.vandorlabs.redstone.RedstoneChannels.level(craft.view,gear.getPos(),776)).append(" error=").append(gear.error());
        return status.toString();
    }
    private static long paintingDrops(WorldServer world){return world.loadedEntityList.stream().filter(e->!e.isDead&&e instanceof net.minecraft.entity.item.EntityItem&&((net.minecraft.entity.item.EntityItem)e).getItem().getItem()==net.minecraft.init.Items.PAINTING).count();}
    public static void paintingRollback4(WorldServer world,EntityPlayerMP actor)throws Exception{
        double x=actor.posX,y=actor.posY,z=actor.posZ;EntityGroundVehicle craft=null;
        try{
            NBTTagCompound fixture=loadResource(world,"followups4-painting");
            NBTTagCompound original=fixture.getTagList("Entities",10).getCompoundTagAt(0);UUID id=original.getUniqueId("UUID");
            long drops=paintingDrops(world);
            VehicleTransfer.testFault=point->{if(point.equals("painting-detached"))throw new IllegalStateException("injected painting detach failure");};
            boolean refused=false;try{assemble(world,actor,new BlockPos(-142,86,166));}catch(Exception expected){refused=true;}finally{VehicleTransfer.testFault=null;}
            require(refused,"caught assembly failure is exercised");
            require(world.getEntityFromUuid(id) instanceof EntityPainting&&!VehicleTransfer.pending(world),"caught assembly failure restores original native painting and retires journal");
            EntityPainting nativeOwner=(EntityPainting)world.getEntityFromUuid(id);
            require(nativeOwner.onValidSurface()&&nativeOwner.art.title.equals(original.getString("Motive"))&&nativeOwner.getHangingPosition().equals(new BlockPos(original.getInteger("TileX"),original.getInteger("TileY"),original.getInteger("TileZ"))),"caught assembly restores exact native art and hanging coordinates");
            require(paintingDrops(world)==drops,"caught detach failure creates no painting drops");
            craft=assemble(world,actor,new BlockPos(-142,86,166));NBTTagCompound saved=craft.structure.write();
            VehicleTransfer.testFault=point->{if(point.equals("painting-parked"))throw new IllegalStateException("injected painting publication failure");};
            refused=false;try{park(world,actor,craft);}catch(Exception expected){refused=true;}finally{VehicleTransfer.testFault=null;}
            require(refused&&!craft.isDead&&saved.equals(craft.structure.write())&&world.getEntityFromUuid(id)==null&&!VehicleTransfer.pending(world),"caught parking failure restores sole original carried owner with unchanged saved NBT");
            long carried=0;for(Entity e:world.loadedEntityList)if(!e.isDead&&e instanceof EntityGroundVehicle&&((EntityGroundVehicle)e).structure!=null){NBTTagList entries=VehiclePaintings.entries(((EntityGroundVehicle)e).structure);for(int n=0;n<entries.tagCount();n++)if(entries.getCompoundTagAt(n).getUniqueId("UUID").equals(id))carried++;}
            require(carried==1&&paintingDrops(world)==drops,"caught parking failure has exactly one usable carried owner and no painting drops");
            park(world,actor,craft);require(craft.isDead&&world.getEntityFromUuid(id) instanceof EntityPainting,"retry parks restored carried owner safely");
            System.out.println("[vandorlabs][reprolab] saved-painting4-rollback PASS caught-detach caught-publish original-NBT exactly-one-owner retry");
        }finally{VehicleTransfer.testFault=null;if(craft!=null&&!craft.isDead){craft.signals.close();world.removeEntityDangerously(craft);}actor.setPosition(x,y,z);}
    }
    public static void painting4(WorldServer world,EntityPlayerMP actor)throws Exception{
        double x=actor.posX,y=actor.posY,z=actor.posZ;EntityGroundVehicle craft=null;
        try{
            NBTTagCompound fixture=loadResource(world,"followups4-painting");
            NBTTagCompound original=fixture.getTagList("Entities",10).getCompoundTagAt(0);UUID id=original.getUniqueId("UUID");
            require(original.getString("Motive").equals("Aztec2")&&original.getByte("Facing")==2,"exact saved art/facing");
            craft=assemble(world,actor,new BlockPos(-142,86,166));
            require(VehiclePaintings.entries(craft.structure).tagCount()==1&&world.getEntityFromUuid(id)==null,"saved painting exclusively carried");
            NBTTagCompound saved=craft.structure.write();
            try{park(world,actor,craft);}catch(Exception failure){
                require(!craft.isDead&&saved.equals(craft.structure.write())&&world.getEntityFromUuid(id)==null,"failed parking retains exact sole carried painting owner");
                throw failure;
            }
            require(craft.isDead&&world.getEntityFromUuid(id) instanceof EntityPainting,"saved painting returns to one native owner");
            EntityPainting restored=(EntityPainting)world.getEntityFromUuid(id);
            require(restored.onValidSurface()&&restored.art.title.equals("Aztec2")&&restored.facingDirection.getHorizontalIndex()==2,"saved painting native support/art/facing restored");
            long owners=world.loadedEntityList.stream().filter(e->!e.isDead&&e.getUniqueID().equals(id)).count();require(owners==1,"one usable native painting UUID");
            require(!VehicleTransfer.pending(world),"successful parking retires ownership journal");
            for(int heading=0;heading<4;heading++){
                loadResource(world,"followups4-painting");craft=assemble(world,actor,new BlockPos(-142,86,166));
                // Exercise parking's actual heading/position transform, including grid rounding.
                craft.rotationYaw=heading*90;craft.setPosition(craft.posX+48.49,craft.posY,craft.posZ+48.51);
                VehicleRotation.Plan plan=VehicleRotation.plan(craft);
                for(VehicleStructure.Cell cell:plan.structure.cells){BlockPos at=plan.origin.add(cell.pos);world.getChunkFromBlockCoords(at);require(world.isAirBlock(at),"cardinal parking destination clear heading="+heading+" at="+at);}
                NBTTagCompound expected=VehiclePaintings.entries(plan.structure).getCompoundTagAt(0);
                if(heading==0){
                    EntityGroundVehicle blocker=new EntityGroundVehicle(world);blocker.install(VehiclePaintings.capture(craft.structure,BlockPos.ORIGIN,Collections.emptyList()));blocker.setPosition(craft.posX,craft.posY,craft.posZ);
                    require(world.spawnEntity(blocker),"other vehicle collision blocker published");VehicleLookup.update(blocker);
                    NBTTagCompound retained=craft.structure.write();long beforeDrops=paintingDrops(world);boolean refused=false;
                    try{park(world,actor,craft);}catch(Exception expectedFailure){refused=true;}finally{blocker.signals.close();world.removeEntityDangerously(blocker);VehicleLookup.remove(blocker);}
                    require(refused&&!craft.isDead&&retained.equals(craft.structure.write())&&world.getEntityFromUuid(id)==null&&paintingDrops(world)==beforeDrops&&!VehicleTransfer.pending(world),"another vehicle still obstructs painting publication without loss or drops");
                }
                try{park(world,actor,craft);}catch(Exception failure){throw new IllegalStateException("Saved painting cardinal parking heading="+heading+" origin="+plan.origin+" yaw="+craft.rotationYaw+" position="+craft.posX+","+craft.posY+","+craft.posZ,failure);}restored=(EntityPainting)world.getEntityFromUuid(id);
                require(craft.isDead&&restored!=null&&restored.onValidSurface()&&restored.art.title.equals("Aztec2")&&restored.facingDirection.getHorizontalIndex()==expected.getByte("Facing")&&restored.getHangingPosition().equals(plan.origin.add(expected.getInteger("TileX"),expected.getInteger("TileY"),expected.getInteger("TileZ"))),"saved painting offset/cardinal native support heading="+heading);
                require(world.loadedEntityList.stream().filter(e->!e.isDead&&e.getUniqueID().equals(id)).count()==1&&!VehicleTransfer.pending(world),"offset/cardinal sole owner and retired journal heading="+heading);
                VehiclePaintings.remove(world,plan.structure,plan.origin);VehicleTransfer.blocks(world,plan.structure,plan.origin,false);
            }
            System.out.println("[vandorlabs][reprolab] saved-painting4 PASS exact-native-cells-NBT Aztec2-north queued-assemble-park cardinal-offset-grid-rounding other-vehicle-obstruction exactly-one-native-owner");
        }finally{if(craft!=null&&!craft.isDead){craft.signals.close();world.removeEntityDangerously(craft);}actor.setPosition(x,y,z);}
    }
    public static void run(WorldServer world,EntityPlayerMP actor)throws Exception{
        String selected=System.getProperty("vandorlabs.followups3Case","");double x=actor.posX,y=actor.posY,z=actor.posZ;
        try{
            if(!selected.equals("tracks")){
                NBTTagCompound fixture=load(world,"painting");UUID id=fixture.getTagList("Entities",10).getCompoundTagAt(0).getUniqueId("UUID");
                EntityGroundVehicle craft=assemble(world,actor,new BlockPos(-141,86,166));
                require(VehiclePaintings.entries(craft.structure).tagCount()==1&&world.getEntityFromUuid(id)==null,"exact painting has only carried ownership");
                NBTTagCompound saved=craft.structure.write();craft.install(VehicleStructure.read(saved));require(saved.equals(craft.structure.write()),"saved painting data and opaque caps survive reload");
                for(int n=0;n<4;n++){VehicleStructure rotated=VehicleRotation.rotate(craft.structure,craft.view,1);craft.install(rotated);}require(saved.equals(craft.structure.write()),"exact painting and native tiles survive four rotations");
                park(world,actor,craft);require(world.getEntityFromUuid(id) instanceof EntityPainting,"native painting restored exactly once");
                craft=assemble(world,actor,new BlockPos(-141,86,166));require(VehiclePaintings.entries(craft.structure).tagCount()==1&&world.getEntityFromUuid(id)==null,"exact painting recapture has one owner");park(world,actor,craft);
                load(world,"painting");assemble(world,actor,new BlockPos(-141,86,166),()->{
                    for(EntityPainting painting:world.getEntitiesWithinAABB(EntityPainting.class,new AxisAlignedBB(-146,82,153,-129,92,170))){painting.art=EntityPainting.EnumArt.AZTEC;break;}
                });
                load(world,"painting");assemble(world,actor,new BlockPos(-141,86,166),()->{
                    TileEntity tile=world.getTileEntity(new BlockPos(-141,86,166));tile.getTileData().setInteger("ChangedDuringPreparation",1);tile.markDirty();
                });
                System.out.println("[vandorlabs][reprolab] saved-taxi-painting PASS exact-native-layout queued-service raw-preflight blocked-disk unchanged-source journal park reload four-turns recapture");
            }
            if(!selected.equals("painting")){
                load(world,"tracks");EntityGroundVehicle craft=assemble(world,actor,new BlockPos(-163,85,190));
                require(roots(craft).size()==3&&roots(craft).stream().allMatch(g->g.assembly().kind()==com.vandorlabs.gear.core.GearTopology.FootKind.TRACK),"actual three TRACK assemblies");
                require(roots(craft).stream().mapToInt(g->g.assembly().feet().size()).sum()==7,"actual one/three/three track footprints");
                taxiRoundTrips(craft);double initial=craft.posY;double[] foot=feet(craft);int material=craft.structure.cells.size();control(craft,true);control(craft,false);settle(craft,false);
                require(Math.abs(craft.posY-(initial-1))<1e-6&&Arrays.equals(foot,feet(craft)),"exact saved chassis descends one block with anchored tracks");
                NBTTagCompound shortSaved=craft.structure.write();craft.install(VehicleStructure.read(shortSaved));require(shortSaved.equals(craft.structure.write()),"shortened saved track section ownership reload");
                BlockPos controller=new BlockPos(craft.toWorld(new Vec3d(craft.structure.controller().pos).addVector(.5,.5,.5)));park(world,actor,craft);craft=assemble(world,actor,controller);
                control(craft,true);settle(craft,true);require(Math.abs(craft.posY-initial)<1e-6&&craft.structure.cells.size()==material&&Arrays.equals(foot,feet(craft)),"park/recapture raises exact original tracks and all retained arm material");park(world,actor,craft);
                System.out.println("[vandorlabs][reprolab] saved-taxi-tracks PASS exact-three-assemblies seven-track-cells cockpit-channel776 queued-service anchored-feet one-block-descent reload park recapture retained-material raise");
            }
        }finally{actor.setPosition(x,y,z);}
    }
}
