package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.coupler.NativeCouplerBlock;
import com.vandorlabs.neoforge.coupler.NativeCouplerEntity;
import com.vandorlabs.neoforge.landing.NativeSideWheel;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.block.Rotation;

/** Planning and recovery both derive trailer ownership from one exact coupler contact. */
final class NativeVehicleCouplings {
    record Plan(NativeTransferSnapshot retained, NativeTransferSnapshot terrain) {}
    record Sections(NativeTransferSnapshot retained, NativeTransferSnapshot detached, BlockPos detachedHead) {}
    record Pilot(BlockPos seat, Direction facing) {}

    private static final NativeTransferSnapshot.Limits LIMITS = NativeVehicleStructure.LIMITS;

    static boolean attached(NativeTransferSnapshot hull, BlockPos head) {
        var cells = map(hull);
        var first = requireHead(cells.get(head));
        var side = NativeCouplerBlock.facing(first.state);
        var second = cells.get(head.relative(side));
        return second != null && NativeCouplerBlock.pair(first.state, second.state, side);
    }

    static Plan attach(NativeTransferSnapshot original, BlockPos head, BlockPos anchor, Rotation rotation,
                       NativeTransferSnapshot physical, HolderLookup.Provider registries, boolean capturedArms, boolean manual) {
        var before = map(original);
        var first = requireHead(before.get(head));
        var face = NativeCouplerBlock.facing(first.state);
        var mate = head.relative(face);
        var source = capturedArms ? NativeVehicleArms.capture(physical, registries) : physical;
        var shifted = NativeVehicleStructure.translate(source, BlockPos.ZERO.subtract(anchor), Rotation.NONE, registries);
        var local = NativeVehicleStructure.translate(shifted, BlockPos.ZERO, inverse(rotation), registries);
        var incoming = map(local);
        var second = requireHead(incoming.get(mate));
        requirePair(first, second, face);
        if (!connected(incoming, mate, null, null, false).equals(incoming.keySet()))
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
        for (var cell : original.cells()) joined.add(cell.pos.equals(head) ? locked(cell, true, manual) : cell);
        for (var cell : local.cells()) joined.add(cell.pos.equals(mate) ? locked(cell, true, manual) : cell);
        return new Plan(new NativeTransferSnapshot(joined, LIMITS), physical);
    }

    static Plan detach(NativeTransferSnapshot original, BlockPos clicked, BlockPos anchor, Rotation rotation,
                       HolderLookup.Provider registries, boolean capturedArms, boolean manual) {
        return detach(separate(original, clicked, manual), anchor, rotation, registries, capturedArms);
    }

    static Plan detach(Sections sections, BlockPos anchor, Rotation rotation, HolderLookup.Provider registries, boolean capturedArms) {
        var fragment = NativeVehicleStructure.translate(sections.detached(), anchor, rotation, registries);
        if (capturedArms) fragment = NativeVehicleArms.parking(fragment, registries);
        return new Plan(sections.retained(), fragment);
    }

    static Sections separate(NativeTransferSnapshot original, BlockPos clicked) {
        return separate(original, clicked, true);
    }

    static Sections separate(NativeTransferSnapshot original, BlockPos clicked, boolean manual) {
        var before = map(original);
        var first = requireHead(before.get(clicked));
        var face = NativeCouplerBlock.facing(first.state);
        var opposite = clicked.relative(face);
        var second = requireHead(before.get(opposite));
        if (!NativeCouplerBlock.pair(first.state, second.state, face))
            throw new IllegalArgumentException("Select a locked Coupler pair");
        var retained = connected(before, BlockPos.ZERO, clicked, opposite, false);
        if (retained.contains(clicked) == retained.contains(opposite))
            throw new IllegalArgumentException("Separate the other hull connections before detaching");
        var front = new ArrayList<NativeRawCell>();
        var trailer = new ArrayList<NativeRawCell>();
        for (var cell : original.cells()) {
            var updated = cell.pos.equals(clicked) || cell.pos.equals(opposite) ? locked(cell, false, manual) : cell;
            (retained.contains(cell.pos) ? front : trailer).add(updated);
        }
        return new Sections(new NativeTransferSnapshot(front, LIMITS), new NativeTransferSnapshot(trailer, LIMITS),
                retained.contains(clicked) ? opposite : clicked);
    }

