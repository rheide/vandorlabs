package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.gear.core.ArmHinge;
import com.vandorlabs.gear.core.ArmResource;
import com.vandorlabs.gear.core.GearMotion;
import com.vandorlabs.gear.core.GearTopology;
import com.vandorlabs.neoforge.gear.*;
import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.redstone.ChannelList;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Detached native columns and their exclusively owned moving attachments. */
final class NativeVehicleArms {
    private static final int DYNAMIC_BYTES = 256;
    private static final int MAX_ROOTS = 32;
    private static final List<String> APPEARANCE = List.of("GearController", "GearColumns", "GearKind",
        "GearHeight", "GearFeet", "GearOwnerOffset", "GearDirection", "ArmMountDirection", "ArmHingeMode",
        "ArmMiddleHinge", "ArmKinkDirection", "ArmRotatePayload", "ArmStartAngle", "ArmActiveAngle",
        "ArmActiveExtension", "ArmLandingAnglesVersion", "ArmRetractingStroke", "GearProgress",
        "GearTargetDeployed", ArmResource.SAVED, ArmResource.SAVED_OUT);
    private final List<Arm> arms;
    private final Map<BlockPos, Arm> roots;
    private final Set<BlockPos> payloadRoots;
    private final Map<BlockPos, NativeRawCell> hull;
    private int revision, collisionRevision = -1;
    private List<AABB> collision = List.of();
    private Map<BlockPos, List<AABB>> collisionByRoot = Map.of();

    NativeVehicleArms(Map<BlockPos, NativeRawCell> hull, HolderLookup.Provider registries) {
        this.hull = hull;
        var values = new ArrayList<Arm>();
        for (var cell : hull.values()) {
            if (!block(cell.state)) continue;
            var raw = cell.tile();
            if (!raw.getBoolean("GearController")) continue;
            var detached = NativeCarriedArmOwnership.detached(cell, registries);
            values.add(new Arm(cell, detached, raw));
        }
        values.sort(Comparator.comparing(a -> a.cell.pos));
        arms = List.copyOf(values);
        var owners = new HashMap<BlockPos, Arm>();
        for (var arm : arms) owners.put(arm.cell.pos, arm);
        roots = Map.copyOf(owners);
        var payloads = new HashSet<BlockPos>();
        for (var arm : arms) if (arm.gear.payloadView() != null) payloads.add(arm.cell.pos);
        payloadRoots = Set.copyOf(payloads);
    }

    static boolean block(BlockState state) {
        return state.getBlock() instanceof NativeGearBlock block && (block.definition().arm()
            || block.definition().kind == NativeGearDefinition.Kind.MOUNT);
    }

    static final String PUBLIC_VIEW = "CarriedArmView";

    static CompoundTag appearance(BlockPos pos, BlockState state, CompoundTag raw, HolderLookup.Provider registries) {
        var result = new CompoundTag();
        for (var key : APPEARANCE) if (raw.contains(key)) result.put(key, raw.get(key).copy());
        if (raw.contains(NativeCarriedArmOwnership.PAYLOAD)) {
            var detached = NativeCarriedArmOwnership.detached(
                new NativeRawCell(pos, state, raw, NativeVehicleStructure.LIMITS.tileBytes()), registries);
            if (detached.payloadView() != null) result.put(PUBLIC_VIEW, detached.payloadView().write());
        } else if (raw.contains(PUBLIC_VIEW, Tag.TAG_COMPOUND)) {
            var view = NativeGearPayloadView.read(raw.getCompound(PUBLIC_VIEW), registries);
            if (!raw.getBoolean("GearController") || view.materialized())
                throw new IllegalArgumentException("Invalid carried Arm appearance owner");
            result.put(PUBLIC_VIEW, view.write());
        }
        return result;
    }

