package com.vandorlabs.vehicle;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import java.io.*;
import java.util.*;

/** Versioned immutable structure. Local coordinates are independent of its current world position. */
public final class VehicleStructure {
    public static final int MAX_BLOCKS=VehicleHullLimits.MAX_BLOCKS, MAX_AXIS=VehicleHullLimits.MAX_AXIS, MAX_NBT_BYTES=4*1024*1024;
    public static final int SCHEMA=1;
    private static final Set<String> GEAR_POSE_KEYS=new HashSet<>(Arrays.asList("GearProgress","GearBlocked","GearTargetDeployed","GearSignalKnown","GearLastSignal","GearLastLevel","GearTrackingSignal","GearRevision","SurfaceDepartureActive","GearParkingHold","GearCouplerPassive"));
    private static final Set<String> TAXI_POSE_KEYS=new HashSet<>(Arrays.asList("Level","Expand","Settle"));
    private static boolean sameGearField(String key,NBTBase before,NBTBase after){
        if(!key.equals(com.vandorlabs.gear.GearTaxiState.KEY)||!(before instanceof NBTTagCompound)||!(after instanceof NBTTagCompound))return Objects.equals(before,after);
        NBTTagCompound a=(NBTTagCompound)before,b=(NBTTagCompound)after;
        for(String name:a.getKeySet())if(!TAXI_POSE_KEYS.contains(name)&&!Objects.equals(a.getTag(name),b.getTag(name)))return false;
        for(String name:b.getKeySet())if(!TAXI_POSE_KEYS.contains(name)&&!a.hasKey(name))return false;
        return true;
    }
    public static final class Cell {
        public final BlockPos pos;
        public final IBlockState state;
        private final NBTTagCompound tile;
        private final Object gearConfigurationIdentity;
        private volatile List<com.vandorlabs.coupler.CouplerAssociation> couplerClaims;
        public Cell(BlockPos pos,IBlockState state,NBTTagCompound tile) {
            this.pos=pos.toImmutable();this.state=state;this.tile=tile==null?null:com.vandorlabs.ramp.RampCopyData.canonicalizeSets(BuildingBlockCompat.canonical(state,com.vandorlabs.redstone.TransmitterSlots.normalize(tile.copy())));this.gearConfigurationIdentity=state.getBlock() instanceof com.vandorlabs.gear.GearBlock?new Object():null;
        }
        private Cell(BlockPos pos,IBlockState state,NBTTagCompound frozen,Object identity){this.pos=pos;this.state=state;this.tile=frozen;this.gearConfigurationIdentity=identity;}
        public Object gearConfigurationIdentity(){return gearConfigurationIdentity;}
        NBTTagCompound gearConfigurationData(){
            if(gearConfigurationIdentity==null||tile==null)throw new IllegalArgumentException("Gear configuration unavailable");NBTTagCompound normalized=tile.copy();for(String key:GEAR_POSE_KEYS)normalized.removeTag(key);
            if(normalized.hasKey(com.vandorlabs.gear.GearTaxiState.KEY,10)){NBTTagCompound motion=normalized.getCompoundTag(com.vandorlabs.gear.GearTaxiState.KEY);for(String key:TAXI_POSE_KEYS)motion.removeTag(key);}return normalized;
        }