    static BlockPos detachedController(Sections sections) {
        var cells = map(sections.detached());
        var driven = connected(cells, sections.detachedHead(), null, null, false, true);
        // Prefer the nearest connected section, independent of the length of its hull.
        var seen = new HashSet<BlockPos>();
        var pending = new ArrayDeque<BlockPos>();
        pending.add(sections.detachedHead());
        while (!pending.isEmpty()) {
            var head = pending.removeFirst();
            if (seen.contains(head)) continue;
            var section = controlledSection(cells, head);
            seen.addAll(section);
            for (var pos : section) {
                var cell = cells.get(pos);
                if (cell.state.is(NativeVehicleBindings.CONTROLLER)) return pos;
                if (!(cell.state.getBlock() instanceof NativeCouplerBlock)) continue;
                var face = NativeCouplerBlock.facing(cell.state);
                var matePosition = pos.relative(face);
                var mate = cells.get(matePosition);
                if (mate != null && driven.contains(matePosition) && !seen.contains(matePosition) && NativeCouplerBlock.pair(cell.state, mate.state, face))
                    pending.add(matePosition);
            }
        }
        return null;
    }

    /** Root selection cannot cross a coupling into a different controller's section. */
    static Pilot pilot(NativeTransferSnapshot snapshot) {
        var cells = map(snapshot);
        boolean multiple = snapshot.cells().stream().filter(cell -> cell.state.is(NativeVehicleBindings.CONTROLLER)).limit(2).count() > 1;
        var section = multiple ? controlledSection(cells, BlockPos.ZERO) : activeCells(cells);
        return pilot(cells, section, BlockPos.ZERO);
    }

    static void requireControlledSections(Map<BlockPos, NativeRawCell> cells, BlockPos rootPilot) {
        var primary = cells.get(BlockPos.ZERO).tile();
        if (primary == null || !primary.hasUUID("VehicleOwner"))
            throw new IllegalArgumentException("The primary Vehicle Controller must have an owner");
        UUID owner = primary.getUUID("VehicleOwner");
        var driven = activeCells(cells);
        var examined = new HashSet<BlockPos>();
        for (var cell : cells.values()) {
            if (!driven.contains(cell.pos) || !cell.state.is(NativeVehicleBindings.CONTROLLER) || examined.contains(cell.pos)) continue;
            var section = controlledSection(cells, cell.pos);
            for (var position : section) {
                if (!position.equals(cell.pos) && cells.get(position).state.is(NativeVehicleBindings.CONTROLLER))
                    throw new IllegalArgumentException("Separate the Vehicle Controllers with matching locked Couplers");
            }
            var tag = cell.tile();
            if (tag == null || !tag.hasUUID("VehicleOwner") || !owner.equals(tag.getUUID("VehicleOwner")))
                throw new IllegalArgumentException("All coupled Vehicle Controllers must have the same owner");
            if (cell.pos.equals(BlockPos.ZERO) && !section.contains(rootPilot))
                throw new IllegalArgumentException("Keep the reference pilot station in the primary Coupler section");
            pilot(cells, section, cell.pos);
            examined.addAll(section);
        }
        examined.addAll(driven);
        double parentFloor = driven.stream().mapToInt(BlockPos::getY).min().orElseThrow();
        for (var at : cells.keySet()) {
            if (examined.contains(at)) continue;
            var cargo = connected(cells, at, null, null, false, true);
            examined.addAll(cargo);
            var controllers = cargo.stream().filter(pos -> cells.get(pos).state.is(NativeVehicleBindings.CONTROLLER)).toList();
            if (controllers.isEmpty() && cargo.stream().noneMatch(pos -> NativeVehicleStructure.pilot(cells.get(pos).state))) continue;
            if (controllers.size() != 1)
                throw new IllegalArgumentException("Carry only a complete parked child vehicle on its own wheels");
            pilot(cells, cargo, controllers.getFirst());
            requireChildSupports(cells, cargo, parentFloor);
        }
    }