    static void validate(Map<BlockPos, NativeRawCell> hull, HolderLookup.Provider registries) {
        var members = new HashSet<BlockPos>();
        var roots = new ArrayList<NativeRawCell>();
        var owners = new HashSet<UUID>();
        var payloadOwners = new HashSet<UUID>();
        var hiddenOwners = new HashSet<BlockPos>();
        int owned = hull.size();
        for (var cell : hull.values()) {
            if (!block(cell.state)) continue;
            var raw = cell.tile();
            if (raw == null || !raw.hasUUID("NativeGearIdentity") || !owners.add(raw.getUUID("NativeGearIdentity"))
                || !raw.contains("GearOwnerOffset", Tag.TAG_LONG) || !raw.contains("ArmMountDirection", Tag.TAG_STRING)
                || raw.getBoolean("NativeGearInert") || raw.getBoolean("ArmAdjustingStart")
                || raw.contains("ArmPayload") || raw.contains("ArmStoredSections") || raw.contains(PUBLIC_VIEW)) {
                throw new IllegalArgumentException("Invalid carried Arm or retained ownership format");
            }
            if (raw.getBoolean("GearController")) roots.add(cell);
            else {
                if (raw.contains(NativeCarriedArmOwnership.PAYLOAD) || raw.contains(NativeCarriedArmOwnership.SECTIONS))
                    throw new IllegalArgumentException("Only the carried Arm root owns payload or hidden sections");
                members.add(cell.pos);
            }
        }
        if (roots.size() > MAX_ROOTS) throw new IllegalArgumentException("Vehicle has too many Arm assemblies (maximum 32)");
        for (var root : roots) {
            var raw = root.tile();
            var settings = NativeGearSettings.readSaved(raw);
            var columns = raw.getList("GearColumns", Tag.TAG_INT_ARRAY);
            int height = raw.getInt("GearHeight");
            double progress = raw.getDouble("GearProgress");
            var mount = Direction.valueOf(raw.getString("ArmMountDirection"));
            var offsets = new HashSet<BlockPos>();
            var arm = NativeCarriedArmOwnership.detached(root, registries);
            var hidden = new HashMap<BlockPos, NativeRawCell>();
            for (var row : NativeCarriedArmOwnership.hidden(arm, NativeVehicleStructure.LIMITS.tileBytes())) {
                if (hull.containsKey(row.pos) || !hiddenOwners.add(row.pos) || !row.tile().hasUUID("NativeGearIdentity")
                    || !owners.add(row.tile().getUUID("NativeGearIdentity"))) {
                    throw new IllegalArgumentException("A hidden Arm section has two owners");
                }
                hidden.put(row.pos, row);
                owned++;
            }
            var payload = arm.payload();
            if (payload != null) {
                if (payload.materialized() || arm.mode() == GearMotion.Mode.STATIC || !payloadOwners.add(payload.id()))
                    throw new IllegalArgumentException("Invalid or duplicate carried Arm attachment owner");
                owned += payload.size();
            }
            if (owned > NativeVehicleStructure.LIMITS.cells())
                throw new IllegalArgumentException("Vehicle Arm ownership exceeds the hull cell limit");
            if (!NativeGearEntity.savedOwnerOffset(raw).equals(BlockPos.ZERO) || settings.pushBlocks() || !raw.getString("GearKind").equals(GearTopology.FootKind.NONE.name())
                || columns.isEmpty() || columns.size() > 64 || columns.size() > 1 && !settings.join()
                || height < 1 || height > GearTopology.MAX_COLUMN_HEIGHT
                || raw.sizeInBytes() > NativeVehicleStructure.LIMITS.tileBytes() - DYNAMIC_BYTES
                || !raw.contains("GearProgress", Tag.TAG_DOUBLE) || !Double.isFinite(progress) || progress < 0 || progress > 1) {
                throw new IllegalArgumentException("Carry complete Arm columns with their mounting blocks");
            }
            for (var entry : columns) {
                int[] xyz = ((IntArrayTag) entry).getAsIntArray();
                if (xyz.length != 3) throw new IllegalArgumentException("Invalid carried Arm column");
                var offset = new BlockPos(xyz[0], xyz[1], xyz[2]);
                var top = root.pos.offset(offset);
                if (NativeGearOrientation.inverse(mount, offset).getY() != 0 || !offsets.add(offset)
                    || !hull.containsKey(top.relative(mount.getOpposite()))) {
                    throw new IllegalArgumentException("Vehicle Arm column has an invalid mount");
                }
                for (int i = 0; i < height; i++) {
                    var position = top.relative(mount, i);
                    if (root.pos.equals(position)) continue;
                    var column = hull.get(position);
                    boolean nativeMember = members.remove(position);
                    if (!nativeMember && i != 0) column = hidden.remove(position);
                    if (column == null || !column.state.is(root.state.getBlock())
                        || !column.tile().getString("ArmMountDirection").equals(mount.name())
                        || !NativeGearEntity.savedOwnerOffset(column.tile()).equals(root.pos.subtract(position))) {
                        throw new IllegalArgumentException("Vehicle is missing a member of its Arm assembly");
                    }
                }
            }
            if (!hidden.isEmpty()) throw new IllegalArgumentException("A hidden Arm section is outside its assembly");
            if (!offsets.contains(BlockPos.ZERO)) throw new IllegalArgumentException("Vehicle Arm is missing its root column");
        }
        if (!members.isEmpty()) throw new IllegalArgumentException("Vehicle Arm section has no carried controller");
    }

