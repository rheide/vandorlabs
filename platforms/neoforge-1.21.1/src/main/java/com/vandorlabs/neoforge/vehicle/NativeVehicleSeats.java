package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Seat geometry in the craft's controller-relative coordinates. */
final class NativeVehicleSeats {
    static final String ASSIGNMENTS = "SeatAssignments";
    static final NativeVehicleSeats EMPTY = new NativeVehicleSeats(Map.of(), Map.of());

    record Seat(BlockPos root, boolean pilot, Set<BlockPos> cells, Vec3 cushion, Direction facing) {}

    private final Map<BlockPos, Seat> roots, clickTargets;

    private NativeVehicleSeats(Map<BlockPos, Seat> roots, Map<BlockPos, Seat> clickTargets) {
        this.roots = roots;
        this.clickTargets = clickTargets;
    }

    Seat at(BlockPos root) { return roots.get(root); }

    Seat clicked(BlockPos cell) { return clickTargets.get(cell); }

    static NativeVehicleSeats build(Map<BlockPos, BlockState> states, Map<BlockPos, CompoundTag> settings,
                                    Map<BlockPos, List<AABB>> collision, Set<BlockPos> driven) {
        var roots = new HashMap<BlockPos, Seat>();
        var clickTargets = new HashMap<BlockPos, Seat>();
        for (var entry : states.entrySet()) {
            var root = entry.getKey();
            var state = entry.getValue();
            if (!NativeCarriedSeat.root(state)) continue;
            var raw = settings.get(root);
            var cells = Set.copyOf(NativeCarriedSeat.cells(root, state, raw));
            var cushion = NativeCarriedSeat.cushion(state, raw).add(root.getX() - .5, root.getY(), root.getZ() - .5);
            var seat = new Seat(root, driven.contains(root) && NativeCarriedSeat.pilot(state),
                    cells, cushion, state.getValue(NativeSeatBlock.FACING));
            roots.put(root, seat);
            for (var at : cells) {
                clickTargets.put(at, seat);
                var member = states.get(at);
                if (!NativeCarriedSeat.supports(member)) continue;
                var shape = NativeCarriedSeat.collision(member, raw);
                if (shape != null) collision.put(at, shape);
            }
        }
        return new NativeVehicleSeats(Map.copyOf(roots), Map.copyOf(clickTargets));
    }

    static CompoundTag readAssignments(CompoundTag data, BlockPos reference, Set<BlockPos> roots) {
        if (!data.contains(ASSIGNMENTS)) {
            var assignments = new CompoundTag();
            if (data.hasUUID("PilotAssignment")) assignments.putLong(data.getUUID("PilotAssignment").toString(), reference.asLong());
            return assignments;
        }
        if (!(data.get(ASSIGNMENTS) instanceof CompoundTag assignments) || assignments.size() > roots.size())
            throw new IllegalArgumentException("Invalid vehicle seat assignments");
        var taken = new HashSet<BlockPos>();
        for (var rider : assignments.getAllKeys()) {
            if (!UUID.fromString(rider).toString().equals(rider) || !assignments.contains(rider, Tag.TAG_LONG))
                throw new IllegalArgumentException("Invalid vehicle seat rider");
            var seat = BlockPos.of(assignments.getLong(rider));
            if (!roots.contains(seat) || !taken.add(seat))
                throw new IllegalArgumentException("Invalid or duplicate occupied vehicle seat");
        }
        return assignments.copy();
    }

    /** Rebase each saved seat along with the snapshot that still owns it. */
    static void writeAssignments(CompoundTag data, CompoundTag assignments, NativeTransferSnapshot hull, BlockPos offset) {
        var roots = new HashSet<BlockPos>();
        for (var cell : hull.cells()) if (NativeCarriedSeat.root(cell.state)) roots.add(cell.pos);
        var retained = new CompoundTag();
        for (var rider : assignments.getAllKeys()) {
            var local = BlockPos.of(assignments.getLong(rider)).subtract(offset);
            if (roots.contains(local)) retained.putLong(rider, local.asLong());
        }
        data.remove("PilotAssignment");
        if (retained.isEmpty()) data.remove(ASSIGNMENTS);
        else data.put(ASSIGNMENTS, retained);
    }

    static boolean available(CompoundTag assignments, BlockPos seat, String rider) {
        long position = seat.asLong();
        for (var key : assignments.getAllKeys()) {
            if (assignments.getLong(key) == position && !key.equals(rider)) return false;
        }
        return true;
    }
}
