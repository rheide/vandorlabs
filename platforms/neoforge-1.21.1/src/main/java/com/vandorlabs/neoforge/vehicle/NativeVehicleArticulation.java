package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.coupler.NativeCouplerBlock;
import com.vandorlabs.neoforge.coupler.NativeCouplerEntity;
import com.vandorlabs.neoforge.propulsion.NativePropulsionBlock;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.physics.HingeGraph;
import com.vandorlabs.physics.RigidTransform;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Static Coupler topology and the authoritative angles of its movable bridges. */
final class NativeVehicleArticulation {
    static final String POSE = "CouplerJointPose";
    static final String LAYOUT = "CouplerBodies";
    private static final String CARGO = "ParkedCargo";
    private static final double MAX_ANGLE = 75;
    private static final double MAX_RATE = 4;
    private static final int MAX_JOINTS = NativeVehicleStructure.LIMITS.cells() / 2;

    record Contact(BlockPos first, BlockPos second) {}
    private record Joint(Contact heads, int parent, int child, Vec3 pivot, Vec3 axle, double hx, double hz) {}

    static final class Frame {
        final double[] angles;
        final RigidTransform[] bodies;

        Frame(double[] angles, RigidTransform[] bodies) {
            this.angles = angles;
            this.bodies = bodies;
        }
    }

    private final Map<BlockPos, Integer> bodyAt;
    private final List<Joint> joints;
    private final Set<Contact> contacts;
    private final AABB[] bounds;
    private final boolean sectionLift;
    private final Set<BlockPos> drivenCells;
    private Frame current;
    private Frame previous;
    private Frame destination;
    private Frame render;
    private float renderedPartial;
    private int interpolation;

    private NativeVehicleArticulation(Map<BlockPos, Integer> bodyAt, List<Contact> edges,
                                     Map<BlockPos, BlockState> states, int bodies, Set<Contact> contacts,
                                     boolean sectionLift, Set<BlockPos> drivenCells) {
        this.bodyAt = Map.copyOf(bodyAt);
        this.contacts = Set.copyOf(contacts);
        this.sectionLift = sectionLift;
        this.drivenCells = Set.copyOf(drivenCells);
        bounds = new AABB[bodies];
        bodyAt.forEach((pos, body) -> {
            var box = new AABB(pos).move(-.5, 0, -.5);
            bounds[body] = bounds[body] == null ? box : bounds[body].minmax(box);
        });
        var linked = new ArrayList<Joint>(edges.size());
        for (var heads : edges) {
            var first = heads.first;
            var state = states.get(first);
            var direction = NativeCouplerBlock.facing(state);
            int parent = bodyAt.get(first), child = bodyAt.get(heads.second);
            var pivot = new Vec3(first.getX() + direction.getStepX() * .5,
                    first.getY() + (direction.getAxis().isVertical() ? .5 + direction.getStepY() * .5 : contactHeight(state)),
                    first.getZ() + direction.getStepZ() * .5);
            var box = bounds[child];
            var center = box.getCenter();
            var axle = new Vec3(center.x, box.minY, center.z);
            double hx = center.x - pivot.x, hz = center.z - pivot.z;
            double length = Math.hypot(hx, hz);
            if (length < .01) {
                hx = direction.getStepX();
                hz = direction.getStepZ();
                if (hx == 0 && hz == 0) hz = 1;
            } else {
                hx /= length;
                hz /= length;
            }
            linked.add(new Joint(heads, parent, child, pivot, axle, hx, hz));
        }
        joints = List.copyOf(linked);
        current = previous = destination = frame(new double[2 * joints.size()]);
    }

