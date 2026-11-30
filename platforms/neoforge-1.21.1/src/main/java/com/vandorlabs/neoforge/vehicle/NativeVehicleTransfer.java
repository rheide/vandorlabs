package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.neoforge.builders.NativeBuilderProtection;
import com.vandorlabs.neoforge.builders.NativeBuilderTransfer;
import com.vandorlabs.neoforge.coupler.NativeCouplerBlock;
import com.vandorlabs.neoforge.coupler.NativeCouplerEntity;
import com.vandorlabs.neoforge.gear.NativeCarriedArmOwnership;
import com.vandorlabs.neoforge.gear.NativeGearJournal;
import com.vandorlabs.neoforge.navigation.observer.NativeObserverProtection;
import com.vandorlabs.neoforge.ramp.NativeRampHeldOwners;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.neoforge.screen.NativeScreenEntity;
import com.vandorlabs.neoforge.transfer.*;
import java.util.*;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/** The loaded hull and its entity exchange ownership through one durable cell/actor journal. */
@EventBusSubscriber(modid = "vandorlabs")
public final class NativeVehicleTransfer {
    private static final ResourceLocation FAMILY_ID = ResourceLocation.fromNamespaceAndPath("vandorlabs", "vehicle_transfer");
    private static final String ESCROW = "VandorLabsVehicleEscrow";
    private static final Set<String> RECIPE_FIELDS = Set.of("Schema", "Parking", "Pilot", "Facing", "Quarter", "Entity");
    private static final Set<String> RIDER_RECIPE_FIELDS = Set.of("Schema", "Parking", "Pilot", "Facing", "Quarter", "Entity",
            NativeVehicleRiderTransfer.RIDERS);
    private static final Set<String> SPLIT_FIELDS = Set.of("Schema", "Head", "Entity");
    private static final Set<String> ARTICULATED_SPLIT_FIELDS = Set.of("Schema", "Head", "Entity", NativeVehicleArticulatedSplit.DESTINATION);
    private static final Set<String> DETACHED_ENTITY_FIELDS = Set.of("Motion","Rotation","FallDistance","Fire","Air",
            "OnGround","Invulnerable","PortalCooldown");
    private static final int CONTINUOUS_SPLIT = 8;
    private static final int CONTINUOUS_COUPLING = 9;
    private static final Set<String> CONTINUOUS_SPLIT_FIELDS = Set.of("Schema", "Head", "Entity", "Signal", NativeVehicleArticulatedSplit.DESTINATION);
    private static final Set<String> CONTINUOUS_COUPLING_FIELDS = Set.of("Schema", "Attach", "Head", "Entity", "Signal");
    private static final Set<String> COUPLING_FIELDS = Set.of("Schema", "Attach", "Head", "Entity");
    private static final Set<String> MARKER_FIELDS = Set.of("Operation", "Owner", "Actor", "Root");
    private static final Set<String> SPLIT_MARKER_FIELDS = Set.of("Operation", "Owner", "Actor", "Root", "ActorRoot");
    private static final NativeTransferSnapshot.Limits LIMITS = NativeVehicleStructure.LIMITS;
    private static final Map<ServerLevel, Set<UUID>> PENDING_ACTORS = new IdentityHashMap<>();
    private static final ThreadLocal<BreakProbe> PROBE = new ThreadLocal<>();
    private record BreakProbe(BlockEvent.BreakEvent event, NativeCellTransactions.Header header) {}

    public static void register() {
        NativeCellTransactions.register(FAMILY);
    }

    public static boolean holdsTerrain(ServerLevel world, BlockPos pos) {
        return NativeCellTransactions.reservedByFamily(world, FAMILY_ID, pos);
    }

    public static boolean holdsScreenChannels(ServerLevel world, BlockPos pos) {
        return holdsTerrain(world, pos) || preparingTerrain(world, pos);
    }

    static boolean preparingTerrain(ServerLevel world, BlockPos pos) {
        return NativeCellTransactions.preparingByFamily(world, FAMILY_ID, pos);
    }

    public static void assemble(ServerPlayer player, BlockPos controller) {
        assemble(player, controller, NativeGroundVehicle.TAXI);
    }

    /** The cockpit delegates all actual block/entity ownership changes to the normal vehicle transfer. */
    public static boolean cockpitMode(ServerPlayer player, com.vandorlabs.neoforge.seating.NativeChairEntity cockpit,
                                      int mode, boolean boarding) {
        var world = player.serverLevel();
        if (!NativeConfigurationAccess.canEditDialog(player,cockpit)
                || cockpit.kind()!=com.vandorlabs.neoforge.seating.NativeSeatKind.COCKPIT
                || mode<0||mode>2||boarding&&!cockpit.cockpitPilot().taxi()) return false;
        if (mode==0) {
            player.displayClientMessage(Component.literal("The cockpit is already parked."),true);
            return true;
        }
        try {
            var controller = NativeVehicleScan.controllerFromCockpit(world,cockpit.getBlockPos(),player.getUUID());
            return assemble(player,controller,mode==2?NativeGroundVehicle.HOVER:NativeGroundVehicle.TAXI);
        } catch (RuntimeException failure) {
            if (!boarding) refused(player,failure);
            return false;
        }
    }

    private static boolean assemble(ServerPlayer player, BlockPos controller, int mode) {
        var world = player.serverLevel();
        try {
            requireEntry(world, player);
            NativeVehicleScan.requireLoaded(world, controller);
            if (!(world.getBlockEntity(controller) instanceof NativeVehicleControllerEntity root)
                || root.ownerId() == null || !NativeConfigurationAccess.canEditDialog(player, root) || !root.mayOperate(player)) {
                throw new IllegalArgumentException("The installed Vehicle Controller did not authorize assembly");
            }
            var hull = NativeVehicleScan.scan(world, controller, player.getUUID());
            var craft = create(world);
            craft.setOwner(root.ownerId());
            craft.setPos(controller.getX() + .5, controller.getY(), controller.getZ() + .5);
            craft.install(hull.local(), hull.pilot(), hull.facing());
            if (mode==NativeGroundVehicle.HOVER && !craft.assembleHover())
                throw new IllegalArgumentException("The vehicle needs lift and a clear Hover pose");
            var departure = root.waypointDeparture();
            if (departure != null && root.ownerId().equals(player.getUUID())) {
                var waypoint = departure.waypoint(world, controller);
                if (waypoint != null) craft.resumeWaypoint(departure, waypoint.settings());
            }
            var empty = air(hull.physical());
            submit(world, player, controller, root.ownerId(), hull.physical(), empty,
                recipe(false, 0, hull.pilot(), hull.facing(), craft,
                    NativeVehicleRiderTransfer.stationary(world, hull.physical(), controller)));
            return true;
        } catch (RuntimeException failure) {
            refused(player, failure);
            return false;
        }
    }

    public static void park(ServerPlayer player, NativeGroundVehicle craft) {
        park(player, craft, null);
    }

    static boolean park(ServerPlayer player, NativeGroundVehicle craft, NativeWaypointDeparture departure) {
        var world = player.serverLevel();
        try {
            requireEntry(world, player);
            craft.parkedWaypoint(departure);
            if (!mayPark(world, player, craft) || escrowed(craft)) {
                throw new IllegalArgumentException("Only the owner can park a settled vehicle");
            }
            var pos = anchor(craft);
            int turn = quarter(craft.getYRot());
            var placed = NativeVehicleArms.parking(
                NativeVehicleStructure.translate(craft.snapshot(), pos, rotation(turn), world.registryAccess()), world.registryAccess());
            NativeVehicleArms.requireClearParking(world, placed, craft);
            NativeVehicleCanopies.requireClearParking(world, placed);
            submit(world, player, pos, craft.owner(), emptyDestination(world, placed), placed,
                recipe(true, turn, craft.pilotSeat(), craft.facing(), craft, craft.liveSeatAssignments()));
            return true;
        } catch (RuntimeException failure) {
            craft.parkedWaypoint(null);
            refused(player, failure);
            return false;
        }
    }

    static BlockPos parkingRack(NativeGroundVehicle craft, BlockPos rack) {
        return anchor(craft).offset(rack.rotate(rotation(quarter(craft.getYRot()))));
    }

    static void toggleCoupler(ServerPlayer player, NativeGroundVehicle craft, BlockPos head) {
        try {
            useCoupler(player, craft, head, false);
        } catch (RuntimeException failure) {
            refused(player, failure);
        }
    }

    static boolean signalCoupler(ServerPlayer player, NativeGroundVehicle craft, BlockPos head, boolean attach) {
        if (!mayCouple(player.serverLevel(), player, craft, head) || !craft.resources().armsReadyToPark()
                || escrowed(craft)) return false;
        if (attach) {
            // Automatic attachment requires the opposing physical head to be requesting a lock.
            if (!stationary(craft) || !craft.couplersAligned()) return false;
            var local = craft.toWorld(head);
            var headPos = BlockPos.containing(local);
            var cell = craft.snapshot().cells().stream().filter(candidate -> candidate.pos.equals(head)).findFirst().orElseThrow();
            var localFace = Vec3.atLowerCornerOf(NativeCouplerBlock.facing(cell.state).getNormal());
            var face = NativeVehicleHull.rotate(localFace, craft.getYRot(), 0, craft.facing());
            var matePos = headPos.relative(Direction.getNearest(face.x, face.y, face.z));
            var world = player.serverLevel();
            var chunk = world.getChunkSource().getChunkNow(matePos.getX() >> 4, matePos.getZ() >> 4);
            if (chunk == null || !(chunk.getBlockEntity(matePos) instanceof NativeCouplerEntity mate) || !mate.engaged()) return false;
        }
        try {
            useCoupler(player, craft, head, true);
            return true;
        } catch (IllegalArgumentException blocked) {
            return false;
        } catch (RuntimeException failure) {
            refused(player, failure);
            return false;
        }
    }