    static List<BlockPos> columnLinks(NativeRawCell cell) {
        if (!block(cell.state) || !cell.hasTile()) return List.of();
        var raw = cell.tile();
        if (!raw.getBoolean("GearController")) return List.of(cell.pos.offset(NativeGearEntity.savedOwnerOffset(raw)));
        var mount = Direction.valueOf(raw.getString("ArmMountDirection"));
        var columns = raw.getList("GearColumns", Tag.TAG_INT_ARRAY);
        int height = raw.getInt("GearHeight");
        if (columns.isEmpty() || columns.size() > 64 || height < 1 || height > GearTopology.MAX_COLUMN_HEIGHT)
            throw new IllegalArgumentException("Invalid carried Arm column dimensions");
        var links = new ArrayList<BlockPos>();
        for (var column : columns) {
            var xyz = ((IntArrayTag) column).getAsIntArray();
            if (xyz.length != 3 || Math.abs((long) xyz[0]) > 64 || Math.abs((long) xyz[1]) > 64 || Math.abs((long) xyz[2]) > 64)
                throw new IllegalArgumentException("Invalid carried Arm column");
            var top = cell.pos.offset(xyz[0], xyz[1], xyz[2]);
            links.add(top.relative(mount.getOpposite()));
            for (int i = 0; i < height; i++) {
                var at = top.relative(mount, i);
                if (!at.equals(cell.pos)) links.add(at);
            }
        }
        return links;
    }

    static Set<BlockPos> nativePayloadPositions(NativeTransferSnapshot physical, HolderLookup.Provider registries) {
        var positions = new HashSet<BlockPos>();
        for (var cell : physical.cells()) if (block(cell.state)) {
            var raw = cell.tile();
            if (raw.getBoolean("GearController") && raw.contains(NativeCarriedArmOwnership.PAYLOAD)) {
                var arm = NativeCarriedArmOwnership.detached(cell, registries);
                for (var at : NativeCarriedArmOwnership.nativePayloadCells(arm)) {
                    if (!positions.add(at)) throw new IllegalArgumentException("Two native Arms share a payload cell");
                }
            }
        }
        return Set.copyOf(positions);
    }

    static NativeTransferSnapshot capture(NativeTransferSnapshot physical, HolderLookup.Provider registries) {
        var cells = index(physical);
        var payloads = new HashSet<BlockPos>();
        boolean changed = false;
        for (var cell : physical.cells()) {
            if (!block(cell.state) || !cell.tile().getBoolean("GearController")) continue;
            var arm = NativeCarriedArmOwnership.detached(cell, registries);
            if (arm.payload() != null && !arm.payload().materialized()) continue;
            var selected = new LinkedHashSet<>(NativeCarriedArmOwnership.nativePayloadCells(arm));
            if (arm.settings().resourceTransfer() == ArmResource.DISABLED) {
                selected.addAll(discover(arm, cells));
            }
            var rows = new ArrayList<NativeRawCell>();
            var ownSections = new HashSet<>(arm.members());
            var hidden = NativeCarriedArmOwnership.hidden(arm, NativeVehicleStructure.LIMITS.tileBytes()).stream()
                .map(row -> row.pos).collect(java.util.stream.Collectors.toSet());
            for (var at : selected) {
                var source = cells.get(at);
                if (source == null) continue;
                if (block(source.state) || ownSections.contains(at) && !hidden.contains(at)
                    || !payloads.add(at)) throw new IllegalArgumentException("Arm attachment overlaps another hull owner");
                rows.add(source);
            }
            if (rows.isEmpty() && arm.payload() == null) continue;
            var raw = NativeCarriedArmOwnership.capture(arm, rows, registries);
            cells.put(cell.pos, new NativeRawCell(cell.pos, cell.state, raw, NativeVehicleStructure.LIMITS.tileBytes()));
            changed = true;
        }
        if (!changed) return physical;
        payloads.forEach(cells::remove);
        return new NativeTransferSnapshot(cells.values(), NativeVehicleStructure.LIMITS);
    }