    private static void requireChildSupports(Map<BlockPos, NativeRawCell> cells, Set<BlockPos> cargo, double parentFloor) {
        var bottoms = new HashMap<BlockPos, Double>();
        for (var at : cargo) {
            var state = cells.get(at).state;
            if (state.getBlock() instanceof NativeSideWheel wheel)
                bottoms.merge(wheel.root(at, state), at.getY() + NativeVehicleStructure.wheelBottom(state), Math::min);
        }
        double floor = bottoms.values().stream().mapToDouble(Double::doubleValue).min().orElse(Double.POSITIVE_INFINITY);
        if (floor <= parentFloor || bottoms.values().stream().filter(bottom -> Math.abs(bottom - floor) < .001).count() < 3)
            throw new IllegalArgumentException("A parked child vehicle needs three wheels on a higher support plane");
    }

    private static Pilot pilot(Map<BlockPos, NativeRawCell> cells, Set<BlockPos> section, BlockPos controller) {
        BlockPos chosen = null;
        for (var pos : section) {
            if (!NativeVehicleStructure.pilot(cells.get(pos).state)) continue;
            var local = pos.subtract(controller);
            if (NativeVehicleStructure.preferredPilot(local, chosen)) chosen = local;
        }
        if (chosen == null) throw new IllegalArgumentException("Each controlled Coupler section needs a pilot station");
        var facing = cells.get(controller.offset(chosen)).state.getValue(com.vandorlabs.neoforge.seating.NativeSeatBlock.FACING);
        return new Pilot(chosen, facing);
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

    private static NativeRawCell locked(NativeRawCell cell, boolean locked, boolean manual) {
        var settings = cell.tile();
        if (manual) NativeCouplerEntity.manualState(settings, locked);
        return new NativeRawCell(cell.pos, cell.state.setValue(NativeCouplerBlock.LOCKED, locked), settings, LIMITS.tileBytes());
    }

    private static Map<BlockPos, NativeRawCell> map(NativeTransferSnapshot snapshot) {
        var indexed = new HashMap<BlockPos, NativeRawCell>();
        for (var cell : snapshot.cells()) if (indexed.put(cell.pos, cell) != null)
            throw new IllegalArgumentException("Duplicate Coupler section cell");
        return indexed;
    }

    static Set<BlockPos> connected(Map<BlockPos, NativeRawCell> cells, BlockPos start) {
        return connected(cells, start, null, null, false);
    }

    static Set<BlockPos> section(Map<BlockPos, NativeRawCell> cells, BlockPos start) {
        return connected(cells, start, null, null, true);
    }

    static Set<BlockPos> activeCells(Map<BlockPos, NativeRawCell> cells) {
        return connected(cells, BlockPos.ZERO, null, null, false, true);
    }

    private static Set<BlockPos> controlledSection(Map<BlockPos, NativeRawCell> cells, BlockPos start) {
        return connected(cells, start, null, null, true, true);
    }

    private static Set<BlockPos> connected(Map<BlockPos, NativeRawCell> cells, BlockPos start, BlockPos first,
                                           BlockPos second, boolean cutAllCouplers) {
        return connected(cells, start, first, second, cutAllCouplers, false);
    }

    private static Set<BlockPos> connected(Map<BlockPos, NativeRawCell> cells, BlockPos start, BlockPos first,
                                           BlockPos second, boolean cutAllCouplers, boolean cutLanding) {
        var seen = new LinkedHashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            var at = queue.removeFirst();
            var cell = cells.get(at);
            var state = cell.state;
            for (var part : NativeVehicleStructure.requiredParts(at, state, cell.tile()))
                if (cells.containsKey(part) && seen.add(part)) queue.add(part);
            for (var part : NativeVehicleArms.columnLinks(cell))
                if (cells.containsKey(part) && seen.add(part)) queue.add(part);
            for (var part : NativeVehicleCanopies.links(cell, false))
                if (cells.containsKey(part) && seen.add(part)) queue.add(part);
            for (var part : NativeVehicleMechanisms.links(cell))
                if (cells.containsKey(part) && seen.add(part)) queue.add(part);
            if (NativeVehicleCanopies.helper(cell)) continue;
            for (var side : Direction.values()) {
                var next = at.relative(side);
                if (at.equals(first) && next.equals(second) || at.equals(second) && next.equals(first)) continue;
                var peer = cells.get(next);
                if (peer == null || cutAllCouplers && NativeCouplerBlock.pair(state, peer.state, side)) continue;
                if (cutLanding && NativeVehicleStructure.landingContact(state, peer.state, side)) continue;
                if (NativeVehicleStructure.touches(state, peer.state, side) && seen.add(next)) queue.add(next);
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
