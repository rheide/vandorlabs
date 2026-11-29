package com.vandorlabs.client;

import java.util.UUID;
import com.google.common.util.concurrent.ListenableFuture;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.vehicle.*;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;

/** A real seat click moves a Futurepack gate and nested mod stacks through Taxi and rotated world restoration. */
final class OptionalDecorTaxiChecks {
    private static final BlockPos BASE = ForeignBuildingLiveChecks.BASE, SEAT = ForeignBuildingLiveChecks.SEAT;
    private static final BlockPos GATE = BASE.add(5, 2, 2), CHEST = BASE.add(6, 2, 2);
    private static final double X = BASE.getX()+2.5, Y = BASE.getY()+4, Z = BASE.getZ()-.5;
    private static ListenableFuture<Boolean> pending;
    private static int stage, ticks;
    private static IBlockState placed;
    private static ItemStack boxed;
    private static UUID craftId;
    private static BlockPos parkedSeat, parkedGate, parkedChest;

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalStateException("optional-decor Taxi stage=" + stage + " tick=" + ticks + " " + message);
    }

    static boolean tick(Minecraft mc) throws java.util.concurrent.ExecutionException, InterruptedException {
        mc.displayGuiScreen(null);
        require(++ticks < 1200, "timeout player=" + mc.player.getPosition() + " mode=" + mc.playerController.getCurrentGameType()
                + " selected=" + mc.player.inventory.currentItem + " held=" + mc.player.getHeldItemMainhand());
        if (pending != null) {
            if (!pending.isDone()) return false;
            boolean complete = pending.get();
            pending = null;
            if (complete) { stage++; ticks=0; }
            return stage == 4;
        }
        if (stage == 1) {
            if (ticks < 15 || mc.playerController.getCurrentGameType() != GameType.CREATIVE
                    || mc.player.inventory.currentItem != 0 || !mc.player.getHeldItemMainhand().isEmpty()
                    || mc.player.getDistanceSq(X,Y,Z) > .1 || mc.world.getBlockState(SEAT).getBlock() != ModBlocks.PILOT_SEAT)
                return false;
            mc.playerController.processRightClickBlock(mc.player, mc.world, SEAT, EnumFacing.UP,
                    new Vec3d(SEAT).addVector(.5, .5, .5), EnumHand.MAIN_HAND);
            stage++; ticks=0;
            return false;
        }
        if (stage == 3 && ticks < 80) return false;
        pending = mc.getIntegratedServer().callFromMainThread(() -> {
            WorldServer world = mc.getIntegratedServer().getWorld(0);
            EntityPlayerMP actor = mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
            if (stage == 0) setup(world, actor);
            else if (stage == 2) return park(world, actor);
            else recapture(world);
            return true;
        });
        return false;
    }

    private static void setup(WorldServer world, EntityPlayerMP actor) {
        ForeignBuildingLiveChecks.prepareWheeledPlatform(world, actor);
        Block gate = Block.getBlockFromName("fp:color_gate_0");
        require(LiveGallery.place(world, actor, new ItemStack(gate), GATE.down(), EnumFacing.UP, .5f, 1, .5f), "placing gate");
        placed = world.getBlockState(GATE);
        require(placed.getBlock() == gate && placed.withRotation(Rotation.CLOCKWISE_90) != placed, "directional gate");
        require(LiveGallery.place(world, actor, new ItemStack(Blocks.CHEST), CHEST.down(), EnumFacing.UP, .5f, 1, .5f), "placing chest");

        ItemStack glass = new ItemStack(Block.getBlockFromName("fp:color_glas"), 3, 4);
        glass.setStackDisplayName("Marked observation glass");
        NBTTagCompound slot = glass.writeToNBT(new NBTTagCompound());
        slot.setByte("Slot", (byte)23);
        NBTTagList slots = new NBTTagList();
        slots.appendTag(slot);
        NBTTagCompound inventory = new NBTTagCompound();
        inventory.setTag("Items", slots);
        boxed = new ItemStack(Blocks.PURPLE_SHULKER_BOX);
        boxed.setTagInfo("BlockEntityTag", inventory);
        ((IInventory)world.getTileEntity(CHEST)).setInventorySlotContents(9, boxed.copy());
        actor.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
        actor.inventoryContainer.detectAndSendChanges();
        actor.connection.setPlayerLocation(X,Y,Z,0,40);
    }

    private static boolean park(WorldServer world, EntityPlayerMP actor) throws Exception {
        for (EntityGroundVehicle craft : VehicleLookup.loaded(world)) {
            if (craft.transferInProgress || craft.structure == null || Math.abs(craft.posX - X) > 12) continue;
            require(!craft.hover && craft.getControllingPassenger() == actor, "real player entered Taxi");
            craftId = craft.getUniqueID();
            assertCarried(craft.structure, craft.view, placed);
            require(world.getBlockState(GATE).getBlock() != placed.getBlock() && world.getTileEntity(CHEST) == null, "world source released");
            craft.stopForParking();
            actor.dismountRidingEntity();
            craft.rotationYaw = 90;
            VehicleRotation.Plan plan = VehicleRotation.plan(craft);
            parkedSeat = plan.origin.add(plan.structure.seat);
            for (VehicleStructure.Cell cell : plan.structure.cells) {
                if (cell.state.getBlock() == placed.getBlock()) parkedGate = plan.origin.add(cell.pos);
                if (cell.state.getBlock() == Blocks.CHEST) parkedChest = plan.origin.add(cell.pos);
            }
            require(parkedGate != null && parkedChest != null, "parked positions");
            VehicleTransfer.park(world, craft, plan.origin, actor, false);
            return true;
        }
        return false;
    }

    private static void recapture(WorldServer world) {
        require(world.getEntityFromUuid(craftId) == null && !VehicleTransfer.pending(world), "parking completed");
        IBlockState turned = placed.withRotation(Rotation.CLOCKWISE_90);
        require(world.getBlockState(parkedGate) == turned, "parked native gate orientation");
        assertBox((IInventory)world.getTileEntity(parkedChest));
        VehicleScan scan = new VehicleScan(world, parkedSeat);
        for (int i=0; i<1000 && !scan.step(256); i++) {}
        require(scan.result != null && scan.error == null, "parked vehicle rescan " + scan.error);
        assertCarried(scan.result, new VehicleWorld(world, scan.result), turned);
        System.out.println("[vandorlabs] optional-decor-taxi PASS Futurepack gate, marked nested chest, rotated park and recapture");
    }

    private static void assertCarried(VehicleStructure structure, VehicleWorld view, IBlockState expected) {
        int gates=0, chests=0;
        for (VehicleStructure.Cell cell : structure.cells) {
            if (cell.state.getBlock() == placed.getBlock()) { require(cell.state == expected, "carried native gate orientation"); gates++; }
            if (cell.state.getBlock() == Blocks.CHEST) { assertBox((IInventory)view.getTileEntity(cell.pos)); chests++; }
        }
        require(gates == 1 && chests == 1, "expected one gate and one cargo chest");
    }

    private static void assertBox(IInventory chest) {
        require(chest != null, "missing native chest");
        for (int i=0; i<chest.getSizeInventory(); i++)
            require(ItemStack.areItemStacksEqual(chest.getStackInSlot(i), i==9 ? boxed : ItemStack.EMPTY), "cargo slot " + i);
    }
}
