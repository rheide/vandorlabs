package com.vandorlabs.neoforge.vehicle;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Walkers remain native passengers while their feet move relative to their Flight cabin. */
final class NativeFlightCabin {
    static final String SAVE = "FlightCabin";
    static final int TOGGLE = NativeVehicleInput.SPRINT | NativeVehicleInput.DOWN;
    private static final double STEP = .215;
    private static final double SLOP = .0001;
    private static final Direction.Axis X = Direction.Axis.X, Y = Direction.Axis.Y, Z = Direction.Axis.Z;

    private static final class Walker {
        Vec3 feet, render;
        double vertical;
        long inputAt = Long.MIN_VALUE;
        int keys;
        Walker(Vec3 feet) { this.feet = this.render = feet; }
    }

    private final NativeGroundVehicle craft;
    private final Map<UUID, Walker> walkers = new HashMap<>();
    private final HashSet<UUID> toggled = new HashSet<>();

    NativeFlightCabin(NativeGroundVehicle craft) { this.craft = craft; }

    boolean walking(Entity rider) { return rider != null && walkers.containsKey(rider.getUUID()); }

    Vec3 feet(Entity rider) {
        var point = walkers.get(rider.getUUID());
        return point == null ? null : craft.level().isClientSide ? point.render : point.feet;
    }

    void clear() {
        toggled.clear();
        if (walkers.isEmpty()) return;
        walkers.clear();
        publish();
    }

    void retainOccupied() {
        if (walkers.keySet().removeIf(id -> craft.getPassengers().stream().noneMatch(rider -> rider.getUUID().equals(id))))
            publish();
    }

    void remove(Entity rider) {
        toggled.remove(rider.getUUID());
        sit(rider);
    }

    void sit(Entity rider) {
        if (walkers.remove(rider.getUUID()) != null) publish();
    }

    /** Consume movement for a standing rider, and the toggle chord for seated and standing riders. */
    boolean input(ServerPlayer rider, int keys) {
        var id = rider.getUUID();
        if ((keys & TOGGLE) == TOGGLE) {
            if (toggled.add(id)) toggle(rider);
            return true;
        }
        toggled.remove(id);
        var walker = walkers.get(id);
        if (walker == null) return false;
        walker.keys = keys;
        walker.inputAt = craft.level().getGameTime();
        return true;
    }