    private static void useCoupler(ServerPlayer player, NativeGroundVehicle craft, BlockPos head, boolean signal) {
        var world = player.serverLevel();
        requireEntry(world, player);
        if (!mayCouple(world, player, craft, head) || !craft.resources().armsReadyToPark() || escrowed(craft)) {
            throw new IllegalArgumentException("The vehicle owner must be present in grounded Taxi or stopped Hover with all Arms settled");
        }
        var root = anchor(craft);
        var entity = canonicalActor(save(craft));
        var hull = craft.snapshot();
        boolean attach = !NativeVehicleCouplings.attached(hull, head);
        boolean continuous = signal || craft.mode() == NativeGroundVehicle.HOVER || !craft.getPassengers().isEmpty() || !stationary(craft);
        var sections = attach ? null : NativeVehicleCouplings.separate(hull, head, !signal);
        var detachedController = attach ? null : NativeVehicleCouplings.detachedController(sections);
        if (detachedController != null && (continuous || craft.articulation().isJoint(head))) {
            splitArticulated(world, player, craft, root, entity, hull, head, detachedController,
                    sections.detachedHead(), signal, continuous);
            return;
        }
        if (!craft.couplersAligned())
            throw new IllegalArgumentException("Straighten the articulated sections before transferring terrain ownership");
        var rotation = couplingRotation(root, entity);
        var clicked = root.offset(head.rotate(rotation));
        if (!NativeVehicleScan.requireLoaded(world, clicked).getBlockState(clicked).isAir()) {
            throw new IllegalArgumentException("Clear terrain around the carried Coupler first");
        }
        NativeVehicleCouplings.Plan plan;
        if (attach) {
            var first = hull.cells().stream().filter(cell -> cell.pos.equals(head)).findFirst().orElseThrow();
            var mate = root.offset(head.relative(NativeCouplerBlock.facing(first.state)).rotate(rotation));
            var parked = NativeVehicleScan.trailer(world, mate, root, craft.owner(), player.getUUID());
            plan = NativeVehicleCouplings.attach(hull, head, root, rotation, parked, world.registryAccess(), true, !signal);
        } else {
            if (detachedController != null) {
                split(world, player, craft, root, entity, head, rotation);
                return;
            }
            plan = NativeVehicleCouplings.detach(sections, root, rotation, world.registryAccess(), true);
        }
        var data = new CompoundTag();
        data.putInt("Schema", continuous ? CONTINUOUS_COUPLING : 5);
        data.putBoolean("Attach", attach);
        if (continuous) data.putBoolean("Signal", signal);
        data.putLong("Head", head.asLong());
        data.put("Entity", entity);
        var terrain = plan.terrain();
        var empty = attach ? air(terrain) : emptyDestination(world, terrain);
        submit(world, player, root, craft.owner(), attach ? terrain : empty, attach ? empty : terrain, data);
    }

    private static boolean stationary(NativeGroundVehicle craft) {
        return Math.abs(craft.driveSpeed()) < .001 && craft.getDeltaMovement().lengthSqr() < 1e-6;
    }

    private static boolean mayCouple(ServerLevel world, ServerPlayer player, NativeGroundVehicle craft, BlockPos head) {
        return craft.level() == world && craft.admitted() && craft.isAlive() && world.getEntity(craft.getUUID()) == craft
            && player.getUUID().equals(craft.owner()) && craft.drivesCell(head)
            && (craft.mode() == NativeGroundVehicle.TAXI && craft.onGround()
                || craft.mode() == NativeGroundVehicle.HOVER && stationary(craft))
            && !craft.autonavigationRunning()
            && (player.getVehicle() == craft || !player.isPassenger() && player.getEyePosition().distanceToSqr(craft.toWorld(head)) <= 64);
    }

    private static void split(ServerLevel world, ServerPlayer player, NativeGroundVehicle craft, BlockPos root,
                              CompoundTag entity, BlockPos head, Rotation rotation) {
        var projection = NativeVehicleStructure.translate(craft.snapshot(), root, rotation, world.registryAccess());
        var held = projection.cells().stream().map(cell -> cell.pos).toList();
        // The existing controller anchor is the unchanged terrain witness. No additional block is needed.
        var witness = new NativeTransferSnapshot(List.of(
                new NativeRawCell(root, NativeVehicleScan.requireLoaded(world, root).getBlockState(root), null, LIMITS.tileBytes())), LIMITS);
        var data = new CompoundTag();
        data.putInt("Schema", 3);
        data.putLong("Head", head.asLong());
        data.put("Entity", entity);
        submit(world, player, root, craft.owner(), witness, witness, held, data);
    }

    private static void splitArticulated(ServerLevel world, ServerPlayer player, NativeGroundVehicle craft, BlockPos root,
                                         CompoundTag old, NativeTransferSnapshot hull, BlockPos head, BlockPos controller,
                                         BlockPos detachedHead, boolean signal, boolean continuous) {
        var saved = NativeGroundVehicle.readSavedVehicle(old, world.registryAccess());
        var centre = craft.toWorld(controller, new Vec3(controller.getX(), controller.getY(), controller.getZ()));
        var clicked = hull.cells().stream().filter(cell -> cell.pos.equals(head)).findFirst().orElseThrow();
        var face = NativeCouplerBlock.facing(clicked.state);
        var from = craft.toWorld(head);
        var toward = craft.toWorld(head, new Vec3(head.getX() + face.getStepX(), head.getY() + .5 + face.getStepY(),
                head.getZ() + face.getStepZ())).subtract(from);
        if (head.equals(detachedHead)) toward = toward.scale(-1);
        var witness = new NativeTransferSnapshot(List.of(new NativeRawCell(root,
                NativeVehicleScan.requireLoaded(world, root).getBlockState(root), null, LIMITS.tileBytes())), LIMITS);
        boolean rigid = !craft.articulation().isJoint(head);
        var heights = new LinkedHashSet<Double>();
        heights.add(centre.y);
        if (!rigid) {
            heights.add(Math.rint(centre.y * 16) / 16);
            heights.add(Math.rint(centre.y * 2) / 2);
        }
        var separations = rigid ? new double[]{0} : new double[]{0, .125, .25};
        for (double height : heights) for (double separation : separations) {
            var candidate = new Vec3(centre.x, height, centre.z).add(toward.scale(separation));
            var plan = new NativeVehicleArticulatedSplit(old, saved, head, candidate, world.registryAccess(), !signal, continuous);
            var retained = loadActor(world, plan.retainedActor);
            var detached = loadActor(world, plan.detachedActor);
            if (!retained.admitted() || !detached.admitted()
                    || !detached.validCouplingPose()
                    || retained.hull().intersects(retained, detached)
                    || !craft.hull().articulate(craft, 0).releaseSweep(plan.before, plan.after)) continue;
            var data = new CompoundTag();
            data.putInt("Schema", continuous ? CONTINUOUS_SPLIT : 6);
            if (continuous) data.putBoolean("Signal", signal);
            data.putLong("Head", head.asLong());
            data.put("Entity", old);
            data.put(NativeVehicleArticulatedSplit.DESTINATION, NativeVehicleArticulatedSplit.positionTag(candidate));
            submit(world, player, root, craft.owner(), witness, witness, plan.held, data);
            return;
        }
        throw new IllegalArgumentException("The detached section cannot settle clear of terrain");
    }

    private static NativeTransferSnapshot emptyDestination(ServerLevel world, NativeTransferSnapshot occupied) {
        var cells = new ArrayList<NativeRawCell>(occupied.cells().size());
        for (var cell : occupied.cells()) {
            var current = NativeVehicleScan.requireLoaded(world, cell.pos).getBlockState(cell.pos);
            if (!current.isAir() || world.getBlockEntity(cell.pos) != null) {
                throw new IllegalArgumentException("Parking is obstructed at " + cell.pos.toShortString());
            }
            cells.add(new NativeRawCell(cell.pos, current, null, LIMITS.tileBytes()));
        }
        return new NativeTransferSnapshot(cells, LIMITS);
    }

    private static Rotation couplingRotation(BlockPos root, CompoundTag actor) {
        var point = actor.getList("Pos", Tag.TAG_DOUBLE);
        var angle = actor.getList("Rotation", Tag.TAG_FLOAT);
        var motion = actor.getList("Motion", Tag.TAG_DOUBLE);
        if (point.size() != 3 || angle.size() != 2 || motion.size() != 3
                || !near(point.getDouble(0), root.getX() + .5, .075) || !near(point.getDouble(1), root.getY(), .075)
                || !near(point.getDouble(2), root.getZ() + .5, .075) || !near(angle.getFloat(1), 0, .001)
                || !near(motion.getDouble(0), 0, .001) || !near(motion.getDouble(1), 0, .001)
                || !near(motion.getDouble(2), 0, .001)) {
            throw new IllegalArgumentException("Center the vehicle over the block grid before using the Coupler");
        }
        float yaw = angle.getFloat(0);
        int turn = Math.round(yaw / 90);
        if (!near(Mth.wrapDegrees(yaw - turn * 90F), 0, .075F)) {
            throw new IllegalArgumentException("Align the Coupler with a cardinal heading");
        }
        return rotation(Math.floorMod(turn, 4));
    }

    private static boolean near(double value, double target, double tolerance) {
        return Double.isFinite(value) && Math.abs(value - target) <= tolerance;
    }

    private static void requireEntry(ServerLevel world, ServerPlayer player) {
        if (!world.getServer().isSameThread() || !player.isAlive() || player.isSpectator() || player.isRemoved() || PROBE.get() != null) {
            throw new IllegalArgumentException("Vehicle transfer requires an active player on the server thread");
        }
        if (world.noSave) throw new IllegalArgumentException("Enable world saving before moving vehicle ownership");
    }

    private static void submit(ServerLevel world, ServerPlayer actor, BlockPos root, UUID owner,
                               NativeTransferSnapshot before, NativeTransferSnapshot after, CompoundTag data) {
        var held = new LinkedHashSet<>(before.cells().stream().map(cell -> cell.pos).toList());
        held.add(root);
        submit(world, actor, root, owner, before, after, held, data);
    }