    static NativeVehicleArticulation build(NativeTransferSnapshot snapshot) {
        var cells = new HashMap<BlockPos, NativeRawCell>();
        var states = new HashMap<BlockPos, BlockState>();
        var ordered = new ArrayList<BlockPos>();
        for (var cell : snapshot.cells()) {
            cells.put(cell.pos, cell);
            states.put(cell.pos, cell.state);
            ordered.add(cell.pos);
        }
        ordered.sort(BlockPos::compareTo);
        var driven = NativeVehicleCouplings.activeCells(cells);
        var sections = new HashMap<BlockPos, Integer>();
        int count = 0;
        for (var at : ordered) {
            if (sections.containsKey(at)) continue;
            for (var member : NativeVehicleCouplings.section(cells, at)) sections.put(member, count);
            count++;
        }
        var pairs = new ArrayList<Contact>();
        var edges = new ArrayList<HingeGraph.Edge>();
        var supports = new int[count];
        for (var at : ordered) {
            var cell = cells.get(at);
            if (driven.contains(at) && lift(cell.state)) supports[sections.get(at)]++;
            if (!(cell.state.getBlock() instanceof NativeCouplerBlock)) continue;
            var side = NativeCouplerBlock.facing(cell.state);
            var peer = at.relative(side);
            var mate = cells.get(peer);
            if (mate == null || at.compareTo(peer) >= 0 || !NativeCouplerBlock.pair(cell.state, mate.state, side)) continue;
            int first = sections.get(at), second = sections.get(peer);
            if (first == second) continue;
            pairs.add(new Contact(at, peer));
            edges.add(new HingeGraph.Edge(first, second, driven.contains(at) && driven.contains(peer)
                && (articulated(cell) || articulated(mate))));
        }
        var graph = new HingeGraph(count, sections.get(BlockPos.ZERO), edges);
        if (graph.joints.size() > MAX_JOINTS) throw new IllegalArgumentException("Too many articulated Coupler joints");
        var bodyAt = new HashMap<BlockPos, Integer>();
        sections.forEach((at, section) -> bodyAt.put(at, graph.body[section]));
        var joints = new ArrayList<Contact>();
        for (var joint : graph.joints) {
            var pair = pairs.get(joint.edge);
            joints.add(bodyAt.get(pair.first) == joint.parent ? pair : new Contact(pair.second, pair.first));
        }
        boolean sectionLift = pairs.stream().filter(pair -> driven.contains(pair.first) && driven.contains(pair.second))
            .allMatch(pair -> supports[sections.get(pair.first)] >= 3 && supports[sections.get(pair.second)] >= 3);
        return new NativeVehicleArticulation(bodyAt, joints, states, graph.bodies, Set.copyOf(pairs), sectionLift, driven);
    }

    private static boolean articulated(NativeRawCell cell) {
        return cell.hasTile() && cell.tile().getBoolean(NativeCouplerEntity.ARTICULATION);
    }

    private static boolean lift(BlockState state) {
        if (!(state.getBlock() instanceof NativePropulsionBlock nozzle)) return false;
        return switch (nozzle.definition().id) {
            case "antigravity_plate", "repulsor_array", "vertical_hover_thruster" -> true;
            default -> false;
        };
    }

    private static double contactHeight(BlockState state) {
        return state.hasProperty(BlockStateProperties.HALF)
                ? state.getValue(BlockStateProperties.HALF) == Half.TOP ? .75 : .25 : .5;
    }

    boolean active() { return !joints.isEmpty(); }
    boolean isJoint(BlockPos head) {
        return joints.stream().anyMatch(joint -> joint.heads.first.equals(head) || joint.heads.second.equals(head));
    }
    boolean sectionLift() { return sectionLift; }
    Set<BlockPos> drivenCells() { return drivenCells; }
    int bodies() { return bounds.length; }
    Vec3 pivot() {
        var root = bounds[0].getCenter();
        return new Vec3(root.x, 0, root.z);
    }
    int bodyAt(BlockPos pos) { return bodyAt.getOrDefault(pos, 0); }
    Frame current() { return current; }

    boolean paired(BlockPos a, BlockPos b) {
        return a != null && b != null && contacts.contains(a.compareTo(b) < 0 ? new Contact(a, b) : new Contact(b, a));
    }

    private RigidTransform joint(Joint joint, double yaw, double pitch) {
        var pivot = joint.pivot;
        return RigidTransform.joint(pivot.x, pivot.y, pivot.z, joint.hx, joint.hz, yaw, pitch);
    }

    private Frame frame(double[] angles) {
        var transforms = new RigidTransform[bodies()];
        transforms[0] = RigidTransform.IDENTITY;
        for (int i = 0; i < joints.size(); i++) {
            var joint = joints.get(i);
            transforms[joint.child] = transforms[joint.parent].then(joint(joint, angles[2 * i], angles[2 * i + 1]));
        }
        return new Frame(angles, transforms);
    }

    Frame between(Frame start, Frame end, double fraction) {
        if (fraction == 0 || start == end) return start;
        if (fraction == 1) return end;
        double[] angles = new double[start.angles.length];
        for (int i = 0; i < angles.length; i++) angles[i] = Mth.lerp(fraction, start.angles[i], end.angles[i]);
        return frame(angles);
    }

