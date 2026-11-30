package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.neoforge.copier.NativeBlueprintDesign;
import com.vandorlabs.neoforge.credentials.NativeCredentialReaderBlock;
import com.vandorlabs.neoforge.credentials.NativeCredentialReaderEntity;
import com.vandorlabs.neoforge.ramp.NativeRampHeldOwners;
import com.vandorlabs.neoforge.screen.NativeChipJournal;
import com.vandorlabs.neoforge.transfer.NativeTransferHolds;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.persistence.LegacyBlockPosition;
import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

final class NativeVehicleDesignWriter {
    private NativeVehicleDesignWriter() {}

    static NativeCredentialReaderEntity mount(ServerLevel world, BlockPos root) {
        NativeCredentialReaderEntity found = null;
        for (Direction side : Direction.values()) {
            var at = root.relative(side);
            if (!world.hasChunkAt(at) || !(world.getBlockEntity(at) instanceof NativeCredentialReaderEntity reader)
                    || !reader.chip() || reader.inert()) continue;
            var state = reader.getBlockState();
            if (!(state.getBlock() instanceof NativeCredentialReaderBlock block)
                    || block.supportDirection(state) != side.getOpposite()) continue;
            if (found != null) throw new IllegalArgumentException("Attach only one Data Chip Mount to the Vehicle Controller");
            found = reader;
        }
        return found;
    }

    static void write(ServerPlayer player, NativeVehicleControllerEntity controller, String name) {
        var world = player.serverLevel();
        var root = controller.getBlockPos();
        if (!controller.mayChangeSecurity(player) || !controller.mayOperate(player)
                || !NativeConfigurationAccess.canEditDialog(player, controller))
            throw new IllegalArgumentException("Only the authorized vehicle owner can write its chip");
        var writer = mount(world, root);
        if (writer == null || !writer.usable(player))
            throw new IllegalArgumentException("Attach an outward-facing Data Chip Mount to the Vehicle Controller");
        permission(world, player, writer.getBlockPos());
        var original = writer.getItem(0).copy();
        if (!NativeChipJournal.vehicle(original) || !writer.canPlaceItem(0, original))
            throw new IllegalArgumentException("Insert a retained Vehicle Chip in the Data Chip Mount");
        var hull = NativeVehicleScan.scan(world, root, player.getUUID(), writer.getBlockPos());
        if (hull.local().cells().stream().filter(cell -> cell.state.is(NativeVehicleBindings.CONTROLLER)).limit(2).count() > 1)
            throw new IllegalArgumentException("Separate the controlled sections before writing a Vehicle Chip");
        for (var cell : hull.local().cells()) if (NativeVehicleArms.block(cell.state)) {
            var tag = cell.tile();
            if (tag.contains("NativeGearPayload") || tag.contains("NativeGearStoredSections"))
                throw new IllegalArgumentException("Return Arm attachments and hidden sections to native blocks before writing a Vehicle Chip");
        }
        for (var cell : hull.physical().cells()) permission(world, player, cell.pos);
        var result = original.copy();
        NativeBlueprintDesign.write(result, name, payload(hull.local(), name), world.registryAccess());
        if (!ItemStack.matches(writer.getItem(0), original) || !writer.canPlaceItem(0, result))
            throw new IllegalStateException("The mounted Vehicle Chip changed");
        writer.setItem(0, result);
        if (!ItemStack.matches(writer.getItem(0), result))
            throw new IllegalStateException("The Data Chip Mount refused the written Vehicle Chip");
        controller.rememberName(name);
    }

    private static void permission(ServerLevel world, ServerPlayer player, BlockPos pos) {
        if (!world.mayInteract(player, pos) || !player.mayUseItemAt(pos, Direction.UP, player.getMainHandItem())
                || NativeRampHeldOwners.blocked(world, pos) || NativeTransferHolds.reserved(world, pos)
                || NativeVehicleTransfer.holdsScreenChannels(world, pos))
            throw new IllegalArgumentException("Vehicle design access refused at " + pos.toShortString());
    }

    private static CompoundTag payload(NativeTransferSnapshot source, String name) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        for (var cell : source.cells()) {
            minX = Math.min(minX, cell.pos.getX());
            minY = Math.min(minY, cell.pos.getY());
            minZ = Math.min(minZ, cell.pos.getZ());
        }
        var normalized = NativeVehicleStructure.translate(source, new BlockPos(-minX, -minY, -minZ), Rotation.NONE);
        var indices = new LinkedHashMap<BlockState, Integer>();
        var palette = new ListTag();
        var cells = new ListTag();
        for (var cell : normalized.cells()) {
            var entry = new CompoundTag();
            entry.putLong("Pos", LegacyBlockPosition.pack(cell.pos.getX(), cell.pos.getY(), cell.pos.getZ()));
            entry.putInt("State", indices.computeIfAbsent(cell.state, state -> {
                palette.add(NbtUtils.writeBlockState(state));
                return indices.size();
            }));
            if (cell.hasTile()) {
                var raw = cell.tile();
                if (cell.state.is(NativeVehicleBindings.CONTROLLER)) {
                    raw.remove("VehicleOwner");
                    raw.putString("VehicleName", com.vandorlabs.programmer.JournalText.bounded(name, 40));
                    raw.remove(NativeWaypointDeparture.KEY);
                }
                entry.put("Tile", raw);
            }
            cells.add(entry);
        }
        var result = new CompoundTag();
        result.putInt("Schema", 1);
        result.put("Palette", palette);
        result.put("Blocks", cells);
        return result;
    }
}
