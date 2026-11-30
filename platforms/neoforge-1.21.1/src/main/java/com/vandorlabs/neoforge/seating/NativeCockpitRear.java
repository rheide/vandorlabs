package com.vandorlabs.neoforge.seating;

import com.vandorlabs.neoforge.ramp.NativeRampHeldOwners;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Four optional cockpit cells reserve the swept seat and armrests while the seat is withdrawn. */
final class NativeCockpitRear {
    private record Cell(BlockPos pos, BlockState before, BlockState state) {}

    static boolean claim(NativeChairEntity tile, ServerLevel world, Player actor) {
        var root = tile.getBlockPos();
        var source = tile.getBlockState();
        var block = (NativeCockpitBlock) source.getBlock();
        var facing = source.getValue(NativeSeatBlock.FACING);
        var plan = new ArrayList<Cell>(4);
        for (int part = block.cells(); part < block.ownedCells(); part++) {
            var pos = root.offset(block.offset(part, facing));
            var state = block.stateFor(source, part);
            if (!world.isInWorldBounds(pos) || !NativeSeatBlock.loaded(world, pos)
                    || NativeRampHeldOwners.blocked(world, pos)
                    || actor != null && (!world.mayInteract(actor, pos)
                    || !actor.mayUseItemAt(pos, Direction.UP, actor.getMainHandItem()))) return false;
            if (owned(world, pos, state)) continue;
            if (!world.isEmptyBlock(pos) || world.getBlockEntity(pos) != null) return false;
            plan.add(new Cell(pos, world.getBlockState(pos), state));
        }

        boolean[] claimed = {false};
        block.whileChanging(world, root, facing, () -> {
            try {
                for (var cell : plan) {
                    if (!world.setBlock(cell.pos(), cell.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)
                            || !owned(world, cell.pos(), cell.state())) return;
                }
                claimed[0] = true;
            } finally {
                if (!claimed[0]) for (var cell : plan)
                    if (world.getBlockState(cell.pos()) == cell.state())
                        world.setBlock(cell.pos(), cell.before(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        });
        return claimed[0];
    }

    static void reconcile(NativeChairEntity tile, ServerLevel world) {
        var source = tile.getBlockState();
        var block = (NativeCockpitBlock) source.getBlock();
        var root = NativeAdvancedChairBlock.root(source,tile.getBlockPos());
        var facing = source.getValue(NativeSeatBlock.FACING);
        if (block.partIndex(source) >= block.cells()) {
            if (!NativeSeatBlock.loaded(world, root)) {
                NativeSeatUpdates.awaitRearRoot(tile);
                return;
            }
            var owner = NativeSeatBlock.rawOwner(world, root);
            if (owner != null && owner.getBlockState().getValue(NativeSeatBlock.FACING) != facing) owner = null;
            if (owner != null && owner.inert()) return;
            if (owner == null || !owner.seatNeedsRear()) block.whileChanging(world, root, facing, () -> {
                var pos = tile.getBlockPos();
                if (owned(world, pos, source)) world.removeBlock(pos, false);
            });
            return;
        }
        if (NativeSeatBlock.proxy(source)) return;
        if (tile.seatNeedsRear()) {
            claim(tile, world, null);
            return;
        }
        block.whileChanging(world, root, facing, () -> {
            for (int part = block.cells(); part < block.ownedCells(); part++) {
                var pos = root.offset(block.offset(part, facing));
                if (NativeSeatBlock.loaded(world, pos) && owned(world, pos, block.stateFor(source, part)))
                    world.removeBlock(pos, false);
            }
        });
    }

    private static boolean owned(ServerLevel level, BlockPos pos, BlockState expected) {
        return level.getBlockState(pos) == expected
                && level.getBlockEntity(pos) instanceof NativeChairEntity proxy && proxy.proxyShareable();
    }

    private NativeCockpitRear() {}
}