    private static Set<BlockPos> discover(NativeGearEntity arm, Map<BlockPos, NativeRawCell> hull) {
        var own = new HashSet<>(arm.members());
        java.util.function.Predicate<BlockPos> occupied = at -> {
            var row = hull.get(at);
            return row != null && !own.contains(at) && !block(row.state)
                && !row.state.is(NativeVehicleBindings.CONTROLLER) && !NativeCarriedSeat.root(row.state);
        };
        var candidate = arm.columns().size() > 1
            ? NativeCarriedArmOwnership.joinedPlatform(arm, occupied)
            : Set.copyOf(NativeCarriedArmOwnership.endpointSupportCells(arm).stream().filter(occupied).toList());
        var selected = new LinkedHashSet<BlockPos>();
        for (var at : candidate) {
            boolean fixed = false;
            for (var face : Direction.values()) {
                var next = at.relative(face);
                var peer = hull.get(next);
                if (peer != null && !own.contains(next) && !candidate.contains(next)
                    && NativeVehicleStructure.touches(hull.get(at).state, peer.state, face)) fixed = true;
            }
            if (fixed) return Set.of();
            selected.add(at);
        }
        return selected;
    }

    static NativeTransferSnapshot parking(NativeTransferSnapshot worldHull, HolderLookup.Provider registries) {
        var cells = index(worldHull);
        boolean changed = false;
        for (var root : worldHull.cells()) {
            if (!block(root.state) || !root.tile().getBoolean("GearController")) continue;
            var arm = NativeCarriedArmOwnership.detached(root, registries);
            var hidden = new ArrayList<>(NativeCarriedArmOwnership.hidden(arm, NativeVehicleStructure.LIMITS.tileBytes()));
            if (arm.payload() == null && hidden.isEmpty()) continue;
            var target = NativeCarriedArmOwnership.endpoint(arm, NativeVehicleStructure.LIMITS.tileBytes());
            if (arm.payload() != null && target.isEmpty()) {
                if (arm.progress() != 0 && arm.progress() != 1)
                    throw new IllegalArgumentException("Park the carried Arm when its attachment aligns with the block grid");
                continue;
            }
            for (var row : target) {
                var occupant = cells.get(row.pos);
                if (occupant != null) {
                    if (arm.definition().kind != NativeGearDefinition.Kind.EXTENDER
                        || !arm.members().contains(row.pos)
                        || arm.columns().stream().map(root.pos::offset).anyMatch(row.pos::equals)
                        || !occupant.state.is(root.state.getBlock())
                        || !NativeGearEntity.savedOwnerOffset(occupant.tile()).equals(root.pos.subtract(row.pos))) {
                        throw new IllegalArgumentException("The parked Arm endpoint overlaps the hull");
                    }
                    hidden.add(occupant);
                }
                cells.put(row.pos, row);
            }
            var occupied = target.stream().map(row -> row.pos).collect(java.util.stream.Collectors.toSet());
            var retained = new ArrayList<NativeRawCell>();
            for (var row : hidden) {
                if (occupied.contains(row.pos)) retained.add(row);
                else if (cells.putIfAbsent(row.pos, row) != null)
                    throw new IllegalArgumentException("A parked hidden Arm section overlaps the hull");
            }
            cells.put(root.pos, new NativeRawCell(root.pos, root.state,
                NativeCarriedArmOwnership.parked(arm, target, retained, registries), NativeVehicleStructure.LIMITS.tileBytes()));
            changed = true;
        }
        return changed ? new NativeTransferSnapshot(cells.values(), NativeVehicleStructure.LIMITS) : worldHull;
    }

