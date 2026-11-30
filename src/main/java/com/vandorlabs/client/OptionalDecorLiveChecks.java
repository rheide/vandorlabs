package com.vandorlabs.client;

import com.google.common.util.concurrent.ListenableFuture;
import com.vandorlabs.vehicle.*;
import java.util.concurrent.ExecutionException;
import com.vandorlabs.items.ModItems;
import com.vandorlabs.machines.BlockRecipeData;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.Loader;
import net.minecraft.world.WorldServer;

/** Check installed mod registrations in their native integrated server world. */
final class OptionalDecorLiveChecks {
    private static ListenableFuture<?> pending;

    static boolean tick(Minecraft mc) {
        if (pending == null) {
            if (mc.getIntegratedServer() == null || mc.player == null) return false;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.displayGuiScreen(null);
            pending = mc.getIntegratedServer().addScheduledTask(() -> {
                WorldServer world = mc.getIntegratedServer().getWorld(0);
                StructuralDecorChecks.verify(world);
                if (Loader.isModLoaded("carpentersblockport")) verifyCarpenterPlacement(world);
                IndustrialDecorChecks.run(world);
                if (Loader.isModLoaded("industrialrenewal")) IndustrialRenewalVehicleChecks.verify(world);
                ScienceFictionBuildingChecks.run(world);
            });
        }
        if (!pending.isDone()) return false;
        try {
            pending.get();
            if ((Loader.isModLoaded("fp") || Loader.isModLoaded("industrialrenewal")) && !OptionalDecorTaxiChecks.tick(mc)) return false;
            System.out.println("[vandorlabs] optional-decor PASS");
            return true;
        } catch (ExecutionException failure) {
            throw new IllegalStateException("Optional decoration checks", failure.getCause());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }

    private static void verifyCarpenterPlacement(WorldServer world) {
        EntityPlayerMP player = world.getMinecraftServer().getPlayerList().getPlayers().get(0);
        ItemStack originalHand = player.getHeldItemMainhand().copy();
        BlockPos support = player.getPosition().east(3).up(16);
        boolean clean = world.isAirBlock(support) && world.isAirBlock(support.up());
        if (!clean) throw new IllegalStateException("Carpenter placement fixture needs empty space");
        try {
            world.setBlockState(support, Blocks.STONE.getDefaultState());
            for (String path : new String[]{"blockcarpentersblock","blockcarpentershatch"}) {
                Block block = Block.getBlockFromName("carpentersblockport:" + path);
                ItemStack item = new ItemStack(block), chip = new ItemStack(ModItems.DATA_CHIP);
                BlockRecipeData.write(chip,item);
                ItemStack output = BlockRecipeData.read(chip);
                if (!ItemStack.areItemStacksEqual(item,output)
                        || !LiveGallery.place(world,player,output,support,EnumFacing.UP,.5f,1,.5f)
                        || world.getBlockState(support.up()).getBlock() != block)
                    throw new IllegalStateException("Carpenter digitized stock item placement failed for "+path);
                TileEntity tile = world.getTileEntity(support.up());
                if (tile == null || !tile.getClass().getName().equals("com.thekryzzz.carpentersblockport.tileentity.TEBase"))
                    throw new IllegalStateException("Missing native Carpenter placement tile for "+path);
                NBTTagCompound data = tile.writeToNBT(new NBTTagCompound());
                if (data.getTagList("cbAttrList",10).tagCount() != 0 || data.hasKey("Items"))
                    throw new IllegalStateException("Fresh Carpenter item contains installed materials for "+path);
                world.setBlockToAir(support.up());
            }
        } finally {
            player.setHeldItem(EnumHand.MAIN_HAND,originalHand);
            world.setBlockToAir(support.up());
            world.setBlockToAir(support);
        }
    }
}