    private void toggle(ServerPlayer rider) {
        if (walking(rider)) {
            sit(rider);
            return;
        }
        var seat = craft.assignedSeat(rider);
        if (!craft.canStandInFlight() || seat == null) return;
        var hull = craft.hull();
        int section = craft.bodyAt(seat.root());
        var cushion = seat.cushion();
        Vec3 nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (x == 0 && z == 0) continue;
            var search = new Vec3(seat.root().getX() + x, cushion.y + .6, seat.root().getZ() + z);
            var standing = body(rider, search);
            var box = new AABB(standing.minX, standing.minY, standing.minZ, standing.maxX, standing.minY + SLOP, standing.maxZ);
            if (!hull.cabinClear(section, box)) continue;
            double dy = hull.clipCabin(section, box, -1.85, Y);
            if (dy == -1.85) continue;
            var floor = search.add(0, dy + SLOP, 0);
            var placed = body(rider, floor);
            if (!hull.cabinInside(section, placed) || !hull.cabinClear(section, placed) || crowded(rider, section, floor)) continue;
            double fromSeat = floor.distanceToSqr(cushion);
            if (fromSeat < distance) {
                distance = fromSeat;
                nearest = floor;
            }
        }
        if (nearest == null) {
            rider.displayClientMessage(Component.literal("No clear standing space beside this seat."), true);
            return;
        }
        walkers.put(rider.getUUID(), new Walker(nearest));
        publish();
        rider.displayClientMessage(Component.literal("Walking on deck. Click an available seat to sit."), true);
    }

    private boolean crowded(ServerPlayer rider, int section, Vec3 feet) {
        for (var other : craft.getPassengers()) {
            if (other == rider) continue;
            var seat = craft.assignedSeat(other);
            if (seat == null || craft.bodyAt(seat.root()) != section) continue;
            var standing = walkers.get(other.getUUID());
            var point = standing == null ? seat.cushion() : standing.feet;
            var offset = feet.subtract(point);
            if (Math.abs(offset.y) < 1.8 && offset.horizontalDistanceSqr() < .36) return true;
        }
        return false;
    }

    void serverTick() {
        if (walkers.isEmpty()) return;
        boolean changed = false;
        for (var entity : craft.getPassengers()) {
            var walker = walkers.get(entity.getUUID());
            if (walker != null && entity instanceof ServerPlayer rider) changed |= move(rider, walker);
        }
        if (changed) publish();
    }

    private boolean move(ServerPlayer rider, Walker walker) {
        var seat = craft.assignedSeat(rider);
        if (seat == null) return walkers.remove(rider.getUUID()) != null;
        var hull = craft.hull();
        int section = craft.bodyAt(seat.root());
        int keys = walker.inputAt >= craft.level().getGameTime() - 10 ? walker.keys : 0;
        int forward = axis(keys, NativeVehicleInput.FORWARD, NativeVehicleInput.BACK);
        int right = axis(keys, NativeVehicleInput.RIGHT, NativeVehicleInput.LEFT);
        double angle = Math.toRadians(rider.getYRot());
        var look = NativeVehicleHull.transform(Vec3.ZERO, craft.getYRot(), 0, 0, craft.facing())
            .then(craft.bodyTransform(section, 1)).inverseVector(-Math.sin(angle), 0, Math.cos(angle));
        double speed = STEP / Math.max(1, Math.hypot(forward, right));
        double dx = (forward * look[0] - right * look[2]) * speed;
        double dz = (forward * look[2] + right * look[0]) * speed;
        var box = body(rider, walker.feet);
        if (!hull.cabinClear(section, box.deflate(SLOP))) return walkers.remove(rider.getUUID()) != null;
        boolean grounded = hull.clipCabin(section, box, -.002, Y) > -.002;
        double dy = grounded && (keys & NativeVehicleInput.BRAKE) != 0 ? .42 : walker.vertical;
        double y = hull.clipCabin(section, box, dy, Y);
        var raised = box.move(0, y, 0);
        double x = hull.clipCabin(section, raised, dx, X);
        double z = hull.clipCabin(section, raised.move(x, 0, 0), dz, Z);
        if (grounded && dy <= 0 && (x != dx || z != dz)) {
            double lift = hull.clipCabin(section, raised, .6, Y);
            var step = raised.move(0, lift, 0);
            double stepX = hull.clipCabin(section, step, dx, X);
            double stepZ = hull.clipCabin(section, step.move(stepX, 0, 0), dz, Z);
            if (stepX * stepX + stepZ * stepZ > x * x + z * z) {
                x = stepX;
                z = stepZ;
                y += lift + hull.clipCabin(section, step.move(x, 0, z), -lift, Y);
            }
        }
        var next = walker.feet.add(x, y, z);
        if (next.equals(walker.feet)) {
            walker.vertical = (y == dy ? dy - .08 : -.08) * .98;
            return false;
        }
        var placed = body(rider, next);
        if (!hull.cabinInside(section, placed)) return walkers.remove(rider.getUUID()) != null;
        if (!hull.cabinClear(section, placed.deflate(SLOP)) || crowded(rider, section, next)) return false;
        walker.vertical = (y == dy ? dy - .08 : -.08) * .98;
        walker.feet = next;
        rider.fallDistance = 0;
        return true;
    }

    private static int axis(int keys, int positive, int negative) {
        return ((keys & positive) == 0 ? 0 : 1) - ((keys & negative) == 0 ? 0 : 1);
    }

    private static AABB body(ServerPlayer rider, Vec3 feet) {
        return rider.getDimensions(Pose.STANDING).makeBoundingBox(feet);
    }

    void clientTick() {
        for (var passenger : craft.getPassengers()) {
            var walker = walkers.get(passenger.getUUID());
            if (walker == null || !(passenger instanceof LivingEntity living)) continue;
            var shift = walker.feet.subtract(walker.render);
            double distance = shift.length();
            var before = walker.render;
            walker.render = distance < .001 ? walker.feet : walker.render.add(shift.scale(Math.min(.65, .35 / distance)));
            living.walkAnimation.update((float) Math.min(1, walker.render.subtract(before).horizontalDistance() * 4), .4F);
        }
    }

    CompoundTag save(boolean persistent) {
        var data = new CompoundTag();
        walkers.forEach((id, walker) -> {
            var row = new CompoundTag();
            row.putDouble("X", walker.feet.x);
            row.putDouble("Y", walker.feet.y);
            row.putDouble("Z", walker.feet.z);
            if (persistent) row.putDouble("Vertical", walker.vertical);
            data.put(id.toString(), row);
        });
        return data;
    }

    static CompoundTag read(CompoundTag data, CompoundTag seats, boolean flying) {
        if (!data.contains(SAVE)) return new CompoundTag();
        var cabin = data.getCompound(SAVE);
        if (!data.contains(SAVE, Tag.TAG_COMPOUND) || !flying || cabin.size() > seats.size())
            throw new IllegalArgumentException("Invalid vehicle Flight cabin");
        for (var id : cabin.getAllKeys()) {
            if (!seats.contains(id, Tag.TAG_LONG) || !cabin.contains(id, Tag.TAG_COMPOUND))
                throw new IllegalArgumentException("Invalid vehicle cabin rider");
            var row = cabin.getCompound(id);
            if (row.size() != 4 || !valid(row, "X", 34) || !valid(row, "Y", 36) || !valid(row, "Z", 34)
                    || !valid(row, "Vertical", 4))
                throw new IllegalArgumentException("Invalid vehicle cabin feet");
        }
        return cabin.copy();
    }

    private static boolean valid(CompoundTag row, String key, double limit) {
        return row.contains(key, Tag.TAG_DOUBLE) && Math.abs(row.getDouble(key)) <= limit;
    }

    void receive(CompoundTag data) {
        walkers.keySet().removeIf(id -> !data.contains(id.toString(), Tag.TAG_COMPOUND));
        for (var key : data.getAllKeys()) {
            var row = data.getCompound(key);
            var id = UUID.fromString(key);
            var feet = new Vec3(row.getDouble("X"), row.getDouble("Y"), row.getDouble("Z"));
            var walker = walkers.computeIfAbsent(id, ignored -> new Walker(feet));
            walker.feet = feet;
            walker.vertical = row.getDouble("Vertical");
        }
    }

    private void publish() { craft.publishCabin(save(false)); }

    void restore(CompoundTag data, CompoundTag assignments) {
        walkers.clear();
        receive(data);
        walkers.entrySet().removeIf(entry -> {
            var seat = craft.seatAt(BlockPos.of(assignments.getLong(entry.getKey().toString())));
            var p = entry.getValue().feet;
            var body = new AABB(p.x - .3, p.y, p.z - .3, p.x + .3, p.y + 1.8, p.z + .3).deflate(SLOP);
            int section = craft.bodyAt(seat.root());
            return !craft.hull().cabinInside(section, body) || !craft.hull().cabinClear(section, body);
        });
        publish();
    }
}