    private static Map<BlockPos, NativeRawCell> index(NativeTransferSnapshot snapshot) {
        var cells = new LinkedHashMap<BlockPos, NativeRawCell>();
        for (var cell : snapshot.cells()) cells.put(cell.pos, cell);
        return cells;
    }

    static void requireClearParking(ServerLevel world, NativeTransferSnapshot snapshot, NativeGroundVehicle craft) {
        var hull = index(snapshot);
        var attachments = new HashMap<BlockPos, List<ParkingBox>>();
        for (var root : snapshot.cells()) {
            if (!block(root.state) || !root.tile().getBoolean("GearController")) continue;
            var gear = NativeCarriedArmOwnership.detached(root, world.registryAccess());
            var payload = gear.payload();
            var owned = new HashSet<>(gear.members());
            List<AABB> shapes;
            if (gear.progress() > 0 && gear.progress() < 1) {
                shapes = NativeGearGeometry.mechanismBoxes(gear, gear.progress());
                owned.addAll(NativeCarriedArmOwnership.nativePayloadCells(gear));
                for (var column : gear.columns()) owned.add(root.pos.offset(column).relative(gear.mount().getOpposite()));
            } else if (payload != null && !payload.materialized()) {
                shapes = payload.boxes(gear, gear.progress());
            } else continue;
            for (var shape : shapes) {
                var box = shape.deflate(.0001);
                if (!NativeVehicleHull.loadedColumns(world, box) || !world.getWorldBorder().isWithinBounds(box)
                    || world.getBlockCollisions(null, box).iterator().hasNext()
                    || !world.getEntities(craft, box, entity -> !entity.isSpectator()).isEmpty()) {
                    throw new IllegalArgumentException("Parking is obstructed at the Arm or its attachment");
                }
                for (var at : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                    BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
                    NativeVehicleScan.requireLoaded(world, at);
                    var row = hull.get(at);
                    if (row != null && !owned.contains(at) && box.intersects(new AABB(at)))
                        throw new IllegalArgumentException("The parked Arm or its attachment overlaps the hull");
                    var cell = at.immutable();
                    var occupants = attachments.computeIfAbsent(cell, unused -> new ArrayList<>());
                    for (var previous : occupants) {
                        if (!previous.owner.equals(root.pos) && previous.box.intersects(box))
                            throw new IllegalArgumentException("Two parked Arm attachments overlap");
                    }
                    occupants.add(new ParkingBox(root.pos, box));
                }
            }
        }
    }

    private record ParkingBox(BlockPos owner, AABB box) {}

    static void rotate(CompoundTag raw, Rotation rotation) {
        var mount = Direction.valueOf(raw.getString("ArmMountDirection"));
        var nextMount = rotation.rotate(mount);
        raw.putString("ArmMountDirection", nextMount.name());
        NativeGearEntity.rotateSavedOwnerOffset(raw, rotation);
        var columns = raw.getList("GearColumns", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < columns.size(); i++) {
            var xyz = columns.getIntArray(i);
            var offset = new BlockPos(xyz[0], xyz[1], xyz[2]).rotate(rotation);
            columns.set(i, new IntArrayTag(new int[]{offset.getX(), offset.getY(), offset.getZ()}));
        }
        for (var field : List.of("GearDirection", "ArmKinkDirection")) if (raw.contains(field, Tag.TAG_STRING)) {
            var direction = GearMotion.Direction.valueOf(raw.getString(field));
            var old = NativeGearOrientation.vector(mount, new BlockPos(direction.axisX(), 0, direction.axisZ()));
            var local = NativeGearOrientation.inverse(nextMount, old.rotate(rotation));
            for (var candidate : GearMotion.Direction.values()) {
                if (candidate.axisX() == local.getX() && candidate.axisZ() == local.getZ()) {
                    raw.putString(field, candidate.name());
                    break;
                }
            }
        }
    }

    boolean readyToPark() {
        for (var arm : arms) {
            var gear = arm.gear;
            if (gear.blocked() || gear.progress() != (gear.target() ? 1 : 0)
                || !gear.target() && gear.payload() == null && !gear.hasStoredSections()) return false;
        }
        return true;
    }