    Frame propose(Frame base, RigidTransform oldRoot, RigidTransform nextRoot, double airborne,
                  ToDoubleFunction<Vec3> ground) {
        var next = new RigidTransform[bodies()];
        next[0] = RigidTransform.IDENTITY;
        var angles = new double[2 * joints.size()];
        for (int i = 0; i < joints.size(); i++) {
            var joint = joints.get(i);
            var parent = nextRoot.then(next[joint.parent]);
            var oldBody = oldRoot.then(base.bodies[joint.child]);
            var axle = joint.axle;
            var pivot = joint.pivot;
            var old = oldBody.point(axle.x, axle.y, axle.z);
            var neutral = parent.point(axle.x, axle.y, axle.z);
            double y = airborne > 0 ? Mth.lerp(airborne, old[1], neutral[1])
                    : ground.applyAsDouble(new Vec3(old[0], old[1], old[2]));
            var target = parent.inverse(old[0], y, old[2]);
            double dx = axle.x - pivot.x, dy = axle.y - pivot.y, dz = axle.z - pivot.z;
            double length = Math.hypot(dx, dz);
            double yaw;
            if (length <= .01) {
                var oldAxis = oldBody.vector(joint.hx, 0, joint.hz);
                var heading = parent.inverseVector(oldAxis[0], oldAxis[1], oldAxis[2]);
                yaw = Math.hypot(heading[0], heading[2]) < 1e-9 ? base.angles[2 * i] :
                        Math.toDegrees(Math.atan2(heading[2], heading[0]) - Math.atan2(joint.hz, joint.hx));
            } else {
                yaw = Math.toDegrees(Math.atan2(target[2] - pivot.z, target[0] - pivot.x) - Math.atan2(dz, dx));
            }
            yaw = approach(base.angles[2 * i], Mth.wrapDegrees(yaw));
            var axis = RigidTransform.rotation(0, 1, 0, -yaw).vector(joint.hx, 0, joint.hz);
            var line = parent.vector(axis[0], 0, axis[2]);
            var up = parent.vector(0, 1, 0);
            double a = line[1] * length + up[1] * dy, b = -line[1] * dy + up[1] * length;
            double radius = Math.hypot(a, b);
            double pitch = radius < 1e-9 ? base.angles[2 * i + 1] : Math.toDegrees(
                    Math.asin(Mth.clamp((y - parent.point(pivot.x, pivot.y, pivot.z)[1]) / radius, -1, 1)) - Math.atan2(a, b));
            pitch = approach(base.angles[2 * i + 1], Mth.wrapDegrees(pitch));
            var limited = RigidTransform.limitedAngles(yaw, pitch, MAX_ANGLE);
            angles[2 * i] = limited[0];
            angles[2 * i + 1] = limited[1];
            next[joint.child] = next[joint.parent].then(joint(joint, limited[0], limited[1]));
        }
        return new Frame(angles, next);
    }

    Frame withPitch(Frame yaw, Frame pitch, boolean level) {
        double[] angles = yaw.angles.clone();
        for (int i = 1; i < angles.length; i += 2) {
            double value = level ? approach(pitch.angles[i], 0) : pitch.angles[i];
            var limited = RigidTransform.limitedAngles(angles[i - 1], value, MAX_ANGLE);
            angles[i - 1] = limited[0];
            angles[i] = limited[1];
        }
        return Arrays.equals(angles, yaw.angles) ? yaw : frame(angles);
    }

    private static double approach(double old, double next) {
        return old + Mth.clamp(next - old, -MAX_RATE, MAX_RATE);
    }

    void commit(Frame next) {
        current = next;
    }

    RigidTransform body(int index, float partial, boolean client) {
        if (index == 0) return RigidTransform.IDENTITY;
        if (!client || partial >= 1) return current.bodies[index];
        if (render == null || renderedPartial != partial) {
            renderedPartial = partial;
            render = between(previous, current, Mth.clamp(partial, 0, 1));
        }
        return render.bodies[index];
    }

    boolean aligned() {
        for (double angle : current.angles) if (Math.abs(angle) > .25) return false;
        return true;
    }

    boolean parkable() {
        for (int i = 0; i < joints.size(); i++) {
            if (Math.abs(current.angles[2 * i]) > 5 || Math.abs(current.angles[2 * i + 1]) > 3) return false;
        }
        for (int i = 1; i < bounds.length; i++) {
            if (current.bodies[i].angle() > 7.5) return false;
            var box = bounds[i];
            for (int corner = 0; corner < 8; corner++) {
                double x = (corner & 1) == 0 ? box.minX : box.maxX;
                double y = (corner & 2) == 0 ? box.minY : box.maxY;
                double z = (corner & 4) == 0 ? box.minZ : box.maxZ;
                var point = current.bodies[i].point(x, y, z);
                if (new Vec3(point[0] - x, point[1] - y, point[2] - z).lengthSqr() > .75 * .75) return false;
            }
        }
        return true;
    }

