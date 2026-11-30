package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.rack.NativeRackBindings;
import com.vandorlabs.neoforge.rack.NativeRackData;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.rack.AutopilotModuleSettings;
import com.vandorlabs.redstone.ChannelList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Real native entity/NBT roundtrips without a connected client or changes to world terrain. */
final class NativeVehicleSaveChecks {
    static void run(ServerLevel world) {
        var pilot = new BlockPos(1, 0, 0);
        var facing = Direction.NORTH;
        var seat = NativeSeatBindings.BLOCKS.get(NativeSeatKind.PILOT).defaultBlockState()
                .setValue(NativeSeatBlock.FACING, facing);
        var rack = cell(world, BlockPos.ZERO.above(), NativeRackBindings.BLOCK.defaultBlockState());
        var module = new ItemStack(NativeRackBindings.AUTOPILOT);
        NativeRackData.configure(module, new AutopilotModuleSettings(ChannelList.of(87), 1, "minecraft:white_concrete", 0));
        var modules = new ListTag();
        modules.add(NativeRackData.writeItem(module, 1, world.registryAccess()));
        var rackData = rack.tile();
        rackData.put("Items", modules);
        var rackOwner = NativeRackBindings.BLOCK.newBlockEntity(rack.pos, rack.state);
        rackOwner.loadWithComponents(rackData, world.registryAccess());
        rack = new NativeRawCell(rack.pos, rack.state, rackOwner.saveWithFullMetadata(world.registryAccess()),
                NativeVehicleStructure.LIMITS.tileBytes());
        var blocks = new NativeTransferSnapshot(List.of(
                cell(world, BlockPos.ZERO, NativeVehicleBindings.CONTROLLER.defaultBlockState()),
                cell(world, pilot, seat),
                cell(world, pilot.above(), seat.setValue(NativeSeatBlock.UPPER, true)), rack), NativeVehicleStructure.LIMITS);
        var source = new NativeGroundVehicle(NativeVehicleBindings.VEHICLE, world);
        source.install(blocks, pilot, facing);
        var stopped = source.saveWithoutId(new CompoundTag());
        var restored = new NativeGroundVehicle(NativeVehicleBindings.VEHICLE, world);
        var target = new BlockPos(13, 72, -29);
        for (int mode : new int[]{NativeGroundVehicle.TAXI, NativeGroundVehicle.HOVER}) {
            stopped.getCompound("Vehicle").putByte("Mode", (byte)mode);
            for (int heading = 0; heading < 4; heading++) for (boolean waiting : new boolean[]{false, true}) {
                var active = stopped.copy();
                var route = new CompoundTag();
                route.putLong("Target", target.asLong());
                route.putInt("Direction", heading);
                var previous = target.relative(Direction.from2DDataValue(heading).getOpposite());
                route.putLong("Previous", previous.asLong());
                route.putLong("Departed", previous.asLong());
                route.putBoolean("DepartureRequested", true);
                if (waiting) {
                    route.putLong("Arrived", 173);
                    route.putBoolean("DeparturePulsed", true);
                }
                active.getCompound("Vehicle").put("Autonavigation", route);
                restored.load(active);
                require(restored.admitted() && restored.mode() == mode && restored.autonavigationRunning()
                        && restored.autonavigationStatus().equals(waiting ? "Waiting at waypoint" : "Following route"),
                        "saved Taxi and Hover routes resume their following/waiting status");
                require(restored.saveWithoutId(new CompoundTag()).getCompound("Vehicle").getCompound("Autonavigation").equals(route),
                        "heading, target, previous leg, departure and wait time survive exactly");

                restored.load(stopped);
                require(restored.admitted() && restored.mode() == mode && !restored.autonavigationRunning()
                        && !restored.saveWithoutId(new CompoundTag()).getCompound("Vehicle").contains("Autonavigation"),
                        "a stopped route stays stopped when reusing an entity");

                var malformed = active.copy();
                malformed.getCompound("Vehicle").getCompound("Autonavigation").putInt("Direction", 4);
                restored.load(malformed);
                require(!restored.admitted() && !restored.autonavigationRunning()
                        && restored.saveWithoutId(new CompoundTag()).getCompound("Vehicle").equals(malformed.getCompound("Vehicle")),
                        "malformed routes preserve the complete original vehicle inert");
            }
        }
        System.out.println("Native vehicle saves PASS Taxi/Hover route headings, exact progress, stopped reload and retained invalid routes");
    }

    private static NativeRawCell cell(ServerLevel world, BlockPos pos, BlockState state) {
        var owner = ((EntityBlock)state.getBlock()).newBlockEntity(pos, state);
        return new NativeRawCell(pos, state, owner == null ? null : owner.saveWithFullMetadata(world.registryAccess()),
                NativeVehicleStructure.LIMITS.tileBytes());
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError("Native vehicle saves: " + message);
    }

    private NativeVehicleSaveChecks() {}
}
