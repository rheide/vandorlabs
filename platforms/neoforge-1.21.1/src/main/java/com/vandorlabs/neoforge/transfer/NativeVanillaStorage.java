package com.vandorlabs.neoforge.transfer;

import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;

/** Vanilla inventories whose saved item contents can move with a transfer journal. */
public final class NativeVanillaStorage {
    private NativeVanillaStorage() {}

    public static boolean supported(BlockEntity tile) {
        if (!(tile instanceof RandomizableContainerBlockEntity storage) || storage.getLootTable() != null) return false;
        var type=tile.getClass();
        return type==BarrelBlockEntity.class || type==ChestBlockEntity.class || type==TrappedChestBlockEntity.class;
    }
}
