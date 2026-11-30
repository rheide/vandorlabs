package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.coupler.NativeCouplerBlock;
import com.vandorlabs.neoforge.coupler.NativeCouplerEntity;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;

/** Planning and recovery both derive trailer ownership from one exact coupler contact. */
final class NativeVehicleCouplings {
    record Plan(NativeTransferSnapshot retained, NativeTransferSnapshot terrain) {}

    private static final NativeTransferSnapshot.Limits LIMITS = NativeVehicleStructure.LIMITS;

    static boolean attached(NativeTransferSnapshot hull, BlockPos head) {
        var cells = map(hull);
        var first = requireHead(cells.get(head));
        var side = NativeCouplerBlock.facing(first.state);
        var second = cells.get(head.relative(side));
        return second != null && NativeCouplerBlock.pair(first.state, second.state, side);
    }

    static Plan attach(NativeTransferSnapshot original, BlockPos head, BlockPos anchor, Rotation rotation,
                       NativeTransferSnapshot physical) {
        var before = map(original);
        var first = requireHead(before.get(head));
        var face = NativeCouplerBlock.facing(first.state);
        var mate = head.relative(face);
        var shifted = NativeVehicleStructure.translate(physical, BlockPos.ZERO.subtract(anchor), Rotation.NONE);
        var local = NativeVehicleStructure.translate(shifted, BlockPos.ZERO, inverse(rotation));
        var incoming = map(local);
        var second = requireHead(incoming.get(mate));
        requirePair(first, second, face);
        if (!connected(incoming, mate, null, null).equals(incoming.keySet()))
            throw new IllegalArgumentException("The parked Coupler section contains disconnected cells");

        // Only the selected contact can weld the two structures together.
        for (var cell : local.cells()) {
            if (before.containsKey(cell.pos)) throw new IllegalArgumentException("The parked section overlaps this vehicle");
            for (var side : Direction.values()) {
                var at = cell.pos.relative(side);
                var other = before.get(at);
                if (other == null || !NativeVehicleStructure.touches(cell.state, other.state, side)) continue;
                if (!(cell.pos.equals(mate) && at.equals(head)))
                    throw new IllegalArgumentException("Leave a gap around the other sides of the Coupler section");
            }
        }

        var joined = new ArrayList<NativeRawCell>(original.cells().size() + local.cells().size());
        for (var cell : original.cells()) joined.add(cell.pos.equals(head) ? locked(cell, true) : cell);
        for (var cell : local.cells()) joined.add(cell.pos.equals(mate) ? locked(cell, true) : cell);
        return new Plan(new NativeTransferSnapshot(joined, LIMITS), physical);
    }

    static Plan detach(NativeTransferSnapshot original, BlockPos clicked, BlockPos anchor, Rotation rotation) {
        var before = map(original);
        var first = requireHead(before.get(clicked));
        var face = NativeCouplerBlock.facing(first.state);
        var opposite = clicked.relative(face);
        var second = requireHead(before.get(opposite));
        if (!NativeCouplerBlock.pair(first.state, second.state, face))
            throw new IllegalArgumentException("Select a locked Coupler pair");
        var retained = connected(before, BlockPos.ZERO, clicked, opposite);
        if (retained.contains(clicked) == retained.contains(opposite))
            throw new IllegalArgumentException("Separate the other hull connections before detaching");
        var front = new ArrayList<NativeRawCell>();
        var trailer = new ArrayList<NativeRawCell>();
        for (var cell : original.cells()) {
            var updated = cell.pos.equals(clicked) || cell.pos.equals(opposite) ? locked(cell, false) : cell;
            (retained.contains(cell.pos) ? front : trailer).add(updated);
        }
        var fragment = NativeVehicleStructure.translate(new NativeTransferSnapshot(trailer, LIMITS), anchor, rotation);
        return new Plan(new NativeTransferSnapshot(front, LIMITS), fragment);
    }

    private static void requirePair(NativeRawCell first, NativeRawCell second, Direction face) {
        if (!NativeCouplerBlock.pair(first.state.setValue(NativeCouplerBlock.LOCKED, true),
                second.state.setValue(NativeCouplerBlock.LOCKED, true), face))
            throw new IllegalArgumentException("Line up two matching Coupler heads");
    }

    private static NativeRawCell requireHead(NativeRawCell cell) {
        if (cell == null || !(cell.state.getBlock() instanceof NativeCouplerBlock) || !cell.hasTile())
            throw new IllegalArgumentException("Line up two matching Coupler heads");
        return cell;
    }

    private static NativeRawCell locked(NativeRawCell cell, boolean locked) {
        return new NativeRawCell(cell.pos, cell.state.setValue(NativeCouplerBlock.LOCKED, locked),
                NativeCouplerEntity.manualState(cell.tile(), locked), LIMITS.tileBytes());
    }

    private static Map<BlockPos, NativeRawCell> map(NativeTransferSnapshot snapshot) {
        var indexed = new HashMap<BlockPos, NativeRawCell>();
        for (var cell : snapshot.cells()) if (indexed.put(cell.pos, cell) != null)
            throw new IllegalArgumentException("Duplicate Coupler section cell");
        return indexed;
    }

    private static Set<BlockPos> connected(Map<BlockPos, NativeRawCell> cells, BlockPos start, BlockPos first, BlockPos second) {
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            var at = queue.removeFirst();
            var cell = cells.get(at);
            var state = cell.state;
            for (var part : NativeVehicleStructure.requiredParts(at, state, cell.tile()))
                if (cells.containsKey(part) && seen.add(part)) queue.add(part);
            for (var side : Direction.values()) {
                var next = at.relative(side);
                if (at.equals(first) && next.equals(second) || at.equals(second) && next.equals(first)) continue;
                var peer = cells.get(next);
                if (peer != null && NativeVehicleStructure.touches(state, peer.state, side) && seen.add(next)) queue.add(next);
            }
        }
        return seen;
    }

    private static Rotation inverse(Rotation rotation) {
        return switch (rotation) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> rotation;
        };
    }
}