    int reservedBytes() { return arms.size() * DYNAMIC_BYTES; }

    CompoundTag poses() {
        var result = new CompoundTag();
        for (var arm : arms) {
            var gear = arm.gear;
            if (gear.mode() == GearMotion.Mode.STATIC) continue;
            int phase = (int)Math.round(gear.progress() * 65535);
            if (gear.target()) phase |= 1 << 16;
            if (gear.retractionStroke()) phase |= 1 << 17;
            result.putInt(Long.toString(arm.cell.pos.asLong()), phase);
        }
        return result;
    }

    List<AABB> collision() {
        collisionByRoot();
        return collision;
    }

    Map<BlockPos, List<AABB>> collisionByRoot() {
        if (collisionRevision != revision) {
            var result = new ArrayList<AABB>();
            var owned = new LinkedHashMap<BlockPos, List<AABB>>();
            for (var arm : arms) {
                var boxes = arm.gear.collisionBoxes().stream().map(box -> box.move(-.5, 0, -.5)).toList();
                result.addAll(boxes);
                owned.put(arm.cell.pos, boxes);
            }
            collision = List.copyOf(result);
            collisionByRoot = Collections.unmodifiableMap(owned);
            collisionRevision = revision;
        }
        return collisionByRoot;
    }
    Set<BlockPos> payloadRoots() { return payloadRoots; }

    NativeGearEntity gearAt(BlockPos root) {
        var arm = roots.get(root);
        return arm == null ? null : arm.gear;
    }

    int revision() { return revision; }
    List<Arm> arms() { return arms; }

    NativeRawCell updated(NativeRawCell cell, HolderLookup.Provider registries) {
        var arm = roots.get(cell.pos);
        return arm == null || !arm.changed ? cell : new NativeRawCell(cell.pos, cell.state,
            arm.gear.saveWithFullMetadata(registries), NativeVehicleStructure.LIMITS.tileBytes());
    }

    void tick(NativeGroundVehicle craft, NativeVehicleResources resources) {
        for (var arm : arms) {
            var gear = arm.gear;
            if (!craft.drivesCell(arm.cell.pos) || gear.mode() == GearMotion.Mode.STATIC || gear.settings().trigger() == 0) continue;
            boolean power;
            var channels = arm.channels;
            if (channels.isEmpty()) power = resources.localLevel(arm.cell.pos) > 0;
            else {
                boolean any = gear.settings().legacyAnyChannels();
                power = !any;
                for (var channel : channels) {
                    boolean signal = resources.channelLevel(craft, arm.cell.pos, channel) > 0;
                    power = any ? power || signal : power && signal;
                    if (power == any) break;
                }
            }
            boolean target = gear.target(), blocked = gear.blocked();
            if ((!arm.known && !gear.parkingHeld()) || (arm.known && arm.power != power)) {
                if (gear.parkingHeld()) gear.releaseCarriedParkingHold();
                target = gear.settings().trigger() == 2 ? power : !power;
                blocked = false;
            }
            var phase = gear.progress();
            boolean retracting = gear.definition().kind == NativeGearDefinition.Kind.EXTENDER
                && (gear.retractionStroke() || phase == 1 && !target);
            if (!gear.parkingHeld() && !blocked && phase != (target ? 1 : 0)) {
                // The native latch changes the arm's geometry before the first retracting step.
                gear.carriedPose(phase, target, retracting, power, false);
                double next = GearMotion.advance(phase, target, 1, NativeGearEntity.DURATION);
                if (clear(craft, arm, phase, next)) phase = next;
                else {
                    blocked = true;
                    var endpoint = gear.lastNativeEndpoint();
                    if (phase != endpoint && clearPath(craft, arm, phase, endpoint)) {
                        phase = endpoint;
                        target = endpoint == 1;
                    }
                }
            }
            if (arm.phase != phase || arm.target != target || arm.power != power || !arm.known || arm.blocked != blocked) {
                gear.carriedPose(phase, target, retracting && !(phase == 1 && target), power, blocked);
                arm.phase = phase;
                arm.target = target;
                arm.power = power;
                arm.known = true;
                arm.blocked = blocked;
                arm.changed = true;
                revision++;
            }
        }
    }

