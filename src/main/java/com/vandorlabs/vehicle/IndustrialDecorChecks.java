package com.vandorlabs.vehicle;

import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.machines.BlockRecipeData;
import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;

/** Checks real, present optional mod registrations against the complete vehicle rotation path. */
public final class IndustrialDecorChecks {
    private static final BlockPos POS = new BlockPos(1, 1, 2);
    private IndustrialDecorChecks() {}

    public static void run(WorldServer world) {
        String[] families = {"matteroverdrive:decorative.beams,industrial_glass", "minejurassic:concrete_stairs,acu_logo,door",
                "hbm:concrete,door_metal", "mwc:copper_ore", "powersuits:tinkertable", "nefdecomod:mug,oak_table",
                "ntmdoors:concrete", "techguns:bunkerdoor,metalpanel"};
        int blocks = 0, states = 0;
        for (String family : families) {
            String[] pair = family.split(":");
            if (!Loader.isModLoaded(pair[0])) continue;
            for (String path : pair[1].split(",")) {
                String name = pair[0] + ":" + path;
                Block block = Block.getBlockFromName(name);
                require(block != null && block.getRegistryName().toString().equals(name), "missing " + name);
                Set<IBlockState> tested = Collections.newSetFromMap(new IdentityHashMap<>());
                for (int meta = 0; meta < 16; meta++) {
                    IBlockState state;
                    try { state = block.getStateFromMeta(meta); } catch (IndexOutOfBoundsException | IllegalArgumentException invalid) { continue; }
                    if (!tested.add(state)) continue;
                    if (block instanceof BlockDoor && state.getValue(BlockDoor.HALF) == BlockDoor.EnumDoorHalf.UPPER) continue;
                    roundTrip(world, state);
                    states++;
                }
                Item item = Item.getItemFromBlock(block);
                if (item instanceof ItemBlock && IndustrialDecorCompat.chipSafe(block.getDefaultState())) {
                    ItemStack sample = new ItemStack(item, 1, block.getMetaFromState(block.getDefaultState()));
                    require(BlockRecipeData.eligible(sample), "chip rejects " + name);
                    NBTTagCompound tag = new NBTTagCompound();
                    tag.setString("Owner", "fixture");
                    sample.setTagCompound(tag);
                    require(!BlockRecipeData.eligible(sample), "chip accepted owner payload on " + name);
                }
                blocks++;
            }
        }
        System.out.println("[vandorlabs] industrial-decor PASS blocks=" + blocks + " states=" + states);
    }

    private static void roundTrip(WorldServer world, IBlockState state) {
        Block block = state.getBlock();
        TileEntity tile = block.hasTileEntity(state) ? block.createTileEntity(world, state) : null;
        NBTTagCompound data = null;
        if (tile != null) {
            tile.setWorld(world);
            tile.setPos(POS);
            data = tile.writeToNBT(new NBTTagCompound());
        }
        List<VehicleStructure.Cell> cells = new ArrayList<>();
        cells.add(new VehicleStructure.Cell(BlockPos.ORIGIN, ModBlocks.PILOT_SEAT.getDefaultState(), null));
        cells.add(new VehicleStructure.Cell(POS, state, data));
        if (block instanceof BlockDoor) {
            VehicleStructure partial = new VehicleStructure(cells, BlockPos.ORIGIN, EnumFacing.NORTH, 3);
            boolean refused = false;
            try { MovingBlockSupport.validate(partial, new VehicleWorld(world, partial)); }
            catch (IllegalArgumentException expected) { refused = true; }
            require(refused, "cropped door accepted " + state);
            cells.add(new VehicleStructure.Cell(POS.up(), block.getDefaultState()
                    .withProperty(BlockDoor.HALF, BlockDoor.EnumDoorHalf.UPPER).withProperty(BlockDoor.HINGE, BlockDoor.EnumHingePosition.RIGHT), null));
        }
        VehicleStructure source = new VehicleStructure(cells, BlockPos.ORIGIN, EnumFacing.NORTH, 3);
        VehicleStructure current = source;
        for (int turn = 0; turn < 4; turn++) {
            VehicleWorld view = new VehicleWorld(world, current);
            MovingBlockSupport.validate(current, view);
            VehicleStructure next = VehicleRotation.rotate(current, view, 1);
            if (turn == 0) {
                BlockPos at = VehicleRotation.cell(POS, (int) source.bounds.maxX, (int) source.bounds.maxZ, 1);
                VehicleStructure.Cell moved = next.at(at);
                for (IProperty<?> p : state.getPropertyKeys()) {
                    Object before = state.getValue(p);
                    if (before instanceof EnumFacing) require(moved.state.getValue(p) == Rotation.CLOCKWISE_90.rotate((EnumFacing) before), "facing " + state);
                    if (before instanceof EnumFacing.Axis) {
                        EnumFacing.Axis axis = (EnumFacing.Axis) before;
                        EnumFacing.Axis expected = axis == EnumFacing.Axis.X ? EnumFacing.Axis.Z : axis == EnumFacing.Axis.Z ? EnumFacing.Axis.X : axis;
                        require(moved.state.getValue(p) == expected, "axis " + state);
                    }
                }
                if (data != null) require(moved.tileData().getInteger("f") == Rotation.CLOCKWISE_90.rotate(EnumFacing.getFront(data.getInteger("f"))).getIndex(), "Tinker Table tile facing");
            }
            current = VehicleStructure.read(next.write());
        }
        require(current.write().equals(source.write()), "four-turn saved state " + state);
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalStateException("industrial-decor: " + message);
    }
}
