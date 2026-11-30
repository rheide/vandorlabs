package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.gear.NativeCarriedArmOwnership;
import com.vandorlabs.neoforge.gear.NativeGearEntity;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/** Loaded-only discovery rooted at the Vehicle Controller. */
final class NativeVehicleScan {
    record Result(NativeTransferSnapshot physical, NativeTransferSnapshot local, BlockPos pilot, Direction facing) {}

    static Result scan(ServerLevel world, BlockPos controller, UUID actor) {
        return scan(world, controller, actor, null);
    }

    static Result scan(ServerLevel world, BlockPos controller, UUID actor, BlockPos writerMount) {
        if (!world.getServer().isSameThread()) throw new IllegalStateException("Vehicle scan requires its server thread");
        requireLoaded(world, controller);
        if (!(world.getBlockEntity(controller) instanceof NativeVehicleControllerEntity root)) {
            throw new IllegalArgumentException("Missing Vehicle Controller");
        }
        var physical = capture(world, controller, controller, root.ownerId(), actor, writerMount);
        var local = NativeVehicleStructure.translate(NativeVehicleArms.capture(physical, world.registryAccess()),
            BlockPos.ZERO.subtract(controller), Rotation.NONE, world.registryAccess());
        var pilot = NativeVehicleCouplings.pilot(local);
        NativeVehicleStructure.validate(local, pilot.seat(), pilot.facing(), world.registryAccess());
        return new Result(physical, local, pilot.seat(), pilot.facing());
    }

    static NativeTransferSnapshot trailer(ServerLevel world, BlockPos mate, BlockPos controller, UUID owner, UUID actor) {
        return capture(world, mate, controller, owner, actor, null);
    }

    static BlockPos controllerFromCockpit(ServerLevel world, BlockPos seat, UUID actor) {
        var hull=capture(world,seat,seat,actor,actor,null);
        var controllers=hull.cells().stream().filter(cell->cell.state.is(NativeVehicleBindings.CONTROLLER)).toList();
        if (controllers.size()!=1)
            throw new IllegalArgumentException("Connect one Vehicle Controller to this cockpit");
        return controllers.getFirst().pos;
    }

    private static NativeTransferSnapshot capture(ServerLevel world, BlockPos start, BlockPos controller, UUID owner, UUID actor, BlockPos writerMount) {
        if (!world.getServer().isSameThread()) throw new IllegalStateException("Vehicle scan requires its server thread");
        var visited = new HashSet<BlockPos>();
        var pending = new ArrayDeque<BlockPos>();
        var cells = new ArrayList<NativeRawCell>();
        var exclusivelyOwned = new HashSet<BlockPos>();
        var readyArms = new HashSet<BlockPos>();
        long tileBytes = 0;
        visited.add(start);
        pending.add(start);
        while (!pending.isEmpty()) {
            var pos = pending.removeFirst();
            if (!NativeVehicleStructure.within(pos.subtract(controller)) || cells.size() == NativeVehicleStructure.LIMITS.cells()) {
                throw new IllegalArgumentException("Disconnect the hull from terrain or reduce its size");
            }
            var chunk = requireLoaded(world, pos);
            var state = chunk.getBlockState(pos);
            boolean armPayload = exclusivelyOwned.contains(pos);
            if (state.isAir() && armPayload) continue;
            if (!armPayload) NativeVehicleStructure.requireSupported(state);
            if (state.getDestroySpeed(world, pos) < 0) throw new IllegalArgumentException("The hull contains an immovable block at " + pos.toShortString());
            var tile = world.getBlockEntity(pos);
            if (tile instanceof NativeGearEntity gear) {
                var armRoot = gear.owner();
                if (gear.inert() || armRoot == null || readyArms.add(armRoot) && !gear.canCarryWithVehicle())
                    throw new IllegalArgumentException("Settle the mounted Arm and its attachment at " + pos.toShortString());
            }
            if (tile != null && !armPayload && !NativeVehicleStructure.supportsTile(tile)) {
                throw new IllegalArgumentException("Unsupported or retained vehicle data at " + pos.toShortString());
            }
            requireStorageAccess(world, pos, state, tile, owner, actor);
            var raw = tile == null ? null : tile.saveWithFullMetadata(world.registryAccess());
            if (NativeVehicleRftoolsCell.supports(state)) NativeVehicleRftoolsCell.contents(raw);
            if (raw != null && (tileBytes += raw.sizeInBytes()) > NativeVehicleStructure.LIMITS.bytes()) {
                throw new IllegalArgumentException("Vehicle storage exceeds the capture byte bound");
            }
            var cell = new NativeRawCell(pos, state, raw, NativeVehicleStructure.LIMITS.tileBytes());
            try {
                if (armPayload) NativeCarriedArmOwnership.stagePayload(world, cell);
                else NativeVehicleStructure.stage(cell, world);
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException("Cannot carry " + state.getBlock().getName().getString()
                    + " at " + pos.toShortString() + ". " + invalid.getMessage(), invalid);
            }
            cells.add(cell);
            if (tile instanceof NativeGearEntity gear && gear.controller()) {
                for (var at : NativeCarriedArmOwnership.nativePayloadCells(gear)) {
                    exclusivelyOwned.add(at);
                    if (visited.add(at)) pending.addFirst(at);
                }
                for (var at : NativeVehicleArms.columnLinks(cell)) {
                    if (!requireLoaded(world, at).getBlockState(at).isAir() && visited.add(at)) pending.add(at);
                }
            }
            for (var part : NativeVehicleStructure.requiredParts(pos, state, raw)) {
                if (visited.add(part)) pending.add(part);
            }
            for (var part : NativeVehicleCanopies.links(cell, true)) {
                if (visited.add(part)) pending.add(part);
            }
            for (var part : NativeVehicleMechanisms.links(cell)) {
                if (visited.add(part)) pending.add(part);
            }
            if (NativeVehicleCanopies.helper(cell) || exclusivelyOwned.contains(pos)) continue;
            for (var side : Direction.values()) {
                if (!NativeVehicleStructure.connectingFace(state, side)) continue;
                var other = pos.relative(side);
                if (other.equals(writerMount) || visited.contains(other)) continue;
                var neighbor = requireLoaded(world, other).getBlockState(other);
                if (!neighbor.isAir() && NativeVehicleStructure.touches(state, neighbor, side) && visited.add(other)) {
                    pending.add(other);
                }
            }
        }
        return new NativeTransferSnapshot(cells, NativeVehicleStructure.LIMITS);
    }

