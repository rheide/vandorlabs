package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.drives.MaxwellEngine;
import com.vandorlabs.rack.ModuleRackPolicy;
import com.vandorlabs.neoforge.builders.NativeBuilderCoreBlock;
import com.vandorlabs.neoforge.builders.NativeBuilderFormation;
import com.vandorlabs.neoforge.transfer.NativeSnapshotAppearance;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The public model of a carried craft. Inventory and tile ownership data stay on the server. */
public final class NativeVehicleVisual {
    public static final int MAX_BYTES = 1024 * 1024;
    private static final int MAX_TILE_BYTES = 48 * 1024;
    private static final int MAX_CELLS = com.vandorlabs.vehicle.VehicleHullLimits.MAX_BLOCKS;


    public record Cell(BlockPos pos, BlockState state, CompoundTag appearance) {
        public Cell {
            pos = pos.immutable();
            appearance = appearance.copy();
        }

        @Override public CompoundTag appearance() { return appearance.copy(); }
    }

    private final List<Cell> cells;
    private final java.util.Map<BlockPos, NativeVehicleCanopies.Visual> canopies;
    public record Maxwell(BlockPos core, Vec3 center, int width) {}
    private final List<Maxwell> engines;
    final int rackCount,batteryCharge,batteryCapacity;
    final boolean speedModule;

    private NativeVehicleVisual(List<Cell> cells) {
        this.cells = List.copyOf(cells);
        var canopies = new java.util.HashMap<BlockPos, NativeVehicleCanopies.Visual>();
        for (var cell : cells) if (NativeVehicleCanopies.block(cell.state)) {
            var canopy = NativeVehicleCanopies.visual(cell.state, cell.appearance);
            if (canopy != null) canopies.put(cell.pos, canopy);
        }
        this.canopies = java.util.Map.copyOf(canopies);
        var engines = new ArrayList<Maxwell>();
        int racks=0,charge=0,capacity=0;
        boolean speedInstalled = false;
        for (var cell : cells) {
            if(cell.state.getBlock() instanceof com.vandorlabs.neoforge.rack.NativeRackBlock){
                racks++;
                int kinds=cell.appearance.getInt("ModuleKinds");
                for (int slot = 0; slot < 4; slot++) {
                    int kind = ModuleRackPolicy.flightSlotKind(kinds, slot);
                    speedInstalled |= kind == ModuleRackPolicy.SPEED;
                    if (kind == ModuleRackPolicy.BATTERY) {
                        charge += cell.appearance.getInt("BatteryCharge" + slot);
                        capacity += com.vandorlabs.neoforge.rack.NativeBatteryModule.CAPACITY;
                    }
                }
            }
            if (!(cell.state.getBlock() instanceof NativeBuilderCoreBlock core) || !core.design.id().equals(MaxwellEngine.DESIGN)
                    || !cell.state.getValue(NativeBuilderCoreBlock.FORMED)) continue;
            var shape = NativeBuilderFormation.savedLayout(core.design, cell.state.getValue(NativeBuilderCoreBlock.FACING), cell.appearance);
            var center = new Vec3(cell.pos.getX() + shape.extentX() * .5 - shape.pivotX() - .5,
                    cell.pos.getY() + shape.height * .5, cell.pos.getZ() + shape.extentZ() * .5 - shape.pivotZ() - .5);
            engines.add(new Maxwell(cell.pos, center, shape.width));
        }
        this.engines = List.copyOf(engines);
        speedModule = speedInstalled;
        rackCount=racks;batteryCharge=charge;batteryCapacity=capacity;
    }

    public List<Cell> cells() { return cells; }
    java.util.Map<BlockPos, NativeVehicleCanopies.Visual> canopies() { return canopies; }
    public List<Maxwell> maxwellEngines() { return engines; }

