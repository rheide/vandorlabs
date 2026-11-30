package com.vandorlabs.machines;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;

/** Native Galacticraft 4.0.2 construction item variants. No dependency on its classes at load time. */
public final class GalacticraftChipMaterials {
    private static final String CORE = "galacticraftcore";
    private static final String PLANETS = "galacticraftplanets";

    private GalacticraftChipMaterials() {}

    private static boolean spaceGlass(String path) {
        return path.equals("space_glass_clear") || path.equals("space_glass_strong") || path.equals("space_glass_vanilla");
    }

    /** The framed panes share their unframed item; the placement callback chooses the tin-framed block. */
    public static IBlockState framedGlassState(ItemStack stack) {
        if (stack.isEmpty() || stack.getMetadata() != 1 || !(stack.getItem() instanceof ItemBlock)) return null;
        Block itemBlock = ((ItemBlock)stack.getItem()).getBlock();
        ResourceLocation id = itemBlock.getRegistryName();
        if (id == null || !CORE.equals(id.getResourceDomain()) || !spaceGlass(id.getResourcePath())
                || stack.getItem() != Item.getItemFromBlock(itemBlock)
                || !stack.getItem().getClass().getName().equals("micdoodle8.mods.galacticraft.core.items.ItemBlockGlassGC")) return null;
        ResourceLocation framed = new ResourceLocation(CORE, id.getResourcePath() + "_tin");
        if (!Block.REGISTRY.containsKey(framed)) return null;
        Block target = Block.REGISTRY.getObject(framed);
        return target.getClass() == itemBlock.getClass() ? target.getDefaultState() : null;
    }

    public static boolean supports(ItemStack stack, IBlockState state) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemBlock)) return false;
        Block itemBlock = ((ItemBlock)stack.getItem()).getBlock();
        ResourceLocation id = itemBlock.getRegistryName();
        if (id == null || stack.getItem() != Item.getItemFromBlock(itemBlock)) return false;
        String domain = id.getResourceDomain(), path = id.getResourcePath();
        if (!CORE.equals(domain) && !PLANETS.equals(domain)) return false;
        int meta = stack.getMetadata();
        if (meta < 0 || meta > 15) return false;
        if (state.getBlock() != itemBlock) return framedGlassState(stack) == state;
        if (state.getBlock().getMetaFromState(state) != meta || itemBlock.getStateFromMeta(meta) != state) return false;
        if (CORE.equals(domain) && !itemBlock.hasTileEntity(state)) {
            switch (path) {
                case "basic_block_core": return meta >= 3 && meta <= 13;
                case "basic_block_moon": return meta <= 6 || meta == 14;
                case "slab_gc_half": return meta < (Loader.isModLoaded(PLANETS) ? 7 : 4);
                case "wall_gc": return meta < (Loader.isModLoaded(PLANETS) ? 6 : 4);
                case "tin_stairs_1": case "tin_stairs_2": case "moon_stairs_stone": case "moon_stairs_brick":
                case "grating": return meta == 0;
                default: return spaceGlass(path) && meta == 0;
            }
        }
        if (!PLANETS.equals(domain)) return false;
        if (path.equals("walkway")) {
            // A plain walkway creates TileEntityNull. The adjacent item variants carry wires and pipes.
            return meta == 0 && itemBlock.getClass().getName().equals("micdoodle8.mods.galacticraft.planets.asteroids.blocks.BlockWalkway")
                    && !stack.hasTagCompound() && !stack.serializeNBT().hasKey("ForgeCaps");
        }
        if (itemBlock.hasTileEntity(state)) return false;
        switch (path) {
            case "mars": return meta <= 9;
            case "venus": return meta <= 13;
            case "asteroids_block": return meta <= 7;
            case "mars_stairs_brick": case "mars_stairs_cobblestone": case "dense_ice": case "venus_rock_scorched":
                return meta == 0;
            default: return false;
        }
    }
}