    private boolean clearPath(NativeGroundVehicle craft, Arm owner, double from, double to) {
        for (int i = 0; i < NativeGearEntity.DURATION && from != to; i++) {
            var next = GearMotion.advance(from, to == 1, 1, NativeGearEntity.DURATION);
            if (!clear(craft, owner, from, next)) return false;
            from = next;
        }
        return from == to;
    }

    private boolean clear(NativeGroundVehicle craft, Arm owner, double before, double after) {
        var first = NativeGearGeometry.boxes(owner.gear, before);
        var second = NativeGearGeometry.boxes(owner.gear, after);
        if (first.size() != second.size()) return false;
        int mechanismCount = NativeGearGeometry.mechanismBoxes(owner.gear, before).size();
        for (int i = 0; i < first.size(); i++) {
            if (first.get(i).equals(second.get(i))) continue;
            var sweep = NativeGearGeometry.swept(owner.gear, first.get(i), second.get(i), before, after);
            if (sweep.getXsize() <= 0 || sweep.getYsize() <= 0 || sweep.getZsize() <= 0) continue;
            for (var at : BlockPos.betweenClosed(BlockPos.containing(sweep.minX, sweep.minY, sweep.minZ),
                BlockPos.containing(sweep.maxX, sweep.maxY, sweep.maxZ))) {
                if (owner.clearCells.contains(at) || !hull.containsKey(at) || craft.bodyAt(at) != craft.bodyAt(owner.cell.pos)) continue;
                var cell = new AABB(at);
                if (!cell.intersects(sweep)) continue;
                // A single level hinge starting at zero moves the socket monotonically away from
                // its home face along the mounting axis. Arc padding can overlap an exactly flush dock.
                boolean socket = i < mechanismCount && (i + 1) % (mechanismCount / owner.gear.columns().size()) == 0;
                if (socket && owner.levelDocks.contains(at) && !cell.intersects(first.get(i).minmax(second.get(i)))) continue;
                return false;
            }
            for (var other : arms) {
                if (other == owner || craft.bodyAt(other.cell.pos) != craft.bodyAt(owner.cell.pos)) continue;
                for (var box : other.gear.collisionBoxes()) if (box.intersects(sweep)) return false;
            }
            if (!craft.armSweepClear(owner.cell.pos, sweep.move(-.5, 0, -.5))) return false;
        }
        return true;
    }

    static final class Arm {
        final NativeRawCell cell;
        final NativeGearEntity gear;
        final List<ChannelList> channels;
        final Set<BlockPos> clearCells;
        final Set<BlockPos> levelDocks;
        boolean target, blocked, power, known, changed;
        double phase;

        Arm(NativeRawCell cell, NativeGearEntity gear, CompoundTag raw) {
            this.cell = cell;
            this.gear = gear;
            phase = gear.progress();
            target = gear.target();
            blocked = gear.blocked();
            known = raw.getBoolean("GearSignalKnown");
            power = raw.getBoolean("GearLastSignal");
            var bank = gear.settings().channels();
            var selected = new ArrayList<ChannelList>();
            for (int i = 0; i < bank.size(); i++) selected.add(ChannelList.of(bank.get(i)));
            channels = List.copyOf(selected);
            var exact = new HashSet<>(gear.members());
            for (var column : gear.columns()) exact.add(cell.pos.offset(column).relative(gear.mount().getOpposite()));
            clearCells = Set.copyOf(exact);
            var settings = gear.settings();
            var docks = new HashSet<BlockPos>();
            if (gear.mode() == GearMotion.Mode.ROTATE_LEVEL && settings.hingeMode() == ArmHinge.Mode.SINGLE
                && settings.startAngle() == 0 && Math.abs(settings.activeAngle()) <= 90
                && settings.resourceTransfer() != ArmResource.DISABLED) {
                for (var column : gear.columns()) {
                    var dock = NativeGearResourceTransfer.carriedHome(gear, cell.pos.offset(column));
                    if (dock != null) docks.add(dock.cell());
                }
            }
            levelDocks = Set.copyOf(docks);
        }
    }
}
