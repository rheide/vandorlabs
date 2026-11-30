package com.vandorlabs.neoforge.trapdoor;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.neoforge.fluid.*;
import com.vandorlabs.neoforge.redstone.*;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.render.TrapdoorLeafPose;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

/** Inactive authoritative leaf host. Rendering consumes one immutable, world-free resolved publication. */
public class NativeTrapdoorEntity extends BlockEntity implements NativeChannelMember,NativeTrapdoorLifecycle.MutableLeaf,ContainedFluidHost {
    private final NativeTrapdoorFluids fluidState=new NativeTrapdoorFluids(this);
    private Boolean projectedCanOffset;private NativeTrapdoorSettings settings;private NativeTrapdoorLinks links;private CompoundTag retained=new CompoundTag();
    private String failure="";public String failureReason(){return failure;}
    private boolean inert,refreshPending=true,powerPending=true,pendingOpen,projectionInverted,registrationResetPending;private Direction projectionFacing;private record Publication(NativeTrapdoorVisual visual,NativeTrapdoorGeometry.Snapshot geometry,net.minecraft.world.phys.shapes.VoxelShape collision){}
    private volatile Publication publication;
    private Direction cachedItemFacing=Direction.NORTH;private boolean itemInstalled;
    public NativeTrapdoorEntity(BlockEntityType<?> type,BlockPos pos,BlockState state){super(type,pos,state);projectionFacing=state.getValue(NativeTrapdoorBlock.FACING);projectionInverted=state.getValue(NativeTrapdoorBlock.HALF)==net.minecraft.world.level.block.state.properties.Half.TOP;pendingOpen=state.getValue(NativeTrapdoorBlock.OPEN);boolean diagonal=state.getBlock() instanceof NativeTrapdoorBlock block&&block.diagonal();settings=NativeTrapdoorSettings.read(new CompoundTag(),diagonal);links=NativeTrapdoorLinks.read(new CompoundTag(),diagonal);publishSingle();}
    public void capturePlacementFluids(BlockState previous){fluidState.capturePlacement(previous);}
    @Override public boolean openingFluidVolume(){return true;}@Override public boolean fluidActionsAllowed(){return !inert;}
    @Override public Direction[] fluidPlacementFaces(){return fluidState.placementFaces();}
    @Override public BlockEntity fluidOwner(){return this;}@Override public NativeFluidSlots containedFluids(){return fluidState.slots();}
    @Override public NativeFluidRegions fluidSurfaceRegions(){return fluidState.surfaceRegions();}
    @Override public NativeFluidSlots.Snapshot effectiveFluidSnapshot(){return fluidState.effective();}@Override public NativeFluidVolume fluidVolumeSnapshot(){return fluidState.volume();}
    @Override public long fluidGeometryRevision(){return fluidState.revision();}@Override public long modelDataRevision(){return fluidState.revision();}
    @Override public NativeFluidRenderSnapshot fluidRenderSnapshot(){return fluidState.render();}@Override public void publishFluidRenderSnapshot(NativeFluidRenderSnapshot snapshot){fluidState.render(snapshot);}
    @Override public void refreshFluidGeometry(){fluidState.refresh();}@Override public int containedFluidSide(double x,double y,double z){return fluidState.side(x,y,z);}@Override public void containedFluidsChanged(){fluidState.changed();}
    @Override public net.neoforged.neoforge.client.model.data.ModelData getModelData(){return net.neoforged.neoforge.client.model.data.ModelData.builder().with(NativeFluidRenderSnapshot.DATA,fluidState.render()).build();}
    public NativeTrapdoorSettings settings(){return settings;}public NativeTrapdoorLinks links(){return links;}public boolean inert(){return inert;}public NativeTrapdoorVisual trapdoorVisual(){var state=publication;return state==null?null:state.visual();}public NativeTrapdoorGeometry.Snapshot geometry(){var state=publication;return state==null?null:state.geometry();}public net.minecraft.world.phys.shapes.VoxelShape collisionShape(){var state=publication;return state==null?net.minecraft.world.phys.shapes.Shapes.empty():state.collision();}
    public BlockPos position(){return worldPosition;}public boolean diagonal(){return settings.diagonal();}public boolean cover(){return settings.choices().cover;}public int geometryPosition(){return settings.choices().position;}public boolean sliding(){return settings.choices().sliding;}public int trigger(){return settings.choices().trigger;}
    public boolean open(){return pendingOpen;}public boolean inverted(){return diagonal()&&projectionInverted;}
    public Direction facing(){return projectionFacing;}
    public CompoundTag itemSettings(){
        boolean offset=canOffsetClosedLeaf()||placementRecovery();
        if(offset&&level!=null){
            // Serialization may run after the chunk detached; never request that unloading chunk again.
            var chunk=level.getChunkSource().getChunkNow(worldPosition.getX()>>4,worldPosition.getZ()>>4);
            var state=chunk==null?null:chunk.getBlockState(worldPosition);
            if(state!=null&&state.getBlock() instanceof NativeTrapdoorBlock)cachedItemFacing=state.getValue(NativeTrapdoorBlock.FACING);
        }
        return new NativeTrapdoorSettings(settings.choices(),settings.channels(),cachedItemFacing.get2DDataValue(),settings.hingeSide(),settings.rotationFlipped(),diagonal()).item(offset);
    }
    public boolean opaqueRecoveryRequired(){return inert&&!placementRecovery();}
    public CompoundTag recoverySnapshot(){return retained.copy();}
    private net.minecraft.world.item.ItemStack forcedRecoveryDrop=net.minecraft.world.item.ItemStack.EMPTY;
    void prepareRecoveryDrop(net.minecraft.world.item.ItemStack stack){forcedRecoveryDrop=stack.copy();}
    net.minecraft.world.item.ItemStack takeRecoveryDrop(){var result=forcedRecoveryDrop;forcedRecoveryDrop=net.minecraft.world.item.ItemStack.EMPTY;return result;}
    public boolean placementRecovery(){return inert&&retained.getBoolean(NativeTrapdoorItem.RECOVERY);}
    public void installItemChoices(NativeTrapdoorSettings next){if(next.diagonal()!=diagonal())throw new IllegalArgumentException("Trapdoor item family");settings=next;projectionFacing=getBlockState().getValue(NativeTrapdoorBlock.FACING);projectionInverted=getBlockState().getValue(NativeTrapdoorBlock.HALF)==net.minecraft.world.level.block.state.properties.Half.TOP;pendingOpen=getBlockState().getValue(NativeTrapdoorBlock.OPEN);cachedItemFacing=Direction.from2DDataValue(next.facing());links=new NativeTrapdoorLinks(null,null,List.of(),1D/16,15D/16,diagonal()?Direction.NORTH:Direction.SOUTH,false,diagonal()&&projectionInverted,false,false,false);retained=new CompoundTag();inert=false;failure="";itemInstalled=true;publishSingle();scheduleRefresh();}
    public void retainPlacementRecovery(){retained=saveWithoutMetadata(level.registryAccess());retained.putBoolean(NativeTrapdoorItem.RECOVERY,true);retained.putBoolean("TrapdoorInert",true);inert=true;publication=null;}
    boolean itemInstalled(){return itemInstalled;}
    void formationSettings(NativeTrapdoorSettings next){settings=next;}
    void formationFacing(Direction next){projectionFacing=next;}
    static void publishFormation(Collection<NativeTrapdoorEntity> changed){publish(changed);if(!changed.isEmpty()){var first=changed.iterator().next();if(first.level instanceof net.minecraft.server.level.ServerLevel server)NativeRedstoneChannels.batch(server,()->{for(var tile:changed)if(tile.installed())NativeRedstoneChannels.channelsChanged(tile);});}}
    static void formationPower(NativeTrapdoorEntity owner,Set<NativeTrapdoorEntity> changed){for(var leaf:NativeTrapdoorLifecycle.evaluatePower(owner,owner.access(),true,tile->((NativeTrapdoorEntity)tile).localPower()))changed.add((NativeTrapdoorEntity)leaf);}
    public boolean canOffsetClosedLeaf(){if(inert)return false;if((level==null||level.isClientSide)&&projectedCanOffset!=null)return projectedCanOffset;return !diagonal()&&links.partner()==null&&links.square()==null&&links.assembly().isEmpty();}
    public void installLinks(NativeTrapdoorLinks value){links=value;}public void installOpen(boolean value){pendingOpen=value;}
    private boolean installed(){return !inert&&level!=null&&!isRemoved()&&loaded(level,worldPosition)&&level.getChunkSource().getChunkNow(worldPosition.getX()>>4,worldPosition.getZ()>>4).getBlockEntities().get(worldPosition)==this;}
    public static boolean loaded(Level level,BlockPos pos){return level!=null&&level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null;}
    public static NativeTrapdoorEntity at(Level level,BlockPos pos){if(!loaded(level,pos))return null;var raw=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4).getBlockEntities().get(pos);return raw instanceof NativeTrapdoorEntity tile&&!tile.isRemoved()&&!tile.inert?tile:null;}
    private NativeTrapdoorLifecycle.Loaded access(){return new NativeTrapdoorLifecycle.Loaded(){public boolean loaded(BlockPos at){return NativeTrapdoorEntity.loaded(level,at);}public NativeTrapdoorLifecycle.Leaf leaf(BlockPos at){return NativeTrapdoorEntity.at(level,at);}};}
    public List<NativeTrapdoorEntity> group(){if(!installed())return List.of(this);return NativeTrapdoorLifecycle.group(this,access()).stream().map(tile->(NativeTrapdoorEntity)tile).toList();}
    public void scheduleRefresh(){refreshPending=powerPending=true;}
    @Override public void onLoad(){super.onLoad();NativeTrapdoorTargets.add(this);fluidState.localChanged();scheduleRefresh();if(level!=null&&!level.isClientSide)NativeRedstoneChannels.queueRegistration(this);}
    @Override public void setRemoved(){NativeTrapdoorTargets.remove(this);NativeFluidWorld.removed(this);NativeRedstoneChannels.unregister(this);super.setRemoved();}
    @Override public void onChunkUnloaded(){NativeTrapdoorTargets.remove(this);NativeFluidWorld.unloaded(this);NativeRedstoneChannels.unregister(this);super.onChunkUnloaded();}
    @Override public BlockEntity channelBlockEntity(){return this;}@Override public ChannelList getRedstoneChannels(){return settings.channels();}
    @Override public boolean isChannelMemberActive(){return installed();}
    @Override public int localSignalLevel(int channel){return installed()?localPower():0;}
    @Override public void setChannelLevel(int value){boolean signal=value>0;if(links.channelSignal()!=signal){links=links.power(signal,links.powerKnown(),links.lastPower());powerPending=true;}}
    @Override public void beforeChannelRegistration(){tickServer();}
    public void tickServer(){if(registrationResetPending&&level!=null&&!level.isClientSide&&loaded(level,worldPosition)&&level.getChunkSource().getChunkNow(worldPosition.getX()>>4,worldPosition.getZ()>>4).getBlockEntities().get(worldPosition)==this){registrationResetPending=false;NativeRedstoneChannels.unregister(this);}if(!installed()||level.isClientSide)return;Set<NativeTrapdoorEntity> edits=new LinkedHashSet<>();if(refreshPending){refreshPending=false;for(var leaf:NativeTrapdoorLifecycle.repair(this,access()))edits.add((NativeTrapdoorEntity)leaf);edits.addAll(group());}if(powerPending){powerPending=false;for(var leaf:NativeTrapdoorLifecycle.evaluatePower(this,access(),false,tile->((NativeTrapdoorEntity)tile).localPower()))edits.add((NativeTrapdoorEntity)leaf);}publish(edits);}
    private int localPower(){return NativeLoadedRedstonePower.level(level,worldPosition);}
    public boolean usable(Player player){return installed()&&player.level()==level&&player.isAlive()&&!player.isSpectator()&&player.distanceToSqr(worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5)<=64&&level.mayInteract(player,worldPosition)&&player.mayUseItemAt(worldPosition,Direction.UP,player.getMainHandItem());}
    /** Manual use validates the clicked face on every loaded member; remote members need no editor-distance check. */
    public boolean canUse(Player player,Direction face){if(!installed()||level.isClientSide||player.level()!=level||!player.isAlive()||player.isSpectator()||player.distanceToSqr(worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5)>64)return false;for(var tile:group())if(!tile.installed()||!level.mayInteract(player,tile.worldPosition)||!player.mayUseItemAt(tile.worldPosition,face,player.getMainHandItem()))return false;return true;}
    public boolean requestOpen(Player player,boolean value){return requestOpen(player,value,Direction.UP);}
    public boolean requestOpen(Player player,boolean value,Direction face){if(!canUse(player,face))return false;requestOpen(value);return true;}
    public void requestOpen(boolean value){if(!installed()||level.isClientSide)return;var all=group();for(var tile:all)tile.pendingOpen=value;publish(all);}
    /** Bounded copied choices require the owning server thread and exact installed identity. */
    public final boolean copiedAvailable(){return level instanceof net.minecraft.server.level.ServerLevel server&&server.getServer().isSameThread()&&NativeRedstoneChannels.open(server)&&installed();}
    public final com.vandorlabs.neoforge.copifier.NativeCopifierTrapdoorEdit.State copiedState(){
        if(!copiedAvailable())throw new IllegalArgumentException("Unavailable copied Trapdoor leaf");
        var current=new NativeTrapdoorSettings(settings.choices(),settings.channels(),facing().get2DDataValue(),settings.hingeSide(),settings.rotationFlipped(),diagonal());
        return new com.vandorlabs.neoforge.copifier.NativeCopifierTrapdoorEdit.State(current,canOffsetClosedLeaf());
    }
    /** Copied settings preserve Source partial-setter semantics; editor validation is deliberately separate. */
    public final boolean configureCopied(CompoundTag values,Player actor){
        if(!copiedAvailable()||actor==null||actor.level()!=level||!actor.isAlive()||actor.isSpectator())return false;
        try{if(!com.vandorlabs.neoforge.copifier.NativeCopifierTrapdoorEdit.prepare(copiedState(),values,true).applicable())return false;}catch(IllegalArgumentException malformed){return false;}
        var all=group();var plans=new LinkedHashMap<NativeTrapdoorEntity,com.vandorlabs.neoforge.copifier.NativeCopifierTrapdoorEdit.Plan>();
        for(var tile:all){
            if(!tile.copiedAvailable()||!level.mayInteract(actor,tile.worldPosition)||!actor.mayUseItemAt(tile.worldPosition,Direction.UP,actor.getMainHandItem()))return false;
            try{plans.put(tile,com.vandorlabs.neoforge.copifier.NativeCopifierTrapdoorEdit.prepare(tile.copiedState(),values,tile==this));}catch(IllegalArgumentException malformed){return false;}
        }
        for(var entry:plans.entrySet()){var tile=entry.getKey();var plan=entry.getValue();if(plan.unpair())tile.links=tile.links.relations(null,null,List.of());tile.settings=plan.state().settings();tile.projectionFacing=Direction.from2DDataValue(tile.settings.facing());tile.powerPending=false;}
        publish(all);var server=(net.minecraft.server.level.ServerLevel)level;NativeRedstoneChannels.batch(server,()->{for(var tile:all)NativeRedstoneChannels.channelsChanged(tile);});
        Set<NativeTrapdoorEntity> changed=new LinkedHashSet<>(all);for(var tile:all)for(var leaf:NativeTrapdoorLifecycle.evaluatePower(tile,access(),true,item->((NativeTrapdoorEntity)item).localPower()))changed.add((NativeTrapdoorEntity)leaf);publish(changed);return true;
    }
    public int groupOpening(){return NativeTrapdoorFormation.opening(this,group());}
    public boolean configure(Player player,NativeTrapdoorSettings next){return configure(player,next,inverted(),null);}
    public boolean configure(Player player,NativeTrapdoorSettings next,boolean requestedInverted,Direction hingeFacing){return configure(player,next,requestedInverted,hingeFacing,-1);}
    public boolean configure(Player player,NativeTrapdoorSettings next,boolean requestedInverted,Direction hingeFacing,int opening){if(next==null||next.choices().texture<0||!ModernFinishCatalog.validChoice(next.choices().texture)||next.diagonal()!=diagonal()||!installed()||level.isClientSide)return false;var all=group();if(all.stream().anyMatch(tile->!tile.usable(player)))return false;
        NativeTrapdoorFormation.setOpening(this,all,opening);
        boolean flip=diagonal()&&inverted()!=requestedInverted;
        for(var tile:all){var data=next.choices();boolean cover=data.cover&&tile.canOffsetClosedLeaf()||tile.cover()&&data.cover;
            if(cover!=data.cover)data=new com.vandorlabs.persistence.TrapdoorData(data.texture,data.position,data.rawLayout,data.trigger,data.tileTexture,cover,data.sliding,data.intoWall,data.overSurface);
            if(tile.diagonal()&&(tile.geometryPosition()==2)!=(data.position==2))tile.links=tile.links.relations(null,null,List.of());
            if(flip)tile.projectionInverted=!tile.projectionInverted;
            if(hingeFacing!=null&&hingeFacing.getAxis().isHorizontal()&&tile.canOffsetClosedLeaf())tile.projectionFacing=hingeFacing;
            tile.settings=new NativeTrapdoorSettings(data,next.channels(),tile.facing().get2DDataValue(),tile==this?next.hingeSide():tile.settings.hingeSide(),tile==this?next.rotationFlipped():tile.settings.rotationFlipped(),diagonal());tile.powerPending=false;
        }
        publish(all);if(level instanceof net.minecraft.server.level.ServerLevel server)NativeRedstoneChannels.batch(server,()->{for(var tile:all)NativeRedstoneChannels.channelsChanged(tile);});
        Set<NativeTrapdoorEntity> changed=new LinkedHashSet<>(all);for(var tile:all)for(var leaf:NativeTrapdoorLifecycle.evaluatePower(tile,access(),true,item->((NativeTrapdoorEntity)item).localPower()))changed.add((NativeTrapdoorEntity)leaf);
        publish(changed);return true;
    }
    private static void publish(Collection<NativeTrapdoorEntity> changed){if(changed.isEmpty())return;var all=new LinkedHashSet<>(changed);for(var tile:changed)all.addAll(tile.group());
        // Install every immutable projection before block-state observers, dirty listeners or packets see a member.
        Map<NativeTrapdoorEntity,Publication> projections=new LinkedHashMap<>();for(var tile:all)if(!tile.inert)try{projections.put(tile,tile.prepareProjection(tile.resolveVisual(tile.group())));}catch(RuntimeException invalid){tile.inert=true;tile.failure=invalid.toString();tile.publication=null;}
        projections.forEach((tile,projection)->tile.publication=projection);
        for(var tile:all){tile.fluidState.refresh();tile.fluidState.localChanged();NativeTrapdoorTargets.add(tile);}
        Map<NativeTrapdoorEntity,BlockState> beforeStates=new LinkedHashMap<>();
        for(var tile:all){if(tile.inert)continue;var before=tile.getBlockState();var after=before.setValue(NativeTrapdoorBlock.OPEN,tile.pendingOpen).setValue(NativeTrapdoorBlock.FACING,tile.facing()).setValue(NativeTrapdoorBlock.HALF,(tile.diagonal()?tile.projectionInverted:tile.geometryPosition()==2)?net.minecraft.world.level.block.state.properties.Half.TOP:net.minecraft.world.level.block.state.properties.Half.BOTTOM);beforeStates.put(tile,before);if(tile.level!=null&&!before.equals(after))tile.level.setBlock(tile.worldPosition,after,net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);}
        for(var entry:beforeStates.entrySet()){var tile=entry.getKey();var before=entry.getValue();var after=tile.getBlockState();tile.setChanged();if(tile.level!=null){tile.level.sendBlockUpdated(tile.worldPosition,before,after,2);if(!before.equals(after))for(Direction direction:Direction.values()){var neighbor=tile.worldPosition.relative(direction);if(loaded(tile.level,neighbor))tile.level.neighborShapeChanged(direction.getOpposite(),after,neighbor,tile.worldPosition,net.minecraft.world.level.block.Block.UPDATE_CLIENTS|net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE,512);}if(before.getValue(NativeTrapdoorBlock.OPEN)!=after.getValue(NativeTrapdoorBlock.OPEN))tile.level.levelEvent(null,tile.pendingOpen?1037:1036,tile.worldPosition,0);}}

    }
    private record Collision(net.minecraft.world.phys.shapes.VoxelShape shape,int cost){}
    private static final Map<NativeTrapdoorGeometry.Snapshot,Collision> COLLISIONS=new LinkedHashMap<>(32,.75F,true);private static int collisionBytes;private static final int COLLISION_BUDGET=4*1024*1024;
    public static net.minecraft.world.phys.shapes.VoxelShape localCollisionShape(NativeTrapdoorGeometry.Snapshot geometry){return collision(geometry);}
    private static synchronized net.minecraft.world.phys.shapes.VoxelShape collision(NativeTrapdoorGeometry.Snapshot geometry){var found=COLLISIONS.get(geometry);if(found!=null)return found.shape();var boxes=new ArrayList<net.minecraft.world.phys.AABB>(geometry.collisionCount());for(int i=0;i<geometry.collisionCount();i++){var box=geometry.collision(i);if(box.maxX>0&&box.minX<1&&box.maxY>0&&box.minY<1&&box.maxZ>0&&box.minZ<1)boxes.add(new net.minecraft.world.phys.AABB(Math.max(0,box.minX),Math.max(0,box.minY),Math.max(0,box.minZ),Math.min(1,box.maxX),Math.min(1,box.maxY),Math.min(1,box.maxZ)));}net.minecraft.world.phys.shapes.VoxelShape shape;try{shape=union(boxes,0,boxes.size());}catch(IllegalStateException invalid){throw new IllegalStateException("Trapdoor local collision union boxes="+boxes.size()+" bounds="+geometry.bounds(),invalid);}int cost=geometry.retainedBytes()+com.vandorlabs.neoforge.NativeVoxelShapes.retainedCost(shape,boxes.size())+128;if(cost>COLLISION_BUDGET)throw new IllegalStateException("Trapdoor collision snapshot exceeds retained budget");COLLISIONS.put(geometry,new Collision(shape,cost));collisionBytes+=cost;var iterator=COLLISIONS.entrySet().iterator();while(collisionBytes>COLLISION_BUDGET&&iterator.hasNext()){collisionBytes-=iterator.next().getValue().cost();iterator.remove();}return shape;}
    /** Balanced native unions retain vanilla's 1e-7 coordinate merger without repeated optimize/decompose passes. */
    private static net.minecraft.world.phys.shapes.VoxelShape union(List<net.minecraft.world.phys.AABB> boxes,int start,int end){
        if(start==end)return net.minecraft.world.phys.shapes.Shapes.empty();if(end-start==1)return net.minecraft.world.phys.shapes.Shapes.create(boxes.get(start));int middle=(start+end)>>>1;var a=union(boxes,start,middle);var b=union(boxes,middle,end);long x=mergedCoordinates(a,b,Direction.Axis.X),y=mergedCoordinates(a,b,Direction.Axis.Y),z=mergedCoordinates(a,b,Direction.Axis.Z);if(14000+16*(x+y+z)+(x*y*z+7)/8>COLLISION_BUDGET)throw new IllegalStateException("Trapdoor native union exceeds checked voxel budget");return net.minecraft.world.phys.shapes.Shapes.joinUnoptimized(a,b,net.minecraft.world.phys.shapes.BooleanOp.OR);
    }
    private static int mergedCoordinates(net.minecraft.world.phys.shapes.VoxelShape a,net.minecraft.world.phys.shapes.VoxelShape b,Direction.Axis axis){var first=a.getCoords(axis);var second=b.getCoords(axis);int i=0,j=0,count=0;double last=Double.NaN;while(i<first.size()||j<second.size()){double value=i<first.size()&&(j>=second.size()||first.getDouble(i)<second.getDouble(j)+1e-7)?first.getDouble(i++):second.getDouble(j++);if(count==0||!(last>=value-1e-7)){last=value;count++;}}return count;}
    private Publication prepareProjection(NativeTrapdoorVisual visual){var before=publication;var geometry=before!=null&&before.visual().pose().equals(visual.pose())&&before.visual().open()==visual.open()?before.geometry():NativeTrapdoorGeometry.snapshot(visual.pose(),visual.open());return new Publication(visual,geometry,before!=null&&before.geometry()==geometry?before.collision():collision(geometry));}
    private void installProjection(NativeTrapdoorVisual visual){publication=prepareProjection(visual);fluidState.localChanged();NativeTrapdoorTargets.add(this);}
    private void publishSingle(){try{installProjection(resolveVisual(List.of(this),false));}catch(RuntimeException invalid){inert=true;failure=invalid.toString();publication=null;}}
    private Direction outside(List<NativeTrapdoorEntity> all){var reference=all.stream().min(Comparator.comparing(NativeTrapdoorEntity::getBlockPos)).orElse(this);boolean bent=false;for(var tile:all)if(tile.worldPosition.getY()>reference.worldPosition.getY()&&(tile.inverted()^(tile.facing()==reference.facing().getOpposite()))!=reference.inverted())bent=true;return reference.inverted()^bent?reference.facing().getOpposite():reference.facing();}
    /** Project a privately staged assembly without querying the terrain under a moving vehicle. */
    public NativeTrapdoorVisual carriedVisual(List<NativeTrapdoorEntity> all) {
        if (level != null || all.stream().anyMatch(tile -> tile.level != null))
            throw new IllegalStateException("Carried Trapdoor projection requires detached members");
        return resolveVisual(all, false);
    }
    private NativeTrapdoorVisual resolveVisual(List<NativeTrapdoorEntity> all){return resolveVisual(all,true);}
    private NativeTrapdoorVisual resolveVisual(List<NativeTrapdoorEntity> all,boolean allowNeighbors){
        boolean reverse=links.reverse(),closedReverse=reverse;int lift=1;double hinge=links.assembly().isEmpty()?1D/16:links.hinge(),travel=links.assembly().isEmpty()?15D/16:links.travel(),overhang=1D/16;
        if(diagonal()){if(geometryPosition()!=2&&all.size()>=2)for(var tile:all)if(!tile.diagonal())throw new IllegalArgumentException("Mixed diagonal relation");boolean hingeReverse=settings.hingeSide()==0?links.reverse():settings.hingeSide()==2;closedReverse=sliding()?links.reverse():hingeReverse^settings.rotationFlipped();reverse=closedReverse;if(!sliding()&&geometryPosition()!=2&&all.size()>=2)reverse=hingeReverse^(inverted()!=(facing()==outside(all).getOpposite()))^settings.rotationFlipped();if(sliding()&&geometryPosition()!=2&&all.size()>=2)lift=facing()==outside(all)?-1:1;hinge=!sliding()&&settings.hingeSide()!=0?(settings.hingeSide()==2?15D/16:1D/16):links.assembly().isEmpty()?(links.reverse()?15D/16:1D/16):links.hinge();}
        if(allowNeighbors&&cover()&&level!=null){var other=at(level,worldPosition.relative(facing(),3));if(other!=null&&other.cover()&&other.diagonal()==diagonal()&&other.geometryPosition()==geometryPosition()&&other.facing()==facing().getOpposite())overhang=0;}
        boolean splitCenter=false;
        if(!diagonal()&&!links.assembly().isEmpty()&&all.size()>1&&NativeTrapdoorFormation.opening(this,all)==0){
            boolean x=facing().getAxis()==Direction.Axis.X;
            int min=all.stream().mapToInt(t->x?t.position().getX():t.position().getZ()).min().orElseThrow();
            int max=all.stream().mapToInt(t->x?t.position().getX():t.position().getZ()).max().orElseThrow();
            int column=(x?position().getX():position().getZ())-min,width=max-min+1;
            var motion=new com.vandorlabs.render.TrapdoorGroupMotion(0,column,width);
            hinge=motion.hinge;travel=motion.travel;splitCenter=(width&1)!=0&&column==width/2;
        }
        var pose=new TrapdoorLeafPose(diagonal(),geometryPosition(),NativeTrapdoorGeometry.turns(facing()),inverted(),sliding(),cover(),settings.choices().overSurface,settings.choices().intoWall,reverse,closedReverse,lift,hinge,travel,overhang,splitCenter);
        boolean tall=diagonal()&&geometryPosition()!=2,widthX=facing().getAxis()==(diagonal()?Direction.Axis.Z:Direction.Axis.X);double ownU=widthX?worldPosition.getX():worldPosition.getZ(),ownV=tall?worldPosition.getY():widthX?worldPosition.getZ():worldPosition.getX(),minU=0,minV=0,maxU=1,maxV=1;int joins=0;
        for(var other:all){double u=(widthX?other.worldPosition.getX():other.worldPosition.getZ())-ownU,v=(tall?other.worldPosition.getY():widthX?other.worldPosition.getZ():other.worldPosition.getX())-ownV;minU=Math.min(minU,u);minV=Math.min(minV,v);maxU=Math.max(maxU,u+1);maxV=Math.max(maxV,v+1);var frame=ModernFinishCatalog.entry(other.settings.choices().texture).frame();if(other!=this&&other.settings.choices().texture>=0&&frame!=null&&frame.border()){double dv=tall?-v:v;if(dv==0){if(u==-1)joins|=1;else if(u==1)joins|=2;}if(u==0){if(dv==-1)joins|=4;else if(dv==1)joins|=8;}}}
        if(cover()){double offset=(sliding()?-1:1)*overhang;minU=(widthX?facing().getStepX():facing().getStepZ())*(1+offset);minV=(widthX?facing().getStepZ():facing().getStepX())*(1+offset);maxU=minU+1;maxV=minV+1;}
        return new NativeTrapdoorVisual(settings,pose,new NativeTrapdoorVisual.ArtworkBounds(minU,minV,maxU,maxV),joins,pendingOpen);
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries){
        forcedRecoveryDrop=net.minecraft.world.item.ItemStack.EMPTY;retained=tag.copy();for(String key:List.of("id","x","y","z"))retained.remove(key);
        try{
            com.vandorlabs.neoforge.NativePlatformComponents.requireSupported(tag,registries);
            boolean diagonal=getBlockState().getBlock() instanceof NativeTrapdoorBlock block&&block.diagonal();
            var next=NativeTrapdoorSettings.read(tag,diagonal);var relation=NativeTrapdoorLinks.read(tag,diagonal);
            if(!Double.isFinite(relation.hinge())||!Double.isFinite(relation.travel()))throw new IllegalArgumentException("Nonfinite Trapdoor motion");
            boolean nextInert=tag.getBoolean("TrapdoorInert");
            var visual=!nextInert&&tag.contains("TrapdoorProjection",Tag.TAG_COMPOUND)?readProjection(next,tag.getCompound("TrapdoorProjection")):null;
            // Platform code may retain mutable nested tags or fail after partially loading them.
            if(!nextInert)try(var platform=com.vandorlabs.neoforge.NativePlatformComponents.guardLoad(this)){super.loadAdditional(tag.copy(),registries);platform.requireSuccessful();}
            fluidState.read(tag.copy(),registries);
            settings=next;cachedItemFacing=Direction.from2DDataValue(next.facing());links=relation;
            projectionFacing=getBlockState().getValue(NativeTrapdoorBlock.FACING);projectionInverted=getBlockState().getValue(NativeTrapdoorBlock.HALF)==net.minecraft.world.level.block.state.properties.Half.TOP;pendingOpen=getBlockState().getValue(NativeTrapdoorBlock.OPEN);
            projectedCanOffset=tag.contains("TrapdoorProjection",Tag.TAG_COMPOUND)?tag.getBoolean("CanOffsetClosedLeaf"):null;itemInstalled=false;inert=nextInert;failure="";
            if(!inert){if(visual!=null)installProjection(visual);else publishSingle();}
            if(inert){publication=null;fluidState.disable();NativeTrapdoorTargets.remove(this);}
            else com.vandorlabs.neoforge.NativePlatformComponents.forgetLoadedFields(retained);
            registrationResetPending=inert;
        }catch(RuntimeException failure){inert=true;registrationResetPending=true;this.failure=failure.toString();publication=null;fluidState.disable();NativeTrapdoorTargets.remove(this);}
        scheduleRefresh();fluidState.localChanged();
    }
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){tag.merge(retained.copy());if(inert){com.vandorlabs.neoforge.NativePlatformComponents.clearForInertSave(this);return;}super.saveAdditional(tag,registries);tag.merge(itemSettings());if(!canOffsetClosedLeaf())tag.remove("TrapdoorCoverFacing");links.write(tag);if(diagonal()){tag.putBoolean("DiagonalInverted",inverted());tag.putInt("DiagonalFacing",facing().get2DDataValue());}tag.putInt("TrapdoorSchema",1);fluidState.write(tag);}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){var tag=new CompoundTag();var visual=trapdoorVisual();if(inert||visual==null){tag.putBoolean("TrapdoorInert",true);return tag;}tag.merge(itemSettings());tag.putBoolean("CanOffsetClosedLeaf",canOffsetClosedLeaf());tag.put("TrapdoorProjection",writeProjection(visual));fluidState.writePublic(tag,registries);return tag;}
    private static CompoundTag writeProjection(NativeTrapdoorVisual visual){var tag=new CompoundTag();var p=visual.pose();tag.putBoolean("SplitCenter",p.splitCenter);tag.putBoolean("Inverted",p.inverted);tag.putBoolean("Reverse",p.reverse);tag.putBoolean("ClosedReverse",p.closedReverse);tag.putInt("Turns",p.turns);tag.putInt("Lift",p.lift);tag.putDouble("Hinge",p.hinge);tag.putDouble("Travel",p.travel);tag.putDouble("Overhang",p.overhang);tag.putInt("Joins",visual.frameJoins());tag.putBoolean("Open",visual.open());tag.putDouble("MinU",visual.artwork().minU());tag.putDouble("MinV",visual.artwork().minV());tag.putDouble("MaxU",visual.artwork().maxU());tag.putDouble("MaxV",visual.artwork().maxV());return tag;}
    private static NativeTrapdoorVisual readProjection(NativeTrapdoorSettings settings,CompoundTag tag){var data=settings.choices();var pose=new TrapdoorLeafPose(settings.diagonal(),data.position,tag.getInt("Turns"),tag.getBoolean("Inverted"),data.sliding,data.cover,data.overSurface,data.intoWall,tag.getBoolean("Reverse"),tag.getBoolean("ClosedReverse"),tag.getInt("Lift"),tag.getDouble("Hinge"),tag.getDouble("Travel"),tag.getDouble("Overhang"),tag.getBoolean("SplitCenter"));return new NativeTrapdoorVisual(settings,pose,new NativeTrapdoorVisual.ArtworkBounds(tag.getDouble("MinU"),tag.getDouble("MinV"),tag.getDouble("MaxU"),tag.getDouble("MaxV")),tag.getInt("Joins"),tag.getBoolean("Open"));}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
}