    CompoundTag save() {
        var saved = new CompoundTag();
        var rows = new ListTag();
        for (int i = 0; i < joints.size(); i++) {
            var heads = joints.get(i).heads;
            if (current.angles[2 * i] == 0 && current.angles[2 * i + 1] == 0) continue;
            var row = new CompoundTag();
            row.putLong("Parent", heads.first.asLong());
            row.putLong("Child", heads.second.asLong());
            row.putDouble("Yaw", current.angles[2 * i]);
            row.putDouble("Pitch", current.angles[2 * i + 1]);
            rows.add(row);
        }
        if (!rows.isEmpty()) {
            saved.putInt("Version", 1);
            saved.put("Joints", rows);
        }
        return saved;
    }

    void restore(Tag encoded) {
        if (encoded == null) return;
        if (!(encoded instanceof CompoundTag saved) || !saved.getAllKeys().equals(Set.of("Version", "Joints"))
                || !saved.contains("Version", Tag.TAG_INT) || saved.getInt("Version") != 1
                || !(saved.get("Joints") instanceof ListTag rows) || rows.getElementType() != Tag.TAG_COMPOUND
                || rows.size() > joints.size()) throw new IllegalArgumentException("Invalid articulated vehicle pose");
        Map<Contact, Integer> indices = new HashMap<>();
        for (int i = 0; i < joints.size(); i++) indices.put(joints.get(i).heads, i);
        var seen = new HashSet<Integer>();
        double[] angles = new double[2 * joints.size()];
        for (var entry : rows) {
            var row = (CompoundTag)entry;
            var heads = new Contact(BlockPos.of(row.getLong("Parent")), BlockPos.of(row.getLong("Child")));
            var index = indices.get(heads);
            double yaw = row.getDouble("Yaw"), pitch = row.getDouble("Pitch");
            if (!row.getAllKeys().equals(Set.of("Parent", "Child", "Yaw", "Pitch"))
                    || !row.contains("Parent", Tag.TAG_LONG) || !row.contains("Child", Tag.TAG_LONG)
                    || !row.contains("Yaw", Tag.TAG_DOUBLE) || !row.contains("Pitch", Tag.TAG_DOUBLE)
                    || index == null || !seen.add(index) || !Double.isFinite(yaw) || !Double.isFinite(pitch)
                    || Math.abs(yaw) > MAX_ANGLE || Math.abs(pitch) > MAX_ANGLE
                    || joint(joints.get(index), yaw, pitch).angle() > MAX_ANGLE + 1e-6)
                throw new IllegalArgumentException("Invalid saved Coupler joint");
            angles[2 * index] = yaw;
            angles[2 * index + 1] = pitch;
        }
        current = previous = destination = frame(angles);
    }

    /** Copy hinges which still connect cells in a replacement snapshot. */
    void copyAngles(NativeVehicleArticulation source, BlockPos offset) {
        var byHeads = new HashMap<Contact, Integer>();
        for (int i = 0; i < source.joints.size(); i++) byHeads.put(source.joints.get(i).heads, i);
        double[] angles = new double[joints.size() * 2];
        for (int i = 0; i < joints.size(); i++) {
            var pair = joints.get(i).heads;
            var previous = byHeads.get(new Contact(pair.first.offset(offset), pair.second.offset(offset)));
            if (previous == null) {
                if (byHeads.containsKey(new Contact(pair.second.offset(offset), pair.first.offset(offset))))
                    throw new IllegalArgumentException("The Coupler release would reverse a retained hinge");
                continue;
            }
            angles[2 * i] = source.current.angles[2 * previous];
            angles[2 * i + 1] = source.current.angles[2 * previous + 1];
        }
        current = previous = destination = frame(angles);
    }

    CompoundTag network() {
        var tag = new CompoundTag();
        if (!active()) return tag;
        var packed = new int[joints.size()];
        for (int i = 0; i < packed.length; i++) {
            var yaw = (short)Math.round(current.angles[2 * i] * 100);
            var pitch = (short)Math.round(current.angles[2 * i + 1] * 100);
            packed[i] = (yaw & 0xffff) | (pitch << 16);
        }
        tag.putIntArray("Angles", packed);
        return tag;
    }

