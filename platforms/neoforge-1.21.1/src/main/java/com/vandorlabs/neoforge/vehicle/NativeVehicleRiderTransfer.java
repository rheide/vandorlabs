package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.seating.NativeChairMount;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Rotation;

/** Seat roots and rider identities checked against the same exact hull on both sides of transfer. */
final class NativeVehicleRiderTransfer {
    static final String RIDERS = "Riders";

    static CompoundTag stationary(ServerLevel world, NativeTransferSnapshot terrain, BlockPos anchor) {
        var seats = roots(terrain);
        var bounds = NativeVehicleScan.bounds(terrain).inflate(1, 3, 1);
        var riders = new CompoundTag();
        var occupied = new HashSet<BlockPos>();
        for (var chair : world.getEntitiesOfClass(NativeChairMount.class, bounds)) {
            var root = chair.chairPos();
            if (!seats.contains(root) || chair.getPassengers().isEmpty()) continue;
            if (chair.getPassengers().size() != 1 || !(chair.getFirstPassenger() instanceof ServerPlayer rider)
                    || !rider.isAlive() || rider.isSpectator() || rider.hasDisconnected() || !occupied.add(root))
                throw new IllegalArgumentException("Could not preserve an occupied stationary chair");
            riders.putLong(rider.getStringUUID(), root.subtract(anchor).asLong());
        }
        return riders;
    }

    static Map<UUID, BlockPos> read(CompoundTag encoded, NativeGroundVehicle.SavedVehicle actor,
                                   NativeTransferSnapshot terrain, BlockPos anchor, Rotation rotation, boolean parking) {
        var localSeats = roots(actor.snapshot());
        var worldSeats = roots(terrain);
        if (encoded.isEmpty() || encoded.size() > localSeats.size() || parking && !encoded.equals(actor.seatAssignments())
                || !parking && !actor.seatAssignments().isEmpty())
            throw new IllegalArgumentException("Vehicle rider receipt differs from its seat assignments");
        var result = new HashMap<UUID, BlockPos>();
        var occupied = new HashSet<BlockPos>();
        for (var key : encoded.getAllKeys()) {
            var id = UUID.fromString(key);
            var seat = BlockPos.of(encoded.getLong(key));
            if (!id.toString().equals(key) || !encoded.contains(key, Tag.TAG_LONG)
                    || !localSeats.contains(seat) || !worldSeats.contains(anchor.offset(seat.rotate(rotation)))
                    || !occupied.add(seat)) throw new IllegalArgumentException("Invalid occupied vehicle seat receipt");
            result.put(id, seat);
        }
        return Map.copyOf(result);
    }

    private static HashSet<BlockPos> roots(NativeTransferSnapshot hull) {
        var seats = new HashSet<BlockPos>();
        for (var cell : hull.cells()) if (NativeCarriedSeat.root(cell.state)) seats.add(cell.pos);
        return seats;
    }

    static boolean allows(Entity entity, NativeGroundVehicle craft, Map<UUID, BlockPos> riders, BlockPos anchor) {
        if (entity instanceof NativeChairMount chair && craft == null) {
            var at = chair.chairPos();
            return at != null && chair.getFirstPassenger() instanceof ServerPlayer rider
                && at.subtract(anchor).equals(riders.get(rider.getUUID()));
        }
        if (!(entity instanceof ServerPlayer player)) return false;
        var seat = riders.get(player.getUUID());
        if (seat == null) return false;
        return craft != null ? player.getVehicle() == craft
            : player.getVehicle() instanceof NativeChairMount chair && anchor.offset(seat).equals(chair.chairPos());
    }

    static boolean permitsAssembly(ServerLevel world, NativeGroundVehicle craft, Map<UUID, BlockPos> riders) {
        for (var entry : riders.entrySet()) {
            var rider = world.getServer().getPlayerList().getPlayer(entry.getKey());
            if (rider == null || !craft.mayRestoreTransferSeat(rider, entry.getValue())) return false;
        }
        return true;
    }

    static Map<UUID, NativeVehicleRiderReceipts.Target> targets(Map<UUID, BlockPos> riders, UUID vehicle,
            BlockPos anchor, Rotation rotation, boolean stationary) {
        var targets = new HashMap<UUID, NativeVehicleRiderReceipts.Target>();
        riders.forEach((id, seat) -> targets.put(id, stationary
            ? new NativeVehicleRiderReceipts.Target(null, anchor, anchor.offset(seat.rotate(rotation)))
            : new NativeVehicleRiderReceipts.Target(vehicle, anchor, seat)));
        return Map.copyOf(targets);
    }

    private NativeVehicleRiderTransfer() {}
}
