package com.vandorlabs.vehicle;

import com.vandorlabs.blocks.BlockConnectedPropulsionLight;
import com.vandorlabs.blocks.BlockPropulsionLight;
import com.vandorlabs.blocks.PanelPlane;
import com.vandorlabs.physics.FlightEnvelope;
import com.vandorlabs.render.ConnectedSquare;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** Differential gameplay checks and deterministic work counts; no renderer or native world. */
public final class PropulsionGroupsChecks {
    private static int checks;

    private static final class CountingBlock extends BlockConnectedPropulsionLight {
        int partitions;
        CountingBlock(String name) { super(name); }
        @Override public int maxConnectedSize() { partitions++; return super.maxConnectedSize(); }
    }

    /** Keep the counter through Cell's initial defensive copy, including opaque nested data. */
    private static final class CountingTag extends NBTTagCompound {
        static int copies;
        @Override public NBTTagCompound copy() {
            copies++;
            NBTTagCompound result = new CountingTag();
            for (String key : getKeySet()) result.setTag(key, getTag(key).copy());
            return result;
        }
    }

    private static void require(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        net.minecraft.init.Bootstrap.register();
        CountingBlock engine = new CountingBlock("impulse_engine_group_check");
        CountingBlock lift = new CountingBlock("vertical_hover_thruster_group_check");
        net.minecraftforge.registries.ForgeRegistry<net.minecraft.block.Block> registry =
                (net.minecraftforge.registries.ForgeRegistry<net.minecraft.block.Block>) net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS;
        boolean locked = registry.isLocked(); registry.unfreeze();
        registry.register(engine); registry.register(lift);
        if (locked) registry.freeze();
        for (CountingBlock block : new CountingBlock[]{engine, lift}) {
            for (EnumFacing face : EnumFacing.VALUES) {
                for (int size = 2; size <= 8; size++) {
                    String[] rows = new String[size];
                    StringBuilder row = new StringBuilder();
                    for (int x = 0; x < size; x++) row.append('#');
                    java.util.Arrays.fill(rows, row.toString());
                    verify(block, face, rows, 1, size == 8 && face == EnumFacing.NORTH);
                }
                verify(block, face, new String[]{"####", "####"}, 2, false);
                verify(block, face, new String[]{"##.###", "##.###", "...###"}, 2, false);
                verify(block, face, new String[]{"##", "#."}, -1, false);
                verify(block, face, new String[]{"##D##", "##F##"}, -1, false);
                verify(block, face, new String[]{"LN", "NL"}, 1, false);
            }
        }
        System.out.println("Propulsion groups PASS " + checks
                + " checks: all six facings, 2..8 squares, rectangular partitions, disconnected/irregular groups,"
                + " disabled/facing boundaries, legacy defaults, reversed cell order and immutable NBT");
    }

    private static void verify(CountingBlock block, EnumFacing face, String[] rows, int expectedPartitions, boolean report) {
        List<VehicleStructure.Cell> cells = new ArrayList<>();
        PanelPlane plane = PanelPlane.of(face);
        IBlockState state = block.getDefaultState().withProperty(BlockPropulsionLight.FACING, face);
        for (int y = 0; y < rows.length; y++) for (int x = 0; x < rows[y].length(); x++) {
            char kind = rows[y].charAt(x);
            if (kind == '.') continue;
            NBTTagCompound tag = kind == 'N' ? null : new CountingTag();
            if (tag != null) {
                if (kind != 'L') tag.setBoolean("PropulsionJoin", kind != 'D');
                NBTTagCompound capabilities = new NBTTagCompound();
                capabilities.setByteArray("UnrelatedProviderData", new byte[1024]);
                tag.setTag("ForgeCaps", capabilities);
            }
            BlockPos at = move(move(new BlockPos(32, 32, 32), plane.right, x), plane.up, y);
            cells.add(new VehicleStructure.Cell(at,
                    kind == 'F' ? state.withProperty(BlockPropulsionLight.FACING, face.getOpposite()) : state, tag));
        }
        for (int order = 0; order < 2; order++) {
            if (order != 0) Collections.reverse(cells);
            VehicleStructure source = VehicleStructure.display(cells);
            NBTTagCompound original = source.write();
            double[] expected = new double[cells.size()];
            block.partitions = CountingTag.copies = 0;
            for (int i = 0; i < cells.size(); i++) expected[i] = reference(source, cells.get(i));
            int oldPartitions = block.partitions, oldCopies = CountingTag.copies;
            block.partitions = CountingTag.copies = 0;
            for (int i = 0; i < cells.size(); i++)
                require(PropulsionGroups.efficiency(source, cells.get(i).pos) == expected[i],
                        "Joined contribution changed for " + face + " at " + cells.get(i).pos);
            int newPartitions = block.partitions, newCopies = CountingTag.copies;
            require(newCopies == 0, "Reading join flags deep-copied " + newCopies + " tile trees");
            if (expectedPartitions >= 0)
                require(newPartitions == expectedPartitions, "Expected " + expectedPartitions
                        + " partition searches, got " + newPartitions + " for " + face);
            PropulsionGroups.effectiveThrusters(source);
            VehicleFlight.hoverCapacity(source);
            require(block.partitions == newPartitions && CountingTag.copies == newCopies,
                    "Subsequent lift/thrust queries rebuilt the immutable partition");
            require(original.equals(source.write()), "Partitioning rewrote saved tile/capability data");
            if (report && order == 0)
                System.out.println("Propulsion 8x8 " + block.getRegistryName() + ": partitions "
                        + oldPartitions + " -> " + newPartitions + ", NBT tree copies " + oldCopies + " -> " + newCopies);
        }
    }

    /** Original member-by-member rule remains the independent oracle for contribution values. */
    private static double reference(VehicleStructure source, VehicleStructure.Cell cell) {
        if (!joins(cell)) return 1;
        CountingBlock block = (CountingBlock)cell.state.getBlock();
        EnumFacing face = cell.state.getValue(BlockPropulsionLight.FACING);
        PanelPlane plane = PanelPlane.of(face);
        ConnectedSquare.Part part = ConnectedSquare.findPartitioned(block.maxConnectedSize(), (x, y) -> {
            VehicleStructure.Cell other = source.at(move(move(cell.pos, plane.right, x), plane.up, y));
            return other != null && other.state.getBlock() == block
                    && other.state.getValue(BlockPropulsionLight.FACING) == face && joins(other);
        });
        return FlightEnvelope.joinedEfficiency(part.size);
    }

    private static boolean joins(VehicleStructure.Cell cell) {
        NBTTagCompound tag = cell.tileData();
        return tag == null || !tag.hasKey("PropulsionJoin") || tag.getBoolean("PropulsionJoin");
    }

    private static BlockPos move(BlockPos pos, EnumFacing face, int distance) {
        return pos.add(face.getFrontOffsetX() * distance, face.getFrontOffsetY() * distance, face.getFrontOffsetZ() * distance);
    }
}
