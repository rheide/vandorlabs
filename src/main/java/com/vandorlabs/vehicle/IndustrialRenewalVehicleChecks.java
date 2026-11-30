package com.vandorlabs.vehicle;

import com.vandorlabs.blocks.BlockVandorDirectional;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.tiles.TileEntityTurntableController;
import com.vandorlabs.turntable.TurntableTransactions;
import java.util.Arrays;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;

/** Checks native Industrial Renewal 0.21.8 metadata, installed tiles and restored blocks. */
public final class IndustrialRenewalVehicleChecks {
    private static final BlockPos START = new BlockPos(1, 1, 1);
    private static final BlockPos[] POSITIONS = {START, new BlockPos(0, 1, 1), new BlockPos(0, 1, 0), new BlockPos(1, 1, 0)};
    // Directional gates, ladders, wall signs and stairs use S,W,N,E in the low two bits.
    private static final int[] HORIZONTAL = {0, 1, 2, 3};
    private static final int[] ACTIVE = {4, 5, 6, 7};
    // BlockBrace.EnumOrientation gives each physical pointing direction its own metadata.
    private static final int[] BRACE = {4, 1, 3, 2}, BRACE_DOWN = {7, 0, 6, 5};
    private static final int[] FIXED = {0};
    private static final int[][] NORTH_SOUTH = {{2, 3}, {4, 5}, {2, 3}, {4, 5}};
    private static final int[][] NORTH_EAST = {{2, 5}, {3, 5}, {3, 4}, {2, 4}};

    private IndustrialRenewalVehicleChecks() {}

    public static void verify(WorldServer world) {
        if (!Loader.isModLoaded("industrialrenewal")) return;
        try {
            for (String path : new String[]{"catwalk_gate", "catwalk_hatch", "catwalk_ladder", "sign_c"}) {
                cycle(world, path, HORIZONTAL, null);
                cycle(world, path, ACTIVE, null);
            }
            cycle(world, "handrail", HORIZONTAL, null);
            for (String path : new String[]{"brace", "brace_steel"}) {
                cycle(world, path, BRACE, null);
                cycle(world, path, BRACE_DOWN, null);
            }
            for (String path : new String[]{"scaffold", "frame", "catwalk_pillar", "concrete",
                    "wall_concrete", "window", "industrial_floor"}) cycle(world, path, FIXED, null);
            for (String path : new String[]{"catwalk", "catwalk_steel", "catwalk_stair", "catwalk_stair_steel"}) {
                int[] headings = path.contains("stair") ? HORIZONTAL : FIXED;
                cycle(world, path, headings, NORTH_SOUTH);
                cycle(world, path, headings, NORTH_EAST);
                IBlockState state = block(path).getDefaultState();
                for (int[] invalid : new int[][]{{2, 2}, {7}}) {
                    NBTTagCompound tile = tileData(world, state);
                    tile.setIntArray("EnabledFacings", invalid);
                    refused(world, state, tile);
                }
            }
            for (String path : new String[]{"bunker_hatch", "electric_gate", "fluid_pipe", "cargo_container"}) {
                IBlockState state = block(path).getDefaultState();
                refused(world, state, tileData(world, state));
            }
            turntable(world);
        } catch (Exception failure) {
            throw new IllegalStateException("Industrial Renewal vehicle checks", failure);
        }
        System.out.println("[vandorlabs] Industrial Renewal vehicle PASS persisted headings, open and closed gates/hatches, braces, catwalk rails, rejected assemblies and Turntable world restore");
    }

    private static Block block(String path) {
        ResourceLocation id = new ResourceLocation("industrialrenewal", path);
        require(Block.REGISTRY.containsKey(id), "missing " + id);
        return Block.REGISTRY.getObject(id);
    }

    private static NBTTagCompound tileData(WorldServer world, IBlockState state) {
        if (!state.getBlock().hasTileEntity(state)) return null;
        TileEntity tile = state.getBlock().createTileEntity(world, state);
        require(tile != null, "missing native tile " + state);
        tile.setWorld(world);
        tile.setPos(START);
        return tile.writeToNBT(new NBTTagCompound());
    }

    private static VehicleStructure fixture(IBlockState state, NBTTagCompound tile) {
        return new VehicleStructure(Arrays.asList(
                new VehicleStructure.Cell(BlockPos.ORIGIN, ModBlocks.PILOT_SEAT.getDefaultState(), null),
                new VehicleStructure.Cell(START, state, tile)), BlockPos.ORIGIN, EnumFacing.NORTH, 3);
    }

