package com.vandorlabs.machines;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

/** Stock Thermal 1.12 building materials and empty, native factory item variants. */
public final class ThermalChipMaterials {
    private static final Set<String> FOUNDATION = new HashSet<>(Arrays.asList(
            "glass", "glass_alloy", "ore", "ore_fluid", "rockwool", "storage", "storage_alloy", "storage_resource"));
    private static final Set<String> MACHINES = new HashSet<>(Arrays.asList(
            "machine", "device", "dynamo", "light", "apparatus"));
    private static final Set<String> STORAGE = new HashSet<>(Arrays.asList("cache", "cell", "tank", "strongbox"));
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.publicLookup();
    private ThermalChipMaterials() {}

    public static boolean supports(ItemStack stack, IBlockState state) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemBlock)) return false;
        Block block = state.getBlock();
        ResourceLocation id = block.getRegistryName();
        int meta = stack.getMetadata();
        if (id == null || meta < 0 || meta > 15 || stack.getItem() != Item.getItemFromBlock(block)
                || Block.getBlockFromItem(stack.getItem()) != block || block.getMetaFromState(state) != meta) return false;
        switch (id.getResourceDomain()) {
            case "thermalfoundation":
                return FOUNDATION.contains(id.getResourcePath()) && !block.hasTileEntity(state) && !stack.hasTagCompound();
            case "thermaldynamics":
                if (!block.getClass().getName().equals("cofh.thermaldynamics.block.BlockDuct")
                        || !stack.getItem().getClass().getName().equals("cofh.thermaldynamics.block.ItemBlockDuct")) return false;
                return duct(stack);
            case "thermalexpansion":
                return (MACHINES.contains(id.getResourcePath()) || STORAGE.contains(id.getResourcePath()))
                        && expansion(stack, block);
            default:
                return false;
        }
    }

    /** The native registry fills holes with a fallback structural duct. Only a matching registered stack is genuine. */
    private static boolean duct(ItemStack stack) {
        try {
            DuctAccess access = DUCTS.get(stack.getItem().getClass());
            int index = (int)access.id.invoke(stack.getItem(), stack);
            Object duct = access.get.invoke(index);
            ItemStack stock = (ItemStack)access.stack.invoke(duct);
            if (!ItemStack.areItemsEqual(stack, stock)) return false;
            if (!stack.hasTagCompound()) return true;
            NBTTagCompound data = stack.getTagCompound();
            // Native dense and vacuum itemducts differ only by this single byte.
            return access.itemDuct.isInstance(duct) && data.getKeySet().size() == 1 && data.hasKey("DenseType",1)
                    && (data.getByte("DenseType") == 1 || data.getByte("DenseType") == 2);
        } catch (Throwable failure) {
            return unavailable(failure);
        }
    }

    private static final class DuctAccess {
        final MethodHandle id, get, stack;
        final Class<?> itemDuct;

        DuctAccess(Class<?> item) throws ReflectiveOperationException {
            ClassLoader loader = item.getClassLoader();
            Class<?> registry = Class.forName("cofh.thermaldynamics.duct.TDDucts",false,loader);
            Class<?> duct = Class.forName("cofh.thermaldynamics.duct.Duct",false,loader);
            itemDuct = Class.forName("cofh.thermaldynamics.duct.DuctItem",false,loader);
            id = LOOKUP.findVirtual(item,"id",MethodType.methodType(int.class,ItemStack.class));
            get = LOOKUP.findStatic(registry,"getDuct",MethodType.methodType(duct,int.class));
            stack = LOOKUP.findGetter(duct,"itemStack",ItemStack.class);
        }
    }

    private static final ClassValue<DuctAccess> DUCTS = new ClassValue<DuctAccess>() {
        protected DuctAccess computeValue(Class<?> item) {
            try { return new DuctAccess(item); }
            catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
        }
    };

    private static final ClassValue<MethodHandle> ENABLED = new ClassValue<MethodHandle>() {
        protected MethodHandle computeValue(Class<?> block) {
            boolean storage = block.getName().startsWith("cofh.thermalexpansion.block.storage.");
            try { return LOOKUP.findStaticGetter(block,"enable",storage ? boolean.class : boolean[].class); }
            catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
        }
    };

    private static final ClassValue<MethodHandle> DEFAULT_TAG = new ClassValue<MethodHandle>() {
        protected MethodHandle computeValue(Class<?> item) {
            try { return LOOKUP.findVirtual(item,"setDefaultTag",MethodType.methodType(ItemStack.class,ItemStack.class,int.class)); }
            catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
        }
    };

    static ItemStack factoryStack(ItemStack item, int level) throws Throwable {
        ItemStack blank = new ItemStack(item.getItem(),1,item.getMetadata());
        return (ItemStack)DEFAULT_TAG.get(item.getItem().getClass()).invoke(item.getItem(),blank,level);
    }

    private static boolean expansion(ItemStack item, Block block) {
        int meta = item.getMetadata();
        try {
            Object enabled = ENABLED.get(block.getClass()).invoke();
            if (enabled instanceof boolean[]) {
                boolean[] variants = (boolean[])enabled;
                if (meta >= variants.length || !variants[meta]) return false;
            } else if (meta != 0 || !Boolean.TRUE.equals(enabled)) return false;
            if (!item.hasTagCompound()) return true;
            // Factory tags encode the genuine tier and default sides, control mode and empty buffers.
            // Matching the complete compound excludes owners, contents, energy, augments and creative tiers.
            int level = item.getTagCompound().getByte("Level");
            return level >= 0 && level <= 4 && ItemStack.areItemStackTagsEqual(item,factoryStack(item,level));
        } catch (Throwable failure) {
            return unavailable(failure);
        }
    }

    private static boolean unavailable(Throwable failure) {
        if (failure instanceof Error && !(failure instanceof LinkageError)) throw (Error)failure;
        return false;
    }
}