    static void requireStorageAccess(ServerLevel world, BlockPos pos, BlockState state, BlockEntity tile, UUID owner, UUID actor) {
        if (NativeVehicleRftoolsCell.supports(state)) {
            NativeVehicleRftoolsCell.requireAccess(tile, owner);
            if (!Objects.equals(owner, actor)) NativeVehicleRftoolsCell.requireAccess(tile, actor);
        } else if (NativeVehicleMekanismTank.supports(state) || NativeVehicleMekanismCube.supports(state)) {
            NativeVehicleMekanismAccess.require(owner, world, pos, state, tile);
            if (!Objects.equals(owner, actor)) NativeVehicleMekanismAccess.require(actor, world, pos, state, tile);
        }
    }

    /** Checks for hull edits in the gap before the durable reservation becomes active. */
    static void requireBoundary(ServerLevel world, NativeTransferSnapshot physical, Set<BlockPos> hull) {
        for (var cell : physical.cells()) {
            if (NativeVehicleCanopies.helper(cell)) continue;
            for (var side : Direction.values()) {
                if (!NativeVehicleStructure.connectingFace(cell.state, side)) continue;
                var neighboring = cell.pos.relative(side);
                if (hull.contains(neighboring)) continue;
                var state = requireLoaded(world, neighboring).getBlockState(neighboring);
                if (!state.isAir() && NativeVehicleStructure.touches(cell.state, state, side)) {
                    throw new IllegalArgumentException("The vehicle hull connected to another block at " + neighboring.toShortString());
                }
            }
        }
    }

    static LevelChunk requireLoaded(ServerLevel world, BlockPos pos) {
        if (world.isOutsideBuildHeight(pos) || !world.getWorldBorder().isWithinBounds(pos)) {
            throw new IllegalArgumentException("Vehicle exceeds the world bounds at " + pos.toShortString());
        }
        var chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) throw new IllegalArgumentException("Load the complete vehicle and its boundary first");
        return chunk;
    }

    static AABB bounds(NativeTransferSnapshot physical) {
        var cells = physical.cells();
        var bounds = new AABB(cells.getFirst().pos);
        for (int i = 1; i < cells.size(); i++) bounds = bounds.minmax(new AABB(cells.get(i).pos));
        return bounds;
    }

    private NativeVehicleScan() {}
}
