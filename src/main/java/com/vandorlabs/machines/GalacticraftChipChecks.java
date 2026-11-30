package com.vandorlabs.machines;

import com.vandorlabs.items.ModItems;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;

/** Exercise the chip encoder and reader using the installed Core and Planets items. */
public final class GalacticraftChipChecks {
    private static final String CORE = "galacticraftcore:", PLANETS = "galacticraftplanets:";

    private GalacticraftChipChecks() {}

    public static void verify() {
        if (!Loader.isModLoaded("galacticraftcore")) return;
        boolean planets = Loader.isModLoaded("galacticraftplanets");
        matrix(CORE+"basic_block_core", 0x3ff8); // metadata 3..13
        matrix(CORE+"basic_block_moon", 0x407f); // terrain 0..6, dungeon brick 14
        matrix(CORE+"slab_gc_half", planets ? 0x7f : 0xf);
        matrix(CORE+"wall_gc", planets ? 0x3f : 0xf);
        for (String type : new String[]{"tin_stairs_1","tin_stairs_2","moon_stairs_stone","moon_stairs_brick","grating"})
            matrix(CORE+type, 1);
        for (String type : new String[]{"space_glass_clear","space_glass_strong","space_glass_vanilla"}) {
            matrix(CORE+type, 3);
            ItemStack item = new ItemStack(block(CORE+type), 1, 1);
            check(BlockRecipeData.state(item).getBlock() == block(CORE+type+"_tin"), "tin frame placement for " + type);
        }
        matrix(CORE+"view_screen", 0);
        matrix(CORE+"landing_pad", 0);
        if (planets) {
            matrix(PLANETS+"mars", 0x03ff);
            matrix(PLANETS+"venus", 0x3fff);
            matrix(PLANETS+"asteroids_block", 0xff);
            for (String type : new String[]{"mars_stairs_brick","mars_stairs_cobblestone","dense_ice","venus_rock_scorched","walkway"})
                matrix(PLANETS+type, 1);
            matrix(PLANETS+"miner_base", 0);
            ItemStack namedWalkway = new ItemStack(block(PLANETS+"walkway"));
            namedWalkway.setStackDisplayName("Configured");
            check(!BlockRecipeData.eligible(namedWalkway), "non-pristine walkway");
        }
        System.out.println("[vandorlabs] Galacticraft chip matrices PASS Core=true Planets=" + planets);
    }

    private static void matrix(String id, int acceptedMetas) {
        Block block = block(id);
        for (int meta=0; meta<16; meta++) {
            ItemStack item = new ItemStack(block, 1, meta);
            boolean expected = (acceptedMetas & (1 << meta)) != 0;
            check(BlockRecipeData.eligible(item) == expected, id + " item metadata " + meta + " expected " + expected);
            if (!expected) continue;
            ItemStack chip = new ItemStack(ModItems.DATA_CHIP);
            BlockRecipeData.write(chip, item);
            ItemStack encoded = BlockRecipeData.read(chip);
            check(ItemStack.areItemStacksEqual(item, encoded), id + " item round trip " + meta);
            IBlockState state = BlockRecipeData.state(item);
            check(state == BlockRecipeData.state(encoded), id + " state round trip " + meta);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setTag("BlockEntityTag", new NBTTagCompound());
            item.setTagCompound(tag);
            check(!BlockRecipeData.eligible(item), id + " accepted embedded tile data");
        }
    }

    private static Block block(String id) {
        ResourceLocation key = new ResourceLocation(id);
        check(Block.REGISTRY.containsKey(key), "missing fixture " + id);
        return Block.REGISTRY.getObject(key);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException("Galacticraft chip check: " + message);
    }
}
