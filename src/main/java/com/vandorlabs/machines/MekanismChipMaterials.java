package com.vandorlabs.machines;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/** Item variants in Mekanism 9 that represent a building material without stored machine state. */
public final class MekanismChipMaterials {
    private MekanismChipMaterials() {}

    public static boolean supports(ItemStack stack, IBlockState state) {
        Block block = state.getBlock();
        ResourceLocation id = block.getRegistryName();
        if (id == null || stack.getItem() != Item.getItemFromBlock(block)) return false;
        int meta = stack.getMetadata();
        if (id.getResourceDomain().equals("mekanismgenerators")) {
            // Reactor Glass and the Laser Focus Matrix share this block and item.
            return id.getResourcePath().equals("reactorglass") && meta == 0 && !stack.hasTagCompound()
                    && block.getMetaFromState(state) == 0;
        }
        if (!id.getResourceDomain().equals("mekanism") || meta < 0 || meta > 15
                || block.hasTileEntity(state) || block.getMetaFromState(state) != meta) return false;
        switch (id.getResourcePath()) {
            case "basicblock":
                // Osmium, bronze, refined obsidian, charcoal, refined glowstone, steel, steel casing, copper and tin.
                return meta <= 5 || meta == 8 || meta == 12 || meta == 13;
            case "oreblock":
                return meta <= 2;
            case "saltblock":
                return meta == 0;
            case "plasticblock":
            case "slickplasticblock":
            case "glowplasticblock":
            case "reinforcedplasticblock":
            case "roadplasticblock":
            case "plasticfence":
                return true;
            default:
                return false;
        }
    }
}
