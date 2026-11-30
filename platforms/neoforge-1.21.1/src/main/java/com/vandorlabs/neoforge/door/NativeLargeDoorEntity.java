package com.vandorlabs.neoforge.door;
import net.minecraft.core.*;
import com.vandorlabs.neoforge.fluid.*;
import com.vandorlabs.render.SpaceDoorControlPanel;
import net.minecraft.world.level.block.state.properties.*;
import net.neoforged.neoforge.client.model.data.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
/** Large roles and immutable geometry/fluid/model projections; production registration is deferred. */
public class NativeLargeDoorEntity extends NativeProgrammableDoorEntity {
    private boolean assigned,horizontal,join;private int column,row;
    public record LargeVisual(Visual shared,BlockPos anchor,int column,int row,NativeLargeDoorGeometry.Snapshot geometry){}
    public static final ModelProperty<LargeVisual> LARGE_VISUAL=new ModelProperty<>();
    private volatile LargeVisual largeVisual;
    private record RootModel(Visual shared,NativeLargeDoorGeometry.Snapshot geometry,long version){}
    private static final class RootPublication {volatile RootModel value;}
    private final RootPublication rootPublication=new RootPublication();private volatile RootPublication binding;private long rootVersion;
    private record ControlSignature(com.vandorlabs.redstone.ChannelList channels,int trigger,int security,int panel,boolean readerOpen,boolean signal){}
    private ControlSignature controls;
    private record JoinProjection(NativeLargeDoorEntity leader,int columns,int rows,int column,int row){
        static JoinProjection local(NativeLargeDoorEntity tile){return new JoinProjection(tile,1,1,0,0);}
    }
    private volatile JoinProjection joined=JoinProjection.local(this);
    public final boolean joinEnabled(){return isAnchor()&&join;}
    final void setJoin(boolean enabled){join=enabled;}
    @Override protected void writeItemChoices(CompoundTag tag){
        if(joinEnabled())tag.putBoolean(com.vandorlabs.render.LargeDoorJoin.TAG,true);
    }
    final void resolveJoinedAssembly(){
        var group=NativeLargeDoorJoins.group(this);
        joined=new JoinProjection(group.anchor,group.columns,group.rows,group.column,group.row);
    }
    final void refreshJoinedAssembly(){
        if(level==null||!isAnchor())return;
        if(!level.isClientSide)NativeLargeDoorLifecycle.updatePower(this);
        var face=getBlockState().getValue(NativeLargeDoorBlock.FACING);
        for(int x=0;x<3;x++)for(int y=0;y<3;y++){
            var pos=NativeLargeDoorLifecycle.cell(worldPosition,face,horizontal,x,y);
            if(NativeLargeDoorLifecycle.loaded(level,pos)&&level.getBlockEntity(pos) instanceof NativeLargeDoorEntity part
                    &&part.anchorPos().equals(worldPosition)){
                part.refreshFluidGeometry();
                NativeFluidWorld.queue(part);
                part.requestModelDataUpdate();
            }
        }
    }
    public final boolean rendersAssembly(){return isAnchor()&&joined.leader()==this;}