    private static void submit(ServerLevel world, ServerPlayer actor, BlockPos root, UUID owner,
                               NativeTransferSnapshot before, NativeTransferSnapshot after, Collection<BlockPos> held, CompoundTag data) {
        var op = NativeCellTransactions.submit(world, FAMILY, actor,
            new NativeCellTransactions.Request(root, owner, before, after, held, data));
        if (op == null) throw new IllegalArgumentException("Vehicle transfer is waiting for journal capacity or recovery");
        int schema = data.getInt("Schema");
        if (schema == 2 || schema == 3 || schema == 5 || schema == 6
                || schema == CONTINUOUS_SPLIT || schema == CONTINUOUS_COUPLING || data.getBoolean("Parking")) {
            PENDING_ACTORS.computeIfAbsent(world, unused -> new HashSet<>()).add(data.getCompound("Entity").getUUID("UUID"));
        }
        var message = schema == 3 || schema == 6 || schema == CONTINUOUS_SPLIT ? "Preparing vehicle separation"
            : schema == 2 || schema == 5 || schema == CONTINUOUS_COUPLING ? data.getBoolean("Attach") ? "Preparing Coupler attachment" : "Preparing Coupler release"
            : data.getBoolean("Parking") ? "Preparing vehicle parking" : "Preparing vehicle assembly";
        actor.displayClientMessage(Component.literal(message), true);
    }

    private static NativeTransferSnapshot air(NativeTransferSnapshot occupied) {
        var cells = new ArrayList<NativeRawCell>(occupied.cells().size());
        for (var cell : occupied.cells()) cells.add(new NativeRawCell(cell.pos, Blocks.AIR.defaultBlockState(), null, LIMITS.tileBytes()));
        return new NativeTransferSnapshot(cells, LIMITS);
    }

    private static boolean mayPark(ServerLevel world, ServerPlayer player, NativeGroundVehicle craft) {
        return mayOperate(world, player, craft) && craft.canParkWithRiders() && player.distanceToSqr(craft) <= 64;
    }

    private static boolean mayOperateStopped(ServerLevel world, ServerPlayer player, NativeGroundVehicle craft) {
        return mayOperate(world, player, craft) && craft.canPark();
    }

    private static boolean mayOperate(ServerLevel world, ServerPlayer player, NativeGroundVehicle craft) {
        return craft.level() == world && !craft.isRemoved() && world.getEntity(craft.getUUID()) == craft
            && player.getUUID().equals(craft.owner());
    }

    private static boolean mayTransfer(ServerLevel world, ServerPlayer player, NativeGroundVehicle craft, Receipt receipt) {
        if (receipt.continuousHead != null)
            return mayCouple(world, player, craft, receipt.continuousHead)
                && assignments(receipt.original).equals(craft.liveSeatAssignments());
        return receipt.coupled == null ? mayPark(world, player, craft) : mayOperateStopped(world, player, craft);
    }

    static BlockPos anchor(NativeGroundVehicle craft) {
        return BlockPos.containing(craft.getX(), Math.round(craft.getY()), craft.getZ());
    }

    private static int quarter(float yaw) {
        int nearest = Math.round(yaw / 90);
        if (!Float.isFinite(yaw) || Math.abs(Mth.wrapDegrees(yaw - nearest * 90F)) > 12) {
            throw new IllegalArgumentException("Align the craft within 12 degrees of a cardinal heading before parking");
        }
        return Math.floorMod(nearest, 4);
    }

    private static Rotation rotation(int turn) {
        return switch (turn) {
            case 0 -> Rotation.NONE;
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> throw new IllegalArgumentException("Invalid vehicle parking heading");
        };
    }

    private static NativeGroundVehicle create(ServerLevel world) {
        var craft = NativeVehicleBindings.VEHICLE.create(world);
        if (craft == null) throw new IllegalStateException("Missing native vehicle entity factory");
        return craft;
    }

    private static CompoundTag recipe(boolean parking, int turn, BlockPos pilot, Direction facing,
                                      NativeGroundVehicle craft, CompoundTag riders) {
        var encoded = new CompoundTag();
        encoded.putInt("Schema", riders.isEmpty() ? 4 : 7);
        if (!riders.isEmpty()) encoded.put(NativeVehicleRiderTransfer.RIDERS, riders);
        encoded.putBoolean("Parking", parking);
        encoded.putInt("Quarter", turn);
        encoded.putLong("Pilot", pilot.asLong());
        encoded.putInt("Facing", facing.get3DDataValue());
        encoded.put("Entity", canonicalActor(save(craft)));
        return encoded;
    }

    private static CompoundTag save(NativeGroundVehicle craft) {
        return craft.saveWithoutId(new CompoundTag());
    }

    private record ActorReceipt(UUID identity, BlockPos anchor, CompoundTag tag) {
        ActorReceipt(CompoundTag tag, BlockPos anchor) {
            this(tag.getUUID("UUID"), anchor, tag.copy());
        }

        ChunkPos chunk() { return new ChunkPos(anchor); }
    }

    private static final class Receipt {
        final boolean placesTerrain;
        final ActorReceipt original;
        final ActorReceipt coupled;
        final ActorReceipt detached;
        final List<ActorReceipt> actors;
        final BlockPos coupler;
        final NativeTransferSnapshot occupied;
        final Set<BlockPos> held;
        NativeVehicleArticulatedSplit articulated;
        BlockPos continuousHead, signalMate;
        boolean signal;
        Rotation riderProjection;
        Set<BlockPos> nativeArmPayload = Set.of();
        NativeEntityCheckpoint checkpoint;
        boolean checkpointRollback;
        final Map<UUID, NativeGroundVehicle> staged = new HashMap<>();
        Future<Void> retirement;
        boolean retirementRollback;
        Map<UUID, BlockPos> riders = Map.of();
        CompoundTag riderAssignments = new CompoundTag();
        Rotation riderRotation = Rotation.NONE;
        Future<Void> riderCheckpoint;
        boolean riderCheckpointRollback;

        Receipt(boolean placesTerrain, ActorReceipt original, ActorReceipt coupled, ActorReceipt detached,
                BlockPos coupler, NativeTransferSnapshot occupied, Set<BlockPos> held) {
            this.placesTerrain = placesTerrain;
            this.original = original;
            this.coupled = coupled;
            this.detached = detached;
            this.coupler = coupler;
            this.occupied = occupied;
            this.held = held;
            actors = detached != null ? List.of(original, coupled, detached)
                : coupled != null ? List.of(original, coupled) : List.of(original);
        }

        Receipt withArmPayloads(HolderLookup.Provider registries) {
            nativeArmPayload = NativeVehicleArms.nativePayloadPositions(occupied, registries);
            return this;
        }

        List<ActorReceipt> expected(boolean rollback) {
            if (coupled == null) return placesTerrain == rollback ? List.of(original) : List.of();
            if (rollback) return List.of(original);
            return detached == null ? List.of(coupled) : List.of(coupled, detached);
        }

        NativeEntityCheckpoint checkpoint(ServerLevel world, NativeCellTransactions.Header header, boolean rollback) {
            if (checkpoint == null || checkpointRollback != rollback) {
                checkpointRollback = rollback;
                staged.clear();
                checkpoint = new NativeEntityCheckpoint(world, actors.stream().map(ActorReceipt::chunk).toList(), () -> {
                    for (var actor : actors) if (!NativeCellTransactions.reservedBy(world, header, actor.anchor())) {
                        throw new IllegalStateException("Vehicle actor checkpoint lost its cell authority");
                    }
                }, 2, (chunk, saved) -> requireActorRecord(header, this, rollback, chunk, saved));
            }
            return checkpoint;
        }

        Map<UUID, NativeVehicleRiderReceipts.Target> riderTargets(boolean rollback) {
            if (continuousHead == null) return Map.of();
            var originalSeats = assignments(original);
            if (originalSeats.isEmpty()) return Map.of();
            var targets = new HashMap<UUID, NativeVehicleRiderReceipts.Target>();
            for (var actor : expected(rollback)) {
                var mounted = assignments(actor);
                for (String rider : mounted.getAllKeys()) {
                    var seat = BlockPos.of(mounted.getLong(rider));
                    var target = new NativeVehicleRiderReceipts.Target(actor.identity(), actor.anchor(), seat);
                    if (!originalSeats.contains(rider, Tag.TAG_LONG) || targets.putIfAbsent(UUID.fromString(rider), target) != null)
                        throw new IllegalArgumentException("A Coupler rider has more than one seat owner");
                }
            }
            for (String rider : originalSeats.getAllKeys()) {
                var identity = UUID.fromString(rider);
                if (targets.containsKey(identity)) continue;
                if (rollback || !placesTerrain || riderProjection == null)
                    throw new IllegalArgumentException("The Coupler transfer lost an occupied seat");
                var position = original.anchor().offset(BlockPos.of(originalSeats.getLong(rider)).rotate(riderProjection));
                boolean parkedSeat = occupied.cells().stream().anyMatch(cell -> cell.pos.equals(position)
                        && com.vandorlabs.neoforge.seating.NativeCarriedSeat.root(cell.state));
                if (!parkedSeat) throw new IllegalArgumentException("The detached seat has no stationary owner");
                targets.put(identity, new NativeVehicleRiderReceipts.Target(null, original.anchor(), position));
            }
            return targets;
        }

        boolean checkpointRiders(ServerLevel world, NativeCellTransactions.Header header, boolean rollback) {
            if (riders.isEmpty() && (continuousHead == null || assignments(original).isEmpty())) return true;
            if (riderCheckpoint == null || riderCheckpointRollback != rollback) {
                try {
                    var targets = continuousHead != null ? riderTargets(rollback)
                        : NativeVehicleRiderTransfer.targets(riders, original.identity(), header.root(),
                            riderRotation, placesTerrain != rollback);
                    riderCheckpoint = NativeVehicleRiderReceipts.checkpoint(world, header.operation(), targets);
                    riderCheckpointRollback = rollback;
                } catch (RejectedExecutionException busy) {
                    return false;
                }
            }
            if (!riderCheckpoint.isDone()) return false;
            try {
                riderCheckpoint.get();
                return true;
            } catch (ExecutionException unavailable) {
                riderCheckpoint = null;
                throw new CompletionException(unavailable.getCause());
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new CompletionException(interrupted);
            }
        }

