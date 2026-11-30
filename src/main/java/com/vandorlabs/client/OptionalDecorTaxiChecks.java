package com.vandorlabs.client;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.google.common.util.concurrent.ListenableFuture;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.vehicle.*;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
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
import net.minecraftforge.fml.common.Loader;

/** A real seat click moves installed mods’ gates and nested item stacks through Taxi and rotated world restoration. */
final class OptionalDecorTaxiChecks {
    private static final BlockPos BASE = ForeignBuildingLiveChecks.BASE, SEAT = ForeignBuildingLiveChecks.SEAT;
    private static final BlockPos CHEST = BASE.add(6, 2, 2);
    private static final double X = BASE.getX()+2.5, Y = BASE.getY(), Z = BASE.getZ()-.5;
    private static ListenableFuture<Boolean> pending;
    private static int stage, ticks;
    private static final List<Gate> gates = new ArrayList<>();

    private static final class Gate {
        final BlockPos source;
        final IBlockState placed;
        final IBlockState turned;
        BlockPos parked;

        Gate(BlockPos source, IBlockState placed) {
            this.source = source;
            this.placed = placed;
            this.turned = placed.withProperty(BlockHorizontal.FACING, placed.getValue(BlockHorizontal.FACING).rotateY());
        }
    }

    private static ItemStack boxed;
    private static UUID craftId;
    private static BlockPos parkedSeat, parkedChest;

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
        NBTTagList slots = new NBTTagList();
        if (Loader.isModLoaded("fp")) {
            placeGate(world, actor, BASE.add(5, 2, 2), "fp:color_gate_0");
            cargo(slots, 23, new ItemStack(Block.getBlockFromName("fp:color_glas"), 3, 4), "Marked observation glass");
        }
        if (Loader.isModLoaded("industrialrenewal")) {
            placeGate(world, actor, BASE.add(5, 2, 3), "industrialrenewal:catwalk_gate");
            cargo(slots, 17, new ItemStack(Block.getBlockFromName("industrialrenewal:catwalk_gate"), 2), "Spare catwalk gates");
        }
        require(LiveGallery.place(world, actor, new ItemStack(Blocks.CHEST), CHEST.down(), EnumFacing.UP, .5f, 1, .5f), "placing chest");
        NBTTagCompound inventory = new NBTTagCompound();
        inventory.setTag("Items", slots);
        boxed = new ItemStack(Blocks.PURPLE_SHULKER_BOX);
        boxed.setTagInfo("BlockEntityTag", inventory);
        ((IInventory)world.getTileEntity(CHEST)).setInventorySlotContents(9, boxed.copy());
        actor.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
        actor.inventoryContainer.detectAndSendChanges();
        actor.connection.setPlayerLocation(X,Y,Z,0,40);
    }

    private static void placeGate(WorldServer world, EntityPlayerMP actor, BlockPos at, String name) {
        Block block = Block.getBlockFromName(name);
        require(block != null && block != Blocks.AIR, "missing gate " + name);
        require(LiveGallery.place(world, actor, new ItemStack(block), at.down(), EnumFacing.UP, .5f, 1, .5f), "placing " + name);
        IBlockState placed = world.getBlockState(at);
        require(placed.getBlock() == block && placed.getPropertyKeys().contains(BlockHorizontal.FACING), "native facing " + name);
        gates.add(new Gate(at, placed));
    }

    private static void cargo(NBTTagList slots, int index, ItemStack item, String label) {
        require(!item.isEmpty(), "missing chest cargo " + label);
        item.setStackDisplayName(label);
        NBTTagCompound slot = item.writeToNBT(new NBTTagCompound());
        slot.setByte("Slot", (byte)index);
        slots.appendTag(slot);
    }

    private static boolean park(WorldServer world, EntityPlayerMP actor) throws Exception {
        for (EntityGroundVehicle craft : VehicleLookup.loaded(world)) {
            if (craft.transferInProgress || craft.structure == null || Math.abs(craft.posX - X) > 12) continue;
            require(!craft.hover && craft.getControllingPassenger() == actor, "real player entered Taxi");
            craftId = craft.getUniqueID();
            assertCarried(craft.structure, craft.view, false);
            for (Gate gate : gates) require(world.getBlockState(gate.source).getBlock() != gate.placed.getBlock(), "gate source released " + gate.placed);
            require(world.getTileEntity(CHEST) == null, "cargo chest source released");
            craft.stopForParking();
            actor.dismountRidingEntity();
            craft.rotationYaw = 90;
            VehicleRotation.Plan plan = VehicleRotation.plan(craft);
            parkedSeat = plan.origin.add(plan.structure.seat);
            for (VehicleStructure.Cell cell : plan.structure.cells) {
                for (Gate gate : gates)
                    if (cell.state.getBlock() == gate.placed.getBlock()) gate.parked = plan.origin.add(cell.pos);
                if (cell.state.getBlock() == Blocks.CHEST) parkedChest = plan.origin.add(cell.pos);
            }
            require(parkedChest != null, "parked chest position");
            for (Gate gate : gates) require(gate.parked != null, "parked position for " + gate.placed);
            VehicleTransfer.park(world, craft, plan.origin, actor, false);
            return true;
        }
        return false;
    }

    private static void recapture(WorldServer world) {
        require(world.getEntityFromUuid(craftId) == null && !VehicleTransfer.pending(world), "parking completed");
        for (Gate gate : gates) require(world.getBlockState(gate.parked) == gate.turned, "parked gate orientation " + gate.turned);
        assertBox((IInventory)world.getTileEntity(parkedChest));
        VehicleScan scan = new VehicleScan(world, parkedSeat);
        for (int i=0; i<1000 && !scan.step(256); i++) {}
        require(scan.result != null && scan.error == null, "parked vehicle rescan " + scan.error);
        assertCarried(scan.result, new VehicleWorld(world, scan.result), true);
        for (Gate gate : gates)
            System.out.println("[vandorlabs] optional-decor-taxi PASS " + gate.turned + ", marked nested chest, rotated park and recapture");
    }

    private static void assertCarried(VehicleStructure structure, VehicleWorld view, boolean rotated) {
        for (Gate gate : gates) {
            int matches = 0;
            IBlockState expected = rotated ? gate.turned : gate.placed;
            for (VehicleStructure.Cell cell : structure.cells) {
                if (cell.state.getBlock() != expected.getBlock()) continue;
                require(cell.state == expected, "carried gate orientation " + expected);
                matches++;
            }
            require(matches == 1, "expected one " + expected.getBlock().getRegistryName());
        }
        int chests = 0;
        for (VehicleStructure.Cell cell : structure.cells) {
            if (cell.state.getBlock() == Blocks.CHEST) {
                assertBox((IInventory)view.getTileEntity(cell.pos));
                chests++;
            }
        }
        require(chests == 1, "expected one cargo chest");
    }

    private static void assertBox(IInventory chest) {
        require(chest != null, "missing native chest");
        for (int i=0; i<chest.getSizeInventory(); i++)
            require(ItemStack.areItemStacksEqual(chest.getStackInSlot(i), i==9 ? boxed : ItemStack.EMPTY), "cargo slot " + i);
    }
}
