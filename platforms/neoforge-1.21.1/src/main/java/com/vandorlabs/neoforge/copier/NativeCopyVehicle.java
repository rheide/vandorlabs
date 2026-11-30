package com.vandorlabs.neoforge.copier;

import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.seating.NativeChairEntity;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.vehicle.NativeVehicleBindings;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The construction recipe owns the new Controller and admits a complete supported pilot station. */
final class NativeCopyVehicle {
    private NativeCopyVehicle() {}

    static boolean supportsSeat(BlockEntity tile) {
        return tile instanceof NativeChairEntity seat && NativeCarriedSeat.carries(seat);
    }

    static void validate(List<NativeRawCell> source, boolean chip) {
        var station = new HashMap<BlockPos, NativeRawCell>();
        NativeRawCell root = null;
        int controllers = 0;
        for (var cell : source) {
            if (cell.state.is(NativeVehicleBindings.CONTROLLER)) controllers++;
            if (!NativeCarriedSeat.supports(cell.state)) continue;
            station.put(cell.pos, cell);
            if (!NativeCarriedSeat.pilot(cell.state)) continue;
            if (root != null) throw incomplete();
            root = cell;
        }
        if (controllers == 0 && station.isEmpty()) return;
        if (!chip || controllers != 1 || root == null) throw incomplete();
        var footprint = NativeCarriedSeat.cells(root.pos, root.state, root.tile());
        if (station.size() != footprint.size() || !station.keySet().containsAll(footprint)) throw incomplete();
        for (var pos : footprint) {
            var member = station.get(pos);
            if (member != root && !NativeCarriedSeat.sameAssembly(root.pos, root.state, member.pos, member.state))
                throw incomplete();
        }
    }

    private static IllegalArgumentException incomplete() {
        return new IllegalArgumentException("Use a Vehicle Chip containing one Controller and a complete matching pilot station");
    }

    static void assign(NativeRawCell source, CompoundTag output, UUID actor) {
        if (source.state.is(NativeVehicleBindings.CONTROLLER)) {
            output.putUUID("VehicleOwner", actor);
            output.remove("WaypointDeparture");
        } else if (NativeCarriedSeat.cockpit(source.state)) {
            NativeCarriedSeat.settleCopiedPose(output);
        }
    }
}
