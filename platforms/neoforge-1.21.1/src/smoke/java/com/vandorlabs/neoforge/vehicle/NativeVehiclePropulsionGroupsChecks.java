package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.propulsion.NativePropulsionBlock;
import com.vandorlabs.neoforge.propulsion.NativePropulsionRegistrations;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.physics.FlightEnvelope;
import com.vandorlabs.propulsion.PropulsionEmission;
import com.vandorlabs.render.ConnectedSquare;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

/** Compare cached groups with the original per-cell partition, including nonuniform hulls. */
final class NativeVehiclePropulsionGroupsChecks {
    private static int copies;

    private static final class CountingTag extends CompoundTag {
        @Override public CountingTag copy() {
            copies++;
            var copy = new CountingTag();
            copy.merge(super.copy());
            return copy;
        }
    }

    private static final class CountingCells extends LinkedHashMap<BlockPos, NativeRawCell> {
        int reads;
        @Override public NativeRawCell get(Object pos) { reads++; return super.get(pos); }
    }

    static void run() {
        var block = NativePropulsionRegistrations.BLOCKS.get("rocket_thruster").get();
        for (var face : Direction.values()) {
            for (int size = 1; size <= 8; size++) verify(block, face, size, size, false);
            verify(block, face, 13, 5, false);
            verify(block, face, 9, 9, true);
        }
        var raw = new CompoundTag();
        var cell = new NativeRawCell(BlockPos.ZERO, block.defaultBlockState(), raw, 65536);
        require(cell.tileBoolean("PropulsionJoin", true) && !cell.tileBoolean("PropulsionJoin", false),
                "missing legacy join flag uses the selected fallback");
        raw.putBoolean("PropulsionJoin", false);
        cell.tile().putBoolean("PropulsionJoin", false);
        require(cell.tileBoolean("PropulsionJoin", true), "scalar query retains defensive ownership");
        for (int kind = 0; kind < 3; kind++) {
            var present = new CompoundTag();
            if (kind == 2) present.putString("PropulsionJoin", "true");
            else present.putBoolean("PropulsionJoin", kind == 1);
            var saved = new NativeRawCell(BlockPos.ZERO, block.defaultBlockState(), present, 65536);
            require(saved.tileBoolean("PropulsionJoin", true) == (kind == 1),
                    "present false, true and wrong-type flags preserve NBT boolean behavior");
        }
        System.out.println("Native propulsion groups PASS all faces, squares, partitioned rectangles, mixed hulls, exact efficiency and no join-query NBT copies");
    }

    private static void verify(NativePropulsionBlock block, Direction face, int width, int height, boolean mixed) {
        var right = Direction.from3DDataValue(PropulsionEmission.right(face.get3DDataValue()));
        var up = Direction.from3DDataValue(PropulsionEmission.up(face.get3DDataValue()));
        var origin = new BlockPos(-21, 95, 13);
        var cells = new CountingCells();
        var enabled = new HashMap<BlockPos, Boolean>();
        var other = NativePropulsionRegistrations.BLOCKS.get("ion_drive").get();
        for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) {
            if (mixed && (x + 3 * y) % 11 == 0) continue;
            var pos = origin.relative(right, x).relative(up, y);
            var raw = new CountingTag();
            raw.putByteArray("OpaqueFuturePayload", new byte[16384]);
            boolean joins = !mixed || (x + y) % 7 != 0;
            if (!joins || (x + y) % 2 == 0) raw.putBoolean("PropulsionJoin", joins);
            var state = (mixed && x % 4 == 1 ? other : block).defaultBlockState()
                    .setValue(NativePropulsionBlock.FACING, mixed && y % 5 == 2 ? face.getOpposite() : face);
            cells.put(pos, new NativeRawCell(pos, state, raw, 65536));
            enabled.put(pos, joins);
        }
        var expected = new HashMap<BlockPos, Double>();
        for (var cell : cells.values()) {
            var nozzle = (NativePropulsionBlock)cell.state.getBlock();
            var facing = cell.state.getValue(NativePropulsionBlock.FACING);
            var localRight = Direction.from3DDataValue(PropulsionEmission.right(facing.get3DDataValue()));
            var localUp = Direction.from3DDataValue(PropulsionEmission.up(facing.get3DDataValue()));
            var part = enabled.get(cell.pos) ? ConnectedSquare.findPartitioned(nozzle.definition().maxConnected, (x, y) -> {
                var peer = cells.get(cell.pos.relative(localRight, x).relative(localUp, y));
                return peer != null && peer.state.is(nozzle)
                        && peer.state.getValue(NativePropulsionBlock.FACING) == facing && enabled.get(peer.pos);
            }) : ConnectedSquare.Part.SINGLE;
            expected.put(cell.pos, FlightEnvelope.joinedEfficiency(part.size));
        }
        var ordered = new ArrayList<>(cells.values());
        for (int order = 0; order < 2; order++) {
            if (order == 1) Collections.reverse(ordered);
            Map<BlockPos, Double> cache = new HashMap<>();
            copies = cells.reads = 0;
            int firstReads = 0;
            for (int i = 0; i < ordered.size(); i++) {
                var cell = ordered.get(i);
                double actual = NativeVehiclePropulsion.efficiency(cell, cells,
                        (NativePropulsionBlock)cell.state.getBlock(), cache);
                require(actual == expected.get(cell.pos), "cached partition matches independent member at " + cell.pos);
                if (i == 0) firstReads = cells.reads;
            }
            require(copies == 0, "join queries do not copy opaque tile payloads");
            if (!mixed && width == height)
                require(cells.reads == firstReads, "whole square needs only one neighborhood search");
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError("Native propulsion groups: " + message);
    }

    private NativeVehiclePropulsionGroupsChecks() {}
}