        boolean retire(ServerLevel world, NativeCellTransactions.Header header, boolean rollback) {
            if (!placesTerrain && coupled == null) return true;
            if (retirement == null || retirementRollback != rollback) {
                try {
                    retirement = NativeVehicleRetirements.checkpoint(world, original.identity(), header.owner(), header.operation(), rollback);
                    retirementRollback = rollback;
                } catch (RejectedExecutionException busy) {
                    return false;
                }
            }
            if (!retirement.isDone()) return false;
            try {
                retirement.get();
                return true;
            } catch (ExecutionException unavailable) {
                retirement = null;
                throw new CompletionException(unavailable.getCause());
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new CompletionException(interrupted);
            }
        }
    }

    private static Receipt decode(HolderLookup.Provider registries, NativeCellTransactions.Header header,
                                  NativeTransferSnapshot before, NativeTransferSnapshot after, Set<BlockPos> held,
                                  CompoundTag encoded) {
        if (encoded.contains("Schema", Tag.TAG_INT)) {
            int schema = encoded.getInt("Schema");
            if (schema == 2 || schema == 5 || schema == CONTINUOUS_COUPLING)
                return decodeCoupling(registries, header, before, after, held, encoded, schema == CONTINUOUS_COUPLING);
            if (schema == 3) return decodeSplit(registries, header, before, after, held, encoded);
            if (schema == 6 || schema == CONTINUOUS_SPLIT)
                return decodeArticulatedSplit(registries, header, before, after, held, encoded, schema == CONTINUOUS_SPLIT);
        }
        int schema = encoded.getInt("Schema");
        boolean occupiedSeats = schema == 7;
        if (!encoded.getAllKeys().equals(occupiedSeats ? RIDER_RECIPE_FIELDS : RECIPE_FIELDS)
            || !encoded.contains("Schema", Tag.TAG_INT)
            || schema != 1 && schema != 4 && !occupiedSeats
            || occupiedSeats && !encoded.contains(NativeVehicleRiderTransfer.RIDERS, Tag.TAG_COMPOUND)
            || !encoded.contains("Parking", Tag.TAG_BYTE)
            || encoded.getByte("Parking") < 0 || encoded.getByte("Parking") > 1 || !encoded.contains("Pilot", Tag.TAG_LONG)
            || !encoded.contains("Facing", Tag.TAG_INT) || !encoded.contains("Quarter", Tag.TAG_INT)
            || !encoded.contains("Entity", Tag.TAG_COMPOUND)) {
            throw new IllegalArgumentException("Malformed Vehicle transfer recipe");
        }
        var parking = encoded.getBoolean("Parking");
        int turn = encoded.getInt("Quarter");
        var rotation = rotation(turn);
        var pilot = BlockPos.of(encoded.getLong("Pilot"));
        int heading = encoded.getInt("Facing");
        if (heading < 2 || heading > 5 || !parking && turn != 0) throw new IllegalArgumentException("Invalid vehicle receipt heading");
        var direction = Direction.from3DDataValue(heading);
        var original = encoded.getCompound("Entity");
        if (!original.hasUUID("UUID") || original.contains("Passengers") || original.contains("id")
            || original.getCompound("NeoForgeData").contains(ESCROW)) {
            throw new IllegalArgumentException("Invalid Vehicle entity owner receipt");
        }
        var point = original.getList("Pos", Tag.TAG_DOUBLE);
        var angle = original.getList("Rotation", Tag.TAG_FLOAT);
        if (point.size() != 3 || angle.size() != 2 || !Double.isFinite(point.getDouble(0))
            || !Double.isFinite(point.getDouble(1)) || !Double.isFinite(point.getDouble(2)) || quarter(angle.getFloat(0)) != turn
            || !Float.isFinite(angle.getFloat(1))) {
            throw new IllegalArgumentException("Malformed Vehicle actor pose receipt");
        }
        var position = BlockPos.containing(point.getDouble(0), Math.round(point.getDouble(1)), point.getDouble(2));
        if (!position.equals(header.root()) || !parking && (point.getDouble(0) != position.getX() + .5
            || point.getDouble(1) != position.getY() || point.getDouble(2) != position.getZ() + .5 || angle.getFloat(0) != 0)) {
            throw new IllegalArgumentException("Vehicle actor pose differs from its journal anchor");
        }
        var occupied = parking ? after : before;
        var empty = parking ? before : after;
        if (!held.equals(new HashSet<>(occupied.cells().stream().map(cell -> cell.pos).toList()))) {
            throw new IllegalArgumentException("Vehicle journal holds cells outside the occupied hull");
        }
        for (var cell : empty.cells()) if (!cell.state.isAir() || cell.hasTile()) {
            throw new IllegalArgumentException("Vehicle parking and assembly require an empty counterpart");
        }
        var body = original.getCompound("Vehicle");
        var saved = NativeGroundVehicle.readSavedVehicle(original, registries);
        var local = saved.snapshot();
        if (!parking || schema == 1) {
            var source = schema != 1 ? NativeVehicleArms.capture(occupied, registries) : occupied;
            var hull = NativeVehicleStructure.translate(source, BlockPos.ZERO.subtract(header.root()), Rotation.NONE, registries);
            var assembled = NativeVehicleStructure.translate(hull, BlockPos.ZERO, rotation(Math.floorMod(-turn, 4)), registries);
            if (!assembled.write().equals(local.write())) {
                throw new IllegalArgumentException("Vehicle assembly changes its block ownership receipt");
            }
        }
        var controller = local.cells().stream().filter(cell -> cell.pos.equals(BlockPos.ZERO)).findFirst().orElseThrow().tile();
        if (!controller.hasUUID("VehicleOwner") || !controller.getUUID("VehicleOwner").equals(header.owner())
            || !body.hasUUID("Owner") || !body.getUUID("Owner").equals(header.owner())
            || !body.contains("Pilot", Tag.TAG_LONG) || body.getLong("Pilot") != pilot.asLong()
            || !body.contains("Facing", Tag.TAG_INT) || body.getInt("Facing") != heading
            || !body.getCompound("Blocks").equals(local.write())) {
            throw new IllegalArgumentException("Vehicle entity hull and exclusive block owner differ");
        }
        if (parking || schema == 1) {
            var reproduced = NativeVehicleStructure.translate(local, header.root(), rotation, registries);
            if (schema != 1) reproduced = NativeVehicleArms.parking(reproduced, registries);
            if (!reproduced.write().equals(occupied.write()))
                throw new IllegalArgumentException("Vehicle terrain receipt is not a reversible hull");
        }
        var receipt = new Receipt(parking, new ActorReceipt(original, position), null, null, null, occupied, held)
            .withArmPayloads(registries);
        if (occupiedSeats) {
            receipt.riderAssignments = encoded.getCompound(NativeVehicleRiderTransfer.RIDERS).copy();
            receipt.riders = NativeVehicleRiderTransfer.read(receipt.riderAssignments, saved, occupied, header.root(), rotation, parking);
            receipt.riderRotation = rotation;
        }
        return receipt;
    }

    private static Receipt decodeCoupling(HolderLookup.Provider registries, NativeCellTransactions.Header header,
                                          NativeTransferSnapshot before, NativeTransferSnapshot after, Set<BlockPos> held,
                                          CompoundTag encoded, boolean continuous) {
        if (!encoded.getAllKeys().equals(continuous ? CONTINUOUS_COUPLING_FIELDS : COUPLING_FIELDS)
                || continuous && !validSignal(encoded) || !encoded.contains("Attach", Tag.TAG_BYTE)
                || encoded.getByte("Attach") < 0 || encoded.getByte("Attach") > 1 || !encoded.contains("Head", Tag.TAG_LONG)
                || !encoded.contains("Entity", Tag.TAG_COMPOUND)) {
            throw new IllegalArgumentException("Malformed Coupler transfer recipe");
        }
        var old = encoded.getCompound("Entity");
        if (!old.hasUUID("UUID") || old.contains("Passengers") || old.contains("id")
                || old.getCompound("NeoForgeData").contains(ESCROW) || !header.actor().equals(header.owner())) {
            throw new IllegalArgumentException("Invalid Coupler entity owner receipt");
        }
        var root = header.root();
        var rotation = couplingRotation(root, old);
        var saved = NativeGroundVehicle.readSavedVehicle(old, registries);
        if (!header.owner().equals(saved.owner()) || !couplingMode(old, saved, continuous) || Math.abs(saved.speed()) >= .001) {
            throw new IllegalArgumentException("Coupler transfer requires a settled vehicle owner");
        }
        var controller = saved.snapshot().cells().stream().filter(cell -> cell.pos.equals(BlockPos.ZERO)).findFirst().orElseThrow().tile();
        if (!controller.hasUUID("VehicleOwner") || !header.owner().equals(controller.getUUID("VehicleOwner"))) {
            throw new IllegalArgumentException("The Coupler Vehicle Controller has another owner");
        }
        var head = BlockPos.of(encoded.getLong("Head"));
        var attach = encoded.getBoolean("Attach");
        var occupied = attach ? before : after;
        var empty = attach ? after : before;
        var positions = new HashSet<>(occupied.cells().stream().map(cell -> cell.pos).toList());
        if (!positions.add(root) || !positions.equals(held) || empty.cells().stream().anyMatch(cell -> !cell.state.isAir() || cell.hasTile())) {
            throw new IllegalArgumentException("Coupler journal terrain differs from its reserved section");
        }

        if (!saved.articulation().aligned()) throw new IllegalArgumentException("Coupler transfer requires aligned sections");
        boolean capturedArms = encoded.getInt("Schema") != 2;
        boolean signal = continuous && encoded.getBoolean("Signal");
        var plan = attach ? NativeVehicleCouplings.attach(saved.snapshot(), head, root, rotation, occupied, registries, capturedArms, !signal)
            : NativeVehicleCouplings.detach(saved.snapshot(), head, root, rotation, registries, capturedArms, !signal);
        if (!plan.terrain().write().equals(occupied.write())) {
            throw new IllegalArgumentException("Coupler journal terrain differs from its exclusive owner");
        }
        // A different native entity identity lets the existing retirement ledger fence any older saved actor chunk.
        if (header.operation().equals(old.getUUID("UUID"))) throw new IllegalArgumentException("Duplicate Coupler vehicle identity");
        var next = old.copy();
        next.putUUID("UUID", header.operation());
        writeReplacement(next, plan.retained(), saved.articulation(), BlockPos.ZERO);
        if (continuous) NativeVehicleSeats.writeAssignments(next.getCompound("Vehicle"), saved.seatAssignments(), plan.retained(), BlockPos.ZERO);
        NativeGroundVehicle.readSavedVehicle(next, registries);
        if (!attach && plan.terrain().cells().stream().anyMatch(cell -> cell.state.is(NativeVehicleBindings.CONTROLLER)))
            throw new IllegalArgumentException("A controlled section must separate as its own vehicle");
        var receipt = new Receipt(!attach, new ActorReceipt(old, root), new ActorReceipt(next, root), null,
                root.offset(head.rotate(rotation)), occupied, held).withArmPayloads(registries);
        if (continuous) {
            receipt.continuousHead = head;
            receipt.signal = signal;
            if (signal && attach) {
                var first = saved.snapshot().cells().stream().filter(cell -> cell.pos.equals(head)).findFirst().orElseThrow();
                receipt.signalMate = root.offset(head.relative(NativeCouplerBlock.facing(first.state)).rotate(rotation));
            }
            receipt.riderProjection = rotation;
            receipt.riderTargets(false);
        }
        return receipt;
    }