    private static void refused(WorldServer world, IBlockState state, NBTTagCompound tile) {
        VehicleStructure structure = fixture(state, tile);
        try { MovingBlockSupport.validate(structure, new VehicleWorld(world, structure)); }
        catch (IllegalArgumentException expected) { return; }
        throw new IllegalStateException("Unsafe capture accepted: " + state + " " + tile);
    }

    private static void cycle(WorldServer world, String path, int[] headings, int[][] faces) throws Exception {
        Block block = block(path);
        IBlockState initial = block.getStateFromMeta(headings[0]);
        NBTTagCompound tile = tileData(world, initial);
        if (faces != null) tile.setIntArray("EnabledFacings", faces[0]);
        VehicleStructure original = fixture(initial, tile), current = original;
        for (int turn = 1; turn <= 4; turn++) {
            VehicleWorld view = new VehicleWorld(world, current);
            MovingBlockSupport.validate(current, view);
            current = VehicleStructure.decode(VehicleRotation.rotate(current, view, 1).encode());
            BlockPos pos = POSITIONS[turn % 4];
            VehicleStructure.Cell moved = current.at(pos);
            require(moved != null && moved.state == block.getStateFromMeta(headings[turn % headings.length]), path + " quarter-turn " + turn);
            if (faces != null) {
                TileEntity restored = new VehicleWorld(world, current).getTileEntity(pos);
                require(restored != null && Arrays.equals(restored.writeToNBT(new NBTTagCompound()).getIntArray("EnabledFacings"),
                        faces[turn % 4]), path + " native rails after turn " + turn);
            }
        }
        require(current.write().equals(original.write()), path + " complete four-turn save");
    }

    private static void turntable(WorldServer world) throws Exception {
        EntityPlayerMP actor = world.getMinecraftServer().getPlayerList().getPlayers().get(0);
        BlockPos seed = actor.getPosition().east(5).up(12);
        BlockPos controller = seed.west();
        BlockPos center = seed.add(1, 1, 1);
        for (BlockPos pos : BlockPos.getAllInBox(controller, seed.add(2, 1, 2))) {
            world.getChunkFromBlockCoords(pos);
            require(world.isAirBlock(pos), "Turntable fixture needs empty space at " + pos);
        }
        try {
            IBlockState surface = Block.getBlockFromName("vandorlabs:turntable_surface").getDefaultState();
            for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) world.setBlockState(seed.add(x, 0, z), surface);
            world.setBlockState(controller, Block.getBlockFromName("vandorlabs:turntable_controller").getDefaultState()
                    .withProperty(BlockVandorDirectional.FACING, EnumFacing.EAST));
            TileEntityTurntableController owner = (TileEntityTurntableController) world.getTileEntity(controller);
            owner.height = 1;
            Block gate = block("catwalk_gate");
            world.setBlockState(center.north(), gate.getStateFromMeta(6));
            world.setBlockState(center, block("catwalk").getDefaultState());
            TileEntity catwalk = world.getTileEntity(center);
            NBTTagCompound data = catwalk.writeToNBT(new NBTTagCompound());
            data.setIntArray("EnabledFacings", NORTH_EAST[0]);
            catwalk.readFromNBT(data);
            catwalk.markDirty();
            for (int turn = 1; turn <= 4; turn++) {
                owner.requestScan(actor);
                TurntableTransactions.drainForChecks(world);
                require(owner.display() != null && owner.lastError.isEmpty(), "Turntable capture " + owner.lastError);
                EnumFacing previous = EnumFacing.getHorizontal((2 + turn - 1) & 3);
                require(world.isAirBlock(center) && world.isAirBlock(center.offset(previous)), "Turntable retained a source block");
                owner.display().setAngle(90);
                owner.requestRestore(actor);
                TurntableTransactions.drainForChecks(world);
                require(owner.display() == null && owner.lastError.isEmpty(), "Turntable restore " + owner.lastError);
                int facing = (2 + turn) & 3;
                require(world.getBlockState(center.offset(EnumFacing.getHorizontal(facing))) == gate.getStateFromMeta(4 | facing),
                        "restored gate position, active flag and heading at turn " + turn);
                require(world.isAirBlock(center.offset(previous)), "duplicate gate at previous heading");
                TileEntity restored = world.getTileEntity(center);
                require(restored != null && Arrays.equals(restored.writeToNBT(new NBTTagCompound()).getIntArray("EnabledFacings"),
                        NORTH_EAST[turn % 4]), "restored catwalk rail faces at turn " + turn);
            }
        } finally {
            for (BlockPos pos : BlockPos.getAllInBox(controller, seed.add(2, 1, 2))) world.setBlockToAir(pos);
        }
    }

    private static void require(boolean ok, String detail) {
        if (!ok) throw new IllegalStateException("Industrial Renewal: " + detail);
    }
}
