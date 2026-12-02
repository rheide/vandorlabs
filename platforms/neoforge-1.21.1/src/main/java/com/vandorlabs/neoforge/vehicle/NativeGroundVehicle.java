package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.drives.MaxwellEngine;
import com.vandorlabs.neoforge.apu.NativeApuBindings;
import com.vandorlabs.neoforge.apu.NativeApuBlock;
import com.vandorlabs.neoforge.apu.NativeApuMenu;
import com.vandorlabs.neoforge.apu.NativeApuState;
import java.util.HashSet;
import com.vandorlabs.neoforge.builders.NativeDriveBindings;
import com.vandorlabs.neoforge.builders.NativeDriveSettings;
import com.vandorlabs.neoforge.builders.NativeDriveDesign;
import com.vandorlabs.neoforge.builders.NativeBuilderCoreBlock;
import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.glass.NativeGlassDisplay;
import com.vandorlabs.neoforge.glass.NativeGlassNavigation;
import com.vandorlabs.neoforge.navigation.NativeNavigationRuntime;
import com.vandorlabs.neoforge.gear.NativeGearBlock;
import com.vandorlabs.neoforge.gear.NativeGearEntity;
import com.vandorlabs.neoforge.gear.NativeGearPayloadTrace;
import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.screen.NativeScreenBlock;
import com.vandorlabs.neoforge.screen.NativeScreenGeometry;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.persistence.ChairSettings;
import com.vandorlabs.persistence.SaveSchema;
import com.vandorlabs.physics.FlightEnvelope;
import com.vandorlabs.physics.FlightKeyboardControls;
import com.vandorlabs.physics.FlightSpeedHold;
import com.vandorlabs.physics.FlightHeadingHold;
import com.vandorlabs.physics.AircraftAttitude;
import com.vandorlabs.physics.FlightTuning;
import com.vandorlabs.physics.RigidTransform;
import com.vandorlabs.screen.SpeedAutopilotPanel;
import com.vandorlabs.screen.ScreenFamily;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.screen.VehicleStatusLayout;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

