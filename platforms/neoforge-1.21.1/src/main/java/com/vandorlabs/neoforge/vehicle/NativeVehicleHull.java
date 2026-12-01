package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.coupler.NativeCouplerBlock;
import com.vandorlabs.physics.OrientedBounds;
import com.vandorlabs.physics.RigidTransform;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.levelgen.Heightmap;
import com.vandorlabs.neoforge.landing.NativeSideWheel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Local immutable collision shapes. World contacts only query already loaded terrain. */
final class NativeVehicleHull {
    private static final double EPSILON = 1e-6;
    private static final int MAX_SHAPES = 4 * com.vandorlabs.vehicle.VehicleHullLimits.MAX_BLOCKS;

    enum FlightContact { CLEAR, WHEEL, OBSTRUCTION }

    private record Cluster(BlockPos origin, boolean wheel, int body, BlockPos coupler) {}
    private record Group(AABB bounds, List<AABB> shapes, boolean wheel, int body, BlockPos coupler) {}
    private record Contact(OrientedBounds hull, OrientedBounds terrain, boolean wheel) {}
    private record Target(BlockPos pos, List<AABB> shapes) {}

    private final List<Group> groups;
    private final List<Target> targets;
    private final Set<BlockPos> couplers;
    private final AABB bounds;
    private final double radius;
    private final Map<BlockPos, NativeTaxiWheels.Wheel> wheels;
    private final double contactFloor;
    private Direction measuredFacing;
    private NativeTaxiWheels taxiWheels;
    private final Supplier<Map<BlockPos, List<AABB>>> mechanism;
    private final Map<BlockPos, List<AABB>> canopy;
    private final NativeVehicleArticulation articulation;
    private final AABB[] bodyBounds;
    private Map<BlockPos, List<AABB>> priorMechanism;
    private List<Group> mechanicalGroups = List.of();
    private AABB mechanicalBounds;

    boolean isCoupler(BlockPos at) {
        return couplers.contains(at);
    }

    NativeVehicleHull(Map<BlockPos, BlockState> cells, Supplier<Map<BlockPos, List<AABB>>> mechanism,
                      Map<BlockPos, List<AABB>> customCollision, Map<BlockPos, List<AABB>> canopy,
                      NativeVehicleArticulation articulation) {
        this.mechanism = mechanism;
        this.canopy = canopy;
        this.articulation = articulation;
        bodyBounds = new AABB[articulation.bodies()];
        var view = new SnapshotBlocks(Map.copyOf(cells));
        var clusters = new LinkedHashMap<Cluster, List<AABB>>();
        var selection = new ArrayList<Target>();
        var couplers = new HashSet<BlockPos>();
        var wheelBounds = new LinkedHashMap<BlockPos, AABB>();
        double lowest = Double.POSITIVE_INFINITY;
        AABB envelope = null;
        int count = 0;
        for (var cell : cells.entrySet()) {
            BlockPos at = cell.getKey();
            BlockState state = cell.getValue();
            if (state.isAir()) continue;
            if (state.getBlock() instanceof NativeCouplerBlock) couplers.add(at);
            int body = articulation.bodyAt(at);
            // An entity is centered in the controller cell horizontally. The cell's base remains local Y=0.
            AABB volume = new AABB(at).move(-.5, 0, -.5);
            envelope = envelope == null ? volume : envelope.minmax(volume);
            bodyBounds[body] = bodyBounds[body] == null ? volume : bodyBounds[body].minmax(volume);
            if (NativeVehicleCanopies.block(state) || NativeVehicleMechanisms.block(state)) continue;
            var custom = customCollision.get(at);
            var outline = custom == null ? state.getShape(view, at, CollisionContext.empty()).toAabbs() : custom;
            if (!outline.isEmpty()) {
                selection.add(new Target(at, outline.stream().map(box -> box.move(at).move(-.5, 0, -.5)).toList()));
            }
            if (mechanism != null && NativeVehicleArms.block(state)) continue;
            var collision=custom==null?state.getCollisionShape(view, at, CollisionContext.empty()).toAabbs():custom;
            for (var part : collision) {
                if (++count > MAX_SHAPES) throw new IllegalArgumentException("Vehicle collision shape limit");
                AABB box = part.move(at).move(-.5, 0, -.5);
                var cluster = new BlockPos(at.getX() >> 2, at.getY() >> 2, at.getZ() >> 2);
                boolean wheel = state.getBlock() instanceof NativeSideWheel && articulation.drivenCells().contains(at);
                if (body == 0 && wheel && state.getBlock() instanceof NativeSideWheel sideWheel) {
                    wheelBounds.merge(sideWheel.root(at, state), box, AABB::minmax);
                }
                if (body == 0) lowest = Math.min(lowest, box.minY);
                var head = articulation.active() && state.getBlock() instanceof NativeCouplerBlock ? at : null;
                clusters.computeIfAbsent(new Cluster(cluster, wheel, body, head), key -> new ArrayList<>()).add(box);
            }
        }
        this.couplers = Set.copyOf(couplers);
        if (envelope == null || count == 0) throw new IllegalArgumentException("Vehicle has no collision shape");
        var assembled = new ArrayList<Group>(clusters.size());
        for (var entry : clusters.entrySet()) {
            var members = entry.getValue();
            AABB extent = members.getFirst();
            for (var box : members) extent = extent.minmax(box);
            envelope = envelope.minmax(extent);
            var cluster = entry.getKey();
            bodyBounds[cluster.body] = bodyBounds[cluster.body].minmax(extent);
            assembled.add(new Group(extent, List.copyOf(members), cluster.wheel, cluster.body, cluster.coupler));
        }
        groups = List.copyOf(assembled);
        targets = List.copyOf(selection);
        bounds = envelope;
        radius = radius(bounds);
        var contacts = new LinkedHashMap<BlockPos, NativeTaxiWheels.Wheel>();
        for (var entry : wheelBounds.entrySet()) {
            var size = ((NativeSideWheel)cells.get(entry.getKey()).getBlock()).size();
            contacts.put(entry.getKey(), new NativeTaxiWheels.Wheel(entry.getValue(), size));
        }
        wheels = java.util.Collections.unmodifiableMap(contacts);
        contactFloor = lowest;
    }