    private static Receipt decodeSplit(HolderLookup.Provider registries, NativeCellTransactions.Header header,
                                       NativeTransferSnapshot before, NativeTransferSnapshot after, Set<BlockPos> held,
                                       CompoundTag encoded) {
        if (!encoded.getAllKeys().equals(SPLIT_FIELDS) || !encoded.contains("Head", Tag.TAG_LONG)
                || !encoded.contains("Entity", Tag.TAG_COMPOUND) || !header.owner().equals(header.actor())) {
            throw new IllegalArgumentException("Malformed rigid vehicle separation");
        }
        var old = encoded.getCompound("Entity");
        if (!old.hasUUID("UUID") || old.contains("Passengers") || old.contains("id")
                || old.getCompound("NeoForgeData").contains(ESCROW)) {
            throw new IllegalArgumentException("Invalid separation owner receipt");
        }
        var root = header.root();
        var rotation = couplingRotation(root, old);
        var saved = NativeGroundVehicle.readSavedVehicle(old, registries);
        if (!header.owner().equals(saved.owner()) || !couplingMode(old, saved, false) || Math.abs(saved.speed()) >= .001
                || !saved.seatAssignments().isEmpty()) {
            throw new IllegalArgumentException("Separation requires a settled vehicle owned by the player");
        }
        var projected = NativeVehicleStructure.translate(saved.snapshot(), root, rotation, registries);
        var positions = new HashSet<>(projected.cells().stream().map(cell -> cell.pos).toList());
        var witness = before.cells().getFirst();
        if (before.cells().size() != 1 || after.cells().size() != 1 || !witness.identical(after.cells().getFirst())
                || !witness.pos.equals(root) || !witness.state.isAir() || witness.hasTile() || !positions.equals(held)) {
            throw new IllegalArgumentException("Separation does not own its exact hull footprint");
        }
        var head = BlockPos.of(encoded.getLong("Head"));
        var sections = NativeVehicleCouplings.separate(saved.snapshot(), head);
        var controller = NativeVehicleCouplings.detachedController(sections);
        if (controller == null) throw new IllegalArgumentException("The detached section has no Vehicle Controller");
        var detached = NativeVehicleStructure.translate(sections.detached(), BlockPos.ZERO.subtract(controller), Rotation.NONE, registries);
        var pilot = NativeVehicleCouplings.pilot(detached);
        var detachedAnchor = root.offset(controller.rotate(rotation));
        var detachedId = UUID.nameUUIDFromBytes(("vandorlabs:rigid_split/" + header.operation())
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (header.operation().equals(old.getUUID("UUID")) || detachedId.equals(old.getUUID("UUID"))
                || detachedId.equals(header.operation())) throw new IllegalArgumentException("Duplicate separation vehicle identity");

        var retainedActor = old.copy();
        retainedActor.putUUID("UUID", header.operation());
        writeReplacement(retainedActor, sections.retained(), saved.articulation(), BlockPos.ZERO);

        // Block/entity attachments stay with their owning cells. The new actor receives only vanilla pose state.
        var detachedActor = new CompoundTag();
        for (String key : DETACHED_ENTITY_FIELDS) if (old.contains(key)) detachedActor.put(key, old.get(key).copy());
        detachedActor.putUUID("UUID", detachedId);
        var pose = old.getList("Pos", Tag.TAG_DOUBLE);
        float yaw = old.getList("Rotation", Tag.TAG_FLOAT).getFloat(0);
        var offset = NativeVehicleHull.rotate(new Vec3(controller.getX(), controller.getY(), controller.getZ()), yaw, 0, saved.facing());
        var detachedPosition = new ListTag();
        detachedPosition.add(DoubleTag.valueOf(pose.getDouble(0) + offset.x));
        detachedPosition.add(DoubleTag.valueOf(pose.getDouble(1) + offset.y));
        detachedPosition.add(DoubleTag.valueOf(pose.getDouble(2) + offset.z));
        if (!BlockPos.containing(detachedPosition.getDouble(0), Math.round(detachedPosition.getDouble(1)),
                detachedPosition.getDouble(2)).equals(detachedAnchor)) throw new IllegalArgumentException("Split anchor pose changed");
        detachedActor.put("Pos", detachedPosition);
        var body = old.getCompound("Vehicle").copy();
        detachedActor.put("Vehicle", body);
        writeReplacement(detachedActor, detached, saved.articulation(), controller);
        body.putLong("Pilot", pilot.seat().asLong());
        body.putInt("Facing", pilot.facing().get3DDataValue());
        body.putDouble("HoverTarget", detachedPosition.getDouble(1));
        body.remove("PilotAssignment");
        body.remove("SpeedHold");
        body.remove("Autonavigation");
        NativeGroundVehicle.readSavedVehicle(retainedActor, registries);
        NativeGroundVehicle.readSavedVehicle(detachedActor, registries);
        return new Receipt(false, new ActorReceipt(old, root), new ActorReceipt(retainedActor, root),
                new ActorReceipt(detachedActor, detachedAnchor), root.offset(head.rotate(rotation)), projected, held);
    }

    private static void writeReplacement(CompoundTag actor, NativeTransferSnapshot snapshot,
                                         NativeVehicleArticulation old, BlockPos offset) {
        var body = actor.getCompound("Vehicle");
        body.put("Blocks", snapshot.write());
        var topology = NativeVehicleArticulation.build(snapshot);
        topology.copyAngles(old, offset);
        var pose = topology.save();
        if (pose.isEmpty()) body.remove(NativeVehicleArticulation.POSE);
        else body.put(NativeVehicleArticulation.POSE, pose);
    }

    private static Receipt decodeArticulatedSplit(HolderLookup.Provider registries, NativeCellTransactions.Header header,
                                                  NativeTransferSnapshot before, NativeTransferSnapshot after,
                                                  Set<BlockPos> held, CompoundTag recipe, boolean continuous) {
        if (!recipe.getAllKeys().equals(continuous ? CONTINUOUS_SPLIT_FIELDS : ARTICULATED_SPLIT_FIELDS)
                || continuous && !validSignal(recipe) || !recipe.contains("Head", Tag.TAG_LONG)
                || !recipe.contains("Entity", Tag.TAG_COMPOUND)
                || !recipe.contains(NativeVehicleArticulatedSplit.DESTINATION, Tag.TAG_LIST)
                || !header.actor().equals(header.owner())) throw new IllegalArgumentException("Malformed articulated separation recipe");
        var original = recipe.getCompound("Entity");
        if (!original.hasUUID("UUID") || original.contains("Passengers") || original.contains("id")
                || original.getCompound("NeoForgeData").contains(ESCROW))
            throw new IllegalArgumentException("Invalid articulated separation owner receipt");
        var saved = NativeGroundVehicle.readSavedVehicle(original, registries);
        var movement = NativeVehicleArticulatedSplit.position(original.getList("Motion", Tag.TAG_DOUBLE));
        if (!header.owner().equals(saved.owner()) || !couplingMode(original, saved, continuous)
                || !continuous && (Math.abs(saved.speed()) >= .001 || movement.lengthSqr() >= 1e-6 || !saved.seatAssignments().isEmpty()))
            throw new IllegalArgumentException("Articulated separation requires grounded Taxi or stopped Hover");
        var head = BlockPos.of(recipe.getLong("Head"));
        if (!continuous && !saved.articulation().isJoint(head))
            throw new IllegalArgumentException("The selected Coupler does not articulate");
        var destination = NativeVehicleArticulatedSplit.position(recipe.getList(NativeVehicleArticulatedSplit.DESTINATION, Tag.TAG_DOUBLE));
        var plan = new NativeVehicleArticulatedSplit(original, saved, head, destination, registries,
                !continuous || !recipe.getBoolean("Signal"), continuous);
        var witness = before.cells().getFirst();
        if (!plan.root.equals(header.root()) || !plan.held.equals(held) || before.cells().size() != 1
                || after.cells().size() != 1 || !witness.identical(after.cells().getFirst())
                || !witness.pos.equals(plan.root) || !witness.state.isAir() || witness.hasTile())
            throw new IllegalArgumentException("Articulated separation reservations changed");
        var detachedId = UUID.nameUUIDFromBytes(("vandorlabs:articulated_split/" + header.operation())
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (header.operation().equals(original.getUUID("UUID")) || detachedId.equals(original.getUUID("UUID"))
                || detachedId.equals(header.operation())) throw new IllegalArgumentException("Duplicate articulated separation identity");
        plan.retainedActor.putUUID("UUID", header.operation());
        plan.detachedActor.putUUID("UUID", detachedId);
        NativeGroundVehicle.readSavedVehicle(plan.retainedActor, registries);
        NativeGroundVehicle.readSavedVehicle(plan.detachedActor, registries);
        var receipt = new Receipt(false, new ActorReceipt(original, plan.root), new ActorReceipt(plan.retainedActor, plan.root),
                new ActorReceipt(plan.detachedActor, plan.detachedAnchor), plan.clicked, before, held);
        receipt.articulated = plan;
        if (continuous) {
            receipt.continuousHead = head;
            receipt.signal = recipe.getBoolean("Signal");
            receipt.riderTargets(false);
        }
        return receipt;
    }

    private static boolean validSignal(CompoundTag recipe) {
        return recipe.contains("Signal", Tag.TAG_BYTE) && recipe.getByte("Signal") >= 0 && recipe.getByte("Signal") <= 1;
    }

    private static boolean couplingMode(CompoundTag actor, NativeGroundVehicle.SavedVehicle saved, boolean continuous) {
        if (saved.mode() == NativeGroundVehicle.TAXI) return actor.getBoolean("OnGround");
        return continuous && saved.mode() == NativeGroundVehicle.HOVER && Math.abs(saved.speed()) < .001
            && NativeVehicleArticulatedSplit.position(actor.getList("Motion", Tag.TAG_DOUBLE)).lengthSqr() < 1e-6;
    }

    private static NativeGroundVehicle loadActor(ServerLevel world, CompoundTag data) {
        var craft = create(world);
        craft.load(data.copy());
        return craft;
    }

    private static NativeGroundVehicle stagedActor(ServerLevel world, Receipt receipt, ActorReceipt actor) {
        return receipt.staged.computeIfAbsent(actor.identity(), unused -> {
            var staged = loadActor(world, actor.tag());
            if (!sameActor(actor, staged, null))
                throw new IllegalStateException("Vehicle actor factory changed its saved receipt");
            return staged;
        });
    }

    private static final NativeCellTransactions.Family<Receipt> FAMILY = new NativeCellTransactions.Family<>() {
        @Override public ResourceLocation id() { return FAMILY_ID; }
        @Override public NativeTransferSnapshot.Limits limits() { return LIMITS; }

        @Override public Receipt readRecipe(HolderLookup.Provider registries, NativeCellTransactions.Header header,
                                           NativeTransferSnapshot before, NativeTransferSnapshot after,
                                           Set<BlockPos> held, CompoundTag encoded) {
            return decode(registries, header, before, after, held, encoded);
        }

        @Override public void authorize(ServerLevel world, NativeCellTransactions.Header header, ServerPlayer actor, Receipt receipt) {
            var root = header.root();
            NativeVehicleScan.requireLoaded(world, root);
            NativeGroundVehicle craft = null;
            if (receipt.placesTerrain || receipt.coupled != null) {
                if (!(world.getEntity(receipt.original.identity()) instanceof NativeGroundVehicle current)
                    || !mayTransfer(world, actor, current, receipt)
                    || receipt.coupled != null && !current.resources().armsReadyToPark()
                    || !sameActor(receipt.original, current, null)) {
                    throw new IllegalArgumentException("The vehicle or its owner changed before parking");
                }
                craft = current;
                if (receipt.coupled == null && !receipt.riderAssignments.equals(current.liveSeatAssignments()))
                    throw new IllegalArgumentException("The occupied vehicle seats changed before parking");
                if (receipt.coupled != null) {
                    requirePermission(world, header, actor, receipt.coupler);
                    if ((receipt.continuousHead == null || actor.getVehicle() != craft)
                            && actor.getEyePosition().distanceToSqr(receipt.coupler.getCenter()) > 64
                            || !NativeVehicleScan.requireLoaded(world, receipt.coupler).getBlockState(receipt.coupler).isAir()
                            || !world.getBlockState(root).isAir() || world.getBlockEntity(root) != null) {
                        throw new IllegalArgumentException("Clear terrain around the carried Coupler and anchor");
                    }
                    if (receipt.signal && current.resources().couplers.requested(current, receipt.continuousHead) != (receipt.signalMate != null))
                        throw new IllegalArgumentException("The carried Coupler signal changed before the transfer");
                    if (receipt.signalMate != null && !(world.getBlockEntity(receipt.signalMate) instanceof NativeCouplerEntity mate && mate.engaged()))
                        throw new IllegalArgumentException("The opposing Coupler is open");
                } else if (actor.distanceToSqr(current) > 64) {
                    throw new IllegalArgumentException("Move closer to the vehicle before parking");
                }
            } else {
                if (!(world.getBlockEntity(root) instanceof NativeVehicleControllerEntity controller)
                    || controller.isRemoved() || !header.owner().equals(controller.ownerId()) || !controller.mayOperate(actor)
                    || actor.distanceToSqr(root.getCenter()) > 64) {
                    throw new IllegalArgumentException("The Vehicle Controller or its authorization changed");
                }
            }
            if (NativeGearJournal.intersectsTransfer(world, receipt.held)) {
                throw new IllegalArgumentException("Wait for the stationary Arm ownership transfer to finish");
            }
            if (receipt.detached != null) {
                var detachedAnchor = receipt.detached.anchor();
                if (!NativeVehicleScan.requireLoaded(world, detachedAnchor).getBlockState(detachedAnchor).isAir()
                        || world.getBlockEntity(detachedAnchor) != null) {
                    throw new IllegalArgumentException("Clear terrain at the detached Vehicle Controller");
                }
                var retained = stagedActor(world, receipt, receipt.coupled);
                var detached = stagedActor(world, receipt, receipt.detached);
                var bounds = craft.getBoundingBox().minmax(retained.getBoundingBox())
                        .minmax(detached.getBoundingBox()).inflate(.125, 0, .125);
                if (!world.getEntities(craft, bounds, entity -> !currentRider(entity, receipt)).isEmpty()) {
                    throw new IllegalArgumentException("Clear players and other entities from the coupled hull");
                }
                for (var pos : receipt.held) {
                    NativeVehicleScan.requireLoaded(world, pos);
                    requirePermission(world, header, actor, pos);
                }
                if (receipt.articulated != null) {
                    var plan = receipt.articulated;
                    if (!craft.hull().articulate(craft, 0).releaseSweep(plan.before, plan.after)
                            || retained.hull().intersects(retained, detached)) {
                        throw new IllegalArgumentException("The detached section cannot settle clear of the original hull");
                    }
                }
                if (!retained.validCouplingPose() || !detached.validCouplingPose())
                    throw new IllegalArgumentException("Both sections need clear poses and sufficient lift or ground support");
                return;
            }
            if (receipt.coupled != null && craft.mode() == NativeGroundVehicle.HOVER
                    && !stagedActor(world, receipt, receipt.coupled).hasHoverLift()) {
                throw new IllegalArgumentException("The resulting vehicle needs sufficient Hover lift in every coupled section");
            }
            if (!receipt.placesTerrain) {
                if (receipt.coupled == null && (!receipt.riderAssignments.equals(NativeVehicleRiderTransfer.stationary(world, receipt.occupied, root))
                        || !receipt.riders.isEmpty() && !NativeVehicleRiderTransfer.permitsAssembly(world,
                            loadActor(world, receipt.original.tag()), receipt.riders)))
                    throw new IllegalArgumentException("The occupied stationary chairs or Pilot Seat permission changed");
                var section = new HashSet<>(receipt.occupied.cells().stream().map(cell -> cell.pos).toList());
                NativeVehicleScan.requireBoundary(world, receipt.occupied, section);
            }
            if (receipt.placesTerrain) {
                NativeVehicleCanopies.requireClearParking(world, receipt.occupied);
                NativeVehicleArms.requireClearParking(world, receipt.occupied, craft);
            }
            var volume = NativeVehicleScan.bounds(receipt.occupied).inflate(.125, 0, .125);
            var transferCraft = craft;
            if (!world.getEntities(craft, volume, entity -> !currentRider(entity, receipt)
                    && !NativeVehicleRiderTransfer.allows(entity, transferCraft, receipt.riders, root)).isEmpty()) {
                throw new IllegalArgumentException("Clear players and other entities from the vehicle hull");
            }
            for (var cell : receipt.occupied.cells()) {
                var chunk = NativeVehicleScan.requireLoaded(world, cell.pos);
                requirePermission(world, header, actor, cell.pos);
                if (receipt.placesTerrain) {
                    if (!chunk.getBlockState(cell.pos).isAir() || world.getBlockEntity(cell.pos) != null) {
                        throw new IllegalArgumentException("Parking is obstructed at " + cell.pos.toShortString());
                    }
                    placeProbe(world, actor, cell);
                } else {
                    breakProbe(world, header, actor, cell);
                }
            }
        }

        @Override public BlockEntity stage(ServerLevel world, NativeCellTransactions.Header header, NativeRawCell cell, Receipt receipt) {
            return receipt.nativeArmPayload.contains(cell.pos)
                ? NativeCarriedArmOwnership.stagePayload(world, cell) : NativeVehicleStructure.stage(cell, world);
        }

        @Override public boolean same(CompoundTag expected, CompoundTag actual) { return sameTile(expected, actual); }

        @Override public void publish(ServerLevel world, NativeCellTransactions.Header header, NativeRawCell before,
                                      NativeRawCell after, BlockEntity staged, NativeTransferHolds.Lease lease, Receipt receipt) {
            var chunk = NativeVehicleScan.requireLoaded(world, after.pos);
            if (chunk.getBlockState(after.pos) != after.state) {
                // Detach contents before onRemove can spill a chest, barrel or storage inventory.
                if (before.hasTile()) world.removeBlockEntity(after.pos);
                try (var scope = lease.allowOnce(after.pos)) {
                    int flags = Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_MOVE_BY_PISTON;
                    boolean written = NativeBuilderTransfer.builder(before.state) || NativeBuilderTransfer.builder(after.state)
                        ? NativeBuilderProtection.set(world, after.pos, after.state, flags)
                        : NativeVehicleObservers.block(before.state) || NativeVehicleObservers.block(after.state)
                            ? NativeObserverProtection.set(world, after.pos, after.state, flags)
                            : world.setBlock(after.pos, after.state, flags);
                    if (!written) {
                        throw new IllegalStateException("Vehicle block publication refused at " + after.pos.toShortString());
                    }
                }
            }
            if (after.hasTile()) {
                if (staged == null) throw new IllegalStateException("Missing staged Vehicle tile");
                world.removeBlockEntity(after.pos);
                world.setBlockEntity(staged);
                staged.setChanged();
            } else if (world.getBlockEntity(after.pos) != null) {
                throw new IllegalStateException("Unexpected tile survived Vehicle publication");
            }
            chunk.setUnsaved(true);
        }

        @Override public boolean intermediate(ServerLevel world, NativeCellTransactions.Header header,
                                              NativeRawCell before, NativeRawCell after, Receipt receipt) {
            var occupied = receipt.placesTerrain ? after : before;
            return occupied.hasTile() && world.getBlockState(occupied.pos) == occupied.state
                && world.getBlockEntity(occupied.pos) == null;
        }

        @Override public boolean readyAdditional(ServerLevel world, NativeCellTransactions.Header header, boolean rollback, Receipt receipt) {
            if (!receipt.checkpoint(world, header, rollback).loaded()) return false;
            for (var actor : receipt.expected(rollback)) stagedActor(world, receipt, actor);
            return true;
        }

        @Override public void installAdditional(ServerLevel world, NativeCellTransactions.Header header, Receipt receipt) {
            if (receipt.placesTerrain || receipt.coupled != null) removeActor(world, header, receipt, receipt.original, false);
            for (var target : receipt.expected(false)) restoreActor(world, header, receipt, target, false);
        }

        @Override public void beforeRollbackAdditional(ServerLevel world, NativeCellTransactions.Header header, Receipt receipt) {
            for (var target : receipt.expected(false)) removeActor(world, header, receipt, target, true);
        }

        @Override public void rollbackAdditional(ServerLevel world, NativeCellTransactions.Header header, Receipt receipt) {
            for (var target : receipt.expected(true)) restoreActor(world, header, receipt, target, true);
        }

        @Override public boolean additionalMatches(ServerLevel world, NativeCellTransactions.Header header, boolean rollback, Receipt receipt) {
            var expected = receipt.expected(rollback);
            for (var target : receipt.actors) {
                var actor = actor(world, header, receipt, target, rollback);
                if (expected.contains(target)) {
                    if (!(actor instanceof NativeGroundVehicle craft) || !sameActor(target, craft, marker(header, target))) return false;
                } else if (actor != null) return false;
            }
            return true;
        }

        @Override public boolean checkpointAdditional(ServerLevel world, NativeCellTransactions.Header header, boolean rollback, Receipt receipt) {
            return receipt.checkpoint(world, header, rollback).poll() && receipt.retire(world, header, rollback)
                && receipt.checkpointRiders(world, header, rollback);
        }

        @Override public void released(ServerLevel world, NativeCellTransactions.Header header, boolean rollback, String error, Receipt receipt) {
            var pending = PENDING_ACTORS.get(world);
            if (pending != null) {
                pending.remove(receipt.original.identity());
                if (pending.isEmpty()) PENDING_ACTORS.remove(world);
            }
            for (var position : receipt.detached == null ? receipt.held : Set.<BlockPos>of()) {
                if (world.getChunkSource().getChunkNow(position.getX() >> 4, position.getZ() >> 4) == null) continue;
                world.invalidateCapabilities(position);
                var tile = world.getBlockEntity(position);
                if (tile instanceof com.vandorlabs.neoforge.coupler.NativeCouplerEntity coupler) {
                    NativeRedstoneChannels.queueRegistration(coupler);
                }
                if (tile instanceof NativeVehicleControllerEntity controller) NativeWaypointDeparture.queue(controller);
                if (tile instanceof NativeScreenEntity screen) NativeRedstoneChannels.queueRegistration(screen);
                if (tile instanceof com.vandorlabs.neoforge.seating.NativeChairEntity seat) {
                    com.vandorlabs.neoforge.seating.NativeSeatUpdates.queue(seat);
                    if (!com.vandorlabs.neoforge.seating.NativeSeatBlock.proxy(seat.getBlockState()))
                        seat.resumeVehicleChannels();
                }
                if (tile instanceof com.vandorlabs.neoforge.apu.NativeApuEntity apu) apu.refreshChannels();
                var state = world.getBlockState(position);
                world.sendBlockUpdated(position, state, state, Block.UPDATE_CLIENTS);
            }
            for (var target : receipt.expected(rollback)) {
                if (world.getEntity(target.identity()) instanceof NativeGroundVehicle craft
                    && craft.getPersistentData().getCompound(ESCROW).equals(marker(header, target))) {
                    NativeVehicleRetirements.active(craft);
                    craft.getPersistentData().remove(ESCROW);
                }
            }
            if (receipt.riderCheckpoint != null || error.isEmpty()) {
                var riders = receipt.continuousHead == null ? receipt.riders.keySet() : receipt.riderTargets(rollback).keySet();
                NativeVehicleRiderReceipts.released(world, header.operation(), riders);
            }
            var player = world.getServer().getPlayerList().getPlayer(header.actor());
            if (rollback && !error.isEmpty()) com.mojang.logging.LogUtils.getLogger()
                .warn("Vehicle transfer rolled back at {}: {}", header.root().toShortString(), error);
            if (player != null) player.displayClientMessage(Component.literal(rollback
                ? error.isEmpty() ? "Vehicle transfer rolled back" : error
                : receipt.detached != null ? "Coupler separated into two vehicles"
                : receipt.coupled != null ? receipt.placesTerrain ? "Coupler section released" : "Coupler section attached"
                    : receipt.placesTerrain ? "Vehicle parked" : "Vehicle assembled"), true);
        }
    };

    private static Entity actor(ServerLevel world, NativeCellTransactions.Header header, Receipt receipt,
                                ActorReceipt target, boolean rollback) {
        var actual = receipt.checkpoint(world, header, rollback).actor(target.chunk(), target.identity());
        var visible = world.getEntity(target.identity());
        if (visible != null && visible != actual) {
            if (world.getServer().getTickCount() != 0 || !(receipt.placesTerrain || receipt.coupled != null)
                || !target.equals(receipt.original)
                || !(visible instanceof NativeGroundVehicle stale) || !header.owner().equals(stale.owner())) {
                throw new IllegalStateException("Vehicle actor moved outside its escrow chunk");
            }
            // Native storage may still have the original UUID in the preceding entity chunk.
            visible.discard();
        }
        return actual == null || actual.isRemoved() ? null : actual;
    }

    private static void restoreActor(ServerLevel world, NativeCellTransactions.Header header, Receipt receipt,
                                     ActorReceipt target, boolean rollback) {
        var marker = marker(header, target);
        var there = actor(world, header, receipt, target, rollback);
        if (there != null) {
            if (!(there instanceof NativeGroundVehicle current)
                || !sameActor(target, current, marker) && !(rollback && sameActor(target, current, null))) {
                throw new IllegalStateException("Vehicle recovery found another entity owner");
            }
            current.getPersistentData().put(ESCROW, marker);
            return;
        }
        var staged = receipt.staged.get(target.identity());
        if (staged == null || staged.isRemoved()) throw new IllegalStateException("Missing staged Vehicle actor");
        staged.getPersistentData().put(ESCROW, marker);
        if (!world.addFreshEntity(staged)) throw new IllegalStateException("Vehicle actor publication refused");
    }

    private static void removeActor(ServerLevel world, NativeCellTransactions.Header header, Receipt receipt,
                                    ActorReceipt target, boolean rollback) {
        var there = actor(world, header, receipt, target, rollback);
        if (there == null && rollback) return;
        if (!(there instanceof NativeGroundVehicle craft) || !sameActor(target, craft, rollback ? marker(header, target) : null)) {
            throw new IllegalStateException("Vehicle owner changed before removal");
        }
        craft.discard();
    }

    private static CompoundTag assignments(ActorReceipt receiver) {
        return receiver.tag().getCompound("Vehicle").getCompound(NativeVehicleSeats.ASSIGNMENTS);
    }

    private static boolean currentRider(Entity entity, Receipt receipt) {
        return receipt.continuousHead != null && entity instanceof ServerPlayer rider
                && rider.getVehicle() instanceof NativeGroundVehicle vehicle && vehicle.getUUID().equals(receipt.original.identity())
                && assignments(receipt.original).contains(rider.getStringUUID(), Tag.TAG_LONG);
    }

    private static boolean allRidersRecorded(ActorReceipt receipt, NativeGroundVehicle craft) {
        var expected = assignments(receipt);
        return expected.size() == craft.getPassengers().size()
                && craft.getPassengers().stream().allMatch(rider -> rider instanceof ServerPlayer
                        && expected.contains(rider.getStringUUID(), Tag.TAG_LONG));
    }

    private static Set<UUID> riderIdentities(CompoundTag seats) {
        var result = new HashSet<UUID>();
        for (var id : seats.getAllKeys()) result.add(UUID.fromString(id));
        return result;
    }

    private static boolean sameActor(ActorReceipt actor, NativeGroundVehicle craft, CompoundTag marker, Receipt transfer) {
        if (transfer.riders.isEmpty()) return sameActor(actor, craft, marker);
        if (!craft.getPassengers().stream().allMatch(rider -> rider instanceof ServerPlayer
                && transfer.riders.containsKey(rider.getUUID()))) return false;
        return craft.snapshot() != null && craft.getUUID().equals(actor.identity()) && actorDataMatches(actor, save(craft), marker);
    }

    private static boolean sameActor(ActorReceipt receipt, NativeGroundVehicle craft, CompoundTag marker) {
        return craft.snapshot() != null && (craft.getPassengers().isEmpty() || allRidersRecorded(receipt, craft))
            && craft.getUUID().equals(receipt.identity())
            && actorDataMatches(receipt, save(craft), marker);
    }

    private static boolean actorDataMatches(ActorReceipt receipt, CompoundTag raw, CompoundTag marker) {
        var canonical = raw.copy();
        var data = canonical.getCompound("NeoForgeData");
        if (marker == null ? data.contains(ESCROW) : !data.getCompound(ESCROW).equals(marker)) return false;
        data.remove(ESCROW);
        return canonicalActor(canonical).equals(receipt.tag());
    }

    private static CompoundTag canonicalActor(CompoundTag raw) {
        if (raw.contains("NeoForgeData", Tag.TAG_COMPOUND) && raw.getCompound("NeoForgeData").isEmpty()) {
            raw.remove("NeoForgeData");
        }
        return raw;
    }

    private static void requireActorRecord(NativeCellTransactions.Header header, Receipt receipt,
                                           boolean rollback, ChunkPos position, CompoundTag chunk) {
        var expected = new HashMap<UUID, ActorReceipt>();
        for (var actor : receipt.expected(rollback)) if (actor.chunk().equals(position)) expected.put(actor.identity(), actor);
        if (chunk != null) for (var item : chunk.getList("Entities", Tag.TAG_COMPOUND)) {
            var raw = (CompoundTag) item;
            if (!raw.hasUUID("UUID")) continue;
            var identity = raw.getUUID("UUID");
            if (receipt.actors.stream().noneMatch(actor -> actor.identity().equals(identity))) continue;
            var target = expected.remove(identity);
            if (target == null) throw new IllegalStateException("Unexpected or duplicate Vehicle in the saved entity checkpoint");
            var type = BuiltInRegistries.ENTITY_TYPE.getKey(NativeVehicleBindings.VEHICLE);
            if (!raw.getString("id").equals(type.toString())) throw new IllegalStateException("Saved Vehicle type differs");
            var saved = raw.copy();
            saved.remove("id");
            if (!actorDataMatches(target, saved, marker(header, target))) throw new IllegalStateException("Saved Vehicle ownership receipt differs");
        }
        if (!expected.isEmpty()) throw new IllegalStateException("Missing Vehicle in the saved entity checkpoint");
    }

    private static CompoundTag marker(NativeCellTransactions.Header header, ActorReceipt actor) {
        var data = new CompoundTag();
        data.putUUID("Operation", header.operation());
        data.putUUID("Owner", header.owner());
        data.putUUID("Actor", header.actor());
        data.putLong("Root", header.root().asLong());
        if (!actor.anchor().equals(header.root())) data.putLong("ActorRoot", actor.anchor().asLong());
        return data;
    }

    /** Pending and recovered actors remain inert until both physical save receipts are durable. */
    public static boolean escrowed(NativeGroundVehicle craft) {
        if (!(craft.level() instanceof ServerLevel world) || !world.getServer().isSameThread()) return false;
        var pending = PENDING_ACTORS.get(world);
        if (pending != null && pending.contains(craft.getUUID())) return true;
        var data = craft.getPersistentData();
        if (!data.contains(ESCROW)) return retirementBlocks(world, craft);
        var saved = data.getCompound(ESCROW);
        boolean detached = saved.contains("ActorRoot", Tag.TAG_LONG);
        if (!saved.getAllKeys().equals(detached ? SPLIT_MARKER_FIELDS : MARKER_FIELDS)
            || !saved.hasUUID("Operation") || !saved.hasUUID("Owner")
            || !saved.hasUUID("Actor") || !saved.contains("Root", Tag.TAG_LONG)) return true;
        var root = BlockPos.of(saved.getLong("Root"));
        var actorRoot = detached ? BlockPos.of(saved.getLong("ActorRoot")) : root;
        if (!saved.getUUID("Owner").equals(craft.owner()) || !actorRoot.equals(anchor(craft))) return true;
        var state = NativeCellTransactions.escrowState(world, FAMILY, saved.getUUID("Operation"), root,
            craft.owner(), saved.getUUID("Actor"), receipt -> receipt.actors.stream().anyMatch(actor ->
                actor.identity().equals(craft.getUUID()) && actor.anchor().equals(actorRoot)));
        if (state != NativeCellTransactions.EscrowState.ABSENT) return true;
        if (retirementBlocks(world, craft)) return true;
        var chunk = world.getChunkSource().getChunkNow(actorRoot.getX() >> 4, actorRoot.getZ() >> 4);
        if (chunk == null || !chunk.getBlockState(actorRoot).isAir()) return true;
        data.remove(ESCROW);
        return false;
    }

    private static boolean retirementBlocks(ServerLevel world, NativeGroundVehicle craft) {
        var state = NativeVehicleRetirements.admission(world, craft);
        if (state == NativeVehicleRetirements.State.RETIRED) craft.discard();
        return state != NativeVehicleRetirements.State.ACTIVE;
    }

    private static void requirePermission(ServerLevel world, NativeCellTransactions.Header header, ServerPlayer actor, BlockPos pos) {
        if (!world.mayInteract(actor, pos) || !actor.mayUseItemAt(pos, Direction.UP, actor.getMainHandItem())
            || NativeRampHeldOwners.foreignToCellReservation(world, pos)
            || NativeTransferHolds.reserved(world, pos) && !NativeCellTransactions.reservedBy(world, header, pos)) {
            throw new IllegalArgumentException("A protection or ownership rule refused " + pos.toShortString());
        }
    }

    private static void breakProbe(ServerLevel world, NativeCellTransactions.Header header, ServerPlayer player, NativeRawCell cell) {
        if (player.blockActionRestricted(world, cell.pos, player.gameMode.getGameModeForPlayer())) {
            throw new IllegalArgumentException("The player cannot remove vehicle cell " + cell.pos.toShortString());
        }
        var tile = world.getBlockEntity(cell.pos);
        NativeVehicleScan.requireStorageAccess(world, cell.pos, cell.state, tile, header.owner(), player.getUUID());
        if (NativeVehicleRftoolsCell.supports(cell.state)) {
            NativeVehicleRftoolsCell.contents(tile.saveWithFullMetadata(world.registryAccess()));
        }
        var event = new BlockEvent.BreakEvent(world, cell.pos, cell.state, player);
        var previous = PROBE.get();
        PROBE.set(new BreakProbe(event, header));
        try {
            if (NeoForge.EVENT_BUS.post(event).isCanceled()) {
                throw new IllegalArgumentException("A break protection rule refused " + cell.pos.toShortString());
            }
        } finally {
            if (previous == null) PROBE.remove(); else PROBE.set(previous);
        }
    }

    /** This proof applies only to the observed event object. It grants no block/inventory write. */
    public static boolean isAuthorizedBreakProbe(BlockEvent.BreakEvent event) {
        var probe = PROBE.get();
        return probe != null && probe.event == event && event.getLevel() instanceof ServerLevel world
            && NativeCellTransactions.reservedBy(world, probe.header, event.getPos());
    }

    /** Allow only the vehicle's read-only break probe for an Arm already staged in its receipt. */
    public static boolean isGearBreakProbe(BlockEvent.BreakEvent event) {
        var probe = PROBE.get();
        return probe != null && probe.event == event && NativeVehicleArms.block(event.getState());
    }

    /** Suppress only native dismantling during this exact read-only Maxwell probe. */
    public static boolean isBuilderBreakProbe(BlockEvent.BreakEvent event) {
        var probe = PROBE.get();
        return probe != null && probe.event == event && NativeBuilderTransfer.builder(event.getState());
    }

    /** Suppress only native dismantling during this exact read-only observer probe. */
    public static boolean isObserverBreakProbe(BlockEvent.BreakEvent event) {
        var probe = PROBE.get();
        return probe != null && probe.event == event && NativeVehicleObservers.block(event.getState());
    }

    private static void placeProbe(ServerLevel world, ServerPlayer player, NativeRawCell cell) {
        var below = NativeVehicleScan.requireLoaded(world, cell.pos.below()).getBlockState(cell.pos.below());
        var previous = BlockSnapshot.create(world.dimension(), world, cell.pos);
        var event = new BlockEvent.EntityPlaceEvent(previous, below, player) {
            @Override public BlockState getPlacedBlock() { return cell.state; }
            @Override public BlockState getState() { return cell.state; }
        };
        var previousProbe = PROBE.get();
        PROBE.set(new BreakProbe(null, null));
        try {
            if (NeoForge.EVENT_BUS.post(event).isCanceled()) {
                throw new IllegalArgumentException("A placement protection rule refused " + cell.pos.toShortString());
            }
        } finally {
            if (previousProbe == null) PROBE.remove(); else PROBE.set(previousProbe);
        }
    }

    static boolean sameTile(CompoundTag expected, CompoundTag actual) {
        if (Objects.equals(expected, actual)) return true;
        if (expected == null || actual == null) return false;
        return canonicalTile(expected).equals(canonicalTile(actual));
    }

    private static CompoundTag canonicalTile(CompoundTag raw) {
        var result = raw.copy();
        NativeVehicleCanopies.canonicalizeHelper(result);
        if (result.contains("keepPacked", Tag.TAG_BYTE) && !result.getBoolean("keepPacked")) result.remove("keepPacked");
        if (result.contains("NeoForgeData", Tag.TAG_COMPOUND) && result.getCompound("NeoForgeData").isEmpty()) {
            result.remove("NeoForgeData");
        }
        return result;
    }

    private static void refused(ServerPlayer player, RuntimeException failure) {
        player.displayClientMessage(Component.literal(Objects.toString(failure.getMessage(), "Vehicle transfer refused")), true);
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel world) PENDING_ACTORS.remove(world);
    }

    private NativeVehicleTransfer() {}
}