    void receive(CompoundTag tag, boolean initial) {
        if (!active() || tag.isEmpty()) return;
        var packed = tag.getIntArray("Angles");
        if (packed.length != joints.size()) return;
        var angles = new double[2 * packed.length];
        for (int i = 0; i < packed.length; i++) {
            var limited = RigidTransform.limitedAngles((short)packed[i] / 100D, (short)(packed[i] >> 16) / 100D, MAX_ANGLE);
            angles[2 * i] = limited[0];
            angles[2 * i + 1] = limited[1];
        }
        if (Arrays.equals(destination.angles, angles)) return;
        destination = frame(angles);
        if (initial) {
            current = previous = destination;
        } else interpolation = 3;
        render = null;
    }

    void clientTick() {
        previous = current;
        if (interpolation > 0) current = between(current, destination, 1D / interpolation--);
        render = null;
    }

    CompoundTag layout() {
        var result = new CompoundTag();
        if (bodyAt.size() != drivenCells.size()) {
            result.putLongArray(CARGO, bodyAt.keySet().stream().filter(at -> !drivenCells.contains(at))
                .sorted().mapToLong(BlockPos::asLong).toArray());
        }
        if (!active()) return result;
        var members = new long[bodyAt.size() * 2];
        int member = 0;
        for (var entry : bodyAt.entrySet()) {
            members[member++] = entry.getKey().asLong();
            members[member++] = entry.getValue();
        }
        var links = new long[joints.size() * 2];
        for (int i = 0; i < joints.size(); i++) {
            links[i * 2] = joints.get(i).heads.first.asLong();
            links[i * 2 + 1] = joints.get(i).heads.second.asLong();
        }
        result.putLongArray("Bodies", members);
        result.putLongArray("Links", links);
        return result;
    }

    static NativeVehicleArticulation fromLayout(Map<BlockPos, BlockState> states, CompoundTag layout) {
        var bodyAt = new HashMap<BlockPos, Integer>();
        var driven = new HashSet<>(states.keySet());
        var fields = new HashSet<>(layout.getAllKeys());
        if (fields.remove(CARGO)) {
            if (!layout.contains(CARGO, Tag.TAG_LONG_ARRAY)) throw new IllegalArgumentException("Invalid parked cargo layout");
            for (long encoded : layout.getLongArray(CARGO)) {
                var at = BlockPos.of(encoded);
                if (at.equals(BlockPos.ZERO) || !driven.remove(at))
                    throw new IllegalArgumentException("Invalid parked cargo cell");
            }
        }
        if (fields.isEmpty()) {
            states.keySet().forEach(at -> bodyAt.put(at, 0));
            return new NativeVehicleArticulation(bodyAt, List.of(), states, 1, Set.of(), true, driven);
        }
        var members = layout.getLongArray("Bodies");
        var links = layout.getLongArray("Links");
        int bodies = links.length / 2 + 1;
        if (!fields.equals(Set.of("Bodies", "Links")) || members.length != states.size() * 2
                || links.length % 2 != 0 || bodies < 2 || bodies > MAX_JOINTS + 1)
            throw new IllegalArgumentException("Invalid vehicle articulation layout");
        for (int i = 0; i < members.length; i += 2) {
            var at = BlockPos.of(members[i]);
            long id = members[i + 1];
            if (!states.containsKey(at) || id < 0 || id >= bodies || bodyAt.put(at, (int)id) != null)
                throw new IllegalArgumentException("Invalid articulated body member");
        }
        if (bodyAt.getOrDefault(BlockPos.ZERO, -1) != 0) throw new IllegalArgumentException("Invalid primary articulated body");
        var reached = new boolean[bodies];
        reached[0] = true;
        var joints = new ArrayList<Contact>();
        for (int i = 0; i < links.length; i += 2) {
            var first = BlockPos.of(links[i]);
            var second = BlockPos.of(links[i + 1]);
            int parent = bodyAt.getOrDefault(first, -1), child = bodyAt.getOrDefault(second, -1);
            var state = states.get(first);
            if (parent < 0 || child < 0 || !reached[parent] || reached[child]
                    || !(state.getBlock() instanceof NativeCouplerBlock)
                    || !first.relative(NativeCouplerBlock.facing(state)).equals(second)
                    || !NativeCouplerBlock.pair(state, states.get(second), NativeCouplerBlock.facing(state)))
                throw new IllegalArgumentException("Invalid articulated body link");
            reached[child] = true;
            joints.add(new Contact(first, second));
        }
        return new NativeVehicleArticulation(bodyAt, joints, states, bodies, Set.of(), true, driven);
    }
}