    NativeTaxiWheels taxiWheels(Direction facing) {
        if (measuredFacing != facing) {
            measuredFacing = facing;
            taxiWheels = new NativeTaxiWheels(wheels, contactFloor, facing);
        }
        return taxiWheels;
    }

    private static double radius(AABB bounds) {
        double rx = Math.max(Math.abs(bounds.minX), Math.abs(bounds.maxX));
        double rz = Math.max(Math.abs(bounds.minZ), Math.abs(bounds.maxZ));
        double ry = Math.max(Math.abs(bounds.minY), Math.abs(bounds.maxY));
        return Math.sqrt(rx * rx + rz * rz + ry * ry);
    }

    AABB bounds(Vec3 at, float yaw, float pitch, float bank, Direction facing) {
        return bounds(transform(at, yaw, pitch, bank, facing), articulation.current());
    }

    private AABB bounds(RigidTransform root, NativeVehicleArticulation.Frame frame) {
        if (!articulation.active()) return broad(shape(activeBounds(), root));
        AABB envelope = null;
        for (int body = 0; body < bodyBounds.length; body++) {
            var volume = broad(shape(bodyBounds[body], root.then(frame.bodies[body])));
            envelope = envelope == null ? volume : envelope.minmax(volume);
        }
        for (var group : mechanismGroups()) {
            envelope = envelope.minmax(broad(shape(group.bounds, root.then(frame.bodies[group.body]))));
        }
        return envelope;
    }

    private List<Group> mechanismGroups() {
        if (mechanism == null && canopy.isEmpty()) return List.of();
        var current = mechanism == null ? Map.<BlockPos, List<AABB>>of() : mechanism.get();
        if (current != priorMechanism) {
            priorMechanism = current;
            var clusters = new LinkedHashMap<Cluster, List<AABB>>();
            AABB enclosing = null;
            for (var entry : com.google.common.collect.Iterables.concat(current.entrySet(), canopy.entrySet())) {
                int body = articulation.bodyAt(entry.getKey());
                for (var box : entry.getValue()) {
                    var center = box.getCenter();
                    var chunk = new BlockPos(Mth.floor(center.x) >> 2, Mth.floor(center.y) >> 2, Mth.floor(center.z) >> 2);
                    clusters.computeIfAbsent(new Cluster(chunk, false, body, null), unused -> new ArrayList<>()).add(box);
                    enclosing = enclosing == null ? box : enclosing.minmax(box);
                }
            }
            var groups = new ArrayList<Group>(clusters.size());
            for (var entry : clusters.entrySet()) {
                var members = entry.getValue();
                groups.add(new Group(members.stream().reduce(AABB::minmax).orElseThrow(), members, false, entry.getKey().body, null));
            }
            mechanicalGroups = List.copyOf(groups);
            mechanicalBounds = enclosing;
        }
        return mechanicalGroups;
    }

    private AABB activeBounds() {
        mechanismGroups();
        return mechanicalBounds == null ? bounds : bounds.minmax(mechanicalBounds);
    }

    private double activeRadius() {
        mechanismGroups();
        return mechanicalBounds == null ? radius : Math.max(radius, radius(mechanicalBounds));
    }

    static RigidTransform transform(Vec3 at, float yaw, float pitch, float bank, Direction facing) {
        var attitude = RigidTransform.translation(at.x, at.y, at.z)
                .then(RigidTransform.joint(0, 0, 0, facing.getStepX(), facing.getStepZ(), yaw, pitch));
        return bank == 0 ? attitude : attitude.then(RigidTransform.rotation(facing.getStepX(), 0, facing.getStepZ(), bank));
    }

    static Vec3 rotate(Vec3 point, float yaw, float pitch, Direction facing) {
        return rotate(point, yaw, pitch, 0, facing);
    }

