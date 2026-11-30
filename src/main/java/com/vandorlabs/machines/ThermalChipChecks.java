package com.vandorlabs.machines;

import com.vandorlabs.items.ModItems;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.Loader;

/** Exercise real registered Thermal factory items through the Tower's item and state codec. */
public final class ThermalChipChecks {
    private ThermalChipChecks() {}

    public static void verify() {
        if (Loader.isModLoaded("thermalfoundation")) {
            for (String family : new String[]{"glass", "glass_alloy", "ore", "ore_fluid", "rockwool",
                    "storage", "storage_alloy", "storage_resource"})
                roundTrip(sample("thermalfoundation:" + family,0));
            roundTrip(sample("thermalfoundation:rockwool",15));
        }
        if (Loader.isModLoaded("thermaldynamics")) {
            for (String duct : new String[]{"duct_0","duct_16","duct_32","duct_48"}) {
                ItemStack stock = sample("thermaldynamics:" + duct,0);
                roundTrip(stock);
                refuse(withByte(stock,"DenseType",3));
                refuse(withByte(stock,"Attachments",1));
            }
            ItemStack itemduct = sample("thermaldynamics:duct_32",0);
            roundTrip(withByte(itemduct,"DenseType",1));
            roundTrip(withByte(itemduct,"DenseType",2));
            refuse(withByte(sample("thermaldynamics:duct_16",0),"DenseType",1));
            refuse(sample("thermaldynamics:duct_48",15));
        }
        if (Loader.isModLoaded("thermalexpansion")) {
            for (String family : new String[]{"machine","dynamo","device","cell","tank","cache","strongbox"}) {
                ItemStack blank = sample("thermalexpansion:" + family,0);
                roundTrip(blank);
                ItemStack factory;
                try { factory = ThermalChipMaterials.factoryStack(blank,0); }
                catch (Throwable failure) { throw new IllegalStateException("Could not obtain factory " + family,failure); }
                roundTrip(factory);
                refuse(withByte(factory,"Creative",1));
                refuse(withByte(factory,"Owner",1));
                refuse(withByte(factory,"Items",1));
                refuse(withByte(factory,"Energy",1));
            }
            ItemStack pulverizer = sample("thermalexpansion:machine",1);
            try { roundTrip(ThermalChipMaterials.factoryStack(pulverizer,3)); }
            catch (Throwable failure) { throw new IllegalStateException("Upgraded but empty Thermal pulverizer",failure); }
            refuse(sample("thermalexpansion:dynamo",15));
        }
    }

    private static void roundTrip(ItemStack sample) {
        if (!BlockRecipeData.eligible(sample))
            throw new IllegalStateException("Tower refused Thermal factory item " + sample.serializeNBT());
        ItemStack chip = new ItemStack(ModItems.DATA_CHIP);
        BlockRecipeData.write(chip,sample);
        if (!ItemStack.areItemStacksEqual(sample,BlockRecipeData.read(chip)))
            throw new IllegalStateException("Tower changed Thermal item " + sample.serializeNBT());
        refuse(withByte(sample,"ForeignSetting",1));
    }

    private static void refuse(ItemStack stack) {
        if (BlockRecipeData.eligible(stack))
            throw new IllegalStateException("Tower accepted configured or unregistered Thermal item " + stack.serializeNBT());
    }

    private static ItemStack withByte(ItemStack source, String key, int value) {
        ItemStack result = source.copy();
        if (!result.hasTagCompound()) result.setTagCompound(new NBTTagCompound());
        result.getTagCompound().setByte(key,(byte)value);
        return result;
    }

    private static ItemStack sample(String name, int damage) {
        Block block = Block.getBlockFromName(name);
        if (block == null || !block.getRegistryName().toString().equals(name))
            throw new IllegalStateException("Missing Thermal fixture " + name);
        return new ItemStack(block,1,damage);
    }
}
