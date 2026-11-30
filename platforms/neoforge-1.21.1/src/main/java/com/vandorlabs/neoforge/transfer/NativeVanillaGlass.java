package com.vandorlabs.neoforge.transfer;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Full vanilla glass has no orientation or tile ownership to rewrite when moved. */
public final class NativeVanillaGlass {
    public static boolean supports(BlockState state) {
        var block = state.getBlock();
        return state.is(Blocks.GLASS) || state.is(Blocks.TINTED_GLASS)
                || block instanceof StainedGlassBlock
                && BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft");
    }

    private NativeVanillaGlass() {}
}