    static CompoundTag project(NativeTransferSnapshot snapshot, HolderLookup.Provider registries) {
        var rows = new ListTag();
        var plain = new it.unimi.dsi.fastutil.longs.LongArrayList();
        boolean compact = snapshot.cells().size() > 2048;
        long retainedBytes = 128;
        for (var source : snapshot.cells()) {
            if (source.state.isAir()) continue;
            if (compact && !source.hasTile()) {
                if (!bounded(source.pos)) throw new IllegalArgumentException("Vehicle appearance offset");
                long offset = (source.pos.getX() + 63) | (source.pos.getY() + 63) << 7 | (source.pos.getZ() + 63) << 14;
                plain.add(((long)Block.getId(source.state) << 21) | offset);
                retainedBytes += Long.BYTES;
                continue;
            }
            var row = new CompoundTag();
            row.putLong("Offset", source.pos.asLong());
            row.putInt("State", Block.getId(source.state));
            if (source.hasTile()) {
                var appearance = projectCell(source.pos, source.state, source.tile(), registries);
                if (appearance.sizeInBytes() > MAX_TILE_BYTES) throw new IllegalArgumentException("Vehicle appearance tile limit");
                row.put("Appearance", appearance);
            }
            retainedBytes += row.sizeInBytes();
            if (rows.size() >= MAX_CELLS || retainedBytes > MAX_BYTES) throw new IllegalArgumentException("Vehicle appearance limit");
            rows.add(row);
        }
        var tag = new CompoundTag();
        tag.put("Cells", rows);
        if (!plain.isEmpty()) tag.putLongArray("Plain", plain.toLongArray());
        if (tag.sizeInBytes() > MAX_BYTES) throw new IllegalArgumentException("Vehicle appearance limit");
        return tag;
    }

    static NativeVehicleVisual read(CompoundTag tag, HolderLookup.Provider registries) {
        if (!Set.of("Cells", "Plain", NativeVehicleArticulation.LAYOUT).containsAll(tag.getAllKeys())
                || tag.contains("Plain") && !tag.contains("Plain", Tag.TAG_LONG_ARRAY)
                || tag.contains(NativeVehicleArticulation.LAYOUT) && !tag.contains(NativeVehicleArticulation.LAYOUT, Tag.TAG_COMPOUND)
                || tag.sizeInBytes() > MAX_BYTES
                || !(tag.get("Cells") instanceof ListTag rows)
                || rows.size() > MAX_CELLS || !rows.isEmpty() && rows.getElementType() != Tag.TAG_COMPOUND) {
            throw new IllegalArgumentException("Malformed vehicle appearance");
        }
        var plain = tag.getLongArray("Plain");
        int count = rows.size() + plain.length;
        if (count < 1 || count > MAX_CELLS) throw new IllegalArgumentException("Vehicle appearance cell count");
        var seen = new HashSet<BlockPos>();
        var cells = new ArrayList<Cell>(count);
        for (long packed : plain) {
            var at = new BlockPos((int)(packed & 127) - 63, (int)(packed >> 7 & 127) - 63, (int)(packed >> 14 & 127) - 63);
            int id = (int)(packed >>> 21);
            var state = Block.stateById(id);
            if ((packed >>> 21) != id || Block.getId(state) != id || state.isAir() || state.hasBlockEntity()
                    || !bounded(at) || !seen.add(at)) throw new IllegalArgumentException("Malformed plain hull cell");
            cells.add(new Cell(at, state, new CompoundTag()));
        }
        for (var entry : rows) {
            var row = (CompoundTag) entry;
            boolean tile = row.contains("Appearance");
            if (!row.getAllKeys().equals(tile ? Set.of("Offset", "State", "Appearance") : Set.of("Offset", "State"))
                    || !row.contains("Offset", Tag.TAG_LONG) || !row.contains("State", Tag.TAG_INT)
                    || tile && !row.contains("Appearance", Tag.TAG_COMPOUND)) {
                throw new IllegalArgumentException("Malformed vehicle appearance cell");
            }
            var at = BlockPos.of(row.getLong("Offset"));
            var state = Block.stateById(row.getInt("State"));
            var appearance = row.getCompound("Appearance");
            if (!bounded(at) || !seen.add(at) || state.isAir() || tile != state.hasBlockEntity()
                    || appearance.sizeInBytes() > MAX_TILE_BYTES
                    || !projectCell(at, state, appearance, registries).equals(appearance)) {
                throw new IllegalArgumentException("Unsupported vehicle appearance cell");
            }
            cells.add(new Cell(at, state, appearance));
        }
        return new NativeVehicleVisual(cells);
    }

    private static CompoundTag projectCell(BlockPos pos, BlockState state, CompoundTag raw, HolderLookup.Provider registries) {
        if (NativeVehicleArms.block(state)) return NativeVehicleArms.appearance(pos, state, raw, registries);
        if (NativeVehicleCanopies.block(state)) return NativeVehicleCanopies.project(state, raw);
        if (NativeVehicleMechanisms.block(state)) return NativeVehicleMechanisms.appearance(state, raw);
        return NativeSnapshotAppearance.project(state, raw, registries);
    }

    static boolean bounded(BlockPos pos) {
        Objects.requireNonNull(pos);
        return NativeVehicleStructure.within(pos);
    }
}