        /** Shares only already-private frozen children; every exported NBT tree remains a defensive copy. */
        Cell withArmObserverStatus(NBTTagCompound payload){
            NBTTagCompound data=tileData();
            data.setTag("ArmPayload",payload.copy());
            Cell updated=new Cell(pos,state,data,gearConfigurationIdentity);
            updated.couplerClaims=couplerClaims;
            return updated;
        }
        public Cell withGearPose(com.vandorlabs.gear.GearTileEntity gear){
            if(!(state.getBlock() instanceof com.vandorlabs.gear.GearBlock)||tile==null||!pos.equals(gear.getPos())||!"vandorlabs:modular_gear".equals(tile.getString("id")))throw new IllegalArgumentException("Current gear pose owner changed");
            if(gear.hasFailedArmSnapshot())return new Cell(pos,state,gear.currentData(tileData()));
            if(!tile.hasKey("x",3)||!tile.hasKey("y",3)||!tile.hasKey("z",3)||tile.getInteger("x")!=pos.getX()||tile.getInteger("y")!=pos.getY()||tile.getInteger("z")!=pos.getZ())return new Cell(pos,state,gear.currentData(tileData()));
            NBTTagCompound pose=gear.currentPoseData(),next=new NBTTagCompound();
            if(!pose.hasKey("GearProgress",6)||!Double.isFinite(pose.getDouble("GearProgress"))||pose.getDouble("GearProgress")<0||pose.getDouble("GearProgress")>1||!pose.hasKey("GearRevision",3))throw new IllegalArgumentException("Invalid gear pose scalars");
            for(String key:new String[]{"GearBlocked","GearTargetDeployed","GearSignalKnown","GearLastSignal"})if(!pose.hasKey(key,1))throw new IllegalArgumentException("Invalid gear pose flag");
            if(pose.hasKey("GearCouplerPassive")&&!pose.hasKey("GearCouplerPassive",1))throw new IllegalArgumentException("Invalid passive Coupler flag");
            if(pose.hasKey("GearParkingHold")&&!pose.hasKey("GearParkingHold",1))throw new IllegalArgumentException("Invalid parking hold flag");
            if(pose.hasKey("SurfaceDepartureActive")&&!pose.hasKey("SurfaceDepartureActive",1))throw new IllegalArgumentException("Invalid surface departure flag");
            for(String key:tile.getKeySet())if(!GEAR_POSE_KEYS.contains(key))next.setTag(key,tile.getTag(key));
            for(String key:pose.getKeySet()){if(!GEAR_POSE_KEYS.contains(key))throw new IllegalArgumentException("Unexpected gear pose field");next.setTag(key,pose.getTag(key).copy());}
            Cell result=new Cell(pos,state,next,gearConfigurationIdentity);result.couplerClaims=couplerClaims;return result;
        }
        boolean hasCouplerClaims(){return !couplerClaims().isEmpty();}
        /** Read only known own-data paths. Never walks provider-owned capability compounds. */
        private List<com.vandorlabs.coupler.CouplerAssociation> couplerClaims(){
            List<com.vandorlabs.coupler.CouplerAssociation> cached=couplerClaims;if(cached!=null)return cached;
            if(tile==null||!(state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler)&&!(state.getBlock() instanceof com.vandorlabs.gear.GearBlock)||state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler&&!tile.hasKey(com.vandorlabs.coupler.CouplerAssociationData.KEY)||state.getBlock() instanceof com.vandorlabs.gear.GearBlock&&!tile.hasKey("ArmPayload",10))return couplerClaims=Collections.emptyList();
            List<com.vandorlabs.coupler.CouplerAssociation> found=new ArrayList<>();
            if(state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler)headClaims(tile,found);else gearClaims(tile,0,found);
            return couplerClaims=found.isEmpty()?Collections.emptyList():Collections.unmodifiableList(found);
        }
        private static void headClaims(NBTTagCompound own,List<com.vandorlabs.coupler.CouplerAssociation> out){
            if(!own.hasKey(com.vandorlabs.coupler.CouplerAssociationData.KEY))return;
            if(out.size()>=2048)throw new IllegalArgumentException("Coupler claim budget exceeded");
            com.vandorlabs.coupler.CouplerAssociation proof=com.vandorlabs.coupler.CouplerAssociationData.read(own);
            if(!own.hasKey("CouplerControlIdentityMost",4)||!own.hasKey("CouplerControlIdentityLeast",4)||!proof.head.equals(own.getUniqueId("CouplerControlIdentity")))throw new IllegalArgumentException("Coupler association head identity changed");out.add(proof);
        }
        private static void gearClaims(NBTTagCompound own,int depth,List<com.vandorlabs.coupler.CouplerAssociation> out){
            if(!own.hasKey("ArmPayload",10))return;if(depth>=8)throw new IllegalArgumentException("Coupler claim nesting exceeds eight snapshots");
            NBTTagCompound payload=own.getCompoundTag("ArmPayload");
            for(String field:new String[]{"Blocks","PlacedBlocks"}){
                if(!payload.hasKey(field,10))continue;NBTTagList rows=payload.getCompoundTag(field).getTagList("Blocks",10);if(rows.tagCount()>MAX_BLOCKS)throw new IllegalArgumentException("Coupler claim snapshot exceeds block budget");
                for(int i=0;i<rows.tagCount();i++){NBTTagCompound row=rows.getCompoundTagAt(i);if(!row.hasKey("Tile",10))continue;NBTTagCompound nested=row.getCompoundTag("Tile");String id=nested.getString("id");if("vandorlabs:square_coupler".equals(id))headClaims(nested,out);else if("vandorlabs:modular_gear".equals(id))gearClaims(nested,depth+1,out);}
            }
        }
        public NBTTagCompound tileData(){return tile==null?null:tile.copy();}
        NBTTagCompound tileFields(String[] names){NBTTagCompound result=new NBTTagCompound();if(tile!=null)for(String name:names)if(tile.hasKey(name))result.setTag(name,tile.getTag(name).copy());return result;}

