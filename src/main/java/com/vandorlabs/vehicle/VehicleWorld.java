package com.vandorlabs.vehicle;

import com.vandorlabs.tiles.TileEntityHexTank;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.chunk.*;
import net.minecraft.world.storage.WorldInfo;
import java.util.*;

/** Read-only local world for collision, extended block states and existing tile renderers.
 * Only explicit vehicle adapters animate tiles and subscribe supported channel controls. */
public final class VehicleWorld extends World {
    /** External ownership receipt supplied by the owning entity/transaction, never inferred from tiles. */
    public static final class CouplerScope {
        public final UUID owner,generation;
        private CouplerScope(UUID owner,UUID generation){this.owner=Objects.requireNonNull(owner);this.generation=Objects.requireNonNull(generation);if(generation.getMostSignificantBits()==0&&generation.getLeastSignificantBits()==0)throw new IllegalArgumentException("Nonzero Coupler generation required");}
        public static CouplerScope external(UUID owner,UUID generation){return new CouplerScope(owner,generation);}
        static boolean same(CouplerScope a,CouplerScope b){return a==b||a!=null&&b!=null&&a.owner.equals(b.owner)&&a.generation.equals(b.generation);}
    }
    private CouplerScope couplerScope;
    private boolean couplerScopeExplicit;
    public CouplerScope couplerScope(){return couplerScope;}
    public void requireCouplerScope(){structure.requireCouplerScope(couplerScope);for(VehicleStructure.Cell cell:structure.cells){TileEntity tile=tiles.get(cell.pos);requireSupportedTile(tile);if(!cell.hasCouplerClaims())continue;if(cell.state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler){if(!(tile instanceof com.vandorlabs.coupler.TileCoupler))throw new IllegalArgumentException("Claimed Coupler owner tile is unavailable");}else if(cell.state.getBlock() instanceof com.vandorlabs.gear.GearBlock){if(!(tile instanceof com.vandorlabs.gear.GearTileEntity)||((com.vandorlabs.gear.GearTileEntity)tile).payload()==null||((com.vandorlabs.gear.GearTileEntity)tile).hasFailedArmSnapshot())throw new IllegalArgumentException("Claimed arm payload owner is unavailable");}}}
    private static final class RetainedCoupler extends IllegalArgumentException {RetainedCoupler(){super("Coupler snapshot retained; unsupported association");}}
    private static void requireSupportedTile(TileEntity tile){if(tile instanceof com.vandorlabs.coupler.TileCoupler&&((com.vandorlabs.coupler.TileCoupler)tile).quarantined())throw new RetainedCoupler();}
    public VehicleStructure structure;
    public EntityGroundVehicle craft;
    public com.vandorlabs.gear.GearTileEntity navigationArm;
    public final World parent;
    VehicleStatus.Reserves reserveReadout;
    long reserveReadoutTick;
    public final Map<BlockPos,TileEntity> tiles=new LinkedHashMap<>();
    private final Map<Long,Chunk> chunks=new HashMap<>();
    public BlockPos origin=BlockPos.ORIGIN;
    public int propulsionLevel;
    private int controlAppearance;
    public net.minecraft.util.math.Vec3d propulsionMotion=net.minecraft.util.math.Vec3d.ZERO;
    public boolean hover;
    public int tileRevision;
    private final VehicleLight localLight=new VehicleLight(this);
    public Map<BlockPos,Integer> lightSources(){return localLight.sources();}
    public java.util.function.Consumer<BlockPos> controlUpdates;
    public static boolean isMovingControl(net.minecraft.block.Block block) {
        return block instanceof com.vandorlabs.blocks.BlockSignalControl && ((com.vandorlabs.blocks.BlockSignalControl)block).hasSelectableType();
    }
    public static boolean isPropulsion(net.minecraft.block.Block block) {
        return block instanceof com.vandorlabs.blocks.BlockPropulsionLight;
    }
    public double recordMotion(double dx,double dy,double dz,float yaw){
        double speed=Math.sqrt(dx*dx+dy*dy+dz*dz),angle=Math.toRadians(yaw),c=Math.cos(angle),s=Math.sin(angle);
        if(speed>.002)propulsionMotion=new net.minecraft.util.math.Vec3d(c*dx+s*dz,dy,-s*dx+c*dz);
        return speed;
    }
    /** Visible propulsion groups and carried lever positions determine the moving mesh key. */
    public int propulsionAppearance(){
        return propulsionLevel|(hover?16:0)|(propulsionMotion.x>.002?32:propulsionMotion.x<-.002?64:0)
                |(propulsionMotion.y>.002?128:propulsionMotion.y<-.002?256:0)|(propulsionMotion.z>.002?512:propulsionMotion.z<-.002?1024:0);
    }
    void controlAppearanceChanged(){controlAppearance++;}
    public int propulsionBrightness(BlockPos pos,int configured) {
        VehicleStructure.Cell cell=structure.at(pos);
        if(cell==null || !(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockPropulsionLight))return configured;
        if(!structure.isActive(pos))return 0;
        if(VehicleFlight.lift(cell.state.getBlock()))return hover?15:0;
        if(channelPropulsion(pos)!=null)return propulsionLevel>0&&!VehicleFlight.opposes(cell.state,propulsionMotion)?0:configured;
        if(!VehicleFlight.opposes(cell.state,propulsionMotion))return 0;
        return propulsionLevel;
    }
    private com.vandorlabs.tiles.TileEntityRedstoneLight channelPropulsion(BlockPos pos){
        TileEntity raw=tiles.get(pos);
        return raw instanceof com.vandorlabs.tiles.TileEntityRedstoneLight && !((com.vandorlabs.tiles.TileEntityRedstoneLight)raw).getRedstoneChannels().isEmpty()?(com.vandorlabs.tiles.TileEntityRedstoneLight)raw:null;
    }
    public VehicleWorld(World parent,VehicleStructure structure) {this(parent,structure,null,false);}
    public VehicleWorld(World parent,VehicleStructure structure,CouplerScope scope) {this(parent,structure,scope,true);}
    private VehicleWorld(World parent,VehicleStructure structure,CouplerScope scope,boolean explicit) {
        super(parent.getSaveHandler(),new WorldInfo(parent.getWorldInfo()),parent.provider,new net.minecraft.profiler.Profiler(),true);
        this.parent=parent;this.couplerScope=scope;this.couplerScopeExplicit=explicit; this.structure=structure;if(explicit)structure.requireCouplerScope(scope); structure.componentView(this,explicit); this.chunkProvider=createChunkProvider();
        for(VehicleStructure.Cell cell:structure.cells) if(cell.hasTileData()) {
            try {
                TileEntity tile=localTile(cell);requireSupportedTile(tile);
                if(tile!=null){tile.setWorld(this); tiles.put(cell.pos,tile);}
            }catch(RuntimeException | LinkageError error) {
                if(error instanceof RetainedCoupler)throw (RetainedCoupler)error;
                // The immutable snapshot remains authoritative even if a mod cannot run in this view.
                VehicleCompatibility.warn(cell.state.getBlock(),"local tile",error);
            }
        }
        if(couplerScopeExplicit)requireCouplerScope();prepareForeignVisuals();
    }
    private float distanceYaw=Float.NaN;
    private double distanceCos,distanceSin;
    /** Renderer distance arguments are physical world coordinates, including OptiFine's global camera. */
    private double physicalTileDistanceSq(BlockPos at,double x,double y,double z){
        double cx=at.getX()+.5,cy=at.getY()+.5,cz=at.getZ()+.5;
        if(craft!=null&&craft.articulation.active()){net.minecraft.util.math.Vec3d point=craft.toWorld(new net.minecraft.util.math.Vec3d(cx,cy,cz),at);cx=point.x;cy=point.y;cz=point.z;}
        else if(craft!=null){
            if(distanceYaw!=craft.rotationYaw){distanceYaw=craft.rotationYaw;distanceCos=Math.cos(Math.toRadians(distanceYaw));distanceSin=Math.sin(Math.toRadians(distanceYaw));}
            double px=structure.bounds.maxX/2,pz=structure.bounds.maxZ/2,lx=cx-px,lz=cz-pz;
            cx=craft.posX+px+distanceCos*lx-distanceSin*lz;cy+=craft.posY;cz=craft.posZ+pz+distanceSin*lx+distanceCos*lz;
        }
        double dx=cx-x,dy=cy-y,dz=cz-z;return dx*dx+dy*dy+dz*dz;
    }
    /** Snapshot signs display saved JSON without re-evaluating server commands. */
    private TileEntity localTile(VehicleStructure.Cell cell){
        final net.minecraft.nbt.NBTTagCompound saved=cell.tileData();
        if(cell.state.getBlock() instanceof net.minecraft.block.BlockSign&&"minecraft:sign".equals(saved.getString("id"))){
            final net.minecraft.util.text.ITextComponent[] original=new net.minecraft.util.text.ITextComponent[4];
            net.minecraft.tileentity.TileEntitySign sign=new net.minecraft.tileentity.TileEntitySign(){
                private net.minecraft.nbt.NBTTagCompound custom;
                @Override public double getDistanceSq(double x,double y,double z){return physicalTileDistanceSq(getPos(),x,y,z);}
                @Override public net.minecraft.nbt.NBTTagCompound getTileData(){if(custom==null)custom=new net.minecraft.nbt.NBTTagCompound();return custom;}
                @Override public net.minecraft.nbt.NBTTagCompound writeToNBT(net.minecraft.nbt.NBTTagCompound output){
                    output.setString("id",saved.getString("id"));output.setInteger("x",getPos().getX());output.setInteger("y",getPos().getY());output.setInteger("z",getPos().getZ());
                    for(int i=0;i<4;i++)output.setString("Text"+(i+1),java.util.Objects.equals(signText[i],original[i])?saved.getString("Text"+(i+1)):net.minecraft.util.text.ITextComponent.Serializer.componentToJson(signText[i]));
                    getStats().writeStatsToNBT(output);
                    if(saved.hasKey("ForgeData",10)||custom!=null&&!custom.hasNoTags())output.setTag("ForgeData",getTileData().copy());
                    if(saved.hasKey("ForgeCaps",10))output.setTag("ForgeCaps",saved.getTag("ForgeCaps").copy());
                    return output;
                }
            };
            sign.setWorld(this);sign.setPos(cell.pos);sign.getStats().readStatsFromNBT(saved);if(saved.hasKey("ForgeData",10))sign.getTileData().merge(saved.getCompoundTag("ForgeData"));
            for(int i=0;i<4;i++){
                String json=saved.getString("Text"+(i+1));
                try{sign.signText[i]=net.minecraft.util.text.ITextComponent.Serializer.jsonToComponent(json);}
                catch(com.google.gson.JsonParseException invalid){sign.signText[i]=new net.minecraft.util.text.TextComponentString(json);}
                if(sign.signText[i]==null)sign.signText[i]=new net.minecraft.util.text.TextComponentString("");
                original[i]=sign.signText[i].createCopy();
            }
            return sign;
        }
        return BuildingBlockCompat.createTile(cell,null,saved);
    }
    private void prepareForeignVisuals(){if(parent.isRemote&&com.vandorlabs.VandorLabs.proxy!=null)com.vandorlabs.VandorLabs.proxy.vehicleBuildingVisuals(this);}
    public void update(VehicleStructure next) {update(next,couplerScope,couplerScopeExplicit);}
    public void update(VehicleStructure next,CouplerScope scope) {update(next,scope,true);}
    private void update(VehicleStructure next,CouplerScope scope,boolean explicit) {
        if(explicit)next.requireCouplerScope(scope);couplerScope=scope;couplerScopeExplicit=explicit;localLight.invalidate();
        VehicleStructure before=structure;structure=next;next.componentView(this,explicit);next.inheritComponents(before);
        if(tiles.keySet().stream().anyMatch(pos->next.at(pos)==null || !next.at(pos).hasTileData()))tileRevision++;
        tiles.keySet().removeIf(pos->next.at(pos)==null || !next.at(pos).hasTileData());
        for(VehicleStructure.Cell cell:next.cells)if(cell.hasTileData()) {
            VehicleStructure.Cell old=before.at(cell.pos);
            if(old!=null && old.state!=cell.state)tileRevision++;
            if(old!=null && old.state.getBlock()==cell.state.getBlock() && old.sameTileData(cell) && tiles.containsKey(cell.pos))continue;
            tiles.remove(cell.pos);
            tileRevision++;
            try {
                TileEntity tile=localTile(cell);requireSupportedTile(tile);
                if(tile!=null){tile.setWorld(this);tiles.put(cell.pos,tile);}
            }catch(RuntimeException | LinkageError error){if(error instanceof RetainedCoupler)throw (RetainedCoupler)error;VehicleCompatibility.warn(cell.state.getBlock(),"local tile update",error);}
        }
        if(couplerScopeExplicit)requireCouplerScope();prepareForeignVisuals();
    }
    @Override protected IChunkProvider createChunkProvider() {
        return new IChunkProvider() {
            // Global collision handlers inspect loaded chunks. A lookup must
            // never allocate a chunk or post capability events for this view.
            public Chunk getLoadedChunk(int x,int z){return chunks.get(chunkKey(x,z));}
            public Chunk provideChunk(int x,int z){return chunks.computeIfAbsent(chunkKey(x,z),k->snapshotChunk(x,z));}
            public boolean tick(){return false;}
            public String makeString(){return "Vehicle local storage";}
            public boolean isChunkGeneratedAt(int x,int z){return true;}
        };
    }
    /** Capability attachment observes the physical parent side. This view stays
     * remote for carried tiles, but is not a physical WorldClient on a server. */
    private Chunk snapshotChunk(int x,int z){
        World physical=parent;while(physical instanceof VehicleWorld)physical=((VehicleWorld)physical).parent;
        return new Chunk(physical,x,z){
            @Override public IBlockState getBlockState(BlockPos p){return VehicleWorld.this.getBlockState(p);}
            @Override public IBlockState getBlockState(int bx,int by,int bz){return getBlockState(new BlockPos((this.x<<4)+(bx&15),by,(this.z<<4)+(bz&15)));}
            @Override public TileEntity getTileEntity(BlockPos p,Chunk.EnumCreateEntityType mode){return VehicleWorld.this.getTileEntity(p);}
            @Override public IBlockState setBlockState(BlockPos p,IBlockState state){return null;}
            @Override public void addTileEntity(TileEntity tile){}
            @Override public void addTileEntity(BlockPos p,TileEntity tile){}
            @Override public void removeTileEntity(BlockPos p){}
            @Override public void onLoad(){}
            @Override public void onUnload(){}
            @Override public void markDirty(){}
        };
    }
    private static long chunkKey(int x,int z){return ((long)x<<32)^(z&0xffffffffL);}
    @Override protected boolean isChunkLoaded(int x,int z,boolean allowEmpty){return true;}
    @Override public boolean isBlockLoaded(BlockPos p){return true;}
    @Override public boolean isBlockLoaded(BlockPos p,boolean allowEmpty){return true;}
    @Override public IBlockState getBlockState(BlockPos p){VehicleStructure.Cell c=structure.at(p);if(c==null)return Blocks.AIR.getDefaultState();
        if(!(c.state.getBlock() instanceof com.vandorlabs.blocks.BlockPropulsionLight))return c.state;
        if(!structure.isActive(p))return c.state.withProperty(com.vandorlabs.blocks.BlockPropulsionLight.POWERED,false).withProperty(com.vandorlabs.blocks.BlockPropulsionLight.PARTICLES,false);
        com.vandorlabs.tiles.TileEntityRedstoneLight light=channelPropulsion(p);
        boolean powered=VehicleFlight.lift(c.state.getBlock())?hover:light==null?propulsionLevel>0:light.isSignalBrightness()?(light.isRedstoneInverted()?15-light.getChannelLevel():light.getChannelLevel())>0:(light.getChannelLevel()>0)!=light.isRedstoneInverted();
        if(!VehicleFlight.lift(c.state.getBlock())&&(light==null||propulsionLevel>0)&&!VehicleFlight.opposes(c.state,propulsionMotion))powered=false;
        return c.state.withProperty(com.vandorlabs.blocks.BlockPropulsionLight.POWERED,powered).withProperty(com.vandorlabs.blocks.BlockPropulsionLight.PARTICLES,false);}
    @Override public TileEntity getTileEntity(BlockPos p){return tiles.get(p);}
    @Override public boolean setBlockState(BlockPos p,IBlockState state,int flags){return false;}
    @Override public void setTileEntity(BlockPos p,TileEntity tile){}
    @Override public void removeTileEntity(BlockPos p){}
    /** Carried tiles are saved by VehicleSignals, never by a synthetic chunk.
     * Chunk construction posts global capability events; a remote view on a
     * physical server must not send other mods down their client-world paths. */
    @Override public void markChunkDirty(BlockPos p,TileEntity tile){
        if(tile!=null && tiles.get(p)==tile){
            if(craft!=null&&(tile instanceof net.minecraft.inventory.IInventory||tile instanceof TileEntityHexTank))craft.flightPayloadChanged();
            controlChanged(p);
        }
    }
    // Only explicit vehicle adapters may update controls. Inherited comparator
    // callbacks would run arbitrary neighbouring mod tiles in this read-only view.
    @Override public void updateComparatorOutputLevel(BlockPos p,net.minecraft.block.Block block){}
    @Override public boolean isSideSolid(BlockPos p,net.minecraft.util.EnumFacing side,boolean fallback){
        return isValid(p)?getBlockState(p).isSideSolid(this,p,side):fallback;
    }
    @Override public int getBlockLightOpacity(BlockPos p){return getBlockState(p).getLightOpacity(this,p);}
    private void controlChanged(BlockPos p){if(controlUpdates!=null)controlUpdates.accept(p.toImmutable());}
    @Override public void notifyBlockUpdate(BlockPos p,IBlockState before,IBlockState after,int flags){controlChanged(p);}
    @Override public void markBlockRangeForRenderUpdate(BlockPos a,BlockPos b){}
    // Recompute only the carried light field. The view never mutates parent chunks.
    @Override public boolean checkLight(BlockPos p){localLight.invalidate();return false;}
    @Override public boolean checkLightFor(EnumSkyBlock type,BlockPos p){if(type==EnumSkyBlock.BLOCK)localLight.invalidate();return false;}
    @Override public void setLightFor(EnumSkyBlock type,BlockPos p,int value){}
    /** Light readers used by foreign block models must not fall back to local chunks. */
    @Override public int getLight(BlockPos p){return loadedParent(p,0,parent::getLight);}
    @Override public int getLight(BlockPos p,boolean neighbors){
        return neighbors?neighborLight(p,at->getLight(at,false)):loadedParent(p,0,absolute->parent.getLight(absolute,false));
    }
    private int neighborLight(BlockPos p,java.util.function.ToIntFunction<BlockPos> read){
        if(loadedParent(p,false,absolute->parent.getBlockState(absolute).useNeighborBrightness())){
            int light=0;
            for(net.minecraft.util.EnumFacing face:net.minecraft.util.EnumFacing.VALUES)if(face!=net.minecraft.util.EnumFacing.DOWN)
                light=Math.max(light,read.applyAsInt(p.offset(face)));
            return light;
        }
        return read.applyAsInt(p);
    }
    @Override public int getLightFromNeighborsFor(EnumSkyBlock type,BlockPos p){
        // World.getLightFromNeighborsFor is client-only in 1.12; use the shared
        // primitive so this override also works during physical-server checks.
        return type==EnumSkyBlock.SKY&&!provider.hasSkyLight()?0:neighborLight(p,at->getLightFor(type,at));
    }
    @Override public boolean canSeeSky(BlockPos p){return loadedParent(p,false,parent::canSeeSky);}
    private double lightX=Double.NaN,lightY,lightZ,lightCos,lightSin,lightPivotX,lightPivotZ;
    private float lightYaw;
    private VehicleStructure lightStructure;
    /** Parent light/biome samples follow the physical cell after yaw and translation. */
    private BlockPos physical(BlockPos pos){
        if(craft==null)return origin.add(pos);
        if(lightStructure!=structure||lightX!=craft.posX||lightY!=craft.posY||lightZ!=craft.posZ||lightYaw!=craft.rotationYaw){
            lightStructure=structure;lightX=craft.posX;lightY=craft.posY;lightZ=craft.posZ;lightYaw=craft.rotationYaw;
            double radians=Math.toRadians(lightYaw);lightCos=Math.cos(radians);lightSin=Math.sin(radians);lightPivotX=structure.bounds.maxX/2;lightPivotZ=structure.bounds.maxZ/2;
        }
        double x=pos.getX()+.5-lightPivotX,z=pos.getZ()+.5-lightPivotZ;
        return new BlockPos(lightX+lightPivotX+lightCos*x-lightSin*z,lightY+pos.getY()+.5,lightZ+lightPivotZ+lightSin*x+lightCos*z);
    }
    private <T> T loadedParent(BlockPos p,T fallback,java.util.function.Function<BlockPos,T> read){
        BlockPos absolute=physical(p);
        return parent.isBlockLoaded(absolute)?read.apply(absolute):fallback;
    }
    @Override public int getCombinedLight(BlockPos p,int minimum){
        BlockPos absolute=physical(p);
        int combined=0;
        if(parent.isBlockLoaded(absolute))combined=com.vandorlabs.VandorLabs.proxy==null
                ?com.vandorlabs.CommonProxy.sharedVehicleCombinedLight(parent,absolute,minimum)
                :com.vandorlabs.VandorLabs.proxy.vehicleCombinedLight(parent,absolute,minimum);
        return (combined&0xFFFF0000)|Math.max(combined&65535,Math.max(minimum,localLight.at(p))<<4);
    }
    @Override public int getLightFor(EnumSkyBlock type,BlockPos p){int parentLight=loadedParent(p,0,absolute->parent.getLightFor(type,absolute));return type==EnumSkyBlock.BLOCK?Math.max(parentLight,localLight.at(p)):parentLight;}
    @Override public net.minecraft.world.biome.Biome getBiome(BlockPos p){return parent.getBiome(physical(p));}
    @Override public long getTotalWorldTime(){return parent.getTotalWorldTime();}
    @Override public long getWorldTime(){return parent.getWorldTime();}
}
