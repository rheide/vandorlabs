package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.physics.RigidTransform;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Reconstructs a controlled split from the original actor and one bounded destination. */
final class NativeVehicleArticulatedSplit {
    static final String DESTINATION = "DetachedPosition";

    final BlockPos root;
    final BlockPos detachedAnchor;
    final BlockPos clicked;
    final CompoundTag retainedActor;
    final CompoundTag detachedActor;
    final Set<BlockPos> held;
    final RigidTransform[] before;
    final RigidTransform[] after;

    NativeVehicleArticulatedSplit(CompoundTag old, NativeGroundVehicle.SavedVehicle saved, BlockPos head,
                                  Vec3 destination, HolderLookup.Provider registries) {
        var source = saved.articulation();
        var sections = NativeVehicleCouplings.separate(saved.snapshot(), head);
        var controller = NativeVehicleCouplings.detachedController(sections);
        if (controller == null || source.bodyAt(controller) == 0)
            throw new IllegalArgumentException("The detached articulated section requires its own Vehicle Controller");
        var detached = NativeVehicleStructure.translate(sections.detached(), BlockPos.ZERO.subtract(controller), Rotation.NONE, registries);
        var pilot = NativeVehicleCouplings.pilot(detached);
        var position = position(old.getList("Pos", Tag.TAG_DOUBLE));
        var angles = old.getList("Rotation", Tag.TAG_FLOAT);
        if (angles.size() != 2 || !Float.isFinite(angles.getFloat(0)) || Math.abs(angles.getFloat(1)) > .001)
            throw new IllegalArgumentException("Invalid articulated source heading");
        root = anchor(position);
        var sourceRoot = NativeVehicleHull.transform(position, angles.getFloat(0), 0, 0, saved.facing());
        var sourceController = sourceRoot.then(source.body(source.bodyAt(controller), 1, false));
        var origin = point(sourceController, controller.getX(), controller.getY(), controller.getZ());
        if (!finite(destination) || destination.distanceTo(origin) > .750001)
            throw new IllegalArgumentException("Detached settling exceeds the Coupler movement limit");
        double angle = Math.toDegrees(Math.acos(Mth.clamp(sourceController.r[4], -1, 1)));
        if (angle > 3.000001)
            throw new IllegalArgumentException("Settle the detached section within 3 degrees of level before separating");
        float yaw = Mth.wrapDegrees((float)Math.toDegrees(Math.atan2(sourceController.r[6], sourceController.r[0])));
        var detachedRoot = NativeVehicleHull.transform(destination, yaw, 0, 0, pilot.facing());
        detachedAnchor = anchor(destination);
        clicked = BlockPos.containing(point(sourceRoot.then(source.body(source.bodyAt(head), 1, false)),
                head.getX(), head.getY() + .5, head.getZ()));

        var retained = NativeVehicleArticulation.build(sections.retained());
        var split = NativeVehicleArticulation.build(detached);
        retained.copyAngles(source, BlockPos.ZERO);
        split.copyAngles(source, controller);
        retainedActor = old.copy();
        write(retainedActor.getCompound("Vehicle"), sections.retained(), retained);
        detachedActor = new CompoundTag();
        for (String key : Set.of("Motion","FallDistance","Fire","Air","OnGround","Invulnerable","PortalCooldown"))
            if (old.contains(key)) detachedActor.put(key, old.get(key).copy());
        var heading = new ListTag();
        heading.add(FloatTag.valueOf(yaw));
        heading.add(FloatTag.valueOf(0));
        detachedActor.put("Rotation", heading);
        detachedActor.put("Pos", positionTag(destination));
        var body = old.getCompound("Vehicle").copy();
        write(body, detached, split);
        body.putLong("Pilot", pilot.seat().asLong());
        body.putInt("Facing", pilot.facing().get3DDataValue());
        body.putDouble("HoverTarget", destination.y);
        body.remove("PilotAssignment");
        body.remove("SpeedHold");
        body.remove("Autonavigation");
        detachedActor.put("Vehicle", body);

        before = new RigidTransform[source.bodies()];
        after = new RigidTransform[source.bodies()];
        for (int b = 0; b < before.length; b++) before[b] = after[b] = sourceRoot.then(source.body(b, 1, false));
        var retainedBodies = new LinkedHashSet<Integer>();
        for (var cell : sections.retained().cells()) retainedBodies.add(source.bodyAt(cell.pos));
        var mapped = new HashMap<Integer, Integer>();
        var shift = RigidTransform.translation(-controller.getX(), -controller.getY(), -controller.getZ());
        for (var cell : detached.cells()) {
            int prior = source.bodyAt(cell.pos.offset(controller)), next = split.bodyAt(cell.pos);
            if (retainedBodies.contains(prior)) throw new IllegalArgumentException("The released heads do not separate two articulated bodies");
            var assigned = mapped.putIfAbsent(prior, next);
            if (assigned != null && assigned != next) throw new IllegalArgumentException("Detached articulated topology changed");
            after[prior] = detachedRoot.then(split.body(next, 1, false)).then(shift);
        }

        var held = new LinkedHashSet<BlockPos>();
        held.add(root);
        held.add(detachedAnchor);
        held.add(clicked);
        for (var cell : saved.snapshot().cells()) {
            int index = source.bodyAt(cell.pos);
            var local = new AABB(cell.pos).move(-.5, 0, -.5);
            var swept = bounds(local, before[index]).minmax(bounds(local, after[index])).deflate(1e-7);
            for (var at : BlockPos.betweenClosed(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                    BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))) held.add(at.immutable());
        }
        this.held = Set.copyOf(held);
    }

    private static AABB bounds(AABB box, RigidTransform transform) {
        var pose = new com.vandorlabs.physics.OrientedBounds(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, transform);
        return new AABB(pose.minX, pose.minY, pose.minZ, pose.maxX, pose.maxY, pose.maxZ);
    }

    static BlockPos anchor(Vec3 position) {
        return BlockPos.containing(position.x, Math.round(position.y), position.z);
    }

    static Vec3 point(RigidTransform transform, double x, double y, double z) {
        var coords = transform.point(x, y, z);
        return new Vec3(coords[0], coords[1], coords[2]);
    }

    private static boolean finite(Vec3 at) {
        return Double.isFinite(at.x) && Double.isFinite(at.y) && Double.isFinite(at.z);
    }

    static Vec3 position(ListTag values) {
        var position = new Vec3(values.getDouble(0), values.getDouble(1), values.getDouble(2));
        if (values.size() != 3 || !finite(position))
            throw new IllegalArgumentException("Invalid articulated separation position");
        return position;
    }

    static ListTag positionTag(Vec3 point) {
        var values = new ListTag();
        values.add(DoubleTag.valueOf(point.x));
        values.add(DoubleTag.valueOf(point.y));
        values.add(DoubleTag.valueOf(point.z));
        return values;
    }

    private static void write(CompoundTag data, NativeTransferSnapshot snapshot, NativeVehicleArticulation articulation) {
        data.put("Blocks", snapshot.write());
        var pose = articulation.save();
        if (pose.isEmpty()) data.remove(NativeVehicleArticulation.POSE);
        else data.put(NativeVehicleArticulation.POSE, pose);
    }
}
