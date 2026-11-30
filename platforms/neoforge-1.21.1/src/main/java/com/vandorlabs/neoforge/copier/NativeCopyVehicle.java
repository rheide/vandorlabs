package com.vandorlabs.neoforge.copier;

import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.seating.NativeChairEntity;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.vehicle.NativeVehicleBindings;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The construction recipe owns the new Controller and admits a complete supported pilot station. */
final class NativeCopyVehicle {
    private NativeCopyVehicle() {}

    static boolean ordinarySeat(BlockState state) {
        return state.is(NativeSeatBindings.BLOCKS.get(NativeSeatKind.PILOT));
    }

    static boolean supportsSeat(BlockEntity tile) {
        return tile instanceof NativeChairEntity seat && ordinarySeat(seat.getBlockState()) && NativeCarriedSeat.carries(seat);
    }

    static void validate(List<NativeRawCell> source, boolean chip) {
        NativeRawCell lower = null, upper = null;
        int controllers = 0;
        for (var cell : source) {
            if (cell.state.is(NativeVehicleBindings.CONTROLLER)) {
                controllers++;
            } else if (ordinarySeat(cell.state)) {
                if (cell.state.getValue(NativeSeatBlock.UPPER)) {
                    if (upper != null) throw new IllegalArgumentException("Use one complete Pilot Seat in the Vehicle Chip");
                    upper = cell;
                } else {
                    if (lower != null) throw new IllegalArgumentException("Use one complete Pilot Seat in the Vehicle Chip");
                    lower = cell;
                }
            }
        }
        if (controllers == 0 && lower == null && upper == null) return;
        if (!chip || controllers != 1 || lower == null || upper == null
                || !NativeCarriedSeat.sameAssembly(lower.pos, lower.state, upper.pos, upper.state))
            throw new IllegalArgumentException("Use a Vehicle Chip containing one Controller and both matching Pilot Seat cells");
    }

    static void assign(NativeRawCell source, CompoundTag output, UUID actor) {
        if (!source.state.is(NativeVehicleBindings.CONTROLLER)) return;
        output.putUUID("VehicleOwner", actor);
        output.remove("WaypointDeparture");
    }
}
