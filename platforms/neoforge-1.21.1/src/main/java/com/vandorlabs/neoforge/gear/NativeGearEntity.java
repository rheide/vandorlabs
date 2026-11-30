package com.vandorlabs.neoforge.gear;

import com.vandorlabs.gear.core.*;
import com.vandorlabs.neoforge.NativePlatformComponents;
import com.vandorlabs.neoforge.redstone.*;
import com.vandorlabs.redstone.ChannelList;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** One authoritative controller advances the complete immutable assembly; members remain native source cells. */
public class NativeGearEntity extends BlockEntity implements NativeChannelMember {
    public static final int DURATION=24;
    static final String PARKING_HOLD = "NativeGearParkingHold";
    public record Visual(NativeGearSettings settings,Direction mount,BlockPos owner,GearTopology.Assembly assembly,
            List<BlockPos> columns,double progress,boolean target,boolean blocked,boolean inert,int revision){}
    private com.vandorlabs.neoforge.gear.track.NativeTrackDescriptor trackDescriptor;
    public com.vandorlabs.neoforge.gear.track.NativeTrackDescriptor trackDescriptor(){return trackDescriptor;}
    protected void validateFamily(CompoundTag tag){}
    private NativeGearSettings settings=NativeGearSettings.defaults();
    private ArmAngleAdjustment angleAdjustment;
    private final LandingAnglePolicy.Cache landingAngleCache=new LandingAnglePolicy.Cache();
    private boolean landing(){return assembly!=null&&assembly.kind()!=GearTopology.FootKind.NONE;}
    private GearMotion.Mode modeFor(NativeGearSettings choices){return definition().kind==NativeGearDefinition.Kind.MOUNT?GearMotion.Mode.STATIC:definition().kind==NativeGearDefinition.Kind.ROTATING?(choices.rotatePayload()?GearMotion.Mode.ROTATE:GearMotion.Mode.ROTATE_LEVEL):GearMotion.Mode.EXTEND;}
    private double landingStowed(GearMotion.Mode mode){return mode==GearMotion.Mode.EXTEND?(socketOffset()>0?6/16D-1/64D-(3/16D+socketOffset()):GearMotion.RETRACTED_FOOT_Y-1/64D):GearMotion.RETRACTED_FOOT_Y;}
    private double landingHingeDrop(NativeGearSettings choices){return !choices.middleHinge()&&modeFor(choices)==GearMotion.Mode.ROTATE_LEVEL&&definition().size==2&&landing()&&assembly.kind()==GearTopology.FootKind.WHEEL?17/128D:0;}
    private double physicalStartAngle(){return angleAdjustment!=null?angleAdjustment.physicalStart:landing()&&settings.landingAnglesVersion()!=1?0:settings.startAngle();}
    private double physicalEndAngle(){return angleAdjustment!=null?angleAdjustment.physicalEnd:landing()&&settings.landingAnglesVersion()!=1?90:settings.activeAngle();}
    public boolean adjustingStart(){return angleAdjustment!=null;}
    public LandingAnglePolicy.Result landingEndpoints(){if(!landing())throw new IllegalStateException("Landing layout unavailable");return landingAngleCache.get(mode(),GearMotion.Direction.values()[settings.direction()],assembly.columnHeight(),definition().size,landingStowed(mode()),landingHingeDrop(settings),socketOffset(),settings.hingeMode(),GearMotion.Direction.values()[settings.kinkDirection()],settings.landingAnglesVersion()==1?settings.startAngle():0,settings.landingAnglesVersion()==1?settings.activeAngle():90,assembly.feet());}
    /** Proposed endpoint geometry, reused by the dialog for a deterministic refusal explanation. */
    public LandingAnglePolicy.Result landingEndpoints(NativeGearSettings next){return LandingAnglePolicy.evaluate(modeFor(next),GearMotion.Direction.values()[next.direction()],assembly.columnHeight(),definition().size,landingStowed(modeFor(next)),landingHingeDrop(next),socketOffset(),next.hingeMode(),GearMotion.Direction.values()[next.kinkDirection()],next.angles(),assembly.feet());}
    private boolean refuseAngleSettings(String reason){error=reason;sync();return false;}
    private void finishStartAdjustment(){if(angleAdjustment==null)return;var completed=angleAdjustment.complete(progress,target);if(!completed.finished)return;settings=settings.withAngles(new ArmLandingAngles(settings.landingAnglesVersion(),completed.angles.physicalStart,completed.angles.physicalEnd));progress=lastEndpoint=completed.phase;target=completed.target;angleAdjustment=null;signalKnown=false;inputDirty=true;requestRebuild();sync();}

    private com.vandorlabs.gear.core.GearPoseCache poseCache;
    private com.vandorlabs.gear.core.GearPoseCache poseCache(){if(poseCache==null)poseCache=new com.vandorlabs.gear.core.GearPoseCache();return poseCache;}
    private Direction mount=Direction.DOWN,componentFrame=Direction.DOWN;private boolean footFacingExplicit;
    public Direction componentFrame(){return componentFrame;}
    private BlockPos owner;
    private GearTopology.Assembly assembly;
    private List<BlockPos> members=List.of(),columns=List.of(BlockPos.ZERO);private Set<GearTopology.Cell> wheelRoots=Set.of();
    private Set<BlockPos> doorPassages = Set.of();
    public boolean wheelRoot(GearTopology.Cell foot){if(definition().size!=2)return true;if(!wheelRoots.isEmpty())return wheelRoots.contains(foot);var at=worldPosition.offset(NativeGearOrientation.vector(mount,new BlockPos(foot.x,foot.y,foot.z)));var tile=NativeGearFormation.at(level,at);return tile!=null&&tile.getBlockState().getValue(NativeGearBlock.PART)==0;}
    private CompoundTag retained=new CompoundTag();
    private UUID operator;
    private java.lang.ref.WeakReference<net.minecraft.server.level.ServerPlayer> authorizedActor=new java.lang.ref.WeakReference<>(null);
    public void authorize(net.minecraft.server.level.ServerPlayer actor){if(actor.level()!=level||!actor.getServer().isSameThread()||!authority())throw new IllegalArgumentException("Arm actor authority");operator=actor.getUUID();authorizedActor=new java.lang.ref.WeakReference<>(actor);setChanged();}
    net.minecraft.server.level.ServerPlayer actor(){var actor=authorizedActor.get();if(actor!=null&&actor.level()==level&&actor.isAlive()&&!actor.isSpectator()&&Objects.equals(operator,actor.getUUID()))return actor;if(level instanceof ServerLevel server&&operator!=null)return server.getServer().getPlayerList().getPlayer(operator);return null;}
    void journalPayload(NativeGearPayload next){journalPayload(next,storedSections);}
    void journalPayload(NativeGearPayload next,NativeGearStoredSections sections){if(!(level instanceof ServerLevel server)||!server.getServer().isSameThread()||NativeGearFormation.at(level,worldPosition)!=this)throw new IllegalStateException("Arm journal root identity changed");var nextView=next==null||next.materialized()?null:next.view(worldPosition,level.registryAccess());if(payload!=next)unavailableEndpoint=null;payload=next;payloadView=nextView;viewHeader=UUID.randomUUID();storedSections=sections;sync();}
    void journalWaiting(String reason){if(!Objects.equals(error,reason)){error=reason.length()>256?reason.substring(0,256):reason;sync();}}
    void journalFailure(String reason){blocked=true;error=reason.length()>256?reason.substring(0,256):reason;sync();}
    void pushFailure(String reason){
        if(progress==0||progress==1)target=progress==1;
        else if(!NativeGearJournal.busy(this)&&NativeGearTargets.clearPath(this,progress,lastEndpoint)){
            var returned=NativeGearRiderPlan.prepare(this,collisionBoxes(),NativeGearGeometry.boxes(this,lastEndpoint));
            if(returned!=null&&returned.commit()){progress=lastEndpoint;target=lastEndpoint==1;}
        }
        journalFailure(reason);
    }
    private NativeGearStoredSections storedSections;private boolean retractionStroke;
    public boolean hasStoredSections(){return storedSections!=null;}
    NativeGearStoredSections sections(){return storedSections;}
    public boolean retractionStroke(){return retractionStroke;}
    public double activeExtension(){int height=assembly==null?1:assembly.columnHeight();return assembly!=null&&assembly.kind()==GearTopology.FootKind.NONE&&definition().kind==NativeGearDefinition.Kind.EXTENDER?(progress==1||retractionStroke?(height==1?-.5:1-height):height):settings.activeExtension();}
    private void latchRetraction(){if(assembly!=null&&assembly.kind()==GearTopology.FootKind.NONE&&definition().kind==NativeGearDefinition.Kind.EXTENDER&&progress==1&&!target&&!retractionStroke){clearInteractionHistory();retractionStroke=true;sync();}}
    private record UnavailableEndpoint(NativeGearPayload payload,NativeGearSettings settings,GearTopology.Assembly assembly,Direction mount,double phase,boolean retracting,String reason){}
    private UnavailableEndpoint unavailableEndpoint;
    String cachedEndpointFailure(NativeGearPayload current){var known=unavailableEndpoint;return known!=null&&known.payload==current&&known.settings.equals(settings)&&known.assembly==assembly&&known.mount==mount&&known.phase==progress&&known.retracting==retractionStroke?known.reason:null;}
    void rememberEndpointFailure(NativeGearPayload current,String reason){unavailableEndpoint=new UnavailableEndpoint(current,settings,assembly,mount,progress,retractionStroke,reason);}
    private NativeGearPayload payload;
    private NativeGearPayloadView payloadView;
    private UUID viewHeader=UUID.randomUUID();
    static java.util.function.BiConsumer<NativeGearEntity,ClientboundBlockEntityDataPacket> packetProbe;
    private NativeGearPayload sentPayload;private UUID sentHeader;private CompoundTag sentDescriptor;
    public NativeGearPayloadView payloadView(){return payloadView;}

