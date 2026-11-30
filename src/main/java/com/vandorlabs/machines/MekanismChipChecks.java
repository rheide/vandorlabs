package com.vandorlabs.machines;

import com.vandorlabs.items.ModItems;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;

/** Exercises registered Mekanism items through the Tower's normal chip writer and reader. */
public final class MekanismChipChecks {
    private MekanismChipChecks() {}

    public static void verify() {
        if (Loader.isModLoaded("mekanism")) {
            for (int meta = 0; meta < 16; meta++) {
                check("mekanism:basicblock", meta, meta <= 5 || meta == 8 || meta == 12 || meta == 13);
                for (String family : new String[]{"plasticblock", "slickplasticblock", "glowplasticblock",
                        "reinforcedplasticblock", "roadplasticblock", "plasticfence"}) {
                    check("mekanism:" + family, meta, true);
                }
            }
            for (int meta = 0; meta <= 3; meta++) check("mekanism:oreblock", meta, meta < 3);
            check("mekanism:saltblock", 0, true);
            check("mekanism:saltblock", 1, false);
            for (String excluded : new String[]{"basicblock2", "machineblock", "energycube", "transmitter",
                    "cardboardbox", "gastank", "boundingblock", "obsidiantnt"}) check("mekanism:" + excluded, 0, false);
            System.out.println("[vandorlabs] Mekanism building chips PASS");
        }
        if (Loader.isModLoaded("mekanismgenerators")) {
            ItemStack glass = check("mekanismgenerators:reactorglass", 0, true);
            check("mekanismgenerators:reactorglass", 1, false);
            check("mekanismgenerators:reactor", 0, false);
            check("mekanismgenerators:generator", 0, false);
            glass.setStackDisplayName("Configured");
            require(!BlockRecipeData.eligible(glass), "named reactor glass");
            glass.setTagInfo("BlockEntityTag", new NBTTagCompound());
            require(!BlockRecipeData.eligible(glass), "reactor glass tile payload");
            System.out.println("[vandorlabs] Mekanism Generators pristine Reactor Glass chip PASS");
        }
    }

    private static ItemStack check(String id, int meta, boolean supported) {
        ResourceLocation key = new ResourceLocation(id);
        require(Block.REGISTRY.containsKey(key), "missing fixture " + id);
        ItemStack sample = new ItemStack(Block.REGISTRY.getObject(key), 1, meta);
        require(BlockRecipeData.eligible(sample) == supported, id + " metadata " + meta);
        if (supported) {
            ItemStack chip = new ItemStack(ModItems.DATA_CHIP);
            BlockRecipeData.write(chip, sample);
            ItemStack result = BlockRecipeData.read(new ItemStack(chip.serializeNBT()));
            require(ItemStack.areItemStacksEqual(sample, result), "restored chip " + id + " metadata " + meta);
        }
        return sample;
    }

    private static void require(boolean ok, String context) {
        if (!ok) throw new IllegalStateException("Mekanism Synthesis Tower: " + context);
    }
}