    static Vec3 rotate(Vec3 point, float yaw, float pitch, float bank, Direction facing) {
        double[] result = transform(Vec3.ZERO, yaw, pitch, bank, facing).point(point.x, point.y, point.z);
        return new Vec3(result[0], result[1], result[2]);
    }

    static Vec3 inverse(Vec3 point, Vec3 at, float yaw, float pitch, float bank, Direction facing) {
        double[] result = transform(at, yaw, pitch, bank, facing).inverse(point.x, point.y, point.z);
        return new Vec3(result[0], result[1], result[2]);
    }

    private static OrientedBounds shape(AABB box, RigidTransform transform) {
        return new OrientedBounds(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, transform);
    }

    private static AABB broad(OrientedBounds box) {
        return new AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    static AABB worldBox(NativeGroundVehicle craft, AABB local) {
        return broad(shape(local, transform(craft.position(), craft.getYRot(), craft.hullPitch(), craft.hullBank(), craft.facing())));
    }

    /** The Arm's swept box is expressed in its own section's controller-relative coordinates. */
    boolean armSweepClear(NativeGroundVehicle craft, BlockPos owner, AABB local) {
        int body = articulation.bodyAt(owner);
        var relative = articulation.current().bodies[body];
        if (articulation.active()) {
            var posed = shape(local, relative);
            if (intersectsOtherBody(posed, body, groups) || intersectsOtherBody(posed, body, mechanismGroups())) return false;
        }
        var root = transform(craft.position(), craft.getYRot(), craft.hullPitch(), craft.hullBank(), craft.facing());
        var posed = shape(local, root.then(relative));
        var bounds = broad(posed);
        var level = craft.level();
        if (!loadedColumns(level, bounds) || !level.getWorldBorder().isWithinBounds(bounds)) return false;
        for (var collision : level.getBlockCollisions(craft, bounds)) {
            for (var box : collision.toAabbs()) if (posed.intersects(shape(box, RigidTransform.IDENTITY))) return false;
        }
        for (var entity : level.getEntities(craft, bounds, e -> !e.isSpectator() && e.getRootVehicle() != craft)) {
            if (posed.intersects(shape(entity.getBoundingBox(), RigidTransform.IDENTITY))) return false;
        }
        return true;
    }

    private boolean intersectsOtherBody(OrientedBounds sweep, int owner, List<Group> candidates) {
        for (var group : candidates) {
            if (group.body == owner) continue;
            var pose = articulation.current().bodies[group.body];
            if (!sweep.intersects(shape(group.bounds, pose))) continue;
            for (var box : group.shapes) if (sweep.intersects(shape(box, pose))) return true;
        }
        return false;
    }

    static boolean loadedColumns(Level world, AABB bounds) {
        for (int x = Mth.floor(bounds.minX) >> 4; x <= Mth.floor(bounds.maxX) >> 4; x++) {
            for (int z = Mth.floor(bounds.minZ) >> 4; z <= Mth.floor(bounds.maxZ) >> 4; z++) {
                if (world.getChunkSource().getChunkNow(x, z) == null) return false;
            }
        }
        return true;
    }

    private List<Contact> contacts(NativeGroundVehicle craft, Vec3 at, float yaw, float pitch, float bank, Vec3 travel) {
        var pose = transform(at, yaw, pitch, bank, craft.facing());
        var frame = articulation.current();
        var envelope = bounds(pose, frame).expandTowards(travel).inflate(EPSILON);
        if (!craft.level().getWorldBorder().isWithinBounds(envelope) || !loadedColumns(craft.level(), envelope)
                || envelope.minY < craft.level().getMinBuildHeight() - EPSILON
                || craft.level().dimension() != Level.OVERWORLD && envelope.maxY > craft.level().getMaxBuildHeight() + EPSILON) return null;
        var contacts = new ArrayList<Contact>();
        for (var group : groups) appendContacts(craft, group, pose.then(frame.bodies[group.body]), travel, contacts);
        for (var group : mechanismGroups()) appendContacts(craft, group, pose.then(frame.bodies[group.body]), travel, contacts);
        return contacts;
    }

    private static void appendContacts(NativeGroundVehicle craft, Group group, RigidTransform pose,
                                       Vec3 travel, List<Contact> contacts) {
        var sweep = broad(shape(group.bounds, pose)).expandTowards(travel).inflate(EPSILON);
        var obstacles = new ArrayList<AABB>();
        for (var candidate : craft.level().getBlockCollisions(craft, sweep)) obstacles.addAll(candidate.toAabbs());
        if (obstacles.isEmpty()) return;
        for (var local : group.shapes) {
            var body = shape(local, pose);
            var volume = broad(body).expandTowards(travel);
            for (var terrain : obstacles) {
                if (volume.intersects(terrain)) contacts.add(new Contact(body, shape(terrain, RigidTransform.IDENTITY), group.wheel));
            }
        }
    }

    ArticulatedMove articulate(NativeGroundVehicle craft, double airborne) {
        return new ArticulatedMove(craft, airborne);
    }

    /** One tick's bounded sweep. Probes hold only immutable candidates until the caller commits. */
    final class ArticulatedMove {
        private static final int MAX_WORK = 800_000;
        private static final double SAMPLE = .08;
        private final NativeGroundVehicle craft;
        private final double airborne;
        private final NativeVehicleArticulation.Frame base = articulation.current();
        private final RigidTransform original;
        private final List<Group> activeGroups;
        private final Map<BlockPos, List<AABB>> terrain = new java.util.HashMap<>();
        private int work;

        record Pose(Vec3 position, float yaw, float pitch, float bank, NativeVehicleArticulation.Frame frame) {}

        ArticulatedMove(NativeGroundVehicle craft, double airborne) {
            this.craft = craft;
            this.airborne = airborne;
            original = transform(craft.position(), craft.getYRot(), craft.hullPitch(), craft.hullBank(), craft.facing());
            var shapes = new ArrayList<Group>(groups);
            shapes.addAll(mechanismGroups());
            activeGroups = List.copyOf(shapes);
        }

        Pose start() {
            return new Pose(craft.position(), craft.getYRot(), craft.hullPitch(), craft.hullBank(), base);
        }

        void commit(Pose pose) {
            articulation.commit(pose.frame);
        }

        private boolean spend(int amount) {
            if (amount > MAX_WORK - work) {
                work = MAX_WORK;
                return false;
            }
            work += amount;
            return true;
        }

        Pose advance(Pose from, Vec3 at, float yaw, float pitch, float bank) {
            Pose accepted = from;
            if (at.equals(from.position) && yaw == from.yaw && pitch == from.pitch && bank == from.bank) return accepted;
            int steps = Math.max(1, (int)Math.ceil(from.position.distanceTo(at) / .16));
            steps = Math.min(256, Math.max(steps, (int)Math.ceil(
                    (Math.abs(Mth.wrapDegrees(yaw - from.yaw)) + Math.abs(pitch - from.pitch)
                            + Math.abs(Mth.wrapDegrees(bank - from.bank))) / .8)));
            double previous = 0;
            for (int step = 1; step <= steps && work < MAX_WORK; step++) {
                double fraction = (double)step / steps;
                var point = from.position.lerp(at, fraction);
                float heading = Mth.rotLerp((float)fraction, from.yaw, yaw);
                float inclination = Mth.lerp((float)fraction, from.pitch, pitch);
                float roll = Mth.rotLerp((float)fraction, from.bank, bank);
                var root = transform(point, heading, inclination, roll, craft.facing());
                var fitted = articulation.propose(base, original, root, airborne, this::ground);
                var next = next(accepted, point, heading, inclination, roll, fitted);
                if (next == null) {
                    double rejected = fraction;
                    for (int i = 0; i < 9 && work < MAX_WORK; i++) {
                        fraction = (previous + rejected) / 2;
                        point = from.position.lerp(at, fraction);
                        heading = Mth.rotLerp((float)fraction, from.yaw, yaw);
                        inclination = Mth.lerp((float)fraction, from.pitch, pitch);
                        roll = Mth.rotLerp((float)fraction, from.bank, bank);
                        root = transform(point, heading, inclination, roll, craft.facing());
                        fitted = articulation.propose(base, original, root, airborne, this::ground);
                        next = next(accepted, point, heading, inclination, roll, fitted);
                        if (next != null) {
                            accepted = next;
                            previous = fraction;
                        } else rejected = fraction;
                    }
                    break;
                }
                accepted = next;
                previous = fraction;
            }
            return accepted;
        }

        private Pose next(Pose from, Vec3 at, float yaw, float pitch, float bank, NativeVehicleArticulation.Frame fitted) {
            var held = new Pose(at, yaw, pitch, bank, from.frame);
            boolean falling = airborne == 0 && !craft.onGround() && at.y < from.position.y
                    && at.x == from.position.x && at.z == from.position.z && yaw == from.yaw;
            if (falling && sweeps(from, held)) return held;
            var proposed = new Pose(at, yaw, pitch, bank, fitted);
            if (sweeps(from, proposed)) return proposed;
            // Trailer pitch is a suspension probe. A terrain hit can still admit the new steering yaw.
            var supported = articulation.withPitch(fitted, from.frame, false);
            if (supported != fitted) {
                var stable = new Pose(at, yaw, pitch, bank, supported);
                if (sweeps(from, stable)) return stable;
            }
            if (at.y < from.position.y && airborne == 0) {
                // Lift a pitched trailer toward level when its tail would suspend the lead section.
                var leveled = articulation.withPitch(fitted, base, true);
                if (leveled != fitted && leveled != supported) {
                    var recovery = new Pose(at, yaw, pitch, bank, leveled);
                    if (sweeps(from, recovery)) return recovery;
                }
            }
            var midpoint = new Pose(at, yaw, pitch, bank, articulation.between(from.frame, fitted, .5));
            if (sweeps(from, midpoint)) return midpoint;
            return !falling && sweeps(from, held) ? held : null;
        }

        Pose settle(Pose pose) {
            var root = transform(pose.position, pose.yaw, pose.pitch, pose.bank, craft.facing());
            var candidate = articulation.propose(base, original, root, airborne, this::ground);
            var next = next(pose, pose.position, pose.yaw, pose.pitch, pose.bank, candidate);
            return next == null ? pose : next;
        }

        boolean releaseSweep(RigidTransform[] source, RigidTransform[] target) {
            double distance = 0;
            for (var group : activeGroups)
                distance = Math.max(distance, displacement(group.bounds, source[group.body], target[group.body]));
            int steps = Math.max(1, (int)Math.ceil(distance / .045));
            if (distance > 1.5) return false;
            for (int step = 1; step <= steps; step++) {
                double part = (double)step / steps;
                var transforms = new RigidTransform[source.length];
                for (int body = 0; body < transforms.length; body++)
                    transforms[body] = RigidTransform.interpolate(source[body], target[body], part);
                if (!safe(transforms)) return false;
            }
            return true;
        }

        boolean stopSupported(Pose pose) {
            var root = transform(pose.position, pose.yaw, pose.pitch, pose.bank, craft.facing());
            var below = RigidTransform.translation(0, -.035, 0).then(root);
            return safe(root, pose.frame) && !safe(below, pose.frame) && work < MAX_WORK;
        }

        boolean clearPose() { return safe(original, base); }

        private boolean sweeps(Pose before, Pose after) {
            var first = transform(before.position, before.yaw, before.pitch, before.bank, craft.facing());
            var last = transform(after.position, after.yaw, after.pitch, after.bank, craft.facing());
            var b = bodyTransforms(first, before.frame);
            var e = bodyTransforms(last, after.frame);
            if (!spend(8 * activeGroups.size())) return false;
            double distance = 0;
            for (var group : activeGroups) distance = Math.max(distance, displacement(group.bounds, b[group.body], e[group.body]));
            int samples = Math.max(1, (int)Math.ceil(distance / SAMPLE));
            if (samples > 256) return false;
            for (int sample = 1; sample <= samples; sample++) {
                double fraction = (double)sample / samples;
                var point = before.position.lerp(after.position, fraction);
                var root = transform(point, Mth.rotLerp((float)fraction, before.yaw, after.yaw),
                        Mth.lerp((float)fraction, before.pitch, after.pitch),
                        Mth.rotLerp((float)fraction, before.bank, after.bank), craft.facing());
                if (!safe(root, articulation.between(before.frame, after.frame, fraction))) return false;
            }
            return true;
        }

        private double ground(Vec3 point) {
            var probe = new AABB(point.x - .15, point.y - 2, point.z - .15,
                    point.x + .15, point.y + .5, point.z + .15);
            var obstacles = obstacles(probe);
            if (obstacles == null) return point.y;
            double height = Double.NEGATIVE_INFINITY;
            for (var box : obstacles)
                if (box.intersects(probe) && box.maxY <= point.y + .50001)
                    height = Math.max(height, box.maxY);
            return height == Double.NEGATIVE_INFINITY ? point.y : height;
        }

        private List<AABB> obstacles(AABB area) {
            if (!loadedColumns(craft.level(), area)) return null;
            var result = new ArrayList<AABB>();
            for (int x = Mth.floor(area.minX) >> 2; x <= Mth.floor(area.maxX) >> 2; x++) {
                for (int y = Mth.floor(area.minY) >> 2; y <= Mth.floor(area.maxY) >> 2; y++) {
                    for (int z = Mth.floor(area.minZ) >> 2; z <= Mth.floor(area.maxZ) >> 2; z++) {
                        var key = new BlockPos(x, y, z);
                        var boxes = terrain.get(key);
                        if (boxes == null) {
                            if (!spend(128)) return null;
                            boxes = new ArrayList<>();
                            var region = new AABB(x * 4, y * 4, z * 4, x * 4 + 4, y * 4 + 4, z * 4 + 4);
                            for (var candidate : craft.level().getBlockCollisions(craft, region)) boxes.addAll(candidate.toAabbs());
                            terrain.put(key, boxes);
                        }
                        if (!spend(boxes.size())) return null;
                        for (var box : boxes) if (box.intersects(area)) result.add(box);
                    }
                }
            }
            return result;
        }

        boolean safe(RigidTransform root, NativeVehicleArticulation.Frame frame) {
            return safe(bodyTransforms(root, frame));
        }

        private boolean safe(RigidTransform[] transforms) {
            if (!spend(15 * activeGroups.size())) return false;
            var volumes = new AABB[activeGroups.size()];
            var exact = new OrientedBounds[activeGroups.size()][];
            for (int i = 0; i < activeGroups.size(); i++) {
                var group = activeGroups.get(i);
                var transform = transforms[group.body];
                var area = broad(shape(group.bounds, transform));
                volumes[i] = area;
                var border = craft.level().getWorldBorder();
                if (area.minX < border.getMinX() || area.maxX > border.getMaxX()
                        || area.minZ < border.getMinZ() || area.maxZ > border.getMaxZ()
                        || area.minY < craft.level().getMinBuildHeight() - EPSILON
                        || craft.level().dimension() != Level.OVERWORLD && area.maxY > craft.level().getMaxBuildHeight() + EPSILON)
                    return false;
                var terrain = obstacles(area);
                if (terrain == null) return false;
                if (terrain.isEmpty()) continue;
                if (!spend(group.shapes.size() * terrain.size())) return false;
                var posed = exact[i] = posed(group, transform);
                for (var obstacle : terrain) {
                    var fixed = shape(obstacle, RigidTransform.IDENTITY);
                    for (var part : posed) if (part.intersects(fixed)) return false;
                }
            }
            for (int i = 0; i < activeGroups.size(); i++) {
                var a = activeGroups.get(i);
                for (int j = i + 1; j < activeGroups.size(); j++) {
                    var b = activeGroups.get(j);
                    if (a.body == b.body) continue;
                    if (!spend(1)) return false;
                    if (!volumes[i].intersects(volumes[j]) || articulation.paired(a.coupler, b.coupler)) continue;
                    if (!spend(a.shapes.size() * b.shapes.size())) return false;
                    if (exact[i] == null) exact[i] = posed(a, transforms[a.body]);
                    if (exact[j] == null) exact[j] = posed(b, transforms[b.body]);
                    for (var first : exact[i]) for (var second : exact[j]) if (first.intersects(second)) return false;
                }
            }
            return true;
        }

        private RigidTransform[] bodyTransforms(RigidTransform root, NativeVehicleArticulation.Frame frame) {
            var result = new RigidTransform[frame.bodies.length];
            for (int i = 0; i < result.length; i++) result[i] = root.then(frame.bodies[i]);
            return result;
        }

        private OrientedBounds[] posed(Group group, RigidTransform transform) {
            var result = new OrientedBounds[group.shapes.size()];
            for (int i = 0; i < result.length; i++) result[i] = shape(group.shapes.get(i), transform);
            return result;
        }
    }

    boolean intersects(NativeGroundVehicle first, NativeGroundVehicle second) {
        if (!first.getBoundingBox().intersects(second.getBoundingBox())) return false;
        var aPose = transform(first.position(), first.getYRot(), first.hullPitch(), first.hullBank(), first.facing());
        var bPose = transform(second.position(), second.getYRot(), second.hullPitch(), second.hullBank(), second.facing());
        var aFrame = articulation.current();
        var other = second.hull();
        var bFrame = other.articulation.current();
        int work = 0;
        for (var a : com.google.common.collect.Iterables.concat(groups, mechanismGroups())) {
            var aTransform = aPose.then(aFrame.bodies[a.body]);
            var aBounds = broad(shape(a.bounds, aTransform));
            for (var b : com.google.common.collect.Iterables.concat(other.groups, other.mechanismGroups())) {
                if (++work > 800_000) return true;
                var bTransform = bPose.then(bFrame.bodies[b.body]);
                if (!aBounds.intersects(broad(shape(b.bounds, bTransform)))) continue;
                for (var aPart : a.shapes) {
                    var posed = shape(aPart, aTransform);
                    for (var bPart : b.shapes) {
                        if (++work > 800_000 || posed.intersects(shape(bPart, bTransform))) return true;
                    }
                }
            }
        }
        return false;
    }

    private static double displacement(AABB box, RigidTransform first, RigidTransform second) {
        double max = 0;
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? box.minX : box.maxX;
            double y = (i & 2) == 0 ? box.minY : box.maxY;
            double z = (i & 4) == 0 ? box.minZ : box.maxZ;
            var a = first.point(x, y, z);
            var b = second.point(x, y, z);
            double dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
            max = Math.max(max, dx * dx + dy * dy + dz * dz);
        }
        return Math.sqrt(max);
    }