        public boolean hasTileData(){return tile!=null;}
        public boolean sameTileData(Cell other){return com.vandorlabs.surface.TextureJoinMigration.same(tile,other.tile);}
        /** Compare private immutable data without exporting or decoding opaque provider envelopes. */
        public boolean sameTileData(NBTTagCompound incoming){return com.vandorlabs.surface.TextureJoinMigration.same(tile,incoming);}
        /** A root-only control delta cannot transfer native/captured arm ownership. */
        public boolean sameArmOwnership(NBTTagCompound incoming){
            if(tile==null||incoming==null)return tile==incoming;
            return Objects.equals(tile.getTag("ArmPayload"),incoming.getTag("ArmPayload"))
                    &&Objects.equals(tile.getTag("ArmStoredSections"),incoming.getTag("ArmStoredSections"))
                    &&sameGearField(com.vandorlabs.gear.GearTaxiState.KEY,tile.getTag(com.vandorlabs.gear.GearTaxiState.KEY),incoming.getTag(com.vandorlabs.gear.GearTaxiState.KEY));
        }
        /** Pose and input edges do not change the assembled gear's baked block model. */
        public boolean sameGearConfiguration(Cell other){
            if(gearConfigurationIdentity!=null&&gearConfigurationIdentity==other.gearConfigurationIdentity)return true;
            if(Objects.equals(tile,other.tile))return true;
            if(tile==null||other.tile==null)return false;
            for(String key:tile.getKeySet())if(!GEAR_POSE_KEYS.contains(key)&&!sameGearField(key,tile.getTag(key),other.tile.getTag(key)))return false;
            for(String key:other.tile.getKeySet())if(!GEAR_POSE_KEYS.contains(key)&&!tile.hasKey(key))return false;
            return true;
        }
        public int tileInteger(String key){return tile==null?0:tile.getInteger(key);}
        public long tileLong(String key){return tile==null?0:tile.getLong(key);}
        public boolean tileBoolean(String key){return tile!=null&&tile.getBoolean(key);}
        public boolean hasTileKey(String key){return tile!=null&&tile.hasKey(key);}
        public boolean hasTileKey(String key,int type){return tile!=null&&tile.hasKey(key,type);}
        public String tileString(String key){return tile==null?"":tile.getString(key);}
    }
    public final List<Cell> cells;
    final List<Cell> maxwellCells,rackCells;
    public final boolean speedModule;
    public final BlockPos seat;
    public final EnumFacing facing;
    public final int gearCount;
    public final AxisAlignedBB bounds;
    private final Map<BlockPos,Cell> byPosition;
    private final List<BlockPos> pilotSeats;
    private final List<BlockPos> passengerSeats;
    private final Cell controller;
    private final NBTTagList paintingData=new NBTTagList();
    NBTTagList paintings(){return paintingData.copy();}
    public final List<Cell> liftCells,exhaustCells,gearCovers,couplers;
    public final boolean hasThruster,hasNonWheeledGear,hasSkisOnly;
    public final boolean displayOnly;
    private VehicleWorld componentView;
    private VehicleWorld.CouplerScope componentScope;
    VehicleWorld.CouplerScope componentScope(){return componentScope;}
    VehicleCouplerTopology couplerTopology;
    // Completed weight of this frozen snapshot, populated by the incremental discovery scan.
    double measuredMass = -1;
    int activeLiftCapacity=-1,activeLiftCount;
    boolean needsComponentView(){return splitComponents||!couplers.isEmpty();}
    VehicleWorld componentView(){return componentView;}
    private Set<BlockPos> activeCells;
    private boolean derivingComponents;
    private final boolean splitComponents;
    private int encodedLength=-1;
    private static int tileLength(NBTTagCompound tile) throws IOException {
        NBTTagCompound wrapper=new NBTTagCompound();
        if(tile!=null)wrapper.setTag("Tile",tile);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        CompressedStreamTools.write(wrapper,new DataOutputStream(bytes));
        return bytes.size();
    }
    /** NBT palette and block headers are identical when only tile contents change. */
    public int lengthWithTiles(Map<BlockPos,NBTTagCompound> changed) throws IOException {
        if(encodedLength<0)encode();
        long length=encodedLength;
        for(Map.Entry<BlockPos,NBTTagCompound> entry:changed.entrySet()){
            Cell old=at(entry.getKey());
            if(old==null)throw new IOException("Unknown vehicle cell");
            length+=(long)tileLength(entry.getValue())-tileLength(old.tile);
        }
        if(length<0||length>Integer.MAX_VALUE)throw new IOException("Invalid vehicle data length");
        return (int)length;
    }
    void inheritEncodedLength(VehicleStructure before) {
        if(before.encodedLength<0||before.cells.size()!=cells.size()||before.gearCount!=gearCount||before.facing!=facing||!before.seat.equals(seat)||before.displayOnly!=displayOnly)return;
        Map<BlockPos,NBTTagCompound> changed=new LinkedHashMap<>();
        for(Cell cell:cells){Cell old=before.at(cell.pos);if(old==null||old.state!=cell.state)return;if(cell!=old&&cell.gearConfigurationIdentity!=null&&cell.gearConfigurationIdentity==old.gearConfigurationIdentity)return;/* Pose revisions leave exact encoding on demand; never recount opaque payload bytes here. */if(!cell.sameTileData(old))changed.put(cell.pos,cell.tile);}
        try{encodedLength=before.lengthWithTiles(changed);}catch(IOException invalid){encodedLength=-1;}
    }
    void componentView(VehicleWorld view){componentView(view,true);}
    void componentView(VehicleWorld view,boolean explicit){
        if(view==null||view.structure!=this)throw new IllegalArgumentException("Current component view required");
        VehicleWorld.CouplerScope next=view.couplerScope();
        if(!explicit&&componentScope!=null&&next==null)return;
        boolean changed=!VehicleWorld.CouplerScope.same(componentScope,next);
        if(componentView!=view||changed){componentView=view;componentScope=next;activeFootKinds=-1;activePropulsion=-1;activeThrusters=-1;if(changed){activeCells=null;couplerTopology=null;activeLiftCapacity=-1;}}
    }
    void inheritComponents(VehicleStructure before){
        if(before.activeCells==null||before.cells.size()!=cells.size()||!VehicleWorld.CouplerScope.same(componentScope,before.componentScope))return;
        for(Cell cell:cells){Cell old=before.at(cell.pos);if(old==null||old.state!=cell.state||cell.state.getBlock() instanceof com.vandorlabs.gear.GearBlock&&!old.sameGearConfiguration(cell)||cell.state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler&&!old.sameTileData(cell))return;}
        activeCells=before.activeCells;activeFootKinds=before.activeFootKinds;activePropulsion=before.activePropulsion;activeThrusters=before.activeThrusters;
    }
    /** Validate every known claim before a view can authorize motion, including non-articulated heads. */
    void requireCouplerScope(VehicleWorld.CouplerScope scope){for(int i=0;i<cells.size();i++){List<com.vandorlabs.coupler.CouplerAssociation> claims=cells.get(i).couplerClaims();for(int j=0;j<claims.size();j++){com.vandorlabs.coupler.CouplerAssociation proof=claims.get(j);if(scope==null||!proof.vehicle.equals(scope.owner)||!proof.generation.equals(scope.generation))throw new IllegalArgumentException("Coupler association requires matching external ownership scope");}}}
    public boolean isActive(BlockPos pos){
        if(displayOnly||derivingComponents)return byPosition.containsKey(pos);
        if(activeCells==null){
            if(!splitComponents)return byPosition.containsKey(pos);
            if(componentView==null)return false;
            derivingComponents=true;try{activeCells=VehicleScan.activeCells(componentView.structure==this?componentView:new VehicleWorld(componentView.parent,this,componentScope));}finally{derivingComponents=false;}
        }
        return activeCells.contains(pos);
    }

