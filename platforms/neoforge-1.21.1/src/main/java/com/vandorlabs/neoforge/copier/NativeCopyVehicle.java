package com.vandorlabs.neoforge.copier;

import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.seating.NativeChairEntity;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.vehicle.NativeVehicleBindings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The construction recipe owns the new Controller and admits complete supported seat assemblies. */
final class NativeCopyVehicle {
    private NativeCopyVehicle() {}

    static boolean supportsSeat(BlockEntity tile) {
        return tile instanceof NativeChairEntity seat && NativeCarriedSeat.carries(seat);
    }

    static void validate(List<NativeRawCell> source, boolean chip) {
        var station = new HashMap<BlockPos, NativeRawCell>();
        var roots = new ArrayList<NativeRawCell>();
        int controllers = 0;
        for (var cell : source) {
            if (cell.state.is(NativeVehicleBindings.CONTROLLER)) controllers++;
            if (!NativeCarriedSeat.supports(cell.state)) continue;
            station.put(cell.pos, cell);
            if (NativeCarriedSeat.root(cell.state)) roots.add(cell);
        }
        if (controllers == 0 && station.isEmpty()) return;
        if (!chip || controllers != 1 || roots.stream().noneMatch(root -> NativeCarriedSeat.pilot(root.state))) throw incomplete();
        for (var root : roots) {
            for (var pos : NativeCarriedSeat.cells(root.pos, root.state, root.tile())) {
                var member = station.remove(pos);
                if (member == null || member != root && !NativeCarriedSeat.sameAssembly(root.pos, root.state, member.pos, member.state))
                    throw incomplete();
            }
        }
        if (!station.isEmpty()) throw incomplete();
    }

    private static IllegalArgumentException incomplete() {
        return new IllegalArgumentException("Use a Vehicle Chip containing one Controller, a pilot station and complete seats");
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