/** Controller-anchored carried vehicle. Only authenticated pilot commands can drive server motion. */
public final class NativeGroundVehicle extends Entity implements IEntityWithComplexSpawn {
    private static final String SAVE_KEY = "Vehicle";
    private static final int SCHEMA = 1;
    private static final Set<String> VEHICLE_FIELDS = Set.of("Schema", "Blocks", "Pilot", "Facing", "Owner", "Mode",
            "Speed", "HoverTarget", "Pitch", "Bank", "FlightPhase", "LaunchTicks", "PilotAssignment", "SpeedHold", "HeadingHold", "Cruise", "Autonavigation", NativeVehicleSeats.ASSIGNMENTS, NativeVehicleArticulation.POSE, NativeFlightCabin.SAVE);
    private static final Set<String> ENTITY_FIELDS = Set.of("id", "UUID", "Pos", "Motion", "Rotation", "FallDistance",
            "Fire", "Air", "OnGround", "Invulnerable", "PortalCooldown", "CustomName", "CustomNameVisible",
            "Silent", "NoGravity", "Glowing", "TicksFrozen", "HasVisualFire", "Tags", "Passengers",
            "NeoForgeData", "neoforge:attachments");
    public static final int TAXI = 0, HOVER = 1, FLIGHT = 2;
    private static final int NO_FLIGHT = 0, RUNWAY = 1, CRUISE = 2, LANDING = 3, RETURN_HOVER = 4, CRUISE_RETURN_HOVER = 5, GLIDING = 6;
    private static final EntityDataAccessor<Boolean> READY = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<CompoundTag> DOOR_POSES = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<CompoundTag> ARM_POSES = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<BlockPos> PILOT = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Float> CUSHION = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Direction> FACING = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Byte> MODE = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> PITCH = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> BANK = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> CLEARANCE = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<CompoundTag> FLIGHT_READOUT = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Float> STEERING = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> SPEED_HOLD = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SPEED_HOLD_READY = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> AUTONAVIGATION = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.INT);
    static final EntityDataAccessor<BlockPos> CRUISE_ROUTE = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.BLOCK_POS);

    private final NativeVehicleCruise cruise = new NativeVehicleCruise(this);
    private final NativeFlightTerrain flightTerrain = new NativeFlightTerrain(this);
    private NativeTransferSnapshot snapshot;
    private static final EntityDataAccessor<org.joml.Vector3f> SEAT_SHIFT = SynchedEntityData.defineId(
            NativeGroundVehicle.class, EntityDataSerializers.VECTOR3);
    private NativeVehicleSeats seats = NativeVehicleSeats.EMPTY;
    private final NativeFlightCabin cabin = new NativeFlightCabin(this);
    private static final EntityDataAccessor<CompoundTag> CABIN = SynchedEntityData.defineId(
            NativeGroundVehicle.class, EntityDataSerializers.COMPOUND_TAG);
    private AABB previousClientBounds;
    private Player boardingRider;
    private NativeVehicleSeats.Seat boardingSeat;
    private NativeWaypointDeparture parkedWaypoint;
    private boolean waypointSnapshotChanged;
    private NativeTransferSnapshot waypointSnapshotInput, waypointSnapshotOutput;
    private NativeVehicleHull hull;
    private NativeVehicleArticulation articulation;
    private static final EntityDataAccessor<CompoundTag> JOINT_POSES = SynchedEntityData.defineId(
            NativeGroundVehicle.class, EntityDataSerializers.COMPOUND_TAG);
    private NativeVehiclePropulsion propulsion;
    private NativeVehicleResources resources;
    private int armRevision;
    private NativeVehicleMeters meters;
    private NativeVehicleAutonavigation autonavigation;
    private static final EntityDataAccessor<CompoundTag> METER_LEVELS = SynchedEntityData.defineId(NativeGroundVehicle.class,EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<CompoundTag> MAXWELL_SETTINGS = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<CompoundTag> SEAT_ASSIGNMENTS = SynchedEntityData.defineId(
            NativeGroundVehicle.class, EntityDataSerializers.COMPOUND_TAG);
    public int meterSurface(BlockPos pos,int slot){return meters==null?0:meters.surface(pos,slot);}
    public int cockpitThrottleLevel(BlockPos pos,int side){
        return meterSurface(pos,NativeVehicleCockpit.FIRST_THROTTLE+side)&15;
    }
    public boolean cockpitSurfaceVisible(BlockPos pos,int slot){
        return (meterSurface(pos,slot)&NativeVehicleMeters.COCKPIT_VISIBLE)!=0;
    }
    private NativeVehicleVisual visual;
    private Map<BlockPos, NativeGearEntity> visualArms = Map.of();

    private Set<BlockPos> visualPayloadRoots = Set.of();
    Set<BlockPos> armPayloadRoots() { return resources == null ? visualPayloadRoots : resources.armPayloadRoots(); }

    boolean armSweepClear(BlockPos owner, AABB centeredSweep) {
        return hull != null && hull.armSweepClear(this, owner, centeredSweep);
    }

    public NativeGearEntity visualArm(BlockPos root) { return visualArms.get(root); }

    NativeVehicleHull.TargetHit closerArmPayload(BlockPos root, Vec3 start, Vec3 end, NativeVehicleHull.TargetHit previous) {
        var arm = resources == null ? visualArms.get(root) : resources.armAt(root);
        if (arm == null || arm.payloadView() == null) return previous;
        int packed = armPose(root);
        double phase = packed < 0 ? arm.progress() : (packed & 65535) / 65535.0;
        var hit = NativeGearPayloadTrace.trace(arm, start.add(.5, 0, .5), end.add(.5, 0, .5), phase);
        return hit != null && hit.distanceSquared() < previous.distance()
                ? new NativeVehicleHull.TargetHit(root, hit.distanceSquared()) : previous;
    }

    private List<NativeVehicleStatus.Panel> status = List.of();
    private Set<BlockPos> clientApuCells = Set.of();
    private final Map<Integer, Integer> clientApuFlags = new HashMap<>();
    private int clientBatteryCharge = -1;
    private Map<BlockPos,NativeGlassDisplay.Panel> glassPanels=Map.of();
    private Map<BlockPos,com.vandorlabs.redstone.ChannelList> glassNavigationChannels=Map.of();
    private Set<BlockPos> clientEngineCells = Set.of();
    private Map<BlockPos, Integer> clientEngineCapacities = Map.of();
    private CompoundTag visualTag;
    private NativeVehicleMechanisms mechanisms;
    private long mechanismRevision;
    private NativeVehiclePropulsion.Readout clientReadout = NativeVehiclePropulsion.Readout.EMPTY;
    private final Map<Integer, Integer> clientGauges = new HashMap<>();
    public record MaxwellSettings(NativeDriveSettings.Engine engine, boolean redstone) {
        private static final MaxwellSettings DEFAULT = new MaxwellSettings(NativeDriveSettings.Engine.DEFAULT, false);
    }
    private final Map<Integer, MaxwellSettings> clientMaxwellSettings = new HashMap<>();
    private CompoundTag retained = new CompoundTag();
    private BlockPos pilot;
    private Direction heading;
    private UUID owner, emergencyOwner;
    private double speed, hoverTarget, approachClearance = Double.NaN;
    private float elevatorRate, rollRate;
    private int flightPhase, launchTicks;
    private long inputAt = Long.MIN_VALUE, usedAt = Long.MIN_VALUE, awaitingPilotUntil = Long.MIN_VALUE;
    private long emergencyDeadline;
    private int keys;
    private final FlightKeyboardControls flightKeyboard = new FlightKeyboardControls();
    private Vec3 target;
    private float targetYaw, clientPitch, previousClientPitch, clientBank, previousClientBank;
    private int interpolation;

    public NativeGroundVehicle(EntityType<? extends NativeGroundVehicle> type, Level level) {
        super(type, level);
    }

    @Override public void onAddedToLevel() {
        super.onAddedToLevel();
        NativeVehicleObservers.updateCruise(this);
    }

    @Override public void onRemovedFromLevel() {
        if (resources != null) resources.closeOutputs();
        flightTerrain.close();
        cruise.closeArrival();
        NativeVehicleObservers.removeCruise(this);
        super.onRemovedFromLevel();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(READY, false);
        data.define(PILOT, BlockPos.ZERO);
        data.define(CUSHION, (float) ChairSettings.pilotCushion(0));
        data.define(SEAT_SHIFT, new org.joml.Vector3f());
        data.define(SEAT_ASSIGNMENTS, new CompoundTag());
        data.define(CABIN, new CompoundTag());
        data.define(FACING, Direction.NORTH);
        data.define(MODE, (byte) 0);
        data.define(PITCH, 0F);
        data.define(BANK, 0F);
        data.define(SPEED, 0F);
        data.define(HEADING_HOLD, 0);
        data.define(SPEED_HOLD, 0);
        data.define(SPEED_HOLD_READY, false);
        data.define(AUTONAVIGATION, -1);
        data.define(STEERING, 0F);
        data.define(METER_LEVELS,new CompoundTag());
        data.define(ARM_POSES, new CompoundTag());
        data.define(DOOR_POSES, new CompoundTag());
        data.define(JOINT_POSES, new CompoundTag());
        data.define(MAXWELL_SETTINGS, new CompoundTag());
        data.define(FLIGHT_READOUT, new CompoundTag());
        data.define(CLEARANCE, -1F);
        data.define(CRUISE_ROUTE, BlockPos.ZERO);
    }

    public NativeTransferSnapshot snapshot() {
        var registries = level().registryAccess();
        var saved = propulsion == null ? snapshot : propulsion.snapshot(registries);
        if (resources != null) saved = resources.snapshot(saved, registries);
        if (meters != null) saved = meters.snapshot(saved);
        if (mechanisms != null) saved = mechanisms.snapshot(saved);
        if (!waypointSnapshotChanged || saved == null) return saved;
        if (waypointSnapshotInput != saved) {
            var cells = new java.util.ArrayList<com.vandorlabs.neoforge.transfer.NativeRawCell>(saved.cells().size());
            for (var cell : saved.cells()) {
                if (cell.pos.equals(BlockPos.ZERO)) {
                    var tag = cell.tile();
                    if (parkedWaypoint == null) tag.remove(NativeWaypointDeparture.KEY);
                    else tag.put(NativeWaypointDeparture.KEY, parkedWaypoint.write());
                    cells.add(new com.vandorlabs.neoforge.transfer.NativeRawCell(cell.pos, cell.state,
                            tag, NativeVehicleStructure.LIMITS.tileBytes()));
                } else cells.add(cell);
            }
            waypointSnapshotInput = saved;
            waypointSnapshotOutput = new NativeTransferSnapshot(cells, NativeVehicleStructure.LIMITS);
        }
        return waypointSnapshotOutput;
    }

    void parkedWaypoint(NativeWaypointDeparture next) {
        if (java.util.Objects.equals(parkedWaypoint, next)) return;
        parkedWaypoint = next;
        waypointSnapshotChanged = true;
        waypointSnapshotInput = null;
    }

    void resumeWaypoint(NativeWaypointDeparture route, com.vandorlabs.neoforge.waypoint.NativeWaypointSettings settings) {
        if (settings.depart() == com.vandorlabs.neoforge.waypoint.NativeWaypointSettings.HOVER && !propulsion.canHover(this))
            throw new IllegalArgumentException("This craft cannot hover from the waypoint");
        autonavigation.resume(route);
        publishAutonavigation();
    }

    NativeVehicleResources resources() { return resources; }
    public int bodyAt(BlockPos local) { return articulation == null ? 0 : articulation.bodyAt(local); }
    public int bodyCount() { return articulation == null ? 1 : articulation.bodies(); }
    public RigidTransform bodyTransform(int body, float partial) {
        return articulation == null || body < 1 || body >= articulation.bodies()
                ? RigidTransform.IDENTITY : articulation.body(body, partial, level().isClientSide);
    }
    boolean couplersAligned() { return articulation == null || articulation.aligned(); }
    boolean couplersParkable() { return articulation == null || articulation.parkable(); }
    boolean sectionLift() { return articulation == null || articulation.sectionLift(); }
    boolean drivesCell(BlockPos at) { return articulation != null && articulation.drivenCells().contains(at); }
    NativeVehicleArticulation articulation() { return articulation; }
    NativeVehicleHull hull() { return hull; }
    public NativeVehicleVisual visual() { return visual; }
    public NativeVehicleMechanisms mechanisms() { return mechanisms; }
    public NativeVehicleCanopies.Visual canopy(BlockPos local) { return visual == null ? null : visual.canopies().get(local); }
    public List<NativeVehicleStatus.Panel> statusPanels() { return status; }
    public BlockPos pilotSeat() { return pilot != null ? pilot : entityData.get(PILOT); }
    public Direction facing() { return heading != null ? heading : entityData.get(FACING); }
    public UUID owner() { return owner; }
    public void setOwner(UUID owner) { this.owner = owner; }
    public int mode() { return entityData.get(MODE); }
    public float hullPitch() { return entityData.get(PITCH); }
    public float hullBank() { return entityData.get(BANK); }
    public float renderPitch(float partial) { return Mth.lerp(partial, previousClientPitch, clientPitch); }
    public float renderBank(float partial) { return Mth.rotLerp(partial, previousClientBank, clientBank); }
    public Vec3 rotateLocalDirection(Vec3 direction, float yaw, float pitch) {
        return rotateLocalDirection(direction, yaw, pitch, hullBank());
    }

    public Vec3 rotateLocalDirection(Vec3 direction, float yaw, float pitch, float bank) {
        return NativeVehicleHull.rotate(direction, yaw, pitch, bank, facing());
    }
    public float driveSpeed() { return entityData.get(SPEED); }
    public boolean hasSpeedModule() {
        return level().isClientSide ? visual != null && visual.speedModule : resources != null && resources.speedModule();
    }
    public boolean canHoldSpeed() {
        return level().isClientSide ? entityData.get(SPEED_HOLD_READY) : hasSpeedModule() && flightPhase == CRUISE;
    }
    private static final EntityDataAccessor<Integer> HEADING_HOLD = SynchedEntityData.defineId(NativeGroundVehicle.class, EntityDataSerializers.INT);
    public int headingHoldSetting(){return entityData.get(HEADING_HOLD);}
    public float compassHeading(){return FlightHeadingHold.compass(facing().toYRot(),getYRot());}
    public int speedHoldSetting() { return entityData.get(SPEED_HOLD); }
    public boolean hasAutonavigation() { return entityData.get(AUTONAVIGATION) >= 0; }
    public boolean autonavigationRunning() { return NativeVehicleAutonavigation.running(entityData.get(AUTONAVIGATION)); }
    public String autonavigationStatus() {
        return hasAutonavigation() ? NativeVehicleAutonavigation.label(entityData.get(AUTONAVIGATION)) : "";
    }
    private void publishAutonavigation() {
        entityData.set(AUTONAVIGATION, autonavigation != null && autonavigation.installed() ? autonavigation.status() : -1);
    }
    private void publishSpeedHold() {
        boolean ready = canHoldSpeed();
        entityData.set(SPEED_HOLD_READY, ready);
        if (!ready && headingHoldSetting()>0) entityData.set(HEADING_HOLD,-headingHoldSetting());
        if (!ready && speedHoldSetting() > 0) entityData.set(SPEED_HOLD, -speedHoldSetting());
    }
    public float wheelSteering(BlockPos root) {
        if (hull == null || mode() == HOVER || flightPhase >= CRUISE || hullPitch() != 0 || hullBank() != 0) return 0;
        var wheels = hull.taxiWheels(facing());
        return -wheels.wheelAngle(driveSpeed()) * entityData.get(STEERING) * wheels.role(root);
    }

    public Vec3 wheelCentre(BlockPos root) {
        return hull.taxiWheels(facing()).centre(root);
    }
    public float groundClearance() { return highFlight() || flightAltitude() >= FlightEnvelope.WORLD_CEILING ? -1 : entityData.get(CLEARANCE); }
    public boolean highFlight() { return cruise.active(); }
    boolean approachingTerrain() { return cruise.approaching(); }
    public double flightAltitude() { return cruise.altitude(); }
    public double routeX() { return cruise.x(); }
    public double routeZ() { return cruise.z(); }
    public NativeVehiclePropulsion.Readout flightReadout() {
        if (propulsion != null && !level().isClientSide) return propulsion.readout(this);
        return clientReadout;
    }

    public int armPose(BlockPos local) {
        var poses = entityData.get(ARM_POSES);
        var key = Long.toString(local.asLong());
        int value = poses.contains(key, Tag.TAG_INT) ? poses.getInt(key) : -1;
        return value >= 0 && value < (1 << 18) ? value : -1;
    }

    public int batteryCharge() {
        if (!level().isClientSide && resources != null) return resources.batteryCharge();
        return clientBatteryCharge >= 0 ? clientBatteryCharge : visual == null ? 0 : visual.batteryCharge;
    }

    public int apuFlags(BlockPos local) {
        return clientApuFlags.getOrDefault(NativeVehiclePropulsion.gaugePosition(local), -1);
    }

    public boolean canUseApu(Player actor, BlockPos target) {
        if (!admitted() || !isAlive() || !actor.isAlive() || actor.isSpectator() || actor.level() != level()
                || toWorld(target).distanceToSqr(actor.getEyePosition()) > 64) return false;
        if (level().isClientSide) return clientApuCells.contains(target);
        return resources.apu(target) != null && actor.getUUID().equals(owner) && !NativeVehicleTransfer.escrowed(this)
                && level().mayInteract(actor, BlockPos.containing(toWorld(target)));
    }

    public NativeApuMenu.Reading apuReading(BlockPos target) {
        var apu = resources == null ? null : resources.apu(target);
        return apu == null ? NativeApuMenu.Reading.EMPTY
                : new NativeApuMenu.Reading(apu.state.fuel(), apu.state.energy(), apu.state.running(), apu.inlet());
    }

    public boolean configureApu(Player actor, BlockPos local, NativeApuState.Settings settings) {
        return !level().isClientSide && canUseApu(actor, local) && resources.configureApu(local, settings, level().registryAccess());
    }

    public int maxwellGauge(BlockPos core) {
        return clientGauges.getOrDefault(NativeVehiclePropulsion.gaugePosition(core), -1);
    }

    public MaxwellSettings maxwellSettings(BlockPos core) {
        return clientMaxwellSettings.getOrDefault(NativeVehiclePropulsion.gaugePosition(core), MaxwellSettings.DEFAULT);
    }

    public int maxwellCapacity(BlockPos core) {
        if (level().isClientSide) return clientEngineCapacities.getOrDefault(core, 0);
        var tank = propulsion == null ? null : propulsion.tank(core);
        return tank == null ? 0 : tank.capacity();
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (level().isClientSide && key.equals(DOOR_POSES) && mechanisms != null) {
            mechanisms.receive(entityData.get(DOOR_POSES), level().getGameTime());
            if (hull != null) setBoundingBox(makeBoundingBox());
        }
        if (level().isClientSide && key.equals(CABIN)) cabin.receive(entityData.get(CABIN));
        if (level().isClientSide && key.equals(JOINT_POSES) && articulation != null) {
            articulation.receive(entityData.get(JOINT_POSES), tickCount < 2);
        }
        if(level().isClientSide && key.equals(METER_LEVELS) && meters!=null) meters.receive(entityData.get(METER_LEVELS));
        if (level().isClientSide && key.equals(MAXWELL_SETTINGS)) {
            clientMaxwellSettings.clear();
            int[] engines = entityData.get(MAXWELL_SETTINGS).getIntArray("Engines");
            if (!NativeVehiclePropulsion.engineArrayValid(engines)) return;
            for (int i = 0; i < engines.length; i += 2) {
                int settings = engines[i + 1];
                clientMaxwellSettings.put(engines[i], new MaxwellSettings(NativeDriveSettings.Engine.unpack(settings & 0xffff),
                        (settings & 1 << 16) != 0));
            }
        }
        if (!level().isClientSide || !key.equals(FLIGHT_READOUT)) return;
        var data = entityData.get(FLIGHT_READOUT);
        clientReadout = new NativeVehiclePropulsion.Readout(data.getDouble("Mass"), data.getDouble("EffectiveMass"),
                data.getInt("Drives"), data.getInt("Fuel"), data.getInt("Capacity"), data.getDouble("Thrust"),
                data.getDouble("TakeoffMass"), data.getDouble("RatedTakeoffMass"), data.getDouble("Ceiling"), data.getBoolean("CanHover"));
        clientBatteryCharge = data.contains("BatteryCharge", Tag.TAG_INT) ? data.getInt("BatteryCharge") : -1;
        clientApuFlags.clear();
        int[] apus = data.getIntArray("ApuFlags");
        if (apus.length % 2 == 0 && apus.length <= 2 * NativeVehicleStructure.LIMITS.cells()) {
            for (int i = 0; i < apus.length; i += 2) {
                if (apus[i + 1] >= 0 && apus[i + 1] <= 3) clientApuFlags.put(apus[i], apus[i + 1]);
            }
        }
        clientGauges.clear();
        int[] gauges = data.getIntArray("Gauges");
        if (!NativeVehiclePropulsion.gaugeArrayValid(gauges)) return;
        for (int index = 0; index < gauges.length; index += 2) clientGauges.put(gauges[index], gauges[index + 1]);
    }

    private void publishFlightReadout() {
        var readout = flightReadout();
        var data = new CompoundTag();
        data.putDouble("Mass", readout.mass());
        data.putDouble("EffectiveMass", readout.effectiveMass());
        data.putInt("Drives", readout.drives());
        data.putInt("Fuel", readout.fuel());
        data.putInt("Capacity", readout.capacity());
        data.putDouble("Thrust", readout.thrust());
        data.putDouble("TakeoffMass", readout.takeoffMass());
        data.putDouble("RatedTakeoffMass", readout.ratedTakeoffMass());
        data.putDouble("Ceiling", readout.ceiling());
        data.putBoolean("CanHover", readout.canHover());
        data.putIntArray("Gauges", propulsion.gauges());
        data.putInt("BatteryCharge", resources.batteryCharge());
        data.putIntArray("ApuFlags", resources.apuFlags());
        entityData.set(FLIGHT_READOUT, data);
    }

    public boolean admitted() { return entityData.get(READY) && hull != null; }

    public void install(NativeTransferSnapshot blocks, BlockPos localPilot, Direction facing) {
        NativeVehicleStructure.validate(blocks, localPilot, facing, level().registryAccess());
        install(blocks, localPilot, facing, NativeVehicleArticulation.build(blocks));
    }

    private void install(NativeTransferSnapshot blocks, BlockPos localPilot, Direction facing, NativeVehicleArticulation topology) {
        var states = new LinkedHashMap<BlockPos, BlockState>();
        var customCollision=new HashMap<BlockPos,List<AABB>>();
        var glassPanels=new HashMap<BlockPos,NativeGlassDisplay.Panel>();
        var glassChannels=new HashMap<BlockPos,com.vandorlabs.redstone.ChannelList>();
        var seatSettings = new HashMap<BlockPos, CompoundTag>();
        for (var cell : blocks.cells()) {
            states.put(cell.pos, cell.state);
            if (NativeCarriedSeat.root(cell.state)) seatSettings.put(cell.pos, cell.tile());
            if (cell.state.getBlock() instanceof NativeScreenBlock screen && screen.family()==ScreenFamily.DIAGONAL)
                addShallowScreen(cell.pos,cell.state,cell.tile(),screen,customCollision);
            if(NativeGlassDisplay.block(cell.state)) {
                var raw=cell.tile();
                addGlass(cell.pos,cell.state,raw,customCollision,glassPanels);
                var panel=glassPanels.get(cell.pos);
                if(panel!=null&&panel.choice()==NativeGlassNavigation.CHOICE)
                    glassChannels.put(cell.pos,NativeGlassNavigation.readChannels(raw,panel.diagonal()));
            }
        }
        var seats = NativeVehicleSeats.build(states, seatSettings, customCollision, topology.drivenCells());
        var appearance = NativeVehicleVisual.project(blocks, level().registryAccess());
        var drive = new NativeVehiclePropulsion(blocks, level().registryAccess(), topology.drivenCells());
        var controls = NativeVehicleMeters.server(blocks, level().getGameTime());
        var resources = new NativeVehicleResources(blocks, level(), drive, controls, topology.drivenCells());
        var layout = topology.layout();
        if (!layout.isEmpty()) {
            appearance.put(NativeVehicleArticulation.LAYOUT, layout);
            if (appearance.sizeInBytes() > NativeVehicleVisual.MAX_BYTES)
                throw new IllegalArgumentException("Vehicle appearance limit");
        }
        var mechanisms = NativeVehicleMechanisms.server(blocks, level().registryAccess(), level().getGameTime());
        var geometry = new NativeVehicleHull(states, mechanisms.collisionWith(resources::armCollisionByRoot), customCollision,
                NativeVehicleCanopies.ownedCollision(NativeVehicleCanopies.owners(blocks)), topology);
        this.mechanisms = mechanisms;
        mechanismRevision = mechanisms.revision();
        entityData.set(DOOR_POSES, mechanisms.publicData());
        articulation = topology;
        entityData.set(JOINT_POSES, topology.network());
        snapshot = blocks;
        hull = geometry;
        propulsion = drive;
        this.resources = resources;
        autonavigation = new NativeVehicleAutonavigation(this, resources.autonavigation);
        for (var cell : blocks.cells()) {
            if (cell.pos.equals(BlockPos.ZERO)) {
                parkedWaypoint = NativeWaypointDeparture.read(cell.tile());
                break;
            }
        }
        waypointSnapshotChanged = false;
        waypointSnapshotInput = null;
        publishAutonavigation();
        armRevision = resources.armRevision();
        entityData.set(ARM_POSES, resources.armPoses());
        meters = controls;
        entityData.set(METER_LEVELS, controls.publicData());
        status = NativeVehicleStatus.panels(blocks);
        this.glassPanels=Map.copyOf(glassPanels);
        glassNavigationChannels=Map.copyOf(glassChannels);
        visualTag = appearance;
        pilot = localPilot.immutable();
        this.seats = seats;
        heading = facing;
        entityData.set(PILOT, pilot);
        entityData.set(FACING, heading);
        var cushion = seats.at(pilot).cushion();
        entityData.set(CUSHION, (float) (cushion.y - pilot.getY()));
        entityData.set(SEAT_SHIFT, new org.joml.Vector3f((float) (cushion.x - pilot.getX()), 0, (float) (cushion.z - pilot.getZ())));
        entityData.set(READY, true);
        entityData.set(MAXWELL_SETTINGS, drive.engineSettings());
        if (!level().isClientSide) publishFlightReadout();
        setBoundingBox(makeBoundingBox());
    }

    public boolean showsEmergencyPark(Player actor) {
        return actor != null && actor.isCreative() && !highFlight() && admitted()
                && actor.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get());
    }

    public boolean canPark() {
        return getPassengers().isEmpty() && canParkWithRiders();
    }

    boolean canParkWithRiders() {
        return settledTaxi() && (!autonavigationRunning() || parkedWaypoint != null);
    }

    public boolean canRideTurntable() {
        return settledTaxi() && !isPassenger() && couplersAligned() && !autonavigationRunning()
                && emergencyOwner == null && !NativeVehicleTransfer.escrowed(this);
    }

    private boolean settledTaxi() {
        return snapshot != null && admitted() && isAlive() && mode() == TAXI && onGround()
                && Math.abs(speed) < .001 && getDeltaMovement().lengthSqr() < 1e-6;
    }

    public double turntableSupportY() {
        return hull == null ? Double.NaN : getY() + hull.supportFloor();
    }

    /** A settled Taxi vehicle must clear terrain and retain support at its new heading. */
    public AABB turntableBounds(Vec3 position, float yaw) {
        boolean supported = articulation.active()
                ? hull.articulate(this, 0).stopSupported(new NativeVehicleHull.ArticulatedMove.Pose(position, yaw, 0, 0, articulation.current()))
                : hull.supportedPose(this, position, yaw);
        return supported ? hull.bounds(position, yaw, 0, 0, facing()) : null;
    }

    boolean hasHoverLift() {
        return admitted() && propulsion.canHover(this);
    }

    boolean validCouplingPose() {
        if (mode() != HOVER) return turntableBounds(position(), getYRot()) != null;
        if (!hasHoverLift()) return false;
        return articulation.active()
                ? hull.articulate(this, .35).clearPose()
                : hull.clearPose(this, position(), getYRot());
    }

    /** Positions the existing seat occupants after an external Taxi pose change. */
    public void positionTurntablePassengers() {
        for (var rider : getPassengers()) positionRider(rider);
    }

    public AABB turntablePassengerBounds(Entity rider, Vec3 position, float yaw) {
        var seat = assignedSeat(rider);
        if (seat == null || rider.getVehicle() != this) return null;
        var at = position.add(bodyOffset(seat.root(), seat.cushion(), yaw))
                .subtract(rider.getVehicleAttachmentPoint(this));
        return rider.getDimensions(rider.getPose()).makeBoundingBox(at);
    }

    public String flightBlocker(Player actor){
        if(mode()==FLIGHT)return null;
        var readout=flightReadout();
        String reason=com.vandorlabs.physics.FlightAdmission.blocker(readout.drives()>0||readout.ratedTakeoffMass()>0,
                readout.thrust(),readout.fuel(),readout.effectiveMass(),isPilot(actor));
        if(reason!=null)return reason;
        boolean grounded=onGround()||level().isClientSide&&groundClearance()>=0&&groundClearance()<.002;
        return mode()==TAXI&&!grounded?"Flight: settle on the ground":null;
    }

    public int statusModes(Player actor) {
        if (!admitted() || !isAlive() || emergencyOwner != null
                || !level().isClientSide && NativeVehicleTransfer.escrowed(this)) return 0;
        int selected = mode() + 1;
        int mask = 1 << selected;
        boolean parkedPose = mode() == TAXI && !autonavigationRunning()
                && (onGround() || level().isClientSide && groundClearance() >= 0 && groundClearance() < .002)
                && Math.abs(driveSpeed()) < .001 && Mth.degreesDifferenceAbs(getYRot(), Math.round(getYRot() / 90F) * 90F) <= 12;
        if (parkedPose && couplersParkable()) mask |= 1 << VehicleStatusLayout.PARK;
        if (!isPilot(actor)) return mask;
        var reading = flightReadout();
        if (mode() != HOVER || groundClearance() >= 0 && groundClearance() <= 3) mask |= 1 << VehicleStatusLayout.TAXI;
        if (reading.canHover()) mask |= 1 << VehicleStatusLayout.HOVER;
        if (flightBlocker(actor)==null) mask |= 1 << VehicleStatusLayout.FLIGHT;
        return mask;
    }

    @Override protected AABB makeBoundingBox() {
        return hull == null ? super.makeBoundingBox() : hull.bounds(position(), getYRot(), hullPitch(), hullBank(), facing());
    }

    @Override public boolean isPickable() { return admitted() && isAlive(); }
    @Override public boolean isPushable() { return false; }
    @Override public boolean hurt(DamageSource source, float amount) { return false; }

    @Override protected boolean canAddPassenger(Entity rider) {
        return level().isClientSide || mayMount(rider);
    }

    // High Flight belongs to the entity chunk. A single rider's RootVehicle would otherwise
    // take the craft out of the world when that rider leaves, stranding other assigned riders.
    @Override public boolean hasExactlyOnePlayerPassenger() {
        return !highFlight() && !NativeVehicleTransfer.escrowed(this) && super.hasExactlyOnePlayerPassenger();
    }

    boolean mayMount(Entity rider) {
        if (!(rider instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()
                || player.level() != level() || !admitted() || !isAlive() || emergencyOwner != null
                || NativeVehicleTransfer.escrowed(this)) return false;
        var seat = mountSeat(player);
        return seat != null && mayUseSeat(player, seat);
    }

    private boolean mayUseSeat(ServerPlayer rider, NativeVehicleSeats.Seat seat) {
        return (!seat.pilot() || owner == null || owner.equals(rider.getUUID()) || rider.isCreative())
                && NativeVehicleSeats.available(entityData.get(SEAT_ASSIGNMENTS), seat.root(), rider.getStringUUID());
    }

    private NativeVehicleSeats.Seat mountSeat(ServerPlayer rider) {
        if (boardingRider == rider) return boardingSeat;
        var assigned = assignedSeat(rider);
        return assigned != null || highFlight() ? assigned : seats.at(pilotSeat());
    }

    NativeVehicleSeats.Seat assignedSeat(Entity rider) {
        var assignments = entityData.get(SEAT_ASSIGNMENTS);
        String key = rider.getStringUUID();
        return assignments.contains(key, Tag.TAG_LONG) ? seats.at(BlockPos.of(assignments.getLong(key))) : null;
    }

    CompoundTag liveSeatAssignments() {
        var assigned = entityData.get(SEAT_ASSIGNMENTS);
        if (assigned.size() != getPassengers().size())
            throw new IllegalArgumentException("Wait for the assigned riders before transferring the vehicle");
        for (var rider : getPassengers()) {
            if (!(rider instanceof ServerPlayer player) || player.hasDisconnected() || !player.isAlive()
                    || assignedSeat(rider) == null || walkingInCabin(rider))
                throw new IllegalArgumentException("Seat all riders before transferring the vehicle");
        }
        return assigned.copy();
    }

    boolean mayRestoreTransferSeat(ServerPlayer rider, BlockPos root) {
        var seat = seats.at(root);
        return seat != null && rider.level() == level() && rider.isAlive() && !rider.isSpectator() && mayUseSeat(rider, seat);
    }

    boolean restoreTransferSeat(ServerPlayer rider, BlockPos root) {
        var seat = seats.at(root);
        if (!mayRestoreTransferSeat(rider, root) || !admitted() || !isAlive()
                || emergencyOwner != null || NativeVehicleTransfer.escrowed(this)) return false;
        if (rider.getVehicle() == this) return seat.equals(assignedSeat(rider));
        if (rider.isPassenger()) return false;
        boardingRider = rider;
        boardingSeat = seat;
        try {
            if (!rider.startRiding(this, true)) return false;
            rider.connection.teleport(rider.getX(), rider.getY(), rider.getZ(), rider.getYRot(), rider.getXRot());
            return true;
        } finally {
            boardingRider = null;
            boardingSeat = null;
        }
    }

    private void assignSeat(Entity rider, NativeVehicleSeats.Seat seat) {
        var assignments = entityData.get(SEAT_ASSIGNMENTS).copy();
        if (seat == null) assignments.remove(rider.getStringUUID());
        else assignments.putLong(rider.getStringUUID(), seat.root().asLong());
        entityData.set(SEAT_ASSIGNMENTS, assignments);
    }

    // Vanilla's controlling-passenger API would accept client vehicle poses.
    private Player helm() {
        for (var rider : getPassengers()) {
            if (rider instanceof Player player) {
                var seat = assignedSeat(player);
                if (seat != null && seat.pilot()) return player;
            }
        }
        return null;
    }

    public boolean isPilot(Player rider) { return rider != null && helm() == rider; }

    private ServerPlayer pilot() { return helm() instanceof ServerPlayer rider ? rider : null; }

    NativeVehicleSeats.Seat seatAt(BlockPos root) { return seats.at(root); }

    public boolean walkingInCabin(Entity rider) { return cabin.walking(rider); }

    public Vec3 cabinFeet(Entity rider) { return cabin.feet(rider); }

    boolean canStandInFlight() { return flightPhase == CRUISE && emergencyOwner == null; }

    void publishCabin(CompoundTag data) { entityData.set(CABIN, data); }

    @Override public boolean canRiderInteract() { return true; }

    @Override protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        var seat = assignedSeat(passenger);
        var feet = cabin.feet(passenger);
        if (seat != null && feet != null) return bodyOffset(seat.root(), feet).add(passenger.getVehicleAttachmentPoint(this));
        if (seat != null) return bodyOffset(seat.root(), seat.cushion());
        if (!level().isClientSide) return Vec3.ZERO;
        var at = pilotSeat();
        var shift = entityData.get(SEAT_SHIFT);
        var fallback = new Vec3(at.getX() + shift.x(), at.getY() + entityData.get(CUSHION), at.getZ() + shift.z());
        return bodyOffset(at, fallback);
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        if (admitted() && mode()==TAXI && onGround()) {
            var seat=BlockPos.containing(passenger.position());
            var heading=Direction.fromYRot(getYRot()+facing().toYRot());
            var assigned = assignedSeat(passenger);
            if (assigned != null && bodyAt(assigned.root()) != 0) {
                var forward = Vec3.atLowerCornerOf(assigned.facing().getNormal());
                var worldForward = bodyOffset(assigned.root(), forward).subtract(bodyOffset(assigned.root(), Vec3.ZERO));
                heading = Direction.getNearest(worldForward.x, 0, worldForward.z);
            }
            var offsets=net.minecraft.world.entity.vehicle.DismountHelper.offsetsForDirection(heading);
            for(int radius=1;radius<=4;radius++)for(var direction:offsets){
                var at=seat.offset(direction[0]*radius,0,direction[1]*radius);
                if(!level().hasChunkAt(at))continue;
                for(int dy=1;dy>=-2;dy--){
                    var feet=net.minecraft.world.entity.vehicle.DismountHelper.findSafeDismountLocation(
                        passenger.getType(),level(),at.above(dy),true);
                    if(feet!=null&&!getBoundingBox().intersects(passenger.getDimensions(passenger.getPose()).makeBoundingBox(feet)))return feet;
                }
            }
        }
        return super.getDismountLocationForPassenger(passenger).add(0, .02, 0);
    }

    private boolean board(ServerPlayer rider, NativeVehicleSeats.Seat seat) {
        if (rider.isPassenger() || highFlight() || !level().mayInteract(rider, BlockPos.containing(toWorld(seat.root()))))
            return false;
        boardingRider = rider;
        boardingSeat = seat;
        try {
            return rider.startRiding(this);
        } finally {
            boardingRider = null;
            boardingSeat = null;
        }
    }

    @Override protected void addPassenger(Entity rider) {
        super.addPassenger(rider);
        if (rider instanceof ServerPlayer player) {
            var seat = mountSeat(player);
            if (seat != null) {
                assignSeat(player, seat);
                positionRider(player);
            }
        }
    }

    boolean resumeFlightSeat(ServerPlayer rider) {
        if (!highFlight() || rider.isPassenger() || assignedSeat(rider) == null || !rider.startRiding(this, true)) return false;
        rider.connection.teleport(rider.getX(), rider.getY(), rider.getZ(), rider.getYRot(), rider.getXRot());
        cruise.refreshTerrain();
        return true;
    }

    void releaseVacantFlightSeats() {
        cabin.retainOccupied();
        var occupied = new CompoundTag();
        var assignments = entityData.get(SEAT_ASSIGNMENTS);
        for (var rider : getPassengers()) {
            String key = rider.getStringUUID();
            if (assignments.contains(key, Tag.TAG_LONG)) occupied.putLong(key, assignments.getLong(key));
        }
        entityData.set(SEAT_ASSIGNMENTS, occupied);
    }

    @Override protected void removePassenger(Entity rider) {
        boolean wasPilot = helm() == rider;
        super.removePassenger(rider);
        if (level().isClientSide) return;
        if (highFlight() && rider instanceof ServerPlayer player && player.hasDisconnected()) {
            if (wasPilot) awaitingPilotUntil = level().getGameTime() + 60;
        } else {
            cabin.remove(rider);
            assignSeat(rider, null);
        }
        if (wasPilot) resetHelmInput();
    }

    private void resetHelmInput() {
        keys = 0;
        flightKeyboard.clear();
        inputAt = Long.MIN_VALUE;
    }

    @Override public InteractionResult interact(Player actor, InteractionHand hand) {
        if (!admitted() || hand != InteractionHand.MAIN_HAND || !actor.isAlive() || actor.isSpectator()
                || !level().isClientSide && NativeVehicleTransfer.escrowed(this)) return InteractionResult.PASS;
        var ray = localRay(actor);
        if (ray == null) return InteractionResult.PASS;
        var traced = trace(ray, actor);
        var cockpit = cockpitHit(actor, ray, traced.distance());
        if (cockpit != null) {
            if (actor instanceof ServerPlayer rider && isPilot(rider)) {
                var seat = assignedSeat(rider).root();
                var at = BlockPos.containing(toWorld(seat));
                if (level().mayInteract(rider, at)) {
                    if (cockpit.click() != null) {
                        meters.activate(seat, cockpit.click(), level().getGameTime());
                    } else if (rider.mayUseItemAt(at, Direction.UP, rider.getMainHandItem())) {
                        int action = availableStatus(rider, cockpit.instrumentAction(), true, showsEmergencyPark(rider));
                        if (action >= 0) applyStatusAction(rider, seat, action);
                    }
                }
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        BlockPos target = traced.pos();
        if (target == null) return InteractionResult.PASS;
        var mechanismUse = mechanisms.interact(this, target, actor);
        if (mechanismUse != InteractionResult.PASS) {
            if (!level().isClientSide && mechanismUse.consumesAction()) setBoundingBox(makeBoundingBox());
            return mechanismUse;
        }
        if (hull.isCoupler(target) && actor.getItemInHand(hand).isEmpty() && (!actor.isPassenger() || actor.getVehicle() == this)) {
            if (actor instanceof ServerPlayer server) NativeVehicleTransfer.toggleCoupler(server, this, target);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        var targetRay = ray.inBody(bodyTransform(bodyAt(target), 1F));
        int navigation = navigationAction(actor, targetRay, target);
        if (navigation != 0) {
            if (actor instanceof ServerPlayer rider) NativeNavigationRuntime.glassAction(rider, this, target, navigation);
            else NativeGlassNavigation.CLIENT.pan(this, target, navigation);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        int action = statusAction(actor, targetRay, target);
        if (action == VehicleStatusLayout.EMERGENCY || action == VehicleStatusLayout.PARK) {
            if (actor instanceof ServerPlayer rider) applyStatusAction(rider, target, action);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (canUseApu(actor, target)) {
            if (actor instanceof ServerPlayer server) NativeApuBindings.openCarried(server, this, target, resources.apu(target).state.settings());
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (isEngineCell(target)) {
            if (actor instanceof ServerPlayer server) {
                var core = resources.engineOwner(target);
                if (!canUseEngine(server, core, target)) return InteractionResult.FAIL;
                NativeDriveBindings.openCarried(server, this, target,
                    new NativeDriveBindings.Edit(0, core, propulsion.settings(core), propulsion.channels(core)));
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (controllerHit(actor, target)) {
            return NativeVehicleBindings.open(actor, this) ? InteractionResult.sidedSuccess(level().isClientSide) : InteractionResult.PASS;
        }
        if (action >= 0) {
            if (actor instanceof ServerPlayer rider) applyStatusAction(rider, target, action);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        var row = meterHit(actor, targetRay, target);
        if (row != null) {
            if (actor instanceof ServerPlayer rider && level().mayInteract(rider, BlockPos.containing(toWorld(target)))) {
                meters.activate(target, row, level().getGameTime());
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        var seat = seats.clicked(target);
        if (seat != null && (!actor.isPassenger() || walkingInCabin(actor)) && actor.getItemInHand(hand).isEmpty()) {
            if (actor instanceof ServerPlayer rider) {
                if (walkingInCabin(rider) && mayUseSeat(rider, seat) && (highFlight()
                        || level().mayInteract(rider, BlockPos.containing(toWorld(seat.root()))))) {
                    assignSeat(rider, seat);
                    cabin.sit(rider);
                    positionRider(rider);
                } else if (!rider.isPassenger()) board(rider, seat);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return InteractionResult.PASS;
    }

    private void applyStatusAction(ServerPlayer rider, BlockPos target, int action) {
        if (action == VehicleStatusLayout.EMERGENCY) {
            requestEmergencyPark(rider);
        } else if (action == VehicleStatusLayout.PARK) {
            NativeVehicleTransfer.park(rider, this);
        } else if (action == VehicleStatusLayout.AUTOPILOT || action == VehicleStatusLayout.NEXT) {
            if (rider == pilot() && level().mayInteract(rider, BlockPos.containing(toWorld(target)))) {
                if (action == VehicleStatusLayout.AUTOPILOT) autonavigation.toggle();
                else autonavigation.next();
                publishAutonavigation();
            }
        } else if (SpeedAutopilotPanel.control(action)) {
            if (rider == pilot() && !NativeVehicleTransfer.escrowed(this)
                    && level().mayInteract(rider, BlockPos.containing(toWorld(target)))) {
                if(SpeedAutopilotPanel.heading(action)) entityData.set(HEADING_HOLD,FlightHeadingHold.change(headingHoldSetting(),action,compassHeading()));
                else entityData.set(SPEED_HOLD, FlightSpeedHold.change(speedHoldSetting(), action, speed));
            }
        } else requestMode(rider, action - 1);
    }

    @Override public InteractionResult interactAt(Player actor, Vec3 hit, InteractionHand hand) {
        return interact(actor, hand);
    }

    Vec3 toWorld(BlockPos local) {
        return toWorld(local, new Vec3(local.getX(), local.getY() + .5, local.getZ()));
    }

    /** Maps a controller-relative point owned by a carried cell to its current physical position. */
    public Vec3 toWorld(BlockPos owner, Vec3 point) {
        return position().add(bodyOffset(owner, point));
    }

    private Vec3 bodyOffset(BlockPos owner, Vec3 point) {
        return bodyOffset(owner, point, getYRot());
    }

    private Vec3 bodyOffset(BlockPos owner, Vec3 point, float yaw) {
        int body = bodyAt(owner);
        if (body != 0) {
            var posed = bodyTransform(body, 1F).point(point.x, point.y, point.z);
            point = new Vec3(posed[0], posed[1], posed[2]);
        }
        return rotateLocalDirection(point, yaw, hullPitch());
    }

    private boolean isEngineCell(BlockPos target) {
        return level().isClientSide ? clientEngineCells.contains(target) : resources.engineOwner(target) != null;
    }

    public boolean canUseEngine(Player actor, BlockPos core, BlockPos target) {
        if (!admitted() || !isAlive() || !actor.isAlive() || actor.isSpectator() || actor.level() != level()
                || actor.getEyePosition().distanceToSqr(toWorld(target)) > 64) return false;
        if (level().isClientSide) return clientEngineCells.contains(target);
        var physical = BlockPos.containing(toWorld(target));
        return core != null && core.equals(resources.engineOwner(target)) && actor.getUUID().equals(owner)
            && !NativeVehicleTransfer.escrowed(this) && level().mayInteract(actor, physical)
            && actor.mayUseItemAt(physical, Direction.UP, actor.getMainHandItem());
    }

    public boolean configureEngine(ServerPlayer actor, BlockPos target, NativeDriveBindings.Edit edit) {
        if (!canUseEngine(actor, edit.root(), target) || !propulsion.configure(edit.root(), edit.config(), edit.channels())) return false;
        entityData.set(MAXWELL_SETTINGS, propulsion.engineSettings());
        return true;
    }

    public boolean purgeEngine(ServerPlayer actor, BlockPos core, BlockPos target) {
        if (!canUseEngine(actor, core, target)) return false;
        propulsion.tank(core).purge();
        propulsion.fuelChanged();
        publishFlightReadout();
        return true;
    }

    private static boolean controllerHit(Player actor, BlockPos target) {
        return target.equals(BlockPos.ZERO) || actor.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get());
    }

    public boolean pointsAtMountedControl(Player actor) {
        var ray = localRay(actor);
        if (ray == null) return false;
        var traced = trace(ray, actor);
        if (cockpitHit(actor, ray, traced.distance()) != null) return true;
        BlockPos target = traced.pos();
        if (target == null) return false;
        if (mechanisms.contains(target)) return true;
        var targetRay = ray.inBody(bodyTransform(bodyAt(target), 1F));
        if (navigationAction(actor, targetRay, target) != 0) return true;
        if (walkingInCabin(actor)) return seats.clicked(target) != null && actor.getMainHandItem().isEmpty();
        if (isEngineCell(target) || canUseApu(actor, target) || controllerHit(actor, target)) return true;
        return statusAction(actor, targetRay, target) >= 0 || meterHit(actor, targetRay, target) != null;
    }

    private NativeVehicleMeters.CockpitClick cockpitHit(Player actor, Ray ray, double obstruction) {
        var seat = isPilot(actor) && !walkingInCabin(actor) ? assignedSeat(actor) : null;
        if (meters == null || seat == null || actor.isShiftKeyDown() || !actor.getMainHandItem().isEmpty()) return null;
        var seatRay = ray.inBody(bodyTransform(bodyAt(seat.root()), 1F));
        return meters.cockpitHit(seat.root(), seatRay.start, seatRay.end, obstruction);
    }

    private NativeVehicleMeters.Click meterHit(Player actor, Ray ray, BlockPos target) {
        return meters == null || actor.isShiftKeyDown() ? null : meters.hit(target, ray.start, ray.end);
    }

    record Ray(Vec3 start, Vec3 end) {
        Ray inBody(RigidTransform pose) {
            if (pose == RigidTransform.IDENTITY) return this;
            return new Ray(inverse(pose, start), inverse(pose, end));
        }

        private static Vec3 inverse(RigidTransform pose, Vec3 point) {
            var local = pose.inverse(point.x, point.y, point.z);
            return new Vec3(local[0], local[1], local[2]);
        }
    }

    private Ray localRay(Player actor) {
        if (hull == null) return null;
        Vec3 start = actor.getEyePosition();
        Vec3 end = start.add(actor.getLookAngle().scale(Math.min(8, actor.entityInteractionRange())));
        if (!NativeVehicleHull.loadedColumns(level(), new AABB(start, end).inflate(1e-5))) return null;
        if (!highFlight()) {
            var terrain = level().clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, actor));
            if (terrain.getType() != HitResult.Type.MISS) end = terrain.getLocation();
        }
        return rootRay(start, end, position(), getYRot(), hullPitch(), hullBank());
    }

    private Ray rootRay(Vec3 start, Vec3 end, Vec3 at, float yaw, float pitch, float bank) {
        return new Ray(NativeVehicleHull.inverse(start, at, yaw, pitch, bank, facing()),
                NativeVehicleHull.inverse(end, at, yaw, pitch, bank, facing()));
    }

    private NativeVehicleHull.TargetHit trace(Ray ray, Entity actor, float partial) {
        var seat = actor.getVehicle() == this && !walkingInCabin(actor) ? assignedSeat(actor) : null;
        return hull.trace(this, ray, seat == null ? Set.of() : seat.cells(), partial);
    }

    private NativeVehicleHull.TargetHit trace(Ray ray, Player actor) {
        return trace(ray, actor, 1F);
    }

    /** Crosshair position on the drawn hull, along a camera ray already clipped against terrain. */
    public Vec3 pickBody(Entity actor, Vec3 start, Vec3 end, float partial) {
        if (!admitted()) return null;
        float yaw = Mth.rotLerp(partial, yRotO, getYRot());
        var ray = rootRay(start, end, getPosition(partial), yaw, renderPitch(partial), renderBank(partial));
        var hit = trace(ray, actor, partial);
        if (hit.pos() == null) return null;
        return start.lerp(end, Math.sqrt(hit.distance() / start.distanceToSqr(end)));
    }

    public BlockPos hit(Player actor) {
        var ray = localRay(actor);
        return ray == null ? null : trace(ray, actor).pos();
    }

    public NativeGlassDisplay.Panel navigationGlass(BlockPos local) {
        var panel = glassPanels.get(local);
        return panel != null && panel.choice() == NativeGlassNavigation.CHOICE ? panel : null;
    }

    public com.vandorlabs.redstone.ChannelList navigationGlassChannels(BlockPos local) {
        return glassNavigationChannels.getOrDefault(local, com.vandorlabs.redstone.ChannelList.EMPTY);
    }

    public BlockPos navigationGlassPosition(BlockPos local) {
        return BlockPos.containing(NativeVehicleObservers.worldPoint(this, local));
    }

    public boolean canReadNavigationGlass(Player actor, BlockPos local) {
        return admitted() && isAlive() && actor.isAlive() && !actor.isSpectator() && actor.level() == level()
                && navigationGlass(local) != null && (level().isClientSide || !NativeVehicleTransfer.escrowed(this))
                && actor.getEyePosition().distanceToSqr(toWorld(local)) <= 64;
    }

    public boolean canUseNavigationGlass(Player actor, BlockPos local) {
        if (!canReadNavigationGlass(actor, local)) return false;
        var pos = BlockPos.containing(toWorld(local));
        return level().mayInteract(actor, pos) && actor.mayUseItemAt(pos, Direction.UP, actor.getMainHandItem());
    }

    private int navigationAction(Player actor, Ray ray, BlockPos target) {
        var pane = navigationGlass(target);
        return pane != null && !actor.isShiftKeyDown() && actor.getMainHandItem().isEmpty()
                && canUseNavigationGlass(actor, target)
                ? pane.navigationAction(ray.start.add(.5,0,.5),ray.end.add(.5,0,.5)) : 0;
    }

    private int statusAction(Player actor, Ray ray, BlockPos target) {
        boolean emergency = showsEmergencyPark(actor);
        boolean mounted = isPilot(actor);
        var glass=glassPanels.get(target);
        if(glass!=null){
            int requested=glass.action(ray.start.add(.5,0,.5),ray.end.add(.5,0,.5));
            return availableStatus(actor,requested,mounted,emergency);
        }
        for (var panel : status) {
            if (!panel.pos().equals(target)) continue;
            int selected = panel.action(ray.start, ray.end);
            if(selected==VehicleStatusLayout.EMERGENCY)return emergency?selected:-1;
            int action=availableStatus(actor,selected,mounted,emergency);
            if(action>=0)return action;
        }
        return -1;
    }

    private int availableStatus(Player actor,int selected,boolean mounted,boolean emergency){
        if(selected==VehicleStatusLayout.EMERGENCY)return emergency?selected:-1;
        if (selected == VehicleStatusLayout.AUTOPILOT || selected == VehicleStatusLayout.NEXT)
            return mounted && hasAutonavigation() && mode() != FLIGHT ? selected : -1;
        if (SpeedAutopilotPanel.control(selected)) return mounted && canHoldSpeed() ? selected : -1;
        if(selected<0||selected>=VehicleStatusLayout.MODE_COUNT)return -1;
        if(mounted&&selected==VehicleStatusLayout.FLIGHT&&!level().isClientSide)return selected;
        return (selected==VehicleStatusLayout.PARK||mounted)&&(statusModes(actor)&(1<<selected))!=0?selected:-1;
    }

    private static void addShallowScreen(BlockPos pos,BlockState state,CompoundTag raw,NativeScreenBlock screen,
                                         Map<BlockPos,List<AABB>> collision){
        if(raw!=null&&raw.getBoolean(SaveSchema.Screen.SHALLOW_DIAGONAL)){
            var shape=NativeScreenGeometry.of(screen.family(),screen.screenState(state),false,-1,false,-1,false,true);
            collision.put(pos,shape.collision());
        }
    }

    private static void addGlass(BlockPos pos,BlockState state,CompoundTag raw,
            Map<BlockPos,List<AABB>> collision,Map<BlockPos,NativeGlassDisplay.Panel> panels){
        if(NativeGlassDisplay.isDiagonal(state))collision.put(pos,NativeGlassDisplay.diagonalGeometry(state,raw).boxes());
        var panel=NativeGlassDisplay.fromSnapshot(pos,state,raw);
        if(panel!=null&&(VehicleInstrument.interactive(panel.choice())||panel.choice()==NativeGlassNavigation.CHOICE))panels.put(pos,panel);
    }

    void input(ServerPlayer actor, int mask) {
        if (actor.getVehicle() != this || actor.level() != level() || actor.isSpectator() || !actor.isAlive()
                || !admitted() || NativeVehicleTransfer.escrowed(this)) return;
        long now = level().getGameTime();
        if (mask == NativeVehicleInput.USE) {
            if ((actor == pilot() || walkingInCabin(actor)) && now != usedAt && actor.containerMenu == actor.inventoryMenu) {
                interact(actor, InteractionHand.MAIN_HAND);
                usedAt = now;
            }
            return;
        }
        if (mode() == FLIGHT && cabin.input(actor, mask)) {
            if (actor == pilot()) resetHelmInput();
            return;
        }
        if (actor != pilot()) return;
        if (emergencyOwner == null) {
            keys = mask;
            if (flightPhase >= CRUISE) {
                flightKeyboard.receive(axis(mask, NativeVehicleInput.FORWARD, NativeVehicleInput.BACK),
                        axis(mask, NativeVehicleInput.RIGHT, NativeVehicleInput.LEFT));
            }
            inputAt = now;
        }
    }

    @Override public void tick() {
        super.tick();
        if (!admitted()) return;
        if (level().isClientSide) {
            previousClientBounds = bodyCount() > 1 ? getBoundingBox() : null;
            previousClientPitch = clientPitch;
            clientPitch = hullPitch();
            previousClientBank = clientBank;
            clientBank = hullBank();
            articulation.clientTick();
            tickInterpolation();
            cabin.clientTick();
            var shapes = mechanisms.collision();
            mechanisms.advance(level().getGameTime());
            if (articulation.active() || shapes != mechanisms.collision()) setBoundingBox(makeBoundingBox());
            return;
        }
        if (NativeVehicleTransfer.escrowed(this)) {
            resources.closeOutputs();
            return;
        }
        if (highFlight() && pilot() == null && level().getGameTime() < awaitingPilotUntil) return;
        meters.expire(level().getGameTime());
        resources.tick(this);
        var mechanismShapes = mechanisms.collision();
        mechanisms.tick(this, resources, level().getGameTime());
        if (mechanismRevision != mechanisms.revision()) {
            mechanismRevision = mechanisms.revision();
            entityData.set(DOOR_POSES, mechanisms.publicData());
        }
        if (mechanismShapes != mechanisms.collision()) setBoundingBox(makeBoundingBox());
        if (armRevision != resources.armRevision()) {
            armRevision = resources.armRevision();
            entityData.set(ARM_POSES, resources.armPoses());
            setBoundingBox(makeBoundingBox());
        }
        if (meters.sample(this, resources, tickCount % 5 == 0)) entityData.set(METER_LEVELS, meters.publicData());
        cabin.serverTick();
        drive();
        resources.couplers.tick(this, resources);
        publishAutonavigation();
        publishSpeedHold();
        if ((flightPhase == CRUISE || flightPhase == GLIDING) && !highFlight() && pilot() != null) flightTerrain.update();
        else flightTerrain.close();
        if (emergencyOwner != null) finishEmergencyPark();
        if (tickCount % 10 == 0) {
            publishFlightReadout();
            if (!status.isEmpty()) entityData.set(CLEARANCE, hull.clearance(this));
        }
    }

    @Override public AABB getBoundingBoxForCulling() {
        var current = getBoundingBox();
        return previousClientBounds == null ? current : current.minmax(previousClientBounds);
    }

    private static int axis(int keys, int positive, int negative) {
        return ((keys & positive) != 0 ? 1 : 0) - ((keys & negative) != 0 ? 1 : 0);
    }

    private void drive() {
        var pilot = pilot();
        boolean active = pilot != null && !walkingInCabin(pilot) && inputAt >= 0 && level().getGameTime() - inputAt <= 10;
        int motion = active ? keys : 0;
        int forward = axis(motion, NativeVehicleInput.FORWARD, NativeVehicleInput.BACK);
        int strafe = axis(motion, NativeVehicleInput.RIGHT, NativeVehicleInput.LEFT);
        boolean braking = (motion & NativeVehicleInput.BRAKE) != 0;
        int riseInput = (motion & NativeVehicleInput.BRAKE) != 0 ? 1 : 0;
        int descentInput = (motion & NativeVehicleInput.DOWN) != 0 ? 1 : 0;
        double mass = propulsion.mass(this);
        double thrust = propulsion.burn(this, flightPhase == RUNWAY || flightPhase == CRUISE || flightPhase == GLIDING, mass);
        if (!autonavigation.active() && parkedWaypoint != null) parkedWaypoint(null);
        if (autonavigation.tick(braking)) return;
        if (flightPhase >= CRUISE) {
            entityData.set(STEERING, 0F);
            flightKeyboard.advance(active && launchTicks == 0);
            flight(active, flightKeyboard.forward(), flightKeyboard.strafe(), mass, thrust);
            entityData.set(SPEED, (float)speed);
            fallDistance = 0;
            return;
        }

        boolean runway = flightPhase == RUNWAY;
        if (runway && (!active || braking || !onGround() || !FlightEnvelope.canFly(mass, thrust))) {
            setMode(TAXI, NO_FLIGHT);
            runway = false;
        }
        boolean hover = mode() == HOVER;
        boolean boost = hover && (motion & NativeVehicleInput.SPRINT) != 0;
        double push = propulsion.thrusterSpeedShare(this);
        double normalSpeed = hover ? FlightTuning.HOVER_SPEED * Math.max(FlightTuning.MIN_THRUSTER_SPEED_SHARE, Math.sqrt(push))
                * (boost ? FlightTuning.HOVER_SPRINT_MULTIPLIER : 1)
                : Mth.lerp(push, FlightTuning.UNPOWERED_TAXI_SPEED, FlightTuning.TAXI_SPEED);
        double targetSpeed = runway ? FlightTuning.RUNWAY_TAKEOFF_SPEED
                : !hover && braking ? 0 : forward * normalSpeed;
        speed = approach(speed, targetSpeed, runway ? FlightEnvelope.takeoffAcceleration(mass, thrust)
                : !active || !hover && braking ? FlightTuning.BRAKE_DECELERATION : forward == 0 ? FlightTuning.COAST_DECELERATION
                : boost ? FlightTuning.BOOST_ACCELERATION : FlightTuning.DRIVE_ACCELERATION);
        float steering = hover ? 0 : (float)approach(entityData.get(STEERING), strafe, .18);
        entityData.set(STEERING, steering);
        var wheels = hull.taxiWheels(facing());
        float turn = hover ? 2.4F * strafe : wheels.turn(steering, speed);
        if (articulation.active()) {
            driveArticulated(hover, runway, forward, riseInput - descentInput, turn);
            return;
        }
        Vec3 pivot = !hover && onGround() ? wheels.pivot : Vec3.ZERO;
        float oldYaw = getYRot(), yaw = hull.turn(this, oldYaw, turn, pivot);
        Vec3 pivotShift = NativeVehicleHull.pivotShift(facing(), pivot, oldYaw, yaw);
        setYRot(Mth.wrapDegrees(yaw));
        int verticalInput = riseInput - descentInput;
        Vec3 at = position().add(pivotShift);
        Vec3 heading = NativeVehicleHull.rotate(new Vec3(facing().getStepX(), 0, facing().getStepZ()), yaw, 0, facing());
        double dx = heading.x * speed, dz = heading.z * speed;
        double dy = hover ? hoverRise(yaw, verticalInput) : Math.max(-.5, getDeltaMovement().y - .04);
        double movedY = hull.clip(this, at, yaw, dy, Direction.Axis.Y);
        double movedX = hull.clip(this, at.add(0, movedY, 0), yaw, dx, Direction.Axis.X);
        double movedZ = hull.clip(this, at.add(movedX, movedY, 0), yaw, dz, Direction.Axis.Z);
        boolean supported = dy < 0 && movedY != dy
                && NativeVehicleHull.loadedColumns(level(), hull.bounds(at, yaw, 0, 0, facing()).move(0, dy, 0));
        if (supported && (movedX != dx || movedZ != dz)) {
            double up = hull.clip(this, at, yaw, .5, Direction.Axis.Y);
            if (up > .001) {
                double stepX = hull.clip(this, at.add(0, up, 0), yaw, dx, Direction.Axis.X);
                double stepZ = hull.clip(this, at.add(stepX, up, 0), yaw, dz, Direction.Axis.Z);
                double down = hull.clip(this, at.add(stepX, up, stepZ), yaw, -up - .04, Direction.Axis.Y);
                if (stepX * stepX + stepZ * stepZ > movedX * movedX + movedZ * movedZ && down > -up - .04) {
                    movedX = stepX;
                    movedY = up + down;
                    movedZ = stepZ;
                }
            }
        }
        if (movedX != dx || movedZ != dz) speed = 0;
        if (hover && movedY != dy) hoverTarget = at.y + movedY;
        setOnGround(supported);
        setPos(at.x + movedX, at.y + movedY, at.z + movedZ);
        setBoundingBox(makeBoundingBox());
        setDeltaMovement(movedX + pivotShift.x, supported || movedY != dy ? 0 : movedY, movedZ + pivotShift.z);
        if (runway) {
            if (!supported || speed == 0) {
                setMode(TAXI, NO_FLIGHT);
            } else if (speed >= FlightTuning.RUNWAY_TAKEOFF_SPEED && forward < 0) {
                setMode(FLIGHT, CRUISE);
                launchTicks = hull.launchTicks();
            }
        }
        entityData.set(SPEED, (float)speed);
        fallDistance = 0;
    }

    private void driveArticulated(boolean hover, boolean runway, int forward, int verticalInput, float turn) {
        var motion = hull.articulate(this, hover ? .35 : 0);
        var start = motion.start();
        var pivot = articulation.pivot();
        float targetYaw = start.yaw() + turn;
        var shifted = start.position().add(NativeVehicleHull.pivotShift(facing(), pivot, start.yaw(), targetYaw));
        var turning = motion.advance(start, shifted, targetYaw, start.pitch(), start.bank());
        var heading = NativeVehicleHull.rotate(new Vec3(facing().getStepX(), 0, facing().getStepZ()), turning.yaw(), 0, facing());
        double dx = heading.x * speed, dz = heading.z * speed;
        double dy = hover ? hoverRise(turning.yaw(), verticalInput) : Math.max(-.5, getDeltaMovement().y - .04);
        var lowered = moveArticulated(motion, turning, 0, dy, 0);
        boolean supported = dy < 0 && lowered.position().y > turning.position().y + dy + 1e-5 && motion.stopSupported(lowered);
        var alongX = moveArticulated(motion, lowered, dx, 0, 0);
        var settled = moveArticulated(motion, alongX, 0, 0, dz);
        if (hover && settled == start) settled = motion.settle(start);
        if (supported && !matches(settled.position(), turning.position().add(dx, settled.position().y - turning.position().y, dz))) {
            var raised = moveArticulated(motion, turning, 0, .5, 0);
            double rise = raised.position().y - turning.position().y;
            if (rise > .001) {
                var stepX = moveArticulated(motion, raised, dx, 0, 0);
                var stepZ = moveArticulated(motion, stepX, 0, 0, dz);
                var stepped = moveArticulated(motion, stepZ, 0, -rise - .04, 0);
                if (stepped.position().subtract(raised.position()).horizontalDistanceSqr()
                        > settled.position().subtract(turning.position()).horizontalDistanceSqr() + 1e-6
                        && motion.stopSupported(stepped)) settled = stepped;
            }
        }
        var moved = settled.position().subtract(turning.position());
        if (Math.abs(moved.x - dx) > 1e-5 || Math.abs(moved.z - dz) > 1e-5) speed = 0;
        supported = supported && motion.stopSupported(settled);
        if (hover && Math.abs(moved.y - dy) > 1e-5) hoverTarget = settled.position().y;
        setOnGround(supported);
        applyArticulated(motion, settled);
        var delta = settled.position().subtract(start.position());
        setDeltaMovement(delta.x, supported || Math.abs(moved.y - dy) > 1e-5 ? 0 : moved.y, delta.z);
        if (runway) {
            if (!supported || speed == 0) setMode(TAXI, NO_FLIGHT);
            else if (speed >= FlightTuning.RUNWAY_TAKEOFF_SPEED && forward < 0) {
                setMode(FLIGHT, CRUISE);
                launchTicks = hull.launchTicks();
            }
        }
        entityData.set(SPEED, (float)speed);
        fallDistance = 0;
    }

    private static boolean matches(Vec3 first, Vec3 second) {
        return first.distanceToSqr(second) < 1e-10;
    }

    private static NativeVehicleHull.ArticulatedMove.Pose moveArticulated(NativeVehicleHull.ArticulatedMove motion,
            NativeVehicleHull.ArticulatedMove.Pose from, double x, double y, double z) {
        return motion.advance(from, from.position().add(x, y, z), from.yaw(), from.pitch(), from.bank());
    }

    private void applyArticulated(NativeVehicleHull.ArticulatedMove motion, NativeVehicleHull.ArticulatedMove.Pose pose) {
        motion.commit(pose);
        setYRot(Mth.wrapDegrees(pose.yaw()));
        entityData.set(PITCH, pose.pitch());
        entityData.set(BANK, pose.bank());
        setPos(pose.position().x, pose.position().y, pose.position().z);
        setBoundingBox(makeBoundingBox());
        entityData.set(JOINT_POSES, articulation.network());
    }

    void brakeAutonavigation() {
        speed = 0;
        setDeltaMovement(Vec3.ZERO);
        entityData.set(SPEED, 0F);
        entityData.set(STEERING, 0F);
    }

    boolean followAutonavigation(BlockPos rack, Vec3 leg, Vec3 lookAhead) {
        double distance = leg.horizontalDistance();
        if (distance < 1e-8) return true;
        var heading = lookAhead.horizontalDistanceSqr() > 1e-9 ? lookAhead : leg;
        var forward = facing();
        float desired = (float)Math.toDegrees(Math.atan2(heading.z, heading.x) - Math.atan2(forward.getStepZ(), forward.getStepX()));
        float oldYaw = getYRot();
        Vec3 pivot = new Vec3(rack.getX(), 0, rack.getZ());
        float turn = Mth.clamp(Mth.wrapDegrees(desired - oldYaw), -3, 3);
        if (articulation.active()) return followArticulated(leg, distance, pivot, oldYaw + turn);
        float yaw = hull.turn(this, oldYaw, turn, pivot);
        double travel = Math.min(distance, .12 * Math.max(.25, Math.cos(Math.toRadians(Mth.wrapDegrees(desired - yaw)))));
        Vec3 offset = NativeVehicleHull.pivotShift(forward, pivot, oldYaw, yaw);
        var at = position().add(offset);
        var proposed = leg.scale(travel / distance);
        double dx = hull.clip(this, at, yaw, proposed.x, Direction.Axis.X);
        double dz = hull.clip(this, at.add(dx, 0, 0), yaw, proposed.z, Direction.Axis.Z);
        var next = at.add(dx, 0, dz);
        if (Math.abs(dx - proposed.x) > 1e-6 || Math.abs(dz - proposed.z) > 1e-6
                || mode() == TAXI && hull.clip(this, next, yaw, -.04, Direction.Axis.Y) == -.04 || turn != 0 && yaw == oldYaw) {
            brakeAutonavigation();
            return false;
        }
        setYRot(Mth.wrapDegrees(yaw));
        setPos(next.x, next.y, next.z);
        setBoundingBox(makeBoundingBox());
        setDeltaMovement(offset.add(dx, 0, dz));
        entityData.set(STEERING, 0F);
        speed = travel;
        entityData.set(SPEED, (float)speed);
        fallDistance = 0;
        return true;
    }

    private boolean followArticulated(Vec3 leg, double distance, Vec3 pivot, float yaw) {
        var motion = hull.articulate(this, mode() == HOVER ? .35 : 0);
        var start = motion.start();
        var point = start.position().add(NativeVehicleHull.pivotShift(facing(), pivot, start.yaw(), yaw));
        var turned = motion.advance(start, point, yaw, 0, 0);
        double travel = Math.min(distance, .12);
        var direction = leg.scale(travel / distance);
        var end = moveArticulated(motion, turned, direction.x, 0, direction.z);
        if (Math.abs(Mth.wrapDegrees(yaw - turned.yaw())) > .001
                || !matches(end.position(), turned.position().add(direction.x, 0, direction.z))
                || mode() == TAXI && !motion.stopSupported(end)) {
            brakeAutonavigation();
            return false;
        }
        applyArticulated(motion, end);
        setDeltaMovement(end.position().subtract(start.position()));
        entityData.set(STEERING, 0F);
        speed = travel;
        entityData.set(SPEED, (float)speed);
        fallDistance = 0;
        return true;
    }

    private double advanceVertical(double amount, double airborne) {
        if (!articulation.active()) return hull.clip(this, position(), getYRot(), amount, Direction.Axis.Y);
        var motion = hull.articulate(this, airborne);
        var start = motion.start();
        var end = moveArticulated(motion, start, 0, amount, 0);
        motion.commit(end);
        entityData.set(JOINT_POSES, articulation.network());
        return end.position().y - start.position().y;
    }

    enum WaypointMode { READY, MOVING, BLOCKED }

    WaypointMode waypointMode(boolean hover, double altitude) {
        if (flightPhase != NO_FLIGHT) return WaypointMode.BLOCKED;
        if (!hover && mode() == TAXI) return onGround() ? WaypointMode.READY : WaypointMode.BLOCKED;
        if (hover) {
            if (!propulsion.canHover(this) || altitude > hull.ceiling(this, getYRot(), 0, 0)
                    || altitude < level().getMinBuildHeight() + 1) return WaypointMode.BLOCKED;
            if (mode() == TAXI) finishFlight(HOVER);
            hoverTarget = altitude;
            if (Math.abs(getY() - altitude) < .001) {
                brakeAutonavigation();
                setOnGround(hull.groundWithin(this, .002));
                return WaypointMode.READY;
            }
        } else if (hull.groundWithin(this, .002)) {
            setOnGround(true);
            finishFlight(TAXI);
            return WaypointMode.READY;
        }
        double move = hover ? hoverRise(getYRot(), 0) : -.24;
        if (hover && Math.abs(move) > Math.abs(altitude - getY())) move = altitude - getY();
        double clipped = advanceVertical(move, hover ? .35 : 0);
        brakeAutonavigation();
        if (Math.abs(clipped) < 1e-8) return WaypointMode.BLOCKED;
        setPos(getX(), getY() + clipped, getZ());
        setBoundingBox(makeBoundingBox());
        setDeltaMovement(0, clipped, 0);
        setOnGround(false);
        fallDistance = 0;
        return WaypointMode.MOVING;
    }

    private double hoverRise(float yaw, int verticalInput) {
        double floor = level().getMinBuildHeight() + 1, ceiling = hull.ceiling(this, yaw, 0, 0);
        double capacity = propulsion.hoverCapacity();
        double load = capacity > 0 ? Math.min(1, propulsion.grossMass(this) / capacity) : 1;
        double acceleration = FlightTuning.HOVER_VERTICAL_ACCELERATION_MIN
                + FlightTuning.HOVER_VERTICAL_ACCELERATION_RANGE * (1 - load);
        if (verticalInput != 0) hoverTarget = verticalInput > 0 ? ceiling : floor;
        hoverTarget = Mth.clamp(hoverTarget, floor, ceiling);
        double delta = hoverTarget - getY(), distance = Math.abs(delta);
        int ticks = Math.max(1, (int)Math.ceil((Math.sqrt(1 + 8 * distance / acceleration) - 1) * .5));
        double targetSpeed = Math.min(FlightTuning.HOVER_VERTICAL_SPEED, distance / ticks + acceleration * (ticks - 1) * .5);
        double rise = Mth.clamp(approach(getDeltaMovement().y, Math.copySign(targetSpeed, delta), acceleration),
                Math.min(0, floor - getY()), Math.max(0, ceiling - getY()));
        if (verticalInput != 0) {
            int stopTicks = (int)Math.ceil(Math.abs(rise) / acceleration);
            double stoppingDistance = stopTicks * (Math.abs(rise) - acceleration * (stopTicks - 1) * .5);
            hoverTarget = Mth.clamp(getY() + Math.copySign(stoppingDistance, rise), floor, ceiling);
        }
        return rise;
    }

    private void setMode(int mode, int phase) {
        if (phase != NO_FLIGHT && autonavigation != null && autonavigation.active()) autonavigation.stop(NativeVehicleAutonavigation.Status.OFF);
        flightPhase = phase;
        flightKeyboard.clear();
        entityData.set(MODE, (byte)mode);
        if (mode != FLIGHT) cabin.clear();
    }

    boolean assembleHover() {
        if (!hasHoverLift()) return false;
        finishFlight(HOVER);
        return true;
    }

    private void requestMode(ServerPlayer rider, int mode) {
        if (rider != pilot() || mode == mode() || emergencyOwner != null) return;
        if (mode == FLIGHT) {
            double available = propulsion.thrust(this, true);
            if (available == 0) {
                notifyPilot(rider, propulsion.hasMaxwell() ? "Fuel and enable the Maxwell Drive before selecting Flight."
                        : "Flight requires a Maxwell Drive or Vehicle Thrusters.");
                return;
            }
            if (!FlightEnvelope.canFly(propulsion.mass(this), available)) {
                notifyPilot(rider, "Effective weight exceeds the available takeoff limit.");
                return;
            }
            if (mode() == TAXI && !onGround()) { notifyPilot(rider, "Takeoff requires a runway."); return; }
            speed = Math.max(0, speed);
            launchTicks = 0;
            keys = 0;
            setMode(FLIGHT, mode() == HOVER ? CRUISE : RUNWAY);
            return;
        }
        if (mode == HOVER && !propulsion.canHover(this)) {
            double mass = propulsion.grossMass(this), capacity = propulsion.hoverCapacity();
            notifyPilot(rider, mass > capacity && capacity > 0
                    ? String.format(java.util.Locale.ROOT, "Hover lift supports %d weight units. This craft weighs %.1f.", (int)capacity, mass)
                    : !sectionLift() ? "Hover requires three lift blocks in each connected Coupler section and a Vehicle Thruster."
                    : "Hover requires three lift blocks and a Vehicle Thruster.");
            return;
        }
        if (flightPhase >= CRUISE) {
            flightPhase = mode == HOVER ? hoverRecoveryPhase() : LANDING;
            return;
        }
        if (mode == TAXI && mode() == HOVER && !hull.groundWithin(this, 3)) {
            notifyPilot(rider, "Descend within three blocks of solid ground before selecting Taxi.");
            return;
        }
        if (autonavigation.active()) autonavigation.stop(NativeVehicleAutonavigation.Status.OFF);
        finishFlight(mode);
    }

    boolean mayEmergencyPark(ServerPlayer actor) {
        return showsEmergencyPark(actor) && actor.getUUID().equals(owner) && NativeVehicleMenu.near(actor, this)
                && !NativeVehicleTransfer.escrowed(this)
                && (getPassengers().isEmpty() || getPassengers().size() == 1 && getFirstPassenger() == actor);
    }

    boolean requestEmergencyPark(ServerPlayer actor) {
        if (!mayEmergencyPark(actor)) {
            notifyPilot(actor, "Emergency Park requires the vehicle owner, Creative Mode and the Configurizer.");
            return false;
        }
        if (autonavigation != null && autonavigation.active()) {
            autonavigation.stop(NativeVehicleAutonavigation.Status.OFF);
            publishAutonavigation();
        }
        emergencyOwner = actor.getUUID();
        emergencyDeadline = level().getGameTime() + 1200;
        keys = 0;
        flightKeyboard.clear();
        inputAt = Long.MIN_VALUE;
        speed = 0;
        if (mode() != TAXI) setMode(FLIGHT, LANDING);
        notifyPilot(actor, "Preparing Emergency Park.");
        return true;
    }

    private void finishEmergencyPark() {
        var world = (ServerLevel)level();
        var actor = world.getServer().getPlayerList().getPlayer(emergencyOwner);
        if (actor == null || !actor.isAlive() || actor.level() != world || !showsEmergencyPark(actor)
                || world.getGameTime() >= emergencyDeadline || getBoundingBox().distanceToSqr(actor.getEyePosition()) > 64) {
            emergencyOwner = null;
            if (actor != null) notifyPilot(actor, "Emergency Park canceled. The vehicle remains assembled.");
            return;
        }
        if (mode() != TAXI || !onGround() || Math.abs(speed) > .001) return;
        emergencyOwner = null;
        float yaw = getYRot();
        float turn = Mth.wrapDegrees(Math.round(yaw / 90F) * 90 - yaw);
        float accepted = hull.turn(this, yaw, turn);
        if (Math.abs(Mth.wrapDegrees(accepted - yaw - turn)) > .001) {
            notifyPilot(actor, "Emergency Park needs room to align the hull with the block grid.");
            return;
        }
        setYRot(Mth.wrapDegrees(accepted));
        setBoundingBox(makeBoundingBox());
        if (actor.getVehicle() == this) actor.stopRiding();
        NativeVehicleTransfer.park(actor, this);
    }

    private static void notifyPilot(ServerPlayer rider, String message) {
        rider.displayClientMessage(Component.literal(message), true);
    }

    private void flight(boolean active, int forward, int strafe, double mass, double thrust) {
        if (flightPhase == CRUISE && (!FlightEnvelope.canFly(mass, thrust) || pilot() == null))
            flightPhase = propulsion.canHover(this) ? hoverRecoveryPhase() : pilot() == null ? LANDING : GLIDING;
        if (flightPhase == GLIDING) {
            if (pilot() == null) flightPhase = LANDING;
            else if (FlightEnvelope.canFly(mass, thrust)) flightPhase = CRUISE;
            else {
                glide();
                return;
            }
        }
        double altitude = flightAltitude();
        double ceiling = propulsion.ceiling(mass, thrust);
        boolean thrusterOnly = thrust <= propulsion.thrusterThrust();
        boolean geographicallyPowered = cruise.allowsTransit() && !thrusterOnly;
        if (!geographicallyPowered) ceiling = Math.min(ceiling, highFlight() ? FlightEnvelope.REENTRY_ALTITUDE
                : hull.ceiling(this, getYRot(), hullPitch(), hullBank()));
        if (flightPhase >= LANDING || altitude > ceiling + .02) {
            flightDescent(ceiling);
            return;
        }
        double response = FlightEnvelope.response(mass, thrust);
        setOnGround(false);
        boolean launching = launchTicks > 0;
        rollRate = AircraftAttitude.rollRate(rollRate, active && !launching ? strafe : 0, response);
        float bank = AircraftAttitude.bank(hullBank(), rollRate);
        if(canHoldSpeed() && headingHoldSetting()>0 && !launching){
            if(active && strafe!=0) entityData.set(HEADING_HOLD,-headingHoldSetting());
            else bank=FlightHeadingHold.bank(headingHoldSetting(),compassHeading(),hullBank());
        }
        double roll = Math.toRadians(bank);
        elevatorRate = AircraftAttitude.elevatorRate(elevatorRate, active && !launching
                ? -forward * (float)(FlightTuning.PITCH_RATE + FlightTuning.PITCH_RATE_PER_RESPONSE * response) : 0);
        float pitch = AircraftAttitude.pitch(hullPitch(), (float)(elevatorRate * Math.cos(roll)));
        float yaw = getYRot() + AircraftAttitude.coordinatedTurn(roll, response) + (float)(elevatorRate * Math.sin(roll));
        if (walkingInCabin(pilot())) {
            pitch = (float) approach(hullPitch(), 0, 2.25);
            bank = AircraftAttitude.levelBank(hullBank());
            roll = Math.toRadians(bank);
            yaw = getYRot();
            rollRate = elevatorRate = 0;
        }
        if (launching) {
            pitch = launchTicks <= 2 ? 3 : 0;
            bank = 0;
            yaw = getYRot();
            launchTicks--;
        }
        double targetSpeed = FlightEnvelope.reserveCruiseSpeed(altitude, mass, thrust);
        if (thrusterOnly) targetSpeed = Math.min(targetSpeed, FlightTuning.THRUSTER_ONLY_MAX_SPEED);
        boolean approaching = false;
        if (!highFlight() && cruise.allowsTransit() && altitude < FlightEnvelope.WORLD_CEILING) {
            float clearance = hull.clearance(this, 2 * FlightTuning.APPROACH_CEILING);
            approachClearance = FlightEnvelope.smoothClearance(approachClearance,
                    clearance >= 0 ? clearance : Double.POSITIVE_INFINITY);
            double approachSpeed = FlightEnvelope.approachSpeed(targetSpeed, approachClearance, launching
                    || getDeltaMovement().y > .05 && pitch > 2, hull.length(facing()));
            approaching = approachSpeed < targetSpeed;
            targetSpeed = approachSpeed;
        } else {
            approachClearance = Double.NaN;
        }
        if (canHoldSpeed()) targetSpeed = FlightSpeedHold.limit(targetSpeed, speedHoldSetting());
        double acceleration = FlightEnvelope.acceleration(mass, thrust) * AircraftAttitude.propulsion(pitch) * (1 + targetSpeed / 10);
        double deceleration = Math.min(FlightTuning.MAX_FLIGHT_DECELERATION,
                FlightTuning.FLIGHT_DECELERATION + Math.max(0, speed - targetSpeed) * FlightTuning.FLIGHT_DECELERATION_PER_EXCESS);
        if (approaching) deceleration = Math.max(deceleration, FlightTuning.APPROACH_DECELERATION);
        speed = approach(speed, targetSpeed, speed <= targetSpeed ? acceleration : deceleration);
        if (!launching && highFlight()) {
            double drop = AircraftAttitude.bankSink(roll, speed) - Math.sin(Math.toRadians(pitch)) * speed;
            speed = FlightEnvelope.descentSpeed(speed, altitude, drop);
        }
        var movement = NativeVehicleHull.rotate(new Vec3(facing().getStepX() * speed, 0, facing().getStepZ() * speed),
                yaw, pitch, facing());
        if (!geographicallyPowered) ceiling = Math.min(ceiling, hull.ceiling(this, yaw, pitch, bank));
        double vertical = launching ? FlightTuning.LAUNCH_CLIMB_SPEED : movement.y - AircraftAttitude.bankSink(roll, speed);
        double rise = FlightEnvelope.sustainableClimb(vertical, ceiling - altitude);
        if (!flightMove(new Vec3(movement.x, rise, movement.z), yaw, pitch, bank, geographicallyPowered)) {
            flightPhase = propulsion.canHover(this) ? hoverRecoveryPhase() : LANDING;
            speed = 0;
            setDeltaMovement(Vec3.ZERO);
        }
    }

    private boolean flightMove(Vec3 travel, float yaw, float pitch, float bank, boolean enterCruise) {
        boolean highFlight = cruise.active();
        if (!highFlight && articulation.active()) {
            var step = hull.articulate(this, .35);
            var start = step.start();
            var end = step.advance(start, start.position().add(travel), yaw, pitch, bank);
            if (!matches(end.position(), start.position().add(travel)) || Math.abs(Mth.wrapDegrees(end.yaw() - yaw)) > .001
                    || Math.abs(end.pitch() - pitch) > .001 || Math.abs(Mth.wrapDegrees(end.bank() - bank)) > .001) return false;
            applyArticulated(step, end);
            setDeltaMovement(travel);
            if (enterCruise && travel.y > 0 && getY() > FlightEnvelope.WORLD_CEILING) cruise.enter();
            return true;
        }
        if (!highFlight) {
            var contact = hull.flightContact(this, yaw, pitch, bank, travel);
            if (contact == NativeVehicleHull.FlightContact.OBSTRUCTION) return false;
            if (contact == NativeVehicleHull.FlightContact.WHEEL) {
                // Let the wheels skim the runway without penetrating the surface or dropping Flight.
                // A wheel that meets a vertical obstacle must wait for a clear heading.
                var tangent = new Vec3(travel.x, Math.max(0, travel.y), travel.z);
                pitch = hullPitch();
                bank = hullBank();
                if (hull.flightContact(this, yaw, pitch, bank, tangent) != NativeVehicleHull.FlightContact.CLEAR) {
                    setDeltaMovement(Vec3.ZERO);
                    return true;
                }
                travel = tangent;
            }
        }
        setYRot(Mth.wrapDegrees(yaw));
        entityData.set(PITCH, pitch);
        entityData.set(BANK, bank);
        if (highFlight) {
            setBoundingBox(makeBoundingBox());
            cruise.move(travel);
        } else {
            setPos(getX() + travel.x, getY() + travel.y, getZ() + travel.z);
            setBoundingBox(makeBoundingBox());
            if (enterCruise && travel.y > 0 && getY() > FlightEnvelope.WORLD_CEILING) cruise.enter();
        }
        setDeltaMovement(travel);
        return true;
    }

    private int hoverRecoveryPhase() {
        return cruise.active() ? CRUISE_RETURN_HOVER : RETURN_HOVER;
    }

    private void flightDescent(double ceiling) {
        elevatorRate = rollRate = 0;
        approachClearance = Double.NaN;
        boolean landing = flightPhase == LANDING;
        boolean cruiseRecovery = flightPhase == CRUISE_RETURN_HOVER;
        boolean resumeHover = cruiseRecovery || flightPhase == RETURN_HOVER;
        float bank = AircraftAttitude.levelBank(hullBank());
        if (cruise.active() && landing && ceiling == 0 && emergencyOwner == null && pilot() != null) {
            flightPhase = GLIDING;
            glide();
            return;
        }
        speed = approach(speed, 0, Math.max(.09, speed / 15));
        float pitch = (float)approach(hullPitch(), 0, 1.5);
        if (cruise.active()) {
            double target = landing || resumeHover ? FlightEnvelope.REENTRY_ALTITUDE : ceiling;
            double descent = Math.max(-Math.min(3, .26 + flightAltitude() / 3500), target - flightAltitude());
            flightMove(new Vec3(0, Math.min(0, descent), 0), getYRot(), pitch, bank, false);
            return;
        }
        boolean level = hullPitch() == 0 && hullBank() == 0;
        if (!level) {
            if (flightMove(Vec3.ZERO, getYRot(), pitch, bank, false)
                    || flightMove(new Vec3(0, .12, 0), getYRot(), pitch, bank, false)) return;
        }
        double target = cruiseRecovery ? FlightEnvelope.REENTRY_ALTITUDE : resumeHover ? getY() : ceiling;
        if (resumeHover && level && getY() <= target + .01) { finishFlight(HOVER); return; }
        double descent = landing || resumeHover && !level ? -.24 : Mth.clamp(target - getY(), -.24, 0);
        double accepted = advanceVertical(descent, 0);
        if (accepted != 0) {
            setPos(getX(), getY() + accepted, getZ());
            setBoundingBox(makeBoundingBox());
            setDeltaMovement(0, accepted, 0);
            return;
        }
        boolean grounded = descent < 0 && hull.groundWithin(this, .002);
        setOnGround(grounded);
        setDeltaMovement(Vec3.ZERO);
        if (grounded && (landing || resumeHover)) finishFlight(resumeHover ? HOVER : TAXI);
    }

    private void glide() {
        rollRate = elevatorRate = 0;
        float bank = AircraftAttitude.levelBank(hullBank());
        double length = hull.length(facing());
        double flareHeight = AircraftAttitude.flareHeight(length, -getDeltaMovement().y);
        float clearance = highFlight() ? -1 : hull.clearance(this, flareHeight + 1);
        boolean flare = clearance >= 0 && clearance <= flareHeight;
        float pitch = flare ? AircraftAttitude.flarePitch(hullPitch(), length)
                : AircraftAttitude.recoveryPitch(hullPitch(), hullPitch(), 0, true);
        double target = FlightTuning.GLIDE_SPEED + Math.min(FlightTuning.GLIDE_DIVE_MAX_GAIN,
                Math.max(0, -pitch) * FlightTuning.GLIDE_DIVE_GAIN_PER_DEGREE);
        double deceleration = Math.min(FlightTuning.MAX_FLIGHT_DECELERATION,
                FlightTuning.FLIGHT_DECELERATION + Math.max(0, speed - target) * FlightTuning.FLIGHT_DECELERATION_PER_EXCESS);
        if (flare) {
            target = Math.min(Math.max(speed, target), FlightEnvelope.landingSpeed(length));
            deceleration = Math.max(deceleration, FlightTuning.APPROACH_DECELERATION);
        }
        speed = approach(speed, target, speed < target ? FlightTuning.GLIDE_ACCELERATION : deceleration);
        double drop = AircraftAttitude.bankSink(Math.toRadians(bank), speed) - Math.sin(Math.toRadians(pitch)) * speed;
        speed = FlightEnvelope.descentSpeed(speed, flightAltitude(), Math.max(.06, drop));
        var travel = NativeVehicleHull.rotate(new Vec3(facing().getStepX() * speed, 0, facing().getStepZ() * speed),
                getYRot(), pitch, facing());
        var step = new Vec3(travel.x, Math.min(-.06, travel.y - AircraftAttitude.bankSink(Math.toRadians(bank), speed)), travel.z);
        if (!highFlight() && !articulation.active()
                && hull.flightContact(this, getYRot(), pitch, bank, step) == NativeVehicleHull.FlightContact.WHEEL) {
            // Check level clearance and forward roll before settling onto the runway.
            if (Math.abs(hullBank()) < 12 && Math.abs(hullPitch()) < 18
                    && hull.flightContact(this, getYRot(), 0, 0, new Vec3(step.x, 0, step.z)) == NativeVehicleHull.FlightContact.CLEAR
                    && flightMove(Vec3.ZERO, getYRot(), 0, 0, false) && hullPitch() == 0 && hullBank() == 0) {
                double reach = Math.min(1.5, Math.max(0, getBoundingBox().minY - level().getMinBuildHeight()));
                double settle = hull.clip(this, position(), getYRot(), -reach, Direction.Axis.Y);
                if (settle > -reach && hull.supportedPose(this, position().add(0, settle, 0), getYRot())) {
                    double rollout = step.horizontalDistance();
                    setPos(getX(), getY() + settle, getZ());
                    finishFlight(TAXI);
                    speed = rollout;
                    setOnGround(true);
                    return;
                }
            }
            flightPhase = LANDING;
        } else if (!flightMove(step, getYRot(), pitch, bank, false)) {
            flightPhase = LANDING;
        }
    }

    private void finishFlight(int nextMode) {
        setMode(nextMode, NO_FLIGHT);
        entityData.set(PITCH, 0F);
        entityData.set(BANK, 0F);
        hoverTarget = getY();
        speed = 0;
        launchTicks = 0;
        keys = 0;
        setDeltaMovement(Vec3.ZERO);
    }

    private static double approach(double value, double target, double amount) {
        return value + Mth.clamp(target - value, -amount, amount);
    }

    @Override public void lerpTo(double x, double y, double z, float yaw, float pitch, int ticks) {
        if (distanceToSqr(x, y, z) > 16384) {
            super.lerpTo(x, y, z, yaw, pitch, ticks);
            setOldPosAndRot();
            previousClientPitch = clientPitch = hullPitch();
            previousClientBank = clientBank = hullBank();
            interpolation = 0;
            return;
        }
        target = new Vec3(x, y, z);
        targetYaw = yaw;
        interpolation = Math.max(1, ticks);
    }

    private void tickInterpolation() {
        if (interpolation == 0) return;
        Vec3 point = position().lerp(target, 1D / interpolation);
        setYRot(Mth.rotLerp(1F / interpolation, getYRot(), targetYaw));
        setPos(point.x, point.y, point.z);
        setBoundingBox(makeBoundingBox());
        interpolation--;
    }

    @Override public double lerpTargetX() { return interpolation > 0 ? target.x : getX(); }
    @Override public double lerpTargetY() { return interpolation > 0 ? target.y : getY(); }
    @Override public double lerpTargetZ() { return interpolation > 0 ? target.z : getZ(); }
    @Override public float lerpTargetYRot() { return interpolation > 0 ? targetYaw : getYRot(); }

    @Override public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        buffer.writeNbt(visualTag);
    }

    @Override public void readSpawnData(RegistryFriendlyByteBuf buffer) {
        try {
            if (!(buffer.readNbt(NbtAccounter.create(NativeVehicleVisual.MAX_BYTES)) instanceof CompoundTag tag) || buffer.isReadable()) return;
            var appearance = NativeVehicleVisual.read(tag, buffer.registryAccess());
            var states = new LinkedHashMap<BlockPos, BlockState>();
            var engines = new HashSet<BlockPos>();
            var apus = new HashSet<BlockPos>();
            var capacities = new HashMap<BlockPos, Integer>();
            var customCollision=new HashMap<BlockPos,List<AABB>>();
            var glassPanels=new HashMap<BlockPos,NativeGlassDisplay.Panel>();
            var seatSettings = new HashMap<BlockPos, CompoundTag>();
            var arms = new HashMap<BlockPos, NativeGearEntity>();
            var payloads = new HashSet<BlockPos>();
            for (var cell : appearance.cells()) {
                states.put(cell.pos(), cell.state());
                if (cell.state().getBlock() instanceof NativeGearBlock block) {
                    var data = cell.appearance();
                    if (data.getBoolean("GearController") && block.newBlockEntity(cell.pos(),cell.state()) instanceof NativeGearEntity arm) {
                        arm.loadWithComponents(data, buffer.registryAccess());
                        arm.loadCarriedView(data, buffer.registryAccess());
                        arms.put(cell.pos(), arm);
                        if (arm.payloadView() != null) payloads.add(cell.pos());
                    }
                }
                if (NativeCarriedSeat.root(cell.state())) seatSettings.put(cell.pos(), cell.appearance());
                if (cell.state().getBlock() instanceof NativeScreenBlock screen && screen.family()==ScreenFamily.DIAGONAL)
                    addShallowScreen(cell.pos(),cell.state(),cell.appearance(),screen,customCollision);
                if(NativeGlassDisplay.block(cell.state()))addGlass(cell.pos(),cell.state(),cell.appearance(),customCollision,glassPanels);
                var block = cell.state().getBlock();
                if (block instanceof NativeApuBlock) apus.add(cell.pos());
                if (block instanceof com.vandorlabs.neoforge.builders.NativeBuilderPartBlock) engines.add(cell.pos());
                else if (block instanceof NativeBuilderCoreBlock core && core.design.drive() == NativeDriveDesign.LONGBURN) {
                    engines.add(cell.pos());
                    int width = com.vandorlabs.neoforge.builders.NativeBuilderFormation.width(core.design, cell.appearance());
                    capacities.put(cell.pos(), MaxwellEngine.tankCapacity(width));
                }
            }
            clientApuCells = Set.copyOf(apus);
            clientEngineCells = Set.copyOf(engines);
            clientEngineCapacities = Map.copyOf(capacities);
            var topology = NativeVehicleArticulation.fromLayout(states, tag.getCompound(NativeVehicleArticulation.LAYOUT));
            seats = NativeVehicleSeats.build(states, seatSettings, customCollision, topology.drivenCells());
            mechanisms = NativeVehicleMechanisms.client(appearance, buffer.registryAccess(), level().getGameTime());
            mechanisms.receive(entityData.get(DOOR_POSES), level().getGameTime());
            hull = new NativeVehicleHull(states, mechanisms::collision, customCollision,
                    NativeVehicleCanopies.ownedCollision(appearance.canopies()), topology);
            articulation = topology;
            articulation.receive(entityData.get(JOINT_POSES), true);
            var panels = new java.util.ArrayList<NativeVehicleStatus.Panel>();
            for (var cell : appearance.cells()) panels.addAll(NativeVehicleStatus.panels(cell.pos(), cell.state(), cell.appearance()));
            status = List.copyOf(panels);
            this.glassPanels=Map.copyOf(glassPanels);
            visualArms = Map.copyOf(arms);
            visualPayloadRoots = Set.copyOf(payloads);
            visual = appearance;
            meters = NativeVehicleMeters.client(appearance);
            meters.receive(entityData.get(METER_LEVELS));
            setBoundingBox(makeBoundingBox());
        } catch (RuntimeException invalidAppearance) {
            hull = null;
            visualArms = Map.of();
            visualPayloadRoots = Set.of();
            visual = null;
        }
    }

    public record SavedVehicle(NativeTransferSnapshot snapshot, BlockPos pilot, Direction facing, UUID owner,
                               int mode, double speed, double hoverTarget, float pitch, float bank, int flightPhase, int launchTicks,
                               NativeVehicleCruise.Route route, CompoundTag seatAssignments, CompoundTag cabin, int speedHold, int headingHold,
                               NativeVehicleArticulation articulation) {}

    public static SavedVehicle readSavedVehicle(CompoundTag entityTag, HolderLookup.Provider registries) {
        if (!(entityTag.get(SAVE_KEY) instanceof CompoundTag data) || !VEHICLE_FIELDS.containsAll(data.getAllKeys())
                || !data.contains("Schema", Tag.TAG_INT)
                || data.getInt("Schema") != SCHEMA || !data.contains("Blocks", Tag.TAG_COMPOUND)
                || !data.contains("Pilot", Tag.TAG_LONG) || !data.contains("Facing", Tag.TAG_INT)
                || !data.contains("Mode", Tag.TAG_BYTE) || !data.contains("Speed", Tag.TAG_DOUBLE)
                || !data.contains("HoverTarget", Tag.TAG_DOUBLE) || !data.contains("Pitch", Tag.TAG_FLOAT)
                || data.contains("Owner") && !data.hasUUID("Owner")
                || data.contains("HeadingHold") && !data.contains("HeadingHold", Tag.TAG_INT)
                || data.contains("SpeedHold") && !data.contains("SpeedHold", Tag.TAG_INT)
                || data.contains("Autonavigation") && !data.contains("Autonavigation", Tag.TAG_COMPOUND)) {
            throw new IllegalArgumentException("Unsupported native vehicle snapshot");
        }
        int face = data.getInt("Facing");
        int mode = data.getByte("Mode");
        double speed = data.getDouble("Speed"), hoverTarget = data.getDouble("HoverTarget");
        float pitch = data.getFloat("Pitch");
        float bank = data.getFloat("Bank");
        int phase = data.getByte("FlightPhase"), launch = data.getByte("LaunchTicks");
        var route = NativeVehicleCruise.Route.read(data);
        if (face < 2 || face > 5 || mode < TAXI || mode > FLIGHT || !Double.isFinite(speed)
                || Math.abs(speed) > 75 // Maximum encodable airspeed in previously released snapshots.
                || !Double.isFinite(hoverTarget) || !AircraftAttitude.validPitch(pitch) || !AircraftAttitude.validBank(bank)
                || data.contains("Bank") && !data.contains("Bank", Tag.TAG_FLOAT)
                || mode != FLIGHT && (phase != NO_FLIGHT || pitch != 0 || bank != 0 || launch != 0 || route != null)
                || data.contains("PilotAssignment") && !data.hasUUID("PilotAssignment")
                || mode == FLIGHT && (phase < RUNWAY || phase > GLIDING || speed < 0 || launch < 0 || launch > 64)
                || route != null && phase == RUNWAY
                || data.contains("FlightPhase") && !data.contains("FlightPhase", Tag.TAG_BYTE)
                || data.contains("LaunchTicks") && !data.contains("LaunchTicks", Tag.TAG_BYTE)) {
            throw new IllegalArgumentException("Invalid native vehicle pose");
        }
        if(mode==FLIGHT)speed=Math.min(speed,FlightEnvelope.MAX_CRUISE_SPEED);
        var blocks = NativeTransferSnapshot.read(registries, data.getCompound("Blocks"), NativeVehicleStructure.LIMITS, tag -> Map.of());
        var pilot = BlockPos.of(data.getLong("Pilot"));
        var facing = Direction.from3DDataValue(face);
        NativeVehicleStructure.validate(blocks, pilot, facing, registries);
        var articulation = NativeVehicleArticulation.build(blocks);
        articulation.restore(data.get(NativeVehicleArticulation.POSE));
        var seatRoots = new HashSet<BlockPos>();
        for (var cell : blocks.cells()) if (NativeCarriedSeat.root(cell.state)) seatRoots.add(cell.pos);
        var assignments = NativeVehicleSeats.readAssignments(data, pilot, seatRoots);
        var cabin = NativeFlightCabin.read(data, assignments, mode == FLIGHT && phase >= CRUISE);
        return new SavedVehicle(blocks, pilot, facing, data.hasUUID("Owner") ? data.getUUID("Owner") : null, mode, speed, hoverTarget, pitch, bank, phase, launch, route,
                assignments, cabin, FlightSpeedHold.stored(data.getInt("SpeedHold")), FlightHeadingHold.stored(data.getInt("HeadingHold")), articulation);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        NativeVehicleObservers.removeCruise(this);
        if (resources != null) resources.closeOutputs();
        retained = new CompoundTag();
        for (String key : tag.getAllKeys()) {
            if (!ENTITY_FIELDS.contains(key)) retained.put(key, tag.get(key).copy());
        }
        entityData.set(READY, false);
        entityData.set(HEADING_HOLD, 0);
        entityData.set(SPEED_HOLD, 0);
        entityData.set(SPEED_HOLD_READY, false);
        entityData.set(AUTONAVIGATION, -1);
        autonavigation = null;
        snapshot = null;
        seats = NativeVehicleSeats.EMPTY;
        entityData.set(SEAT_ASSIGNMENTS, new CompoundTag());
        cabin.clear();
        awaitingPilotUntil = Long.MIN_VALUE;
        hull = null;
        articulation = null;
        propulsion = null;
        resources = null;
        visual = null;
        visualTag = null;
        status = List.of();
        try {
            var saved = readSavedVehicle(tag, level().registryAccess());
            install(saved.snapshot, saved.pilot, saved.facing, saved.articulation);
            owner = saved.owner;
            speed = saved.speed;
            hoverTarget = saved.hoverTarget;
            launchTicks = saved.launchTicks;
            setMode(saved.mode, saved.route != null && saved.flightPhase == RETURN_HOVER ? CRUISE_RETURN_HOVER : saved.flightPhase);
            if (hasSpeedModule()) entityData.set(HEADING_HOLD,saved.headingHold);
            if (hasSpeedModule()) entityData.set(SPEED_HOLD, saved.speedHold);
            publishSpeedHold();
            if (mode() == TAXI || mode() == HOVER) autonavigation.load(tag.getCompound(SAVE_KEY).getCompound("Autonavigation"));
            publishAutonavigation();
            cruise.restore(saved.route);
            entityData.set(SEAT_ASSIGNMENTS, saved.seatAssignments);
            cabin.restore(saved.cabin, saved.seatAssignments);
            if (saved.route != null && saved.seatAssignments.getAllKeys().stream()
                    .anyMatch(key -> seats.at(BlockPos.of(saved.seatAssignments.getLong(key))).pilot())) {
                awaitingPilotUntil = level().getGameTime() + 100;
            }
            entityData.set(PITCH, saved.pitch);
            entityData.set(BANK, saved.bank);
            entityData.set(SPEED, (float)speed);
            setBoundingBox(makeBoundingBox());
            retained.remove(SAVE_KEY);
        } catch (RuntimeException | LinkageError unavailable) {
            // The original payload stays on the entity for repair or a later compatible loader.
            snapshot = null;
            hull = null;
            articulation = null;
            propulsion = null;
            if (resources != null) resources.closeOutputs();
            resources = null;
            visualTag = null;
            entityData.set(READY, false);
        }
        NativeVehicleObservers.updateCruise(this);
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.merge(retained);
        if (snapshot == null) return;
        var data = new CompoundTag();
        data.putInt("Schema", SCHEMA);
        data.put("Blocks", snapshot().write());
        data.putLong("Pilot", pilotSeat().asLong());
        data.putInt("Facing", facing().get3DDataValue());
        if (owner != null) data.putUUID("Owner", owner);
        data.putByte("Mode", (byte)mode());
        data.putDouble("Speed", speed);
        if (autonavigation != null && autonavigation.active()) data.put("Autonavigation", autonavigation.save());
        data.putDouble("HoverTarget", hoverTarget);
        data.putFloat("Pitch", hullPitch());
        if (hullBank() != 0) data.putFloat("Bank", hullBank());
        if (flightPhase != NO_FLIGHT) data.putByte("FlightPhase", (byte)flightPhase);
        if (launchTicks != 0) data.putByte("LaunchTicks", (byte)launchTicks);
        var assignments = entityData.get(SEAT_ASSIGNMENTS);
        if (!assignments.isEmpty()) data.put(NativeVehicleSeats.ASSIGNMENTS, assignments.copy());
        var walkers = cabin.save(true);
        if (!walkers.isEmpty()) data.put(NativeFlightCabin.SAVE, walkers);
        if (headingHoldSetting() != 0) data.putInt("HeadingHold",headingHoldSetting());
        if (speedHoldSetting() != 0) data.putInt("SpeedHold", speedHoldSetting());
        var joints = articulation.save();
        if (!joints.isEmpty()) data.put(NativeVehicleArticulation.POSE, joints);
        cruise.write(data);
        tag.put(SAVE_KEY, data);
    }
}