    private int activePropulsion=-1;
    public boolean activeThruster(){
        if(!splitComponents)return hasThruster;
        if(activePropulsion<0){activePropulsion=0;for(Cell cell:exhaustCells)if(isActive(cell.pos)&&!VehicleFlight.lift(cell.state.getBlock())){activePropulsion=1;break;}}
        return activePropulsion==1;
    }
    private int activeThrusters=-1;
    /** Active vehicle thruster blocks (Rocket Thruster, Ion Drive, Plasma Vent, Impulse Engine), excluding lift blocks. */
    public int activeThrusterCount(){
        if(activeThrusters<0){int count=0;for(Cell cell:exhaustCells)if((!splitComponents||isActive(cell.pos))&&!VehicleFlight.lift(cell.state.getBlock()))count++;activeThrusters=count;}
        return activeThrusters;
    }
    private int activeFootKinds=-1;
    private int activeFootKinds(){
        if(!splitComponents)return (hasNonWheeledGear?1:0)|(hasSkisOnly?2:0);
        if(activeFootKinds>=0)return activeFootKinds;
        boolean non=false,ski=false,other=false;
        for(Cell cell:cells)if(isActive(cell.pos)){
            net.minecraft.block.Block block=cell.state.getBlock();
            non|=com.vandorlabs.blocks.BlockNonWheeledLandingGear.forbidsTaxi(block);
            if(block instanceof com.vandorlabs.gear.GearBlock){com.vandorlabs.gear.GearBlock.Kind kind=((com.vandorlabs.gear.GearBlock)block).kind();ski|=kind==com.vandorlabs.gear.GearBlock.Kind.SKI;other|=kind==com.vandorlabs.gear.GearBlock.Kind.WHEEL||kind==com.vandorlabs.gear.GearBlock.Kind.PLATE;}
            else if(block instanceof com.vandorlabs.blocks.BlockNonWheeledLandingGear){boolean isSki=((com.vandorlabs.blocks.BlockNonWheeledLandingGear)block).ski;ski|=isSki;other|=!isSki;}
            else if(block instanceof com.vandorlabs.blocks.BlockLandingGear||block instanceof com.vandorlabs.blocks.BlockWheel)other=true;
        }
        return activeFootKinds=(non?1:0)|(ski&&!other?2:0);
    }
    public boolean activeNonWheeledGear(){return (activeFootKinds()&1)!=0;}
    public boolean activeSkisOnly(){return (activeFootKinds()&2)!=0;}
    public VehicleStructure(List<Cell> cells,BlockPos seat,EnumFacing facing,int gearCount) {
        this(cells,seat,facing,gearCount,false);
    }
    /** An inert display snapshot shares block/tile preservation without vehicle requirements. */
    public static VehicleStructure display(List<Cell> cells){return new VehicleStructure(cells,BlockPos.ORIGIN,EnumFacing.NORTH,0,true);}
    private VehicleStructure(List<Cell> cells,BlockPos seat,EnumFacing facing,int gearCount,boolean displayOnly) {
        if(cells.isEmpty()&&!displayOnly||cells.size()>MAX_BLOCKS||!facing.getAxis().isHorizontal()||gearCount<1&&!displayOnly)
            throw new IllegalArgumentException("Invalid vehicle structure");
        Map<BlockPos,Cell> positions=new LinkedHashMap<>();
        List<BlockPos> seats=new ArrayList<>(),passengers=new ArrayList<>();List<Cell> lifts=new ArrayList<>(),exhausts=new ArrayList<>(),covers=new ArrayList<>(),couplerCells=new ArrayList<>();
        List<Cell> drives=Collections.emptyList(),racks=Collections.emptyList();boolean thruster=false,nonWheeled=false,skis=false,otherFeet=false;Cell control=null;
        boolean speedModule=false;
        int x=0,y=0,z=0;
        for(Cell cell:cells) {
            if(cell.tile!=null&&cell.tile.hasKey("ForgeData",10)&&cell.tile.getCompoundTag("ForgeData").hasKey(VehiclePaintings.KEY,9)){NBTTagList list=cell.tile.getCompoundTag("ForgeData").getTagList(VehiclePaintings.KEY,10);for(int i=0;i<list.tagCount();i++){if(paintingData.tagCount()>=64)throw new IllegalArgumentException("Too many vehicle paintings");paintingData.appendTag(list.getCompoundTagAt(i).copy());}}
            if(cell.pos.getX()<0||cell.pos.getY()<0||cell.pos.getZ()<0
                    ||cell.pos.getX()>=(displayOnly?128:MAX_AXIS)||cell.pos.getY()>=(displayOnly?128:MAX_AXIS)||cell.pos.getZ()>=(displayOnly?128:MAX_AXIS)
                    ||positions.put(cell.pos,cell)!=null)throw new IllegalArgumentException("Invalid vehicle cell");
            x=Math.max(x,cell.pos.getX()+1);y=Math.max(y,cell.pos.getY()+1);z=Math.max(z,cell.pos.getZ()+1);
            if(VehicleSeats.supports(cell.state)&&VehicleSeats.lower(cell.state,cell.pos).equals(cell.pos))passengers.add(cell.pos);
            if(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockPilotSeat
                    && !cell.state.getValue(com.vandorlabs.blocks.BlockPilotSeat.UPPER))seats.add(cell.pos);
            if(control==null&&cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockVehicleController)control=cell;
            if(com.vandorlabs.blocks.BlockNonWheeledLandingGear.forbidsTaxi(cell.state.getBlock()))nonWheeled=true;
            net.minecraft.block.Block gear=cell.state.getBlock();
            if(gear instanceof com.vandorlabs.blocks.BlockModuleRack && cell.tile!=null){
                if(racks.isEmpty())racks=new ArrayList<>();
                racks.add(cell);
                NBTTagList items=cell.tile.getTagList("Items",10);
                for(int i=0;i<items.tagCount();i++){
                    NBTTagCompound item=items.getCompoundTagAt(i);
                    if(com.vandorlabs.rack.ModuleRackPolicy.SPEED_ID.equals(item.getString("id")) && item.getByte("Count")>0 && (item.getByte("Slot")&255)<4)speedModule=true;
                }
            }
            if(gear instanceof com.vandorlabs.blocks.BlockConstructorCore&&com.vandorlabs.drives.MaxwellEngine.DESIGN.equals(((com.vandorlabs.blocks.BlockConstructorCore)gear).design)){
                if(drives.isEmpty())drives=new ArrayList<>();
                drives.add(cell);
            }
            if(gear instanceof com.vandorlabs.gear.GearBlock){com.vandorlabs.gear.GearBlock.Kind kind=((com.vandorlabs.gear.GearBlock)gear).kind();if(kind==com.vandorlabs.gear.GearBlock.Kind.SKI)skis=true;else if(kind==com.vandorlabs.gear.GearBlock.Kind.PLATE||kind==com.vandorlabs.gear.GearBlock.Kind.WHEEL)otherFeet=true;}
            else if(gear instanceof com.vandorlabs.blocks.BlockNonWheeledLandingGear){if(((com.vandorlabs.blocks.BlockNonWheeledLandingGear)gear).ski)skis=true;else otherFeet=true;}
            else if(gear instanceof com.vandorlabs.blocks.BlockLandingGear||gear instanceof com.vandorlabs.blocks.BlockWheel)otherFeet=true;
            if(gear instanceof com.vandorlabs.blocks.BlockProgrammableTrapdoor&&cell.tile!=null&&cell.tile.getBoolean("TrapdoorCover"))covers.add(cell);
            if(gear instanceof com.vandorlabs.coupler.BlockCoupler)couplerCells.add(cell);
            if(VehicleFlight.exhaust(cell.state.getBlock()))exhausts.add(cell);
            if(VehicleFlight.lift(cell.state.getBlock()))lifts.add(cell);
            else if(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockPropulsionLight)thruster=true;
        }
        if(control==null)for(Cell cell:cells)if(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockCockpit){control=cell;break;}
        if(!displayOnly && (!positions.containsKey(seat)||!(positions.get(seat).state.getBlock() instanceof com.vandorlabs.blocks.BlockPilotSeat)))
            throw new IllegalArgumentException("Missing pilot seat");
        this.splitComponents=cells.stream().filter(c->c.state.getBlock() instanceof com.vandorlabs.blocks.BlockVehicleController).limit(2).count()>1;
        this.cells=Collections.unmodifiableList(new ArrayList<>(cells));this.byPosition=Collections.unmodifiableMap(positions);
        this.speedModule=speedModule;
        this.rackCells=racks.isEmpty()?racks:Collections.unmodifiableList(racks);
        this.maxwellCells=drives.isEmpty()?drives:Collections.unmodifiableList(drives);
        this.pilotSeats=Collections.unmodifiableList(seats);this.passengerSeats=Collections.unmodifiableList(passengers);this.controller=control;this.gearCovers=Collections.unmodifiableList(covers);this.couplers=Collections.unmodifiableList(couplerCells);this.liftCells=Collections.unmodifiableList(lifts);this.exhaustCells=Collections.unmodifiableList(exhausts);this.hasThruster=thruster;this.hasNonWheeledGear=nonWheeled;this.hasSkisOnly=skis&&!otherFeet;
        this.seat=seat.toImmutable();this.facing=facing;this.gearCount=gearCount;this.bounds=new AxisAlignedBB(0,0,0,x,y,z);this.displayOnly=displayOnly;
    }
    public Cell at(BlockPos pos){return byPosition.get(pos);}
    public List<BlockPos> passengerSeats(){return passengerSeats;}
    public List<BlockPos> pilotSeats(){
        return pilotSeats;
    }
    public boolean hasDedicatedController(){return controller!=null&&controller.state.getBlock() instanceof com.vandorlabs.blocks.BlockVehicleController;}
    public Cell controller(){
        return controller;
    }
    /** Raw ownership comparison for exact copies, without vehicle parking/legacy normalization. */
    /** Exact immutable comparison without building two complete serialized NBT trees. */
    public boolean sameSnapshot(VehicleStructure other){
        return sameSnapshot(other,false);
    }
    boolean sameParkingPreview(VehicleStructure other){return sameSnapshot(other,true);}
    private boolean sameSnapshot(VehicleStructure other,boolean parkingPreview){
        if(this==other)return true;
        if(other==null||displayOnly!=other.displayOnly||gearCount!=other.gearCount||facing!=other.facing||!seat.equals(other.seat)||cells.size()!=other.cells.size())return false;
        for(int i=0;i<cells.size();i++){
            Cell a=cells.get(i),b=other.cells.get(i);
            if(a==b)continue;
            if(!a.pos.equals(b.pos)||a.state!=b.state)return false;
            if(!a.sameTileData(b)&&!(parkingPreview&&maxwellCells.contains(a)&&sameMaxwellPreview(a,b)))return false;
        }
        return true;
    }
    private static boolean sameMaxwellPreview(Cell a,Cell b){
        NBTTagCompound before=a.tileData(),after=b.tileData();
        if(before==null||after==null)return false;
        // The final, frozen snapshot still retains the drive's current fuel and throttle.
        for(String key:new String[]{"MaxwellFuel","MaxwellBurnUnits","MaxwellBurnMicro","MaxwellActiveLevel","NavigationScreenOn"}){
            before.removeTag(key);after.removeTag(key);
        }
        return com.vandorlabs.surface.TextureJoinMigration.same(before,after);
    }
    public boolean matchesExact(World world,BlockPos origin){
        for(Cell cell:cells){BlockPos at=origin.add(cell.pos);if(!world.isBlockLoaded(at)||world.getBlockState(at)!=cell.state)return false;TileEntity tile=world.getTileEntity(at);
            if(MekanismTankCompat.reactorGlass(tile)&&!MekanismTankCompat.standaloneReactorGlass(tile))return false;
            if(cell.tile==null){if(tile!=null)return false;}
            else if(tile==null||!cell.tile.equals(BuildingBlockCompat.canonical(cell.state,VehicleTileData.translated(TransferNetworkCompat.write(tile),BlockPos.ORIGIN.subtract(origin)))))return false;
        }
        return true;
    }
    public boolean matches(World world,BlockPos origin) {
        for(Cell cell:cells) {
            BlockPos p=origin.add(cell.pos);
            if(!world.isBlockLoaded(p))return false;
            VehicleStructure.Cell original=VehicleEscalators.original(world,this,origin,p);
            if(original!=null){
                if(original.state!=cell.state)return false;
                NBTTagCompound expected=cell.tileData(),actual=original.tileData()==null?null:VehicleTileData.translated(original.tileData(),BlockPos.ORIGIN.subtract(origin));
                if(!java.util.Objects.equals(expected,actual))return false;continue;
            }
            if(world.getBlockState(p)!=cell.state)return false;
            TileEntity tile=world.getTileEntity(p);
            if(MekanismTankCompat.reactorGlass(tile)&&!MekanismTankCompat.standaloneReactorGlass(tile))return false;
            if(cell.tile==null){if(tile!=null)return false;}
            else {
                if(tile==null)return false;
                NBTTagCompound captured=TransferNetworkCompat.write(tile);
                if(cell.tile.getBoolean("VehicleRampFrozen")) {
                    if(tile instanceof com.vandorlabs.tiles.TileEntityRampController)for(BlockPos source:((com.vandorlabs.tiles.TileEntityRampController)tile).vehicleSources()) {
                        if(!world.isBlockLoaded(source))return false;
                        TileEntity part=world.getTileEntity(source);
                        if(!world.isAirBlock(source) && !(part instanceof com.vandorlabs.tiles.TileEntityControlledRamp && ((com.vandorlabs.tiles.TileEntityRampController)tile).owns((com.vandorlabs.tiles.TileEntityControlledRamp)part)))return false;
                    }
                    captured=VehicleEscalators.paused(captured);
                    // Live escalators may advance while the preview is open.
                    // Configuration/ownership must match, but capture phase is fixed.
                    captured.setDouble("EscalatorDistance",cell.tile.getDouble("EscalatorDistance"));
                } else if(VehicleEscalators.active(tile) && cell.tile.getTagList("Sources",10).tagCount()==0)captured=VehicleEscalators.legacyPaused(captured);
                NBTTagCompound actual=VehicleTileData.translated(captured,BlockPos.ORIGIN.subtract(origin));
                NBTTagCompound saved=cell.tile.copy();
                // A short pulse can fall while the bounded scan is still running.
                if(tile instanceof com.vandorlabs.tiles.TileEntityPilotSeat){VehicleSeatSettings.clearSignalEdges(actual);VehicleSeatSettings.clearSignalEdges(saved);}
                if(!saved.equals(BuildingBlockCompat.canonical(cell.state,actual)))return false;
            }
        }
        return true;
    }
    public NBTTagCompound write() {
        NBTTagCompound out=new NBTTagCompound();out.setInteger("Schema",SCHEMA);
        if(displayOnly)out.setBoolean("DisplayOnly",true);
        out.setLong("Seat",seat.toLong());out.setInteger("Facing",facing.getHorizontalIndex());out.setInteger("GearCount",gearCount);
        Map<IBlockState,Integer> palette=new LinkedHashMap<>();NBTTagList states=new NBTTagList(), blocks=new NBTTagList();
        for(Cell cell:cells) {
            Integer id=palette.get(cell.state);
            if(id==null){id=palette.size();palette.put(cell.state,id);states.appendTag(NBTUtil.writeBlockState(new NBTTagCompound(),cell.state));}
            NBTTagCompound tag=new NBTTagCompound();tag.setLong("Pos",cell.pos.toLong());tag.setInteger("State",id);
            if(cell.tile!=null)tag.setTag("Tile",cell.tile.copy());blocks.appendTag(tag);
        }
        out.setTag("Palette",states);out.setTag("Blocks",blocks);return out;
    }
    public static VehicleStructure read(NBTTagCompound tag) {
        return read(tag,false);
    }
    public static VehicleStructure readDisplay(NBTTagCompound tag){return read(tag,true);}
    private static VehicleStructure read(NBTTagCompound tag,boolean displayOnly) {
        if(tag.getBoolean("DisplayOnly")!=displayOnly)throw new IllegalArgumentException("Incompatible structure kind");
        if(tag.getInteger("Schema")!=SCHEMA)throw new IllegalArgumentException("Unsupported vehicle schema");
        NBTTagList palette=tag.getTagList("Palette",10),blocks=tag.getTagList("Blocks",10);
        if(blocks.tagCount()>MAX_BLOCKS||palette.tagCount()>MAX_BLOCKS||palette.tagCount()==0 && (!displayOnly || blocks.tagCount()!=0))
            throw new IllegalArgumentException("Oversize vehicle data");
        List<Cell> cells=new ArrayList<>();
        for(int i=0;i<blocks.tagCount();i++) {
            NBTTagCompound b=blocks.getCompoundTagAt(i);int state=b.getInteger("State");
            if(state<0||state>=palette.tagCount())throw new IllegalArgumentException("Invalid vehicle palette index");
            NBTTagCompound saved=palette.getCompoundTagAt(state);
            // Mode is a render-only Ramp property added after existing vehicle saves.
            if("vandorlabs:programmable_ramp".equals(saved.getString("Name")) && !saved.getCompoundTag("Properties").hasKey("mode")){
                saved=saved.copy();NBTTagCompound properties=saved.getCompoundTag("Properties");properties.setString("mode","0");saved.setTag("Properties",properties);
            }
            // 2.5 hexagonal engines had no listed connected-part property. Ordinary
            // chunk metadata already defaults to SINGLE; saved vehicle/turntable palettes need it too.
            if(Arrays.asList("vandorlabs:rocket_thruster_hexagonal","vandorlabs:ion_drive_hexagonal",
                    "vandorlabs:plasma_vent_hexagonal","vandorlabs:impulse_engine_hexagonal").contains(saved.getString("Name"))
                    && !saved.getCompoundTag("Properties").hasKey("part")){
                saved=saved.copy();NBTTagCompound properties=saved.getCompoundTag("Properties");properties.setString("part","single");saved.setTag("Properties",properties);
            }
            boolean legacyMatter=com.vandorlabs.persistence.RenamedBlocks.OLD_MATTER.equals(saved.getString("Name"));
            saved=com.vandorlabs.persistence.RetiredCockpitGlass.stateTag(saved);
            net.minecraft.util.ResourceLocation name=new net.minecraft.util.ResourceLocation(saved.getString("Name"));
            if(!net.minecraft.block.Block.REGISTRY.containsKey(name))throw new IllegalArgumentException("Missing vehicle block "+name);
            IBlockState parsed=NBTUtil.readBlockState(saved);
            if(!NBTUtil.writeBlockState(new NBTTagCompound(),parsed).equals(saved))throw new IllegalArgumentException("Unknown vehicle block properties");
            if(parsed.getBlock()==net.minecraft.init.Blocks.AIR)throw new IllegalArgumentException("Air in vehicle structure");
            BlockPos position=BlockPos.fromLong(b.getLong("Pos"));
            if(legacyMatter&&b.hasKey("Tile"))throw new IllegalArgumentException("Unexpected retired Matter Block tile");
            NBTTagCompound tile=legacyMatter?com.vandorlabs.persistence.RenamedBlocks.matterTile(position)
                    :b.hasKey("Tile",10)?com.vandorlabs.persistence.RetiredCockpitGlass.tileData(b.getCompoundTag("Tile")):null;
            cells.add(new Cell(position,parsed,tile));
        }
        int facing=tag.getInteger("Facing");if(facing<0||facing>3)throw new IllegalArgumentException("Invalid vehicle facing");
        return new VehicleStructure(cells,BlockPos.fromLong(tag.getLong("Seat")),EnumFacing.getHorizontal(facing),tag.getInteger("GearCount"),displayOnly);
    }
    public byte[] encode() throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream output=new DataOutputStream(new FilterOutputStream(bytes) {
            private int size;
            @Override public void write(int value)throws IOException{if(++size>MAX_NBT_BYTES)throw new IOException("Vehicle data exceeds 4 MiB");out.write(value);}
            @Override public void write(byte[] b,int off,int len)throws IOException{size+=len;if(size>MAX_NBT_BYTES)throw new IOException("Vehicle data exceeds 4 MiB");out.write(b,off,len);}
        });
        CompressedStreamTools.write(write(),output);output.flush();encodedLength=bytes.size();return bytes.toByteArray();
    }
    public static VehicleStructure decode(byte[] bytes)throws IOException {
        if(bytes.length>MAX_NBT_BYTES)throw new IOException("Oversize vehicle snapshot");
        return read(CompressedStreamTools.read(new DataInputStream(new ByteArrayInputStream(bytes)),new NBTSizeTracker(MAX_NBT_BYTES*4L)));
    }
}