    /** A vehicle supplies only the public projection to its detached client-side Arm. */
    public void loadCarriedView(CompoundTag appearance, HolderLookup.Provider registries) {
        if (level != null || !controller()) throw new IllegalStateException("Expected detached Arm controller");
        if (appearance.contains("CarriedArmView")) {
            payloadView = NativeGearPayloadView.read(appearance.getCompound("CarriedArmView"), registries);
            if (payloadView.materialized()) throw new IllegalArgumentException("Expected captured Arm view");
        }
    }
    private void refreshView(HolderLookup.Provider registries){payloadView=payload==null||payload.materialized()?null:payload.view(worldPosition,registries);}
    public NativeGearPayload payload(){return payload;}
    public boolean ownsCaptured(){return storedSections!=null||payload!=null&&!payload.materialized()||inert&&(retained.contains("NativeGearPayload")||retained.contains("ArmPayload")||retained.contains("ArmStoredSections")||retained.contains("NativeGearStoredSections"));}
    private UUID identity=UUID.randomUUID();
    public UUID identity(){return identity;}
    private boolean clientIdentityKnown,loadedIdentity;
    private boolean inert,initialized,rebuild=true,inputDirty=true,target=true,blocked,signalKnown,lastSignal;
    private boolean parkingHeld;
    private double progress=1,lastEndpoint=1;
    private int received,revision;
    private String error="Complete the mounting struts first";
    private volatile Visual visual;
    private GearTopology.Assembly reachAssembly;private List<BlockPos> reachColumns;private NativeGearPayload reachPayload;private NativeGearPayloadView reachView;private NativeGearSettings reachSettings;private double reach;
    /** Conservative origin reach for every pose; recomputed once per immutable geometry/header change. */
    public double geometryReach(){if(reachAssembly!=assembly||reachColumns!=columns||reachPayload!=payload||reachView!=payloadView||reachSettings!=settings){reachAssembly=assembly;reachColumns=columns;reachPayload=payload;reachView=payloadView;reachSettings=settings;int height=assembly==null?1:assembly.columnHeight();double base=2*height+8+Math.abs(settings.activeExtension());reach=base;for(var column:columns)reach=Math.max(reach,base+distance(column));if(assembly!=null)for(var foot:assembly.feet())reach=Math.max(reach,base+Math.abs(foot.x)+Math.abs(foot.y)+Math.abs(foot.z));if(payloadView!=null){var frame=payloadView.reference();double offset=Math.abs(frame.tx())+Math.abs(frame.ty())+Math.abs(frame.tz());for(var cell:payloadView.cells())reach=Math.max(reach,base+offset+distance(cell.source())+3);}}return reach;}
    private static double distance(BlockPos pos){return Math.abs((double)pos.getX())+Math.abs((double)pos.getY())+Math.abs((double)pos.getZ());}
    private final double[] interactionPhases=new double[4];private final long[] interactionTicks=new long[4];private int interactionHead,interactionCount;
    private void clearInteractionHistory(){interactionHead=interactionCount=0;}
    private void recordInteractionPhase(){if(!(level instanceof ServerLevel server)||!server.getServer().isSameThread())return;int previous=(interactionHead+3)%4;if(interactionCount>0&&interactionPhases[previous]==progress){interactionTicks[previous]=level.getGameTime();return;}interactionPhases[interactionHead]=progress;interactionTicks[interactionHead]=level.getGameTime();interactionHead=(interactionHead+1)%4;interactionCount=Math.min(4,interactionCount+1);}
    /** Actual recent server poses, bounded by count and age; caller supplies no cosmetic pose authority. */
    public double[] recentInteractionPhases(){if(!(level instanceof ServerLevel server)||!server.getServer().isSameThread())return new double[0];var result=new double[interactionCount];int count=0;long now=level.getGameTime();for(int n=0;n<interactionCount;n++){int index=(interactionHead+3-n)%4;if(now>=interactionTicks[index]&&now-interactionTicks[index]<=8)result[count++]=interactionPhases[index];}return java.util.Arrays.copyOf(result,count);}
    private double boxesPhase=Double.NaN;
    private GearTopology.Assembly sourceAssembly;private List<BlockPos> sourceColumns;private Set<GearTopology.Cell> sourceWheels;private NativeGearSettings sourceSettings;private Direction sourceMount;private List<BlockPos> interactionSources=List.of();
    private com.vandorlabs.neoforge.gear.track.NativeTrackDescriptor sourceTracks;
    public List<BlockPos> interactionSources(){if(sourceAssembly!=assembly||sourceColumns!=columns||sourceWheels!=wheelRoots||sourceSettings!=settings||sourceMount!=mount||sourceTracks!=trackDescriptor){sourceAssembly=assembly;sourceColumns=columns;sourceWheels=wheelRoots;sourceSettings=settings;sourceMount=mount;sourceTracks=trackDescriptor;var result=new ArrayList<BlockPos>();if(assembly!=null){boolean swing=definition().kind==NativeGearDefinition.Kind.ROTATING,fixed=definition().kind==NativeGearDefinition.Kind.MOUNT;int perColumn=2+(swing?(settings.middleHinge()?NativeGearGeometry.model("swing_linkage_upper",true).size()+NativeGearGeometry.model("swing_linkage_lower",true).size():NativeGearGeometry.model("swing_linkage",true).size()):1)+(assembly.kind()!=GearTopology.FootKind.NONE||!fixed?1:0);for(var column:columns){var address=worldPosition.offset(column);for(int i=0;i<perColumn;i++)result.add(address);}if(assembly.kind()!=GearTopology.FootKind.NONE)for(var foot:assembly.feet()){if(assembly.kind()==GearTopology.FootKind.WHEEL&&!wheelRoot(foot))continue;var address=worldPosition.offset(NativeGearOrientation.vector(mount,new BlockPos(foot.x,foot.y,foot.z)));if(assembly.kind()==GearTopology.FootKind.TRACK){if(trackDescriptor==null)throw new IllegalStateException("Missing Track interaction descriptor");var view=trackDescriptor.feet().stream().filter(entry->entry.cell().equals(foot)).findFirst().orElseThrow();int count=com.vandorlabs.neoforge.gear.track.NativeTrackGeometry.boxes(trackDescriptor.style().ordinal(),settings.footFacing(),view.appearance()).size();for(int n=0;n<count;n++)result.add(address);}else{result.add(address);if(assembly.kind()==GearTopology.FootKind.SKI)result.add(address);}}}interactionSources=List.copyOf(result);}return interactionSources;}
    private List<AABB> boxes=List.of();private double interactionBoxPhase=Double.NaN;private List<AABB> interactionBoxes=List.of();
    public List<AABB> interactionBoxes(double phase){if(interactionBoxPhase!=phase){interactionBoxes=NativeGearGeometry.mechanismBoxes(this,phase);interactionBoxPhase=phase;}return interactionBoxes;}
    public NativeGearEntity(BlockEntityType<?> type,BlockPos pos,BlockState state){super(type,pos,state);publish();}
    public NativeGearDefinition definition(){return ((NativeGearBlock)getBlockState().getBlock()).definition();}
    public CompoundTag itemChoices(){if(inert)throw new IllegalStateException("Inert arm has retained ownership");var result=settings.choices();result.putBoolean("Deployed",target);return result;}
    public CompoundTag recoverySnapshot(){if(!inert)throw new IllegalStateException("Healthy arm has no retained failure");return retained.copy();}
    public void retainPlacementRecovery(Direction face,CompoundTag choices){if(!authority())throw new IllegalStateException("Arm recovery placement authority");var snapshot=stateTag(true);snapshot.putString("ArmMountDirection",face.name());NativeGearSettings.readChoices(choices).writeSaved(snapshot);retained=snapshot;inert=true;assembly=null;trackDescriptor=null;owner=null;members=List.of();columns=List.of(BlockPos.ZERO);doorPassages=Set.of();NativeRedstoneChannels.unregister(this);sync();}
    private NativeGearResourceTransfer resourceConnection;
    private ArmResourceIndicator resourceIndicator;
    private ArmResourceIndicator indicator(){
        if(resourceIndicator==null)resourceIndicator=new ArmResourceIndicator();
        return resourceIndicator;
    }
    public boolean powerInputConnected(){
        var root=controllerEntity();
        if(root==null||root.settings.resourceOut()||root.settings.resourceTransfer()!=ArmResource.POWER||!root.resourceEndpointAvailable())return false;
        return ArmResource.forward(this,false,()->{
            for(var column:root.columns){var at=root.worldPosition.offset(column).relative(root.mount.getOpposite());
                if(!com.vandorlabs.neoforge.fluid.NativeFluidWorld.loaded(root.level,at))continue;
                if(root.level.getBlockEntity(at) instanceof NativeGearEntity source){if(source.powerInputConnected())return true;}
                else {var energy=root.level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,at,root.mount);if(energy!=null&&energy.canExtract())return true;}
            }return false;
        });
    }
    void resourceTransferred(ArmResource mode){
        if(indicator().publish(mode,level.getGameTime()))
            level.blockEvent(worldPosition,getBlockState().getBlock(),ArmResourceIndicator.BLOCK_EVENT,mode.ordinal());
    }
    void resourcePulse(ArmResource mode){indicator().receive(mode,level.getGameTime());}
    public boolean resourceBarActive(ArmResource mode){
        return resourceIndicator!=null&&level!=null&&resourceIndicator.active(mode,level.getGameTime());
    }

    public boolean canTransferResources(){return assembly!=null&&assembly.kind()==GearTopology.FootKind.NONE;}
    boolean resourceEndpointAvailable(){
        return initialized&&controller()&&canTransferResources()&&angleAdjustment==null
                &&progress==(target?1:0)&&(payload==null||payload.materialized())&&!NativeGearJournal.busy(this);
    }
    /** A parked arm is eligible once its native journal and saved topology have settled. */
    public boolean canCarryWithVehicle() {
        var root = controllerEntity();
        if (root == null || root.inert || inert || !root.controller() || !root.canTransferResources()
            || !root.initialized || root.rebuild || root.angleAdjustment != null || !root.doorPassages.isEmpty()
            || !root.completeMembers() || !root.columns.contains(BlockPos.ZERO)
            || root.settings.pushBlocks() || root.settings.carryLoad() && root.payload == null) return false;
        return (root.parkingHeld || root.progress == (root.target ? 1 : 0) && !root.blocked
            && (root.settings.trigger() == 0 || root.signalKnown))
            && NativeGearJournal.readyToPrepare(root) == NativeGearJournal.Status.READY
            && !NativeGearJournal.busy(root);
    }

    /** Updates only the detached carried pose. This instance has no physical-world authority. */
    public void carriedPose(double phase, boolean deployed, boolean retracting, boolean powered, boolean hit) {
        if (getLevel() != null || !controller() || !canTransferResources() || !Double.isFinite(phase) || phase < 0 || phase > 1) {
            throw new IllegalStateException("Invalid detached Vehicle arm pose");
        }
        progress = phase;
        target = deployed;
        retractionStroke = retracting;
        signalKnown = true;
        lastSignal = powered;
        blocked = hit;
        error = hit ? "Motion blocked; clear the arm stroke" : "";
        if (phase == 0 || phase == 1) lastEndpoint = phase;
        boxesPhase = interactionBoxPhase = Double.NaN;
        publish();
    }

    NativeGearResourceTransfer resourceConnection(){
        if(resourceConnection==null)resourceConnection=new NativeGearResourceTransfer(this);
        return resourceConnection;
    }
    public NativeGearSettings settings(){return settings;}public Direction mount(){return mount;}public BlockPos owner(){return owner;}
    public GearTopology.Assembly assembly(){return assembly;}public List<BlockPos> members(){return members;}public List<BlockPos> columns(){return columns;}
    public double progress(){return progress;} public double lastNativeEndpoint(){return lastEndpoint;}public boolean target(){return target;}public boolean blocked(){return blocked;}public boolean inert(){return inert;}
    public boolean controller(){return assembly!=null&&worldPosition.equals(owner);}
    public String error(){return error;}public Visual visual(){return visual;}
    public NativeGearEntity controllerEntity(){if(controller())return this;return owner==null?null:NativeGearFormation.at(level,owner);}
    boolean authority(){return !inert&&!isRemoved()&&level instanceof ServerLevel server&&server.getServer().isSameThread()&&NativeRedstoneChannels.open(server)&&NativeGearFormation.at(level,worldPosition)==this;}
    public double socketOffset(){return assembly==null||assembly.kind()==GearTopology.FootKind.NONE?13/16D:assembly.kind()==GearTopology.FootKind.WHEEL?(definition().size==2?11/16D:9/16D):assembly.kind()==GearTopology.FootKind.TRACK?11/16D:0;}
    public GearMotion.Mode mode(){return definition().kind==NativeGearDefinition.Kind.MOUNT?GearMotion.Mode.STATIC:definition().kind==NativeGearDefinition.Kind.ROTATING?(settings.rotatePayload()?GearMotion.Mode.ROTATE:GearMotion.Mode.ROTATE_LEVEL):GearMotion.Mode.EXTEND;}
    public GearMotion.Pose pose(double phase){int height=assembly==null?1:assembly.columnHeight();double stowed=assembly==null||assembly.kind()==GearTopology.FootKind.NONE?-height-activeExtension():GearMotion.RETRACTED_FOOT_Y;
        if(assembly!=null&&assembly.kind()!=GearTopology.FootKind.NONE&&mode()==GearMotion.Mode.EXTEND)stowed=socketOffset()>0?6/16D-1/64D-(3/16D+socketOffset()):stowed-1/64D;
        double hingeDrop=!settings.middleHinge()&&mode()==GearMotion.Mode.ROTATE_LEVEL&&definition().size==2&&assembly!=null&&assembly.kind()==GearTopology.FootKind.WHEEL?17/128D:0;
        return poseCache().get(mode(),GearMotion.Direction.values()[settings.direction()],height,phase,stowed,hingeDrop,socketOffset(),physicalEndAngle(),physicalStartAngle(),settings.hingeMode(),GearMotion.Direction.values()[settings.kinkDirection()],definition().size);}
    public GearMotion.Pose poseAtAngle(double angle){return GearMotion.pose(mode(),GearMotion.Direction.values()[settings.direction()],assembly==null?1:assembly.columnHeight(),1,0,0,socketOffset(),angle,angle,settings.hingeMode(),GearMotion.Direction.values()[settings.kinkDirection()],definition().size);}
    public List<AABB> collisionBoxes(){if(assembly==null||inert)return List.of();if(boxesPhase!=progress){boxes=NativeGearGeometry.boxes(this,progress);boxesPhase=progress;}return boxes;}
    private void changedGeometry(){boxesPhase=interactionBoxPhase=Double.NaN;NativeGearTargets.changed(this);}
    private void publish(){visual=new Visual(settings,mount,owner,assembly,List.copyOf(columns),progress,target,blocked,inert,revision);}
    private void sync(){recordInteractionPhase();revision=Math.addExact(revision,1);changedGeometry();publish();setChanged();if(level!=null)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);}
    public void release(){if(!authority()||storedSections!=null)return;var previous=members;for(BlockPos pos:previous){var tile=NativeGearFormation.at(level,pos);if(tile==null||!worldPosition.equals(tile.owner))continue;tile.clearInteractionHistory();tile.owner=null;tile.assembly=null;tile.trackDescriptor=null;tile.wheelRoots=Set.of();tile.members=List.of();tile.columns=List.of(BlockPos.ZERO);tile.doorPassages=Set.of();tile.progress=tile.lastEndpoint=1;tile.target=true;tile.initialized=false;tile.rebuild=true;tile.sync();var state=level.getBlockState(pos);if(state.hasProperty(NativeGearBlock.ASSEMBLED)&&state.getValue(NativeGearBlock.ASSEMBLED))level.setBlock(pos,state.setValue(NativeGearBlock.ASSEMBLED,false),Block.UPDATE_CLIENTS);NativeRedstoneChannels.queueRegistration(tile);}}
    public void requestRebuild(){if(level instanceof ServerLevel&&!inert){rebuild=true;inputDirty=true;NativeRedstoneChannels.queueRegistration(this);}}
    public void placed(Direction face,CompoundTag choices){if(!authority())throw new IllegalStateException("Arm placement authority");clearInteractionHistory();mount=Objects.requireNonNull(face);if(definition().foot())componentFrame=face;if(choices!=null){footFacingExplicit=choices.getBoolean("NativeGearFootFacingExplicit");settings=NativeGearSettings.readChoices(choices);if(!choices.getBoolean("NativeGearDirectionExplicit")){var inherited=settings.editableChoices();inherited.putInt("Direction",GearMotion.Direction.valueOf(getBlockState().getValue(NativeGearBlock.FACING).name()).ordinal());settings=NativeGearSettings.readChoices(inherited);}target=!choices.contains("Deployed",Tag.TAG_BYTE)||choices.getBoolean("Deployed");}requestRebuild();sync();}
    private void install(NativeGearFormation.Scan scan){if(!authority()||!worldPosition.equals(scan.root()))throw new IllegalStateException("Arm assembly owner");
        for(BlockPos pos:scan.members()){var tile=NativeGearFormation.at(level,pos);if(tile==null||tile.inert)throw new IllegalStateException("Arm member changed during formation");var old=tile.controllerEntity();if(old!=null&&old!=this&&old.progress!=1)throw new IllegalArgumentException("Return every arm to rest before joining");}
        var nextTracks=com.vandorlabs.neoforge.gear.track.NativeTrackDescriptor.capture(this,scan.assembly());
        if(assembly==null||assembly.kind()!=scan.assembly().kind()||assembly.columnHeight()!=scan.assembly().columnHeight()||!assembly.feet().equals(scan.assembly().feet())||!columns.equals(scan.columns()))clearInteractionHistory();if(assembly==null||assembly.kind()!=scan.assembly().kind())signalKnown=false;assembly=scan.assembly();if(assembly.kind()!=GearTopology.FootKind.NONE&&payload!=null&&payload.materialized()){payload=null;payloadView=null;viewHeader=UUID.randomUUID();}members=scan.members();columns=scan.columns();owner=worldPosition;
        var missingSections = new HashSet<>(restoredMembers(worldPosition, mount, assembly, columns));
        missingSections.removeAll(members);
        doorPassages = Set.copyOf(missingSections);var roots=new HashSet<GearTopology.Cell>();if(assembly.kind()==GearTopology.FootKind.WHEEL&&definition().size==2)for(var foot:assembly.feet()){var member=NativeGearFormation.at(level,worldPosition.offset(NativeGearOrientation.vector(mount,new BlockPos(foot.x,foot.y,foot.z))));if(member!=null&&member.getBlockState().getValue(NativeGearBlock.PART)==0)roots.add(foot);}wheelRoots=Set.copyOf(roots);if(!footFacingExplicit&&assembly.kind()!=GearTopology.FootKind.NONE){var firstFoot=assembly.feet().get(0);var foot=NativeGearFormation.at(level,worldPosition.offset(NativeGearOrientation.vector(mount,new BlockPos(firstFoot.x,firstFoot.y,firstFoot.z))));if(foot!=null)settings=settings.withFootFacing(foot.getBlockState().getValue(NativeGearBlock.FACING).get2DDataValue());}error="";initialized=true;rebuild=false;
        trackDescriptor=nextTracks;
        for(BlockPos pos:members){var tile=NativeGearFormation.at(level,pos);if(tile!=this){tile.owner=worldPosition;tile.assembly=null;tile.trackDescriptor=null;tile.wheelRoots=Set.of();tile.members=List.of();tile.columns=List.of(BlockPos.ZERO);tile.doorPassages=Set.of();tile.settings=settings;tile.mount=mount;tile.rebuild=false;tile.initialized=true;tile.sync();}var state=level.getBlockState(pos);if(state.hasProperty(NativeGearBlock.ASSEMBLED)&&!state.getValue(NativeGearBlock.ASSEMBLED))level.setBlock(pos,state.setValue(NativeGearBlock.ASSEMBLED,true),Block.UPDATE_CLIENTS);}
        sync();if(settings.resourceTransfer()!=com.vandorlabs.gear.core.ArmResource.DISABLED)invalidateResourceInputs();}
    private static List<BlockPos> restoredMembers(BlockPos root,Direction mount,GearTopology.Assembly assembly,List<BlockPos> columns){if(assembly==null)return List.of();var result=new LinkedHashSet<BlockPos>();for(var column:columns)for(int i=0;i<assembly.columnHeight();i++)result.add(root.offset(column).relative(mount,i));if(assembly.kind()!=GearTopology.FootKind.NONE)for(var foot:assembly.feet())result.add(root.offset(NativeGearOrientation.vector(mount,new BlockPos(foot.x,foot.y,foot.z))));return List.copyOf(result);}
    boolean interiorSection(BlockPos pos) {
        if (assembly == null) return false;
        for (var column : columns) {
            var start = worldPosition.offset(column);
            for (int step = 1; step < assembly.columnHeight() - 1; step++) {
                if (start.relative(mount, step).equals(pos)) return true;
            }
        }
        return false;
    }

    void noteDoorSection(BlockPos pos, boolean seated) {
        if (!authority() || !controller() || !interiorSection(pos)) return;
        var passages = new HashSet<>(doorPassages);
        if (seated ? passages.add(pos) : passages.remove(pos)) updateDoorPassages(passages);
    }

    private void updateDoorPassages(Set<BlockPos> next) {
        doorPassages = Set.copyOf(next);
        members = restoredMembers(worldPosition, mount, assembly, columns).stream().filter(pos -> !doorPassages.contains(pos)).toList();
        sync();
    }

    private void reconcileSeatedDoors() {
        if (!controller()) return;
        var passages = new HashSet<>(doorPassages);
        for (var column : columns) for (int step = 1; step < assembly.columnHeight() - 1; step++) {
            var pos = worldPosition.offset(column).relative(mount, step);
            if (!NativeGearFormation.loaded(level, pos)) continue;
            if (level.getBlockEntity(pos) instanceof com.vandorlabs.neoforge.door.NativeLargeDoorEntity door
                    && door.holdsArmSection(this)) passages.add(pos);
            else {
                var section = NativeGearFormation.at(level, pos);
                if (section != null && worldPosition.equals(section.owner())) passages.remove(pos);
            }
        }
        if (!passages.equals(doorPassages)) updateDoorPassages(passages);
    }

    private Set<BlockPos> readDoorPassages(CompoundTag tag, GearTopology.Assembly geometry,
                                         Direction direction, List<BlockPos> offsets) {
        if (!tag.contains("GearDoorPassages")) return Set.of();
        if (!tag.contains("GearDoorPassages", Tag.TAG_LONG_ARRAY) || geometry == null)
            throw new IllegalArgumentException("Malformed arm door passages");
        var cells = tag.getLongArray("GearDoorPassages");
        var interior = new HashSet<BlockPos>();
        for (var column : offsets) for (int step = 1; step < geometry.columnHeight() - 1; step++) {
            interior.add(column.relative(direction, step));
        }
        if (cells.length == 0 || cells.length > interior.size()) throw new IllegalArgumentException("Arm door passage bounds");
        var positions = new HashSet<BlockPos>();
        for (long packed : cells) {
            var offset = BlockPos.of(packed);
            if (!interior.contains(offset) || !positions.add(worldPosition.offset(offset)))
                throw new IllegalArgumentException("Arm door passage outside its column");
        }
        return Set.copyOf(positions);
    }

    public boolean formationReady(){return initialized;}
    public boolean completeMembers(){return cachedMembersIntact();}
    private boolean cachedMembersIntact(){if(!controller())return false;for (var pos : doorPassages) if (!NativeGearFormation.doorCell(level, pos)) return false;for(var pos:members){if(!NativeGearFormation.loaded(level,pos))return false;if(storedSections!=null&&storedSections.at(pos)!=null)continue;var member=NativeGearFormation.at(level,pos);if(member==null||member.inert||!worldPosition.equals(member.owner)||member.mount!=mount||assembly.kind()==GearTopology.FootKind.NONE&&member.definition()!=definition())return false;}return true;}
    /** Stationary one-item mesh extension; called before the placement consumes its item. */
    void appendFoot(net.minecraft.server.level.ServerPlayer actor,BlockPos added){
        if(!authority()||inert||!controller()||assembly==null||assembly.kind()==GearTopology.FootKind.NONE||progress!=0||target||definition().kind!=NativeGearDefinition.Kind.ROTATING||payload!=null||storedSections!=null||(NativeGearJournal.busy(this)||NativeGearHolds.blocked(level,worldPosition)))throw new IllegalArgumentException("Stop the Rotating Arm before extending its landing gear");
        var scan=NativeGearFormation.scan(this);
        if(!scan.valid()||!scan.root().equals(worldPosition)||scan.assembly().kind()!=assembly.kind()||scan.assembly().columnHeight()!=assembly.columnHeight()||!scan.columns().equals(columns)||scan.members().size()!=members.size()+1||!scan.members().containsAll(members)||!scan.members().contains(added)||scan.assembly().feet().size()!=assembly.feet().size()+1||!scan.assembly().feet().containsAll(assembly.feet()))throw new IllegalArgumentException("The landing gear cannot join the stopped assembly");
        var prior=assembly;java.util.List<AABB> preview;
        try{assembly=scan.assembly();preview=NativeGearGeometry.mechanismBoxes(this,progress);}finally{assembly=prior;}
        boolean clear=NativeGearTargets.excluding(this,Set.of(added),()->{
            for(var box:preview){var inside=box.deflate(.0001);if(inside.getXsize()<=0||inside.getYsize()<=0||inside.getZsize()<=0)continue;
                for(var at:BlockPos.betweenClosed(BlockPos.containing(inside.minX,inside.minY,inside.minZ),BlockPos.containing(inside.maxX,inside.maxY,inside.maxZ)))if(!NativeGearFormation.loaded(level,at)||!level.mayInteract(actor,at)||!actor.mayUseItemAt(at,Direction.UP,actor.getMainHandItem()))return false;
                for(var collision:level.getBlockCollisions(null,inside))if(net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(net.minecraft.world.phys.shapes.Shapes.create(inside),collision,net.minecraft.world.phys.shapes.BooleanOp.AND))return false;
                if(!level.getEntities(actor,inside,net.minecraft.world.entity.Entity::isAlive).isEmpty())return false;
            }return true;
        });
        if(!clear)throw new IllegalArgumentException("Clear the visible landing gear position first");
        install(scan);
    }
    private void rebuild(){if(!authority())return;reconcileSeatedDoors();var existing=controllerEntity();if(existing!=null&&existing!=this&&existing.hasStoredSections()){existing.requestRebuild();initialized=true;rebuild=false;return;}if(storedSections!=null){members=restoredMembers(worldPosition,mount,assembly,columns).stream().filter(pos -> !doorPassages.contains(pos)).toList();initialized=true;rebuild=!cachedMembersIntact();if(rebuild)error="Load every arm section before extending";return;}var scan=NativeGearFormation.scan(this);if(!scan.valid()){error=scan.error();initialized=true;rebuild=scan.pending();if(controller()&&progress!=1){blocked=true;sync();}return;}var root=NativeGearFormation.at(level,scan.root());if(root==null)return;if(root!=this){root.rebuild=true;NativeRedstoneChannels.queueRegistration(root);initialized=true;rebuild=false;return;}if(assembly!=null&&progress!=1&&(assembly.columnHeight()!=scan.assembly().columnHeight()||assembly.kind()!=scan.assembly().kind()||!members.equals(scan.members())||!columns.equals(scan.columns()))){error="Return the arm to rest before changing its assembly";rebuild=false;initialized=true;return;}try{install(scan);}catch(IllegalArgumentException refused){error=Objects.toString(refused.getMessage(),"Arm formation refused");rebuild=false;initialized=true;}}
    /** Pure journal after-image: no live ownership, channels or neighbouring tiles are changed here. */
    CompoundTag landingAfter(GearTopology.FootKind kind,List<GearTopology.Cell> feet,int facing,Set<GearTopology.Cell> roots,HolderLookup.Provider registries){if(!controller()||inert||progress!=0||assembly.kind()!=GearTopology.FootKind.NONE||payload!=null||storedSections!=null||definition().kind!=NativeGearDefinition.Kind.ROTATING)throw new IllegalArgumentException("Active arm is not ready to adopt feet");var topology=GearTopology.validate(assembly.columnHeight(),kind,feet);if(!topology.isValid())throw new IllegalArgumentException(topology.error());var tag=saveWithFullMetadata(registries);var choices=footFacingExplicit?settings:settings.withFootFacing(facing);choices.writeSaved(tag);if(!footFacingExplicit)tag.remove("ArmFootFacing");tag.putInt("GearFootFacing",choices.footFacing());tag.putString("GearKind",kind.name());tag.putBoolean("GearOperational",true);tag.putBoolean("GearSignalKnown",false);tag.putBoolean("GearBlocked",false);tag.putString("GearError","");tag.putInt("GearRevision",Math.addExact(revision,1));var list=new ListTag();for(var foot:topology.assembly().feet())list.add(new IntArrayTag(new int[]{foot.x,foot.y,foot.z}));tag.put("GearFeet",list);tag.remove("GearWheelRoots");if(!roots.isEmpty()){var rootList=new ListTag();roots.stream().sorted(java.util.Comparator.comparingInt((GearTopology.Cell cell)->cell.x).thenComparingInt(cell->cell.y).thenComparingInt(cell->cell.z)).forEach(cell->rootList.add(new IntArrayTag(new int[]{cell.x,cell.y,cell.z})));tag.put("GearWheelRoots",rootList);}NativeGearSnapshot.stage(registries,new NativeGearSnapshot.Cell(worldPosition,getBlockState(),tag),true);return tag;}
    void journalLanding(CompoundTag after,net.minecraft.server.level.ServerPlayer actor){if(!authority()||!after.hasUUID("NativeGearIdentity")||!identity.equals(after.getUUID("NativeGearIdentity")))throw new IllegalStateException("Landing journal root identity changed");var installed=after.copy();installed.putInt("GearRevision",Math.addExact(Math.max(revision,installed.getInt("GearRevision")),1));loadWithComponents(installed,level.registryAccess());if(inert||!controller()||assembly.kind()==GearTopology.FootKind.NONE||progress!=0)throw new IllegalStateException("Landing journal after-image refused");authorize(actor);setChanged();level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);}
    public boolean canConfigureFootFacing(){return assembly!=null&&assembly.kind().configurableFacing();}
    public boolean canPushBlocks(){return mount.getAxis().isHorizontal()&&definition().kind==NativeGearDefinition.Kind.EXTENDER&&assembly!=null&&assembly.kind()==GearTopology.FootKind.NONE;}
    public boolean configureStandaloneTrack(NativeGearSettings next){
        if(!authority()||!(this instanceof com.vandorlabs.neoforge.gear.track.NativeTrackEntity)||owner!=null||assembly!=null||next.pushBlocks()||next.carryLoad()||com.vandorlabs.neoforge.ramp.NativeRampHeldOwners.blocked(level,worldPosition))return false;
        settings=Objects.requireNonNull(next);signalKnown=false;inputDirty=true;requestRebuild();sync();return true;
    }
    public boolean configure(NativeGearSettings next,boolean requestedTarget){if(!authority()||!controller()||next.pushBlocks()&&!settings.pushBlocks()&&!canPushBlocks())return false;var prior=settings;next=Objects.requireNonNull(next).retainLegacyAngles(prior,landing());
        if(landing()&&definition().kind==NativeGearDefinition.Kind.ROTATING&&next.landingAnglesVersion()==1&&!landingEndpoints(next).valid())return refuseAngleSettings(LandingAnglePolicy.ERROR);
        boolean startChanged=definition().kind==NativeGearDefinition.Kind.ROTATING&&next.angles().start(landing())!=prior.angles().start(landing());
        ArmAngleAdjustment adjustment=angleAdjustment;
        if(startChanged){try{adjustment=ArmAngleAdjustment.idle(prior.angles().start(landing()),prior.angles().end(landing())).begin(next.angles().start(landing()),next.angles().end(landing()),progress,target);}catch(IllegalArgumentException refused){return refuseAngleSettings(refused.getMessage());}}
        if((next.hingeMode()!=prior.hingeMode()||next.kinkDirection()!=prior.kinkDirection())&&(progress!=1||physicalStartAngle()!=0))return false;if(next.pushBlocks()!=prior.pushBlocks()&&(progress!=0&&progress!=1||payload!=null&&!payload.materialized()||NativeGearJournal.busy(this)))return false;boolean shape=next.landingAnglesVersion()!=prior.landingAnglesVersion()||next.direction()!=prior.direction()||next.rotatePayload()!=prior.rotatePayload()||next.hingeMode()!=prior.hingeMode()||next.kinkDirection()!=prior.kinkDirection()||next.join()!=prior.join()||next.joinRange()!=prior.joinRange()||next.carryLoad()!=prior.carryLoad()||next.loadHeight()!=prior.loadHeight()||next.startAngle()!=prior.startAngle()||next.activeAngle()!=prior.activeAngle()||next.activeExtension()!=prior.activeExtension()||next.footFacing()!=prior.footFacing();if(angleAdjustment!=null&&shape)return refuseAngleSettings("Wait for the starting angle adjustment to finish");if(shape&&(progress!=1||storedSections!=null||payload!=null&&!payload.materialized()||NativeGearJournal.busy(this)))return false;if(assembly.kind()!=GearTopology.FootKind.NONE&&next.carryLoad()&&mode()!=GearMotion.Mode.EXTEND)return false;
        boolean resourceChanged=next.resourceTransfer()!=prior.resourceTransfer()||next.resourceOut()!=prior.resourceOut();
if(shape)clearInteractionHistory();if(next.footFacing()!=prior.footFacing())footFacingExplicit=true;settings=next;angleAdjustment=adjustment;signalKnown=false;inputDirty=true;blocked=false;error="";if(next.trigger()==0)target=definition().kind==NativeGearDefinition.Kind.MOUNT||requestedTarget;if(angleAdjustment!=null)target=false;requestRebuild();NativeRedstoneChannels.channelsChanged(this);sync();if(resourceChanged)invalidateResourceInputs();return true;}
    private void invalidateResourceInputs(){
        for(BlockPos column:columns)level.invalidateCapabilities(worldPosition.offset(column));
    }
    public boolean parkingHeld() { return parkingHeld; }

    public void releaseCarriedParkingHold() {
        if (level != null) throw new IllegalStateException("Expected detached Vehicle arm");
        parkingHeld = false;
    }

    public boolean command(boolean deployed){if(!authority()||!controller()||definition().kind==NativeGearDefinition.Kind.MOUNT)return false;if(target!=deployed||blocked||parkingHeld){parkingHeld=false;target=deployed;blocked=false;error="";sync();}return true;}
    private void input(){if(!authority()||!controller()||settings.trigger()==0||angleAdjustment!=null)return;boolean power;
        if(settings.channels().isEmpty()){power=false;for(BlockPos column:columns)power|=NativeLoadedRedstonePower.level(level,worldPosition.offset(column))>0;}
        else {power=!settings.legacyAnyChannels();for(int i=0;i<settings.channels().size();i++){boolean on=NativeRedstoneChannels.level((ServerLevel)level,worldPosition,settings.channels().get(i))>0;power=settings.legacyAnyChannels()?power||on:power&&on;}}
        if (parkingHeld && !signalKnown) {
            signalKnown = true;
            lastSignal = power;
            setChanged();
            return;
        }
        if(!signalKnown||lastSignal!=power){signalKnown=true;lastSignal=power;boolean on=settings.trigger()==1?power:!power;command(assembly.kind()==GearTopology.FootKind.NONE?!on:on);setChanged();}}
    private void upgradeHingeAtRest(){
        if(settings.hingeMode()!=com.vandorlabs.gear.core.ArmHinge.Mode.LEGACY_CENTER||definition().kind!=NativeGearDefinition.Kind.ROTATING||progress!=1||!target||settings.startAngle()!=0||storedSections!=null||payload!=null&&!payload.materialized()||NativeGearJournal.busy(this)||!completeMembers())return;
        settings=settings.withHingeMode(com.vandorlabs.gear.core.ArmHinge.Mode.DOUBLE);clearInteractionHistory();
        for(var at:members){var member=NativeGearFormation.at(level,at);if(member!=null&&member!=this){member.settings=settings;member.clearInteractionHistory();member.sync();}}sync();
    }
    public static void tick(net.minecraft.world.level.Level world,BlockPos pos,BlockState state,NativeGearEntity tile){if(!(world instanceof ServerLevel)||!tile.authority()||!tile.initialized||com.vandorlabs.neoforge.transfer.NativeTransferHolds.blocked(world,pos))return;if(tile.rebuild){tile.rebuild();return;}if(!tile.controller())return;tile.finishStartAdjustment();tile.upgradeHingeAtRest();if(tile.inputDirty||tile.settings.trigger()!=0){tile.inputDirty=false;tile.input();}if(tile.parkingHeld)return;tile.latchRetraction();if(!NativeGearPayloadService.beforeTick(tile))return;if(tile.blocked||tile.definition().kind==NativeGearDefinition.Kind.MOUNT||tile.progress==(tile.target?1:0))return;
        double next=GearMotion.advance(tile.progress,tile.target,1,DURATION);var before=tile.collisionBoxes();var after=NativeGearGeometry.boxes(tile,next);try{if(!NativeGearPushing.prepare(tile,next,before,after))return;}catch(RuntimeException refused){tile.pushFailure(Objects.toString(refused.getMessage(),"Native block contact refused"));return;}var riders=NativeGearTargets.clear(tile,tile.progress,next,before,after)?NativeGearRiderPlan.prepare(tile,before,after):null;if(riders==null||!riders.commit()){tile.blocked=true;tile.error="Motion blocked; clear the arm stroke";if(tile.progress!=tile.lastEndpoint&&NativeGearTargets.clearPath(tile,tile.progress,tile.lastEndpoint)){var returned=NativeGearRiderPlan.prepare(tile,before,NativeGearGeometry.boxes(tile,tile.lastEndpoint));if(returned!=null&&returned.commit()){tile.progress=tile.lastEndpoint;tile.target=tile.lastEndpoint==1;}}tile.sync();return;}
        tile.progress=next;if(next==0||next==1)tile.lastEndpoint=next;tile.finishStartAdjustment();tile.sync();}
    private static long packed(BlockPos pos){return ((long)pos.getX()&67108863L)<<38|((long)pos.getY()&4095L)<<26|((long)pos.getZ()&67108863L);}
    private static BlockPos unpack(long value){return new BlockPos((int)(value>>38),(int)(value<<26>>52),(int)(value<<38>>38));}
    public static BlockPos savedOwnerOffset(CompoundTag tag) { return unpack(tag.getLong("GearOwnerOffset")); }

    public static void rotateSavedOwnerOffset(CompoundTag tag, net.minecraft.world.level.block.Rotation rotation) {
        if (tag.contains("GearOwnerOffset", Tag.TAG_LONG)) {
            tag.putLong("GearOwnerOffset", packed(savedOwnerOffset(tag).rotate(rotation)));
        }
    }

    private static Direction readMount(CompoundTag tag){if(!tag.contains("ArmMountDirection",Tag.TAG_STRING))return Direction.DOWN;try{return Direction.valueOf(tag.getString("ArmMountDirection").toUpperCase(Locale.ROOT));}catch(IllegalArgumentException invalid){throw new IllegalArgumentException("Unknown arm mounting face",invalid);}}
    private static void validateOwn(CompoundTag tag){if(tag.sizeInBytes()>2*1024*1024)throw new IllegalArgumentException("Arm NBT exceeds bounded host budget");for(String key:List.of("GearColumns","GearFeet","GearWheelRoots")){if(tag.contains(key)&&!tag.contains(key,Tag.TAG_LIST))throw new IllegalArgumentException("Malformed arm list "+key);if(tag.contains(key)){var list=(ListTag)tag.get(key);if(list.size()>64||!list.isEmpty()&&list.getElementType()!=Tag.TAG_INT_ARRAY)throw new IllegalArgumentException("Arm list bound/type "+key);Set<BlockPos> unique=new HashSet<>();for(var raw:list){var cell=((IntArrayTag)raw).getAsIntArray();if(cell.length!=3||Math.abs((long)cell[0])>64||Math.abs((long)cell[1])>64||Math.abs((long)cell[2])>64||!unique.add(new BlockPos(cell[0],cell[1],cell[2])))throw new IllegalArgumentException("Arm list cell bound/duplicate "+key);}}}for(String key:List.of("GearController","GearOperational","GearTargetDeployed","GearBlocked","GearSignalKnown","GearLastSignal","NativeGearInert","ArmRetractingStroke"))if(tag.contains(key)&&!tag.contains(key,Tag.TAG_BYTE))throw new IllegalArgumentException("Malformed arm boolean "+key);for(String key:List.of("GearHeight","GearRevision","NativeGearSchema"))if(tag.contains(key)&&!tag.contains(key,Tag.TAG_INT))throw new IllegalArgumentException("Malformed arm integer "+key);for(String key:List.of("ArmMountDirection","ArmFootComponentFrame","GearKind","GearMode","GearError"))if(tag.contains(key)&&(!tag.contains(key,Tag.TAG_STRING)||tag.getString(key).length()>256))throw new IllegalArgumentException("Malformed arm text "+key);for(String key:List.of("GearProgress","NativeGearLastEndpoint"))if(tag.contains(key)&&!tag.contains(key,Tag.TAG_DOUBLE))throw new IllegalArgumentException("Malformed arm phase "+key);if(tag.contains("GearOwnerOffset")&&!tag.contains("GearOwnerOffset",Tag.TAG_LONG))throw new IllegalArgumentException("Malformed arm owner offset");if(tag.contains("NativeGearStoredSections")&&!tag.contains("NativeGearStoredSections",Tag.TAG_COMPOUND))throw new IllegalArgumentException("Malformed stored arm sections type");if(tag.contains("NativeGearPayload")&&!tag.contains("NativeGearPayload",Tag.TAG_COMPOUND))throw new IllegalArgumentException("Malformed arm payload type");if(tag.contains("NativeGearIdentity")&&!tag.hasUUID("NativeGearIdentity"))throw new IllegalArgumentException("Malformed arm identity");}
    private static GearTopology.Assembly readAssembly(CompoundTag tag){if(!tag.getBoolean("GearController"))return null;int height=tag.getInt("GearHeight");var kind=GearTopology.FootKind.valueOf(tag.getString("GearKind"));List<GearTopology.Cell> feet=new ArrayList<>();for(var raw:tag.getList("GearFeet",Tag.TAG_INT_ARRAY)){int[] cell=((IntArrayTag)raw).getAsIntArray();if(cell.length!=3)throw new IllegalArgumentException("Invalid arm foot offset");feet.add(new GearTopology.Cell(cell[0],cell[1],cell[2]));}var result=GearTopology.validate(height,kind,feet);if(!result.isValid())throw new IllegalArgumentException(result.error());return result.assembly();}
    private boolean acceptsFull(CompoundTag input){return level==null||!level.isClientSide||!clientIdentityKnown||input.hasUUID("NativeGearIdentity")&&identity.equals(input.getUUID("NativeGearIdentity"))&&input.getInt("GearRevision")>=revision;}
    @Override protected void loadAdditional(CompoundTag input,HolderLookup.Provider registries){if(!acceptsFull(input))return;CompoundTag original=input.copy();unavailableEndpoint=null;clearInteractionHistory();try{
        validateOwn(input);validateFamily(input);
        var nextTracks=input.contains("NativeTrackFootView")?com.vandorlabs.neoforge.gear.track.NativeTrackDescriptor.read(input.getCompound("NativeTrackFootView")):null;
        identity=input.hasUUID("NativeGearIdentity")?input.getUUID("NativeGearIdentity"):UUID.randomUUID();
        if(input.contains("NativeGearSchema")&&(!input.contains("NativeGearSchema",Tag.TAG_INT)||input.getInt("NativeGearSchema")!=1))throw new IllegalArgumentException("Future arm schema");
        for(String key:List.of("ArmPayload","ArmStoredSections","GearParkingOriginal","GearTaxi","GearTaxiState","TaxiArm"))if(input.contains(key))throw new IllegalArgumentException("Retained arm ownership requires recovery");
        var nextSections=input.contains("NativeGearStoredSections")?NativeGearStoredSections.read(registries,worldPosition,identity,readMount(input),definition(),input.getCompound("NativeGearStoredSections")):null;
        var nextPayload=input.contains("NativeGearPayload")?NativeGearPayload.read(registries,worldPosition,input.getCompound("NativeGearPayload")):null;
        var nextView=input.getBoolean("NativeGearReuseView")?payloadView:input.contains("NativeGearPublicView")?NativeGearPayloadView.read(input.getCompound("NativeGearPublicView"),registries):null;
        if(input.getBoolean("NativeGearReuseView")&&(nextView==null||!input.hasUUID("NativeGearViewHeader")||!viewHeader.equals(input.getUUID("NativeGearViewHeader"))||!input.getBoolean("NativeGearPayloadPresent")))throw new IllegalArgumentException("Missing cached arm appearance header");
        if(nextView!=null&&nextView.materialized())throw new IllegalArgumentException("Materialized arm must clear its public payload");
        var nextSettings=NativeGearSettings.readSaved(input);ArmAngleAdjustment nextAdjustment=null;
        if(input.contains("ArmAdjustingStart")&&!input.contains("ArmAdjustingStart",Tag.TAG_BYTE)||input.contains("ArmSavedEndAngle")&&!input.contains("ArmSavedEndAngle",Tag.TAG_DOUBLE))throw new IllegalArgumentException("Malformed angle adjustment");
        if(input.getBoolean("ArmAdjustingStart")){if(definition().kind!=NativeGearDefinition.Kind.ROTATING||!input.contains("ArmSavedEndAngle",Tag.TAG_DOUBLE))throw new IllegalArgumentException("Incomplete retained angle adjustment");nextAdjustment=ArmAngleAdjustment.retained(nextSettings.startAngle(),nextSettings.activeAngle(),true,input.getDouble("ArmSavedEndAngle"));nextSettings=nextSettings.withAngles(new ArmLandingAngles(nextSettings.landingAnglesVersion(),nextAdjustment.configuredStart(),nextAdjustment.configuredEnd()));}
        var nextMount=readMount(input);double nextProgress=input.contains("GearProgress",Tag.TAG_DOUBLE)?input.getDouble("GearProgress"):1;if(!Double.isFinite(nextProgress)||nextProgress<0||nextProgress>1)throw new IllegalArgumentException("Invalid arm progress");var nextAssembly=readAssembly(input);if(nextAssembly!=null&&nextAssembly.kind()==GearTopology.FootKind.TRACK&&nextTracks==null)throw new IllegalArgumentException("Track ownership requires its complete immutable descriptor");if(nextTracks!=null&&(nextAssembly==null||nextAssembly.kind()!=GearTopology.FootKind.TRACK||!new java.util.HashSet<>(nextTracks.feet().stream().map(com.vandorlabs.neoforge.gear.track.NativeTrackDescriptor.Foot::cell).toList()).equals(new java.util.HashSet<>(nextAssembly.feet()))))throw new IllegalArgumentException("Track descriptor assembly mismatch");List<BlockPos> nextColumns=new ArrayList<>();for(var raw:input.getList("GearColumns",Tag.TAG_INT_ARRAY)){int[] cell=((IntArrayTag)raw).getAsIntArray();if(cell.length!=3||Math.abs(cell[0])>64||Math.abs(cell[1])>64||Math.abs(cell[2])>64)throw new IllegalArgumentException("Invalid arm column");nextColumns.add(new BlockPos(cell[0],cell[1],cell[2]));}if(nextColumns.isEmpty())nextColumns.add(BlockPos.ZERO);
        var nextPassages = readDoorPassages(input, nextAssembly, nextMount, nextColumns);
        if (nextSections != null && nextPassages.stream().anyMatch(pos -> nextSections.at(pos) != null))
            throw new IllegalArgumentException("Door passage overlaps an owned arm section");
        if (input.contains(PARKING_HOLD) && (!input.contains(PARKING_HOLD, Tag.TAG_BYTE)
                || input.getByte(PARKING_HOLD) != 1 || nextAssembly == null
                || nextAssembly.kind() != GearTopology.FootKind.NONE || nextAdjustment != null
                || nextPayload == null || nextPayload.materialized() && nextPayload.capturePhase() != nextProgress)) {
            throw new IllegalArgumentException("Invalid parked Arm motion hold");
        }
        parkingHeld = input.getBoolean(PARKING_HOLD);
        NativePlatformComponents.requireSupported(original,registries);try(var platform=NativePlatformComponents.guardLoad(this)){super.loadAdditional(original.copy(),registries);platform.requireSuccessful();}NativePlatformComponents.forgetLoadedFields(original);retained=original;operator=input.hasUUID("ArmOperator")?input.getUUID("ArmOperator"):input.contains("ArmOperatorMost",Tag.TAG_LONG)&&input.contains("ArmOperatorLeast",Tag.TAG_LONG)?new UUID(input.getLong("ArmOperatorMost"),input.getLong("ArmOperatorLeast")):null;authorizedActor=new java.lang.ref.WeakReference<>(null);payload=nextPayload;trackDescriptor=nextTracks;storedSections=nextSections;retractionStroke=input.getBoolean("ArmRetractingStroke");settings=nextSettings;angleAdjustment=nextAdjustment;footFacingExplicit=input.contains("ArmFootFacing",Tag.TAG_INT);mount=nextMount;componentFrame=input.contains("ArmFootComponentFrame",Tag.TAG_STRING)?Direction.valueOf(input.getString("ArmFootComponentFrame")):definition().foot()&&definition()!=NativeGearDefinition.LARGE_WHEEL?mount:Direction.DOWN;progress=nextProgress;lastEndpoint=input.contains("NativeGearLastEndpoint",Tag.TAG_DOUBLE)?input.getDouble("NativeGearLastEndpoint"):nextProgress==0?0:1;if(lastEndpoint!=0&&lastEndpoint!=1)throw new IllegalArgumentException("Invalid arm recovery endpoint");target=!input.contains("GearTargetDeployed",Tag.TAG_BYTE)||input.getBoolean("GearTargetDeployed");blocked=input.getBoolean("GearBlocked");error=input.getString("GearError");if(error.length()>256)error=error.substring(0,256);signalKnown=input.getBoolean("GearSignalKnown");lastSignal=input.getBoolean("GearLastSignal");revision=input.getInt("GearRevision");owner=input.contains("GearOwnerOffset",Tag.TAG_LONG)?worldPosition.offset(unpack(input.getLong("GearOwnerOffset"))):nextAssembly!=null?worldPosition:null;assembly=nextAssembly;var nextWheelRoots=new HashSet<GearTopology.Cell>();for(var raw:input.getList("GearWheelRoots",Tag.TAG_INT_ARRAY)){var cell=((IntArrayTag)raw).getAsIntArray();var foot=new GearTopology.Cell(cell[0],cell[1],cell[2]);if(nextAssembly==null||nextAssembly.kind()!=GearTopology.FootKind.WHEEL||definition().size!=2||!nextAssembly.feet().contains(foot))throw new IllegalArgumentException("Wheel root outside its source footprint");nextWheelRoots.add(foot);}wheelRoots=Set.copyOf(nextWheelRoots);columns=List.copyOf(nextColumns);doorPassages=nextPassages;members=nextAssembly!=null?restoredMembers(worldPosition,mount,nextAssembly,columns).stream().filter(pos -> !doorPassages.contains(pos)).toList():List.of();if(payload!=null)payload=payload.migrateLegacy(this);inert=input.getBoolean("NativeGearInert");loadedIdentity=input.hasUUID("NativeGearIdentity");if(level!=null&&level.isClientSide){clientIdentityKnown=loadedIdentity;payloadView=nextView;viewHeader=input.hasUUID("NativeGearViewHeader")?input.getUUID("NativeGearViewHeader"):UUID.randomUUID();}else refreshView(registries);for(String heavy:List.of("NativeGearPayload","NativeGearStoredSections","NativeGearPublicView","NativeGearViewHeader","NativeGearReuseView","NativeGearPayloadPresent"))retained.remove(heavy);
        }catch(RuntimeException failure){NativePlatformComponents.clearForInertSave(this);retained=original;trackDescriptor=null;payload=null;payloadView=null;storedSections=null;wheelRoots=Set.of();retractionStroke=false;settings=NativeGearSettings.defaults();angleAdjustment=null;assembly=null;trackDescriptor=null;owner=null;members=List.of();columns=List.of(BlockPos.ZERO);doorPassages=Set.of();progress=lastEndpoint=1;target=true;blocked=true;inert=true;error="Original arm snapshot retained";}
        if (inert) parkingHeld = false;
        initialized=false;rebuild=true;inputDirty=true;changedGeometry();publish();if(level instanceof ServerLevel){if(inert)NativeRedstoneChannels.unregister(this);else NativeRedstoneChannels.queueRegistration(this);}}
    private CompoundTag stateTag(boolean full){var tag=full?retained.copy():new CompoundTag();if(trackDescriptor!=null)tag.put("NativeTrackFootView",trackDescriptor.write());else tag.remove("NativeTrackFootView");settings.writeSaved(tag);if(angleAdjustment!=null){tag.putDouble("ArmStartAngle",angleAdjustment.physicalStart);tag.putDouble("ArmActiveAngle",angleAdjustment.physicalEnd);tag.putBoolean("ArmAdjustingStart",true);tag.putDouble("ArmSavedEndAngle",angleAdjustment.savedEnd);}else{tag.remove("ArmAdjustingStart");tag.remove("ArmSavedEndAngle");}if(!footFacingExplicit)tag.remove("ArmFootFacing");if(definition().foot()&&(definition()!=NativeGearDefinition.LARGE_WHEEL||componentFrame!=Direction.DOWN))tag.putString("ArmFootComponentFrame",componentFrame.name());else tag.remove("ArmFootComponentFrame");tag.putInt("NativeGearSchema",1);tag.putUUID("NativeGearIdentity",identity);if(full&&operator!=null)tag.putUUID("ArmOperator",operator);else tag.remove("ArmOperator");if(full&&storedSections!=null)tag.put("NativeGearStoredSections",storedSections.write(identity));else tag.remove("NativeGearStoredSections");if(retractionStroke)tag.putBoolean("ArmRetractingStroke",true);else tag.remove("ArmRetractingStroke");if(full&&payload!=null)tag.put("NativeGearPayload",payload.write());else tag.remove("NativeGearPayload");tag.putString("ArmMountDirection",mount.name());tag.putDouble("GearProgress",progress);tag.putDouble("NativeGearLastEndpoint",lastEndpoint);tag.putBoolean("GearTargetDeployed",target);tag.putBoolean("GearBlocked",blocked);tag.putString("GearError",error);tag.putBoolean("GearSignalKnown",signalKnown);tag.putBoolean("GearLastSignal",lastSignal);tag.putInt("GearRevision",revision);tag.putString("GearMode",mode().name());tag.putBoolean("GearConfigured",true);tag.putInt("GearFootFacing",settings.footFacing());tag.putBoolean("GearController",controller());tag.putBoolean("GearOperational",assembly!=null&&!inert);if(owner!=null)tag.putLong("GearOwnerOffset",packed(owner.subtract(worldPosition)));else tag.remove("GearOwnerOffset");var list=new ListTag();for(BlockPos column:columns)list.add(new IntArrayTag(new int[]{column.getX(),column.getY(),column.getZ()}));tag.put("GearColumns",list);
        if (full && parkingHeld) tag.putBoolean(PARKING_HOLD, true);
        else tag.remove(PARKING_HOLD);
        if (doorPassages.isEmpty()) tag.remove("GearDoorPassages");
        else tag.putLongArray("GearDoorPassages", doorPassages.stream().sorted().map(pos -> pos.subtract(worldPosition)).mapToLong(BlockPos::asLong).toArray());
        tag.remove("GearWheelRoots");if(!wheelRoots.isEmpty()){var rootList=new ListTag();wheelRoots.stream().sorted(java.util.Comparator.comparingInt((GearTopology.Cell cell)->cell.x).thenComparingInt(cell->cell.y).thenComparingInt(cell->cell.z)).forEach(cell->rootList.add(new IntArrayTag(new int[]{cell.x,cell.y,cell.z})));tag.put("GearWheelRoots",rootList);}if(assembly!=null){tag.putInt("GearHeight",assembly.columnHeight());tag.putString("GearKind",assembly.kind().name());var feet=new ListTag();for(var foot:assembly.feet())feet.add(new IntArrayTag(new int[]{foot.x,foot.y,foot.z}));tag.put("GearFeet",feet);}return tag;}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){if(inert){NativePlatformComponents.clearForInertSave(this);tag.merge(retained.copy());return;}tag.merge(stateTag(true));super.saveAdditional(tag,registries);}
    /** Chunk/watch updates always carry the complete immutable appearance header. */
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){var tag=stateTag(false);tag.putBoolean("NativeGearInert",inert);tag.putUUID("NativeGearViewHeader",viewHeader);tag.putBoolean("NativeGearPayloadPresent",payloadView!=null);if(payloadView!=null)tag.put("NativeGearPublicView",payload!=null?payload.viewTag(worldPosition,registries):payloadView.write());return tag;}
    private static final List<String> MOTION_KEYS=List.of("GearProgress","NativeGearLastEndpoint","GearTargetDeployed","GearBlocked","GearError","GearSignalKnown","GearLastSignal","GearRevision");
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){var packet=ClientboundBlockEntityDataPacket.create(this,(tile,registries)->{
        var descriptor=stateTag(false);descriptor.putBoolean("NativeGearInert",inert);for(String key:MOTION_KEYS)descriptor.remove(key);
        boolean force=Boolean.getBoolean("vandorlabs.gearFullMotionPackets"),header=sentPayload!=payload||!Objects.equals(sentHeader,viewHeader);boolean full=force||!descriptor.equals(sentDescriptor)||header;
        sentDescriptor=descriptor;sentPayload=payload;sentHeader=viewHeader;
        if(full){if(header||force)return getUpdateTag(level.registryAccess());var base=stateTag(false);base.putBoolean("NativeGearInert",inert);base.putUUID("NativeGearViewHeader",viewHeader);base.putBoolean("NativeGearPayloadPresent",payloadView!=null);if(payloadView!=null)base.putBoolean("NativeGearReuseView",true);return base;}
        var tag=new CompoundTag();tag.putBoolean("NativeGearMotionOnly",true);tag.putUUID("NativeGearIdentity",identity);tag.putUUID("NativeGearViewHeader",viewHeader);tag.putBoolean("NativeGearPayloadPresent",payloadView!=null);tag.putInt("GearRevision",revision);tag.putDouble("GearProgress",progress);tag.putDouble("NativeGearLastEndpoint",lastEndpoint);tag.putBoolean("GearTargetDeployed",target);tag.putBoolean("GearBlocked",blocked);tag.putString("GearError",error);tag.putBoolean("GearSignalKnown",signalKnown);tag.putBoolean("GearLastSignal",lastSignal);return tag;
    });if(packetProbe!=null)packetProbe.accept(this,packet);return packet;}
    @Override public void onDataPacket(net.minecraft.network.Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider registries){handleUpdateTag(packet.getTag(),registries);}
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider registries){
        if(!tag.getBoolean("NativeGearMotionOnly")){if(tag.getBoolean("NativeGearReuseView")&&(payloadView==null||!tag.hasUUID("NativeGearViewHeader")||!viewHeader.equals(tag.getUUID("NativeGearViewHeader"))))return;if(acceptsFull(tag))loadWithComponents(tag,registries);return;}
        // Partial publications cannot initialize another owner or silently retain an obsolete header.
        if(!tag.hasUUID("NativeGearIdentity")||!identity.equals(tag.getUUID("NativeGearIdentity"))||!tag.hasUUID("NativeGearViewHeader")||!viewHeader.equals(tag.getUUID("NativeGearViewHeader"))||tag.getBoolean("NativeGearPayloadPresent")!=(payloadView!=null)||!tag.contains("GearRevision",Tag.TAG_INT)||tag.getInt("GearRevision")<=revision)return;
        double phase=tag.getDouble("GearProgress"),endpoint=tag.getDouble("NativeGearLastEndpoint");if(!tag.contains("GearProgress",Tag.TAG_DOUBLE)||!Double.isFinite(phase)||phase<0||phase>1||!tag.contains("NativeGearLastEndpoint",Tag.TAG_DOUBLE)||(endpoint!=0&&endpoint!=1)||tag.getString("GearError").length()>256)return;
        progress=phase;lastEndpoint=endpoint;revision=tag.getInt("GearRevision");target=tag.getBoolean("GearTargetDeployed");blocked=tag.getBoolean("GearBlocked");error=tag.getString("GearError");signalKnown=tag.getBoolean("GearSignalKnown");lastSignal=tag.getBoolean("GearLastSignal");changedGeometry();publish();
    }
    @Override public void onLoad(){super.onLoad();if(level!=null&&level.isClientSide)clientIdentityKnown=loadedIdentity;NativeGearTargets.add(this);if(level instanceof ServerLevel&&!inert)NativeRedstoneChannels.queueRegistration(this);}
    @Override public void setRemoved(){NativeGearTargets.remove(this);if(level instanceof ServerLevel)NativeRedstoneChannels.unregister(this);super.setRemoved();}
    @Override public void onChunkUnloaded(){NativeGearTargets.remove(this);if(level instanceof ServerLevel)NativeRedstoneChannels.unregister(this);super.onChunkUnloaded();}
    @Override public BlockEntity channelBlockEntity(){return this;}@Override public ChannelList getRedstoneChannels(){return inert||owner!=null&&!owner.equals(worldPosition)?ChannelList.EMPTY:settings.channels();}
    @Override public void beforeChannelRegistration(){if(!authority()||NativeGearHolds.blocked(level,worldPosition)||com.vandorlabs.neoforge.transfer.NativeTransferHolds.blocked(level,worldPosition))return;if(rebuild)rebuild();initialized=true;inputDirty=true;}
    @Override public void setChannelLevel(int value){if(authority()&&received!=value){received=value;inputDirty=true;}}
}