    private volatile NativeLargeDoorGeometry.Snapshot rootGeometry;private NativeDoorSettings rootGeometrySettings;private BlockState rootGeometryState;
    private static final NativeFluidVolume EMPTY_VOLUME=NativeFluidVolume.build(java.util.List.of(new net.minecraft.world.phys.AABB(0,0,0,1,1,1)),NativeFluidVolume.SINGLE_SIDE);
    private record FluidPose(NativeLargeDoorGeometry.Snapshot geometry,int column,int row,NativeDoorFluidGeometry.Plane plane,NativeFluidVolume volume,long revision){}
    private volatile FluidPose fluidPose=new FluidPose(null,0,0,null,EMPTY_VOLUME,0);
    private NativeFluidSlots.Snapshot effectiveBase;private volatile NativeFluidSlots.Snapshot effective;
    private int openingWater=-1;private long effectiveRevision,modelRevision;
    public NativeLargeDoorEntity(BlockEntityType<?> type,BlockPos pos,BlockState state){super(type,pos,state,true,false);effective=containedFluids().snapshot();publishProjection(settings(),state,pos,null);}
    public final void assign(BlockPos anchor){assign(anchor,false);}
    public final void assign(BlockPos anchor,boolean horizontal){this.horizontal=horizontal;Direction front=getBlockState().getValue(NativeLargeDoorBlock.FACING);column=NativeLargeDoorLifecycle.distance(anchor,worldPosition,front.getCounterClockWise());row=NativeLargeDoorLifecycle.distance(anchor,worldPosition,NativeLargeDoorLifecycle.rows(front,horizontal));assigned=true;NativeLargeDoorTargets.add(this);if(level!=null&&!level.isClientSide&&isAnchor())com.vandorlabs.neoforge.redstone.NativeRedstoneChannels.queueRegistration(this);publishProjection(settings(),getBlockState(),anchor,null);NativeFluidWorld.queue(this);setChanged();}
    public final boolean isHorizontal(){return horizontal;}
    public final boolean isAnchor(){return assigned&&column==0&&row==0;}
    public final int column(){return column;}public final int row(){return row;}
    public final BlockPos anchorPos(){return level==null||!(getBlockState().getBlock() instanceof NativeLargeDoorBlock)?worldPosition:NativeLargeDoorLifecycle.cell(worldPosition,getBlockState().getValue(NativeLargeDoorBlock.FACING),horizontal,-column,-row);}
    private static final String SEATED_ARM = "NativeSeatedArm";
    private com.vandorlabs.neoforge.gear.NativeGearSeatedSection seatedArm;
    private Tag retainedSeatedArm;
    final com.vandorlabs.neoforge.gear.NativeGearSeatedSection seatedArm() { return seatedArm; }
    final boolean retainedSeatedArm() { return retainedSeatedArm != null; }
    final void seatArm(com.vandorlabs.neoforge.gear.NativeGearSeatedSection section) {
        seatedArm = section;
        retainedSeatedArm = null;
        setChanged();
    }
    public final boolean holdsArmSection(com.vandorlabs.neoforge.gear.NativeGearEntity arm) {
        return seatedArm != null && seatedArm.belongsTo(arm);
    }
    private void writeRole(CompoundTag tag){tag.putBoolean("LargeDoorAssigned",assigned);tag.putInt("LargeDoorColumn",column);tag.putInt("LargeDoorRow",row);if(horizontal)tag.putBoolean("LargeDoorHorizontal",true);if(joinEnabled())tag.putBoolean(com.vandorlabs.render.LargeDoorJoin.TAG,true);else tag.remove(com.vandorlabs.render.LargeDoorJoin.TAG);}
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries){
        // Released Large parts all use the rotating block prototype when the motion schema is absent.
        // Normalize locally before publishing; followers deliberately never enter the channel-registration hook.
        if(!tag.contains("SpaceDoorSchema")&&getBlockState().getBlock() instanceof NativeLargeDoorBlock){tag=tag.copy();tag.putBoolean("SpaceDoorSliding",false);tag.putInt("SpaceDoorSchema",2);}
        seatedArm = null;
        retainedSeatedArm = null;
        if (tag.contains(SEATED_ARM)) {
            var receipt = tag.get(SEATED_ARM);
            try {
                if (!(receipt instanceof CompoundTag section)) throw new IllegalArgumentException("Invalid seated arm receipt");
                seatedArm = com.vandorlabs.neoforge.gear.NativeGearSeatedSection.read(registries, worldPosition, section);
            } catch (RuntimeException unavailable) {
                retainedSeatedArm = receipt.copy();
            }
            tag = tag.copy();
            tag.remove(SEATED_ARM);
        }
        join=tag.getBoolean(com.vandorlabs.render.LargeDoorJoin.TAG);horizontal=tag.getBoolean("LargeDoorHorizontal");assigned=tag.getBoolean("LargeDoorAssigned");column=tag.getInt("LargeDoorColumn");row=tag.getInt("LargeDoorRow");if(column<0||column>2||row<0||row>2)assigned=false;super.loadAdditional(tag,registries);NativeLargeDoorTargets.add(this);NativeLargeDoorJoins.invalidate(this);}
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeRole(tag);
        if (seatedArm != null) tag.put(SEATED_ARM, seatedArm.save());
        else if (retainedSeatedArm != null) tag.put(SEATED_ARM, retainedSeatedArm.copy());
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){var tag=super.getUpdateTag(registries);writeRole(tag);return tag;}
    private void publishProjection(NativeDoorSettings settings,BlockState raw,BlockPos anchor,NativeLargeDoorGeometry.Snapshot geometry){
        publishProjection(settings,raw,anchor,geometry,column,row);
    }
    private synchronized void publishProjection(NativeDoorSettings settings,BlockState raw,BlockPos anchor,
                                               NativeLargeDoorGeometry.Snapshot geometry,int column,int row){
        var resolved=raw.setValue(NativeLargeDoorBlock.PAIRED,true).setValue(NativeLargeDoorBlock.HINGE,DoorHingeSide.RIGHT).setValue(NativeLargeDoorBlock.HALF,geometry!=null&&worldPosition.equals(anchor)?DoubleBlockHalf.LOWER:DoubleBlockHalf.UPPER);var previous=largeVisual;
        if(previous!=null&&previous.shared().settings()==settings&&previous.shared().state()==resolved&&previous.shared().recovery()==placementRecovery()&&previous.shared().readers()==(binding==null||binding.value==null?readerProjection():binding.value.shared().readers())&&previous.anchor().equals(anchor)&&previous.column()==column&&previous.row()==row&&previous.geometry()==geometry)return;
        var side=settings.door().panel?(settings.door().sliding?SpaceDoorControlPanel.Side.RIGHT:SpaceDoorControlPanel.Side.LEFT):SpaceDoorControlPanel.Side.NONE;
        largeVisual=new LargeVisual(new Visual(settings,resolved,side,true,placementRecovery(),binding==null||binding.value==null?readerProjection():binding.value.shared().readers()),anchor.immutable(),column,row,geometry);modelRevision++;requestModelDataUpdate();
    }
    public final LargeVisual largeVisual(){var current=largeVisual;var link=binding;var published=link==null?null:link.value;if(current==null||published==null)return current;var common=published.shared();var state=common.state().setValue(NativeLargeDoorBlock.HALF,worldPosition.equals(current.anchor())?DoubleBlockHalf.LOWER:DoubleBlockHalf.UPPER);if(current.shared().settings()==common.settings()&&current.shared().state()==state&&current.shared().readers()==common.readers()&&current.shared().recovery()==common.recovery()&&current.geometry()==published.geometry())return current;var observed=current;current=new LargeVisual(new Visual(common.settings(),state,common.side(),true,common.recovery(),common.readers()),current.anchor(),current.column(),current.row(),published.geometry());synchronized(this){if(largeVisual==observed&&binding==link&&link.value==published)largeVisual=current;else current=largeVisual;}return current;}
    private void publishRoot(NativeLargeDoorGeometry.Snapshot geometry){var state=getBlockState().setValue(NativeLargeDoorBlock.PAIRED,true).setValue(NativeLargeDoorBlock.HINGE,DoorHingeSide.RIGHT).setValue(NativeLargeDoorBlock.HALF,DoubleBlockHalf.LOWER);var profile=settings();var readers=readerProjection();var before=rootPublication.value;if(before==null||before.shared().settings()!=profile||before.shared().state()!=state||before.shared().readers()!=readers||before.shared().recovery()!=placementRecovery()||before.geometry()!=geometry){var side=profile.door().panel?(profile.door().sliding?SpaceDoorControlPanel.Side.RIGHT:SpaceDoorControlPanel.Side.LEFT):SpaceDoorControlPanel.Side.NONE;rootPublication.value=new RootModel(new Visual(profile,state,side,true,placementRecovery(),readers),geometry,++rootVersion);}binding=rootPublication;}
    @Override public ModelData getModelData(){var p=largeVisual();if(p==null)return super.getModelData();return super.getModelData().derive().with(SETTINGS,p.shared().settings()).with(VISUAL,p.shared()).with(LARGE_VISUAL,p).with(NativeFluidRenderSnapshot.DATA,fluidRenderSnapshot()).build();}
    @Override public long modelDataRevision(){var link=binding;return modelRevision+(link==null||link.value==null?0:link.value.version());}
    private void queueAssembly(BlockPos anchor,Direction face){if(level==null)return;for(int x=0;x<3;x++)for(int y=0;y<3;y++){BlockPos pos=NativeLargeDoorLifecycle.cell(anchor,face,horizontal,x,y);if(!pos.equals(worldPosition)&&NativeFluidWorld.loaded(level,pos)&&level.getBlockEntity(pos) instanceof NativeLargeDoorEntity part&&part.anchorPos().equals(anchor))NativeFluidWorld.queue(part);}}
    private NativeLargeDoorGeometry.Snapshot rootGeometry(int columns,int rows){
        var state=getBlockState();var settings=settings();
        boolean open=state.getValue(NativeLargeDoorBlock.OPEN);
        int step=settings.iris()?irisStep(open):0;
        if(rootGeometry!=null&&rootGeometrySettings==settings&&rootGeometryState==state&&rootGeometry.key().horizontal()==horizontal
                &&rootGeometry.columns()==columns&&rootGeometry.rows()==rows&&rootGeometry.key().irisStep()==step)return rootGeometry;
        var key=NativeLargeDoorGeometry.key(settings,state.getValue(NativeLargeDoorBlock.FACING),open,horizontal,step);
        var before=rootGeometry;
        if(before==null||!before.key().equals(key)||before.columns()!=columns||before.rows()!=rows){
            rootGeometry=NativeLargeDoorGeometry.build(key,worldPosition,columns,rows);
            if(!key.iris())queueAssembly(worldPosition,key.face());
        }
        rootGeometrySettings=settings;rootGeometryState=state;
        return rootGeometry;
    }
    final NativeLargeDoorGeometry.Snapshot rootGeometrySnapshot(){
        var layout=joined;
        return layout.leader()==this?rootGeometry(layout.columns(),layout.rows()):null;
    }
    final NativeLargeDoorGeometry.Part irisCollisionPart(){
        var root=level==null?null:NativeLargeDoorLifecycle.root(level,worldPosition);
        if(root==null)return null;
        var group=root.joined;
        var leader=group.leader();
        if(!leader.settings().iris())return null;
        var geometry=leader.rootGeometry(group.columns(),group.rows());
        return geometry.part(column+group.column()*3,row+group.row()*3);
    }
    private final NativeOpeningFluidRegions largeFluidRegions=new NativeOpeningFluidRegions();
    @Override public NativeFluidRegions fluidSurfaceRegions(){var geometry=fluidPose.geometry();return geometry!=null&&geometry.key().shaped()?null:largeFluidRegions.snapshot();}
    @Override public void refreshFluidGeometry(){
        var before=fluidPose;var root=level==null?null:NativeLargeDoorLifecycle.root(level,worldPosition);
        if(root==null||column<0||column>2||row<0||row>2){if(before.geometry()!=null){queueAssembly(anchorPos(),getBlockState().getValue(NativeLargeDoorBlock.FACING));fluidPose=new FluidPose(null,column,row,null,EMPTY_VOLUME,before.revision()+1);}publishEffective(0);largeFluidRegions.clear();binding=null;publishProjection(settings(),getBlockState(),anchorPos(),null);return;}
        var group=root.joined;
        var leader=group.leader();
        int groupColumn=column+group.column()*3,groupRow=row+group.row()*3;
        var geometry=leader.rootGeometry(group.columns(),group.rows());
        if(before.geometry()!=geometry||before.column()!=groupColumn||before.row()!=groupRow){
            var built=NativeLargeDoorFluidGeometry.build(leader.settings(),geometry,groupColumn,groupRow);
            fluidPose=new FluidPose(geometry,groupColumn,groupRow,built.plane(),built.volume(),before.revision()+1);
        }
        publishEffective(NativeDoorOpeningFluids.sources(level,worldPosition,fluidFacing(),geometry.key().open(),containedFluids().snapshot()));
        var plane=fluidPose.plane();
        if(geometry.key().shaped())largeFluidRegions.clear();
        else if(horizontal)largeFluidRegions.prepare(plane.x(),plane.y(),plane.z(),plane.near(),plane.far(),geometry.key().open(),effectiveFluidSnapshot(),.999,.999);
        else largeFluidRegions.prepareDoor(this,plane.x(),plane.z(),plane.near(),plane.far(),geometry.key().open(),effectiveFluidSnapshot());
        leader.publishRoot(geometry);
        binding=leader.rootPublication;
        publishProjection(leader.settings(),leader.getBlockState(),leader.getBlockPos(),geometry,groupColumn,groupRow);
        largeVisual();
    }
    private void publishEffective(int water){var stored=containedFluids().snapshot();if(effectiveBase!=null&&effectiveBase.revision==stored.revision&&openingWater==water)return;effectiveBase=stored;openingWater=water;effective=stored.withOpeningWater(water,++effectiveRevision);}
    @Override public NativeFluidSlots.Snapshot effectiveFluidSnapshot(){var value=effective;return value==null?containedFluids().snapshot():value;}
    @Override public NativeFluidVolume fluidVolumeSnapshot(){return fluidPose.volume();}
    @Override public long fluidGeometryRevision(){return fluidPose.revision();}
    @Override public boolean openingFluidVolume(){return fluidPose.geometry()!=null;}
    @Override public int containedFluidSide(double x,double y,double z){var p=fluidPose.plane();return p==null?0:p.side(x,y,z);}
    private Direction fluidFacing(){return horizontal?Direction.DOWN:getBlockState().getValue(NativeLargeDoorBlock.FACING);}
    @Override public Direction[] fluidPlacementFaces(){var p=fluidPose.plane();return p==null?new Direction[0]:new Direction[]{fluidFacing(),fluidFacing().getOpposite()};}
    void openingChanged(){markWaterGushDirty();}
    @Override public void containedFluidsChanged(){super.containedFluidsChanged();if(level!=null&&!level.isClientSide)markWaterGushDirty();NativeFluidWorld.queue(this);}
    @Override public void onLoad(){super.onLoad();NativeLargeDoorTargets.add(this);NativeLargeDoorJoins.invalidate(this);}
    @Override public void setRemoved(){NativeLargeDoorJoins.invalidate(this);NativeLargeDoorTargets.remove(this);super.setRemoved();}
    @Override public void onChunkUnloaded(){NativeLargeDoorJoins.invalidate(this);NativeLargeDoorTargets.remove(this);super.onChunkUnloaded();}
    @Override protected Boolean legacySlidingModel(){return getBlockState().getBlock() instanceof NativeLargeDoorBlock?Boolean.FALSE:null;}
    @Override protected NativeProgrammableDoorEntity controlRoot(){return level==null?null:NativeLargeDoorLifecycle.root(level,worldPosition);}
    @Override protected boolean controlRole(){return getBlockState().getBlock() instanceof NativeLargeDoorBlock&&isAnchor();}
    @Override protected boolean controlStructureComplete(){return level!=null&&NativeLargeDoorLifecycle.complete(level,this);}
    @Override protected int controlLocalSignal(){return NativeLargeDoorLifecycle.localPower(level,this);}
    @Override protected void controlPowerChanged(){NativeLargeDoorLifecycle.updatePower(this);controls=controlSignature();}
    @Override protected NativeProgrammableDoorEntity credentialMate(){return null;}
    @Override protected boolean readerUsable(net.minecraft.server.level.ServerPlayer player){return level!=null&&NativeLargeDoorLifecycle.authorized(level,this,player);}
    @Override protected void queueFluidParts(){
        NativeFluidWorld.queue(this);
        if(level==null||!settings().iris()||!isAnchor())return;
        var group=joined;
        if(group.leader()!=this)return;
        Direction face=getBlockState().getValue(NativeLargeDoorBlock.FACING);
        for(int column=0;column<group.columns()*3;column++)for(int row=0;row<group.rows()*3;row++)
            NativeFluidWorld.queueAt(level,NativeLargeDoorLifecycle.cell(worldPosition,face,horizontal,column,row));
    }
    @Override protected void preparePublication(){NativeLargeDoorJoins.invalidate(this);var before=rootGeometry;boolean update=!java.util.Objects.equals(controls,controlSignature());if(update)controlPowerChanged();refreshFluidGeometry();if(!update&&before!=rootGeometry&&level!=null){Direction face=getBlockState().getValue(NativeLargeDoorBlock.FACING);for(int x=0;x<3;x++)for(int y=0;y<3;y++){BlockPos pos=NativeLargeDoorLifecycle.cell(worldPosition,face,horizontal,x,y);if(NativeFluidWorld.loaded(level,pos)&&level.getBlockEntity(pos) instanceof NativeLargeDoorEntity part&&part.anchorPos().equals(worldPosition))part.refreshFluidGeometry();}}}
    private ControlSignature controlSignature(){var d=settings().door();return new ControlSignature(getRedstoneChannels(),d.trigger,settings().securityMode(),settings().panelMode(),settings().securityMode()>0&&securityOpen(),channelSignal());}
    @Override protected void publicationCompleted(){if(!java.util.Objects.equals(controls,controlSignature()))localInputChanged();}

}