    double length(Direction facing) {
        return facing.getAxis() == Direction.Axis.X ? bounds.getXsize() : bounds.getZsize();
    }

    int launchTicks() { return Math.max(5, (int)Math.ceil(activeRadius() * .31) + 2); }

    double ceiling(NativeGroundVehicle craft, float yaw, float pitch, float bank) {
        return craft.level().getMaxBuildHeight() - bounds(Vec3.ZERO, yaw, pitch, bank, craft.facing()).maxY;
    }

    float clearance(NativeGroundVehicle craft) {
        return clearance(craft, Double.POSITIVE_INFINITY);
    }

    float clearance(NativeGroundVehicle craft, double maxDepth) {
        if (craft.getY() >= com.vandorlabs.physics.FlightEnvelope.WORLD_CEILING) return -1;
        var world = craft.level();
        var box = craft.getBoundingBox();
        if (!loadedColumns(world, box)) return -1;
        var pos = new BlockPos.MutableBlockPos();
        double highest = Double.NEGATIVE_INFINITY;
        int top = Math.min(world.getMaxBuildHeight() - 1, Mth.floor(box.minY));
        int floor = Math.max(world.getMinBuildHeight(), Mth.floor(box.minY - maxDepth));
        for (int x = Mth.floor(box.minX + .001); x <= Mth.floor(box.maxX - .001); x++) {
            for (int z = Mth.floor(box.minZ + .001); z <= Mth.floor(box.maxZ - .001); z++) {
                var chunk = world.getChunkSource().getChunkNow(x >> 4, z >> 4);
                int start = Math.min(top, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15));
                for (int y = start; y >= floor && y + 1 > highest; y--) {
                    pos.set(x, y, z);
                    var state = chunk.getBlockState(pos);
                    if (state.isAir() || state.liquid()) continue;
                    var shape = state.getCollisionShape(world, pos);
                    if (shape.isEmpty()) continue;
                    double surface = y + shape.max(Direction.Axis.Y);
                    if (surface <= box.minY + .001) highest = Math.max(highest, surface);
                }
                if (highest >= box.minY - .001) return 0;
            }
        }
        return highest == Double.NEGATIVE_INFINITY ? -1 : (float)Math.max(0, box.minY - highest);
    }

    boolean groundWithin(NativeGroundVehicle craft, double distance) {
        var contacts = contacts(craft, craft.position(), craft.getYRot(), craft.hullPitch(), craft.hullBank(), new Vec3(0, -distance, 0));
        return contacts != null && blocked(contacts, new Vec3(0, -distance, 0), 1);
    }

    boolean supportedPose(NativeGroundVehicle craft, Vec3 position, float yaw) {
        var floor = new Vec3(0, -.04, 0);
        var contacts = contacts(craft, position, yaw, 0, 0, floor);
        return contacts != null && !blocked(contacts, Vec3.ZERO, 0) && blocked(contacts, floor, 1);
    }

    boolean clearPose(NativeGroundVehicle craft, Vec3 position, float yaw) {
        var contacts = contacts(craft, position, yaw, 0, 0, Vec3.ZERO);
        return contacts != null && !blocked(contacts, Vec3.ZERO, 0);
    }

    double supportFloor() {
        mechanismGroups();
        return mechanicalBounds == null ? contactFloor : Math.min(contactFloor, mechanicalBounds.minY);
    }

    FlightContact flightContact(NativeGroundVehicle craft, float yaw, float pitch, float bank, Vec3 travel) {
        float yawChange = Mth.wrapDegrees(yaw - craft.getYRot());
        float pitchChange = pitch - craft.hullPitch();
        float bankChange = Mth.wrapDegrees(bank - craft.hullBank());
        int steps = Math.max(1, (int)Math.ceil(activeRadius() * Math.toRadians(
                Math.abs(yawChange) + Math.abs(pitchChange) + Math.abs(bankChange)) / .15));
        FlightContact result = FlightContact.CLEAR;
        for (int step = 1; step <= steps; step++) {
            float fraction = (float)step / steps;
            var contacts = contacts(craft, craft.position(), craft.getYRot() + yawChange * fraction,
                    craft.hullPitch() + pitchChange * fraction, craft.hullBank() + bankChange * fraction, travel);
            if (contacts == null) return FlightContact.OBSTRUCTION;
            for (var contact : contacts) {
                if (!contact.hull.sweepsInto(contact.terrain, travel.x, travel.y, travel.z)) continue;
                if (!contact.wheel) return FlightContact.OBSTRUCTION;
                result = FlightContact.WHEEL;
            }
        }
        return result;
    }

    float turn(NativeGroundVehicle craft, float yaw, float amount) {
        return turn(craft, yaw, amount, Vec3.ZERO);
    }

    float turn(NativeGroundVehicle craft, float yaw, float amount, Vec3 pivot) {
        if (amount == 0) return yaw;
        double sweepRadius = activeRadius() + pivot.horizontalDistance();
        int steps = Math.max(1, (int)Math.ceil(sweepRadius * Math.abs(Math.toRadians(amount)) / .15));
        float accepted = yaw;
        for (int step = 1; step <= steps; step++) {
            float angle = yaw + amount * step / steps;
            var at = craft.position().add(pivotShift(craft.facing(), pivot, yaw, angle));
            var contacts = contacts(craft, at, angle, craft.hullPitch(), craft.hullBank(), Vec3.ZERO);
            if (contacts == null || blocked(contacts, Vec3.ZERO, 0)) break;
            accepted = angle;
        }
        return accepted;
    }

    static Vec3 pivotShift(Direction facing, Vec3 pivot, float oldYaw, float newYaw) {
        if (pivot.equals(Vec3.ZERO) || oldYaw == newYaw) return Vec3.ZERO;
        return rotate(pivot, oldYaw, 0, facing).subtract(rotate(pivot, newYaw, 0, facing));
    }

    double clip(NativeGroundVehicle craft, Vec3 at, float yaw, double amount, Direction.Axis axis) {
        if (amount == 0) return 0;
        var travel = switch (axis) {
            case X -> new Vec3(amount, 0, 0);
            case Y -> new Vec3(0, amount, 0);
            case Z -> new Vec3(0, 0, amount);
        };
        var contacts = contacts(craft, at, yaw, craft.hullPitch(), craft.hullBank(), travel);
        if (contacts == null) return 0;
        if (!blocked(contacts, travel, 1)) return amount;
        double left = 0, right = 1;
        for (int step = 0; step < 13; step++) {
            double middle = (left + right) / 2;
            if (blocked(contacts, travel, middle)) right = middle;
            else left = middle;
        }
        return Math.abs(amount * left) < EPSILON ? 0 : amount * left;
    }

    boolean cabinInside(int body, AABB rider) {
        return bodyBounds[body].inflate(0, 2, 0).intersects(rider);
    }

    boolean cabinClear(int body, AABB rider) {
        return cabinClear(groups, body, rider) && cabinClear(mechanismGroups(), body, rider);
    }

    private static boolean cabinClear(List<Group> shapes, int body, AABB rider) {
        for (var group : shapes) {
            if (group.body != body || !group.bounds.intersects(rider)) continue;
            for (var shape : group.shapes) if (shape.intersects(rider)) return false;
        }
        return true;
    }

    double clipCabin(int body, AABB rider, double distance, Direction.Axis axis) {
        if (distance == 0) return 0;
        var sweep = rider.expandTowards(axis == Direction.Axis.X ? distance : 0, axis == Direction.Axis.Y ? distance : 0, axis == Direction.Axis.Z ? distance : 0)
            .inflate(EPSILON);
        distance = clipCabin(groups, body, rider, sweep, distance, axis);
        return clipCabin(mechanismGroups(), body, rider, sweep, distance, axis);
    }

    private static double clipCabin(List<Group> shapes, int body, AABB rider, AABB sweep, double distance, Direction.Axis axis) {
        var first = Direction.Axis.values()[(axis.ordinal() + 1) % 3];
        var second = Direction.Axis.values()[(axis.ordinal() + 2) % 3];
        for (var group : shapes) {
            if (group.body != body || !group.bounds.intersects(sweep)) continue;
            for (var shape : group.shapes) {
                if (shape.min(first) >= rider.max(first) - EPSILON || shape.max(first) <= rider.min(first) + EPSILON
                        || shape.min(second) >= rider.max(second) - EPSILON || shape.max(second) <= rider.min(second) + EPSILON) continue;
                if (distance > 0 && shape.min(axis) >= rider.max(axis) - EPSILON)
                    distance = Math.min(distance, Math.max(0, shape.min(axis) - rider.max(axis)));
                else if (distance < 0 && shape.max(axis) <= rider.min(axis) + EPSILON)
                    distance = Math.max(distance, Math.min(0, shape.max(axis) - rider.min(axis)));
            }
        }
        return distance;
    }

    record TargetHit(BlockPos pos, double distance) {}

    TargetHit trace(NativeGroundVehicle craft, NativeGroundVehicle.Ray rootRay, Set<BlockPos> riddenSeat, float partial) {
        BlockPos result = null;
        double distance = rootRay.start().distanceToSqr(rootRay.end());
        var rays = craft.bodyCount() > 1 ? new NativeGroundVehicle.Ray[craft.bodyCount()] : null;
        if (rays != null) rays[0] = rootRay;
        for (var target : targets) {
            if (riddenSeat.contains(target.pos)) continue;
            var ray = targetRay(craft, rootRay, rays, target.pos, partial);
            for (var shape : target.shapes) {
                var hit = shape.clip(ray.start(), ray.end());
                if (hit.isEmpty()) continue;
                // Every body pose is rigid, so squared distances can be compared across bodies.
                double next = ray.start().distanceToSqr(hit.get());
                if (next < distance) {
                    distance = next;
                    result = target.pos;
                }
            }
        }
        for (var target : craft.mechanisms().selection().entrySet()) {
            var ray = targetRay(craft, rootRay, rays, target.getKey(), partial);
            for (var shape : target.getValue()) {
                var hit = shape.clip(ray.start(), ray.end());
                if (hit.isEmpty()) continue;
                double next = ray.start().distanceToSqr(hit.get());
                if (next < distance) {
                    distance = next;
                    result = target.getKey();
                }
            }
        }
        var closest = new TargetHit(result, distance);
        for (var root : craft.armPayloadRoots()) {
            var ray = targetRay(craft, rootRay, rays, root, partial);
            closest = craft.closerArmPayload(root, ray.start(), ray.end(), closest);
        }
        return closest;
    }

    private static NativeGroundVehicle.Ray targetRay(NativeGroundVehicle craft, NativeGroundVehicle.Ray rootRay,
                                                      NativeGroundVehicle.Ray[] rays, BlockPos owner, float partial) {
        if (rays == null) return rootRay;
        int body = craft.bodyAt(owner);
        if (rays[body] == null) rays[body] = rootRay.inBody(craft.bodyTransform(body, partial));
        return rays[body];
    }

    private static boolean blocked(List<Contact> contacts, Vec3 travel, double fraction) {
        for (var pair : contacts) {
            if (pair.hull.sweepsInto(pair.terrain, travel.x * fraction, travel.y * fraction, travel.z * fraction)) return true;
        }
        return false;
    }

    private record SnapshotBlocks(Map<BlockPos, BlockState> states) implements BlockGetter {
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return states.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public int getHeight() { return 128; }
        @Override public int getMinBuildHeight() { return -64; }
    }
}
