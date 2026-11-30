package com.vandorlabs.neoforge.transfer;

import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;

/** Vanilla inventories whose saved item contents can move with a transfer journal. */
public final class NativeVanillaStorage {
    private NativeVanillaStorage() {}

    static boolean pairedChest(BlockState state) {
        return state.getBlock() instanceof ChestBlock && state.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE;
    }

    public static boolean chestPartners(BlockPos firstPos, BlockState first, BlockPos secondPos, BlockState second) {
        return pairedChest(first) && second.getBlock() == first.getBlock() && pairedChest(second)
            && second.getValue(BlockStateProperties.CHEST_TYPE) != first.getValue(BlockStateProperties.CHEST_TYPE)
            && second.getValue(ChestBlock.FACING) == first.getValue(ChestBlock.FACING)
            && firstPos.relative(ChestBlock.getConnectedDirection(first)).equals(secondPos)
            && secondPos.relative(ChestBlock.getConnectedDirection(second)).equals(firstPos);
    }

    public static void requireCompleteChests(List<NativeRawCell> source) {
        if (source.stream().noneMatch(cell -> pairedChest(cell.state))) return;
        var chests = new HashMap<BlockPos, NativeRawCell>();
        for (var cell : source) {
            if (pairedChest(cell.state)) chests.put(cell.pos, cell);
        }
        for (var cell : chests.values()) {
            var partner = chests.get(cell.pos.relative(ChestBlock.getConnectedDirection(cell.state)));
            if (!cell.hasTile() || partner == null || !chestPartners(cell.pos, cell.state, partner.pos, partner.state)) {
                throw new IllegalArgumentException("Capture both matching halves of the input chest at " + cell.pos.toShortString());
            }
        }
    }

    public static boolean supported(BlockEntity tile) {
        if (!(tile instanceof RandomizableContainerBlockEntity storage) || storage.getLootTable() != null) return false;
        var type=tile.getClass();
        return type==BarrelBlockEntity.class || type==ChestBlockEntity.class || type==TrappedChestBlockEntity.class;
    }
}
