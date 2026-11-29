package com.vandorlabs.vehicle;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.items.ModItems;
import com.vandorlabs.machines.BlockRecipeData;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;

/** Checks installed optional blocks through the moving structure and saved vehicle paths. */
public final class ScienceFictionBuildingChecks {
    private static final BlockPos SAMPLE = new BlockPos(1, 1, 0);
    private static final BlockPos CARGO = new BlockPos(2, 0, 0);

    private ScienceFictionBuildingChecks() {}

    private static void require(boolean value, String message) {
        if (!value) throw new IllegalStateException("optional-decor: " + message);
    }

    public static void run(WorldServer world) {
        check(world, "scpnewblocksandstairs", "blast_door", "black_tile_floor", "black_metal_panel_slab", "black_metal_panel_stairs", "airlock_sign");
        check(world, "securitycraft", "keypad_door", "crystal_quartz", "crystal_quartz_slab");
        check(world, "starwars", "water_pump", "base_clear_glass", "quartz_activated", "base_buttons");
        check(world, "fp", "modular_door", "color_glas", "color_iron_stair4", "color_gate_0", "composite_door");
        check(world, "cyberware", "surgery_chamber", "component_box");
        check(world, "madscience", "airlock_door", "reinforced_wall", "observation_glass", "microscope");
    }

    private static Block block(String domain, String name) {
        ResourceLocation key = new ResourceLocation(domain, name);
        require(Block.REGISTRY.containsKey(key), "missing installed block " + key);
        return Block.REGISTRY.getObject(key);
    }

    private static VehicleStructure.Cell sample(WorldServer world, IBlockState state) {
        TileEntity tile = state.getBlock().createTileEntity(world, state);
        NBTTagCompound data = null;
        if (tile != null) {
            tile.setWorld(world);
            tile.setPos(SAMPLE);
            data = tile.writeToNBT(new NBTTagCompound());
        }
        return new VehicleStructure.Cell(SAMPLE, state, data);
    }

    private static void check(WorldServer world, String domain, String refused, String... names) {
        if (!Loader.isModLoaded(domain)) return;
        Block unsupported = block(domain, refused);
        IBlockState negative = unsupported.getDefaultState();
        VehicleStructure.Cell bad = sample(world, negative);
        require(!MovingBlockSupport.supported(bad, unsupported.createTileEntity(world, negative)), "placed " + negative);
        require(!ScienceFictionBuildingCompat.chip(negative), "chip " + negative);
        ItemStack cargo = new ItemStack(unsupported);
        // Some generated helper blocks and two-block doors have no BlockItem. Use a placed-family item in that case.
        if (cargo.isEmpty()) cargo = new ItemStack(block(domain, names[0]));
        require(!cargo.isEmpty(), "missing cargo fixture " + domain);
        cargo.setStackDisplayName("Cargo " + domain);
        int count = 0;
        for (String name : names) {
            Block block = block(domain, name);
            verifyChip(block);
            Set<IBlockState> seen = new HashSet<>();
            for (int meta = 0; meta < 16; meta++) {
                IBlockState state;
                try { state = block.getStateFromMeta(meta); }
                catch (IllegalArgumentException | IndexOutOfBoundsException invalid) { continue; }
                if (!seen.add(state)) continue;
                // The upper half is reconstructed as the companion cell below for each lower state.
                if (block instanceof BlockDoor && state.getValue(BlockDoor.HALF) == BlockDoor.EnumDoorHalf.UPPER) continue;
                verify(world, state, cargo);
                count++;
            }
        }
        System.out.println("[vandorlabs] optional-decor " + domain + " PASS states=" + count + " refused=" + refused);
    }

    private static void verifyChip(Block block) {
        ItemStack item = new ItemStack(block);
        if (item.isEmpty() || !(item.getItem() instanceof ItemBlock)) return;
        boolean supported = ScienceFictionBuildingCompat.chip(BlockRecipeData.state(item));
        require(BlockRecipeData.eligible(item) == supported, "Tower sample " + block.getRegistryName());
        if (!supported) return;
        ItemStack chip = new ItemStack(ModItems.DATA_CHIP);
        BlockRecipeData.write(chip, item);
        require(ItemStack.areItemStacksEqual(item, BlockRecipeData.read(chip)), "Tower recipe " + block.getRegistryName());
        NBTTagCompound forged = new NBTTagCompound();
        forged.setTag("BlockEntityTag", new NBTTagCompound());
        item.setTagCompound(forged);
        require(!BlockRecipeData.eligible(item), "Tower accepted embedded tile data " + block.getRegistryName());
    }

    private static void verify(WorldServer world, IBlockState state, ItemStack cargo) {
        List<VehicleStructure.Cell> cells = new ArrayList<>();
        cells.add(new VehicleStructure.Cell(BlockPos.ORIGIN, ModBlocks.PILOT_SEAT.getDefaultState(), null));
        VehicleStructure.Cell sample = sample(world, state);
        cells.add(sample);
        if (state.getBlock() instanceof BlockDoor)
            cells.add(new VehicleStructure.Cell(SAMPLE.up(), state.getBlock().getStateFromMeta(9), null));
        TileEntityChest chest = new TileEntityChest();
        chest.setPos(CARGO);
        chest.setInventorySlotContents(17, cargo.copy());
        cells.add(new VehicleStructure.Cell(CARGO, Blocks.CHEST.getDefaultState(), chest.writeToNBT(new NBTTagCompound())));
        VehicleStructure original = new VehicleStructure(cells, BlockPos.ORIGIN, EnumFacing.NORTH, 3);
        VehicleStructure carried = VehicleStructure.read(original.write());
        for (int turn = 0; turn < 4; turn++) {
            VehicleWorld view = new VehicleWorld(world, carried);
            MovingBlockSupport.validate(carried, view);
            BlockPos pos = VehicleRotation.cell(SAMPLE, (int)original.bounds.maxX, (int)original.bounds.maxZ, turn);
            VehicleStructure.Cell current = carried.at(pos);
            for (IProperty<?> property : state.getPropertyKeys())
                if (state.getValue(property) instanceof EnumFacing)
                    require(current.state.getValue(property) == Rotation.values()[turn].rotate((EnumFacing)state.getValue(property)),
                            "facing " + state + " turn " + turn);
            carried = VehicleRotation.rotate(carried, view, 1);
        }
        require(original.write().equals(carried.write()), "saved block state, tile and cargo round trip " + state);
        boolean chipExpected = ScienceFictionBuildingCompat.labMaterialChip(state)
                || !sample.hasTileData() && !(state.getBlock() instanceof BlockDoor);
        require(ScienceFictionBuildingCompat.chip(state) == chipExpected, "chip eligibility " + state);
    }
}
