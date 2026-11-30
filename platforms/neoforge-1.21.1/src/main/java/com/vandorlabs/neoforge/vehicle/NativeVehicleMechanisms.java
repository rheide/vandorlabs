package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.animation.DoorAnimation;
import com.vandorlabs.neoforge.door.NativeDoorGeometry;
import com.vandorlabs.neoforge.door.NativeDoorLifecycle;
import com.vandorlabs.neoforge.door.NativeDoorSettings;
import com.vandorlabs.neoforge.door.NativeLargeDoorBlock;
import com.vandorlabs.neoforge.door.NativeLargeDoorGeometry;
import com.vandorlabs.neoforge.door.NativeProgrammableDoorBlock;
import com.vandorlabs.neoforge.door.NativeProgrammableDoorEntity;
import com.vandorlabs.neoforge.fluid.ContainedFluidHost;
import com.vandorlabs.neoforge.ramp.NativeRampBlock;
import com.vandorlabs.neoforge.ramp.NativeRampEntity;
import com.vandorlabs.neoforge.segmented.NativeSegmentedArtwork;
import com.vandorlabs.neoforge.segmented.NativeSegmentedDoorBlock;
import com.vandorlabs.neoforge.segmented.NativeSegmentedDoorEntity;
import com.vandorlabs.neoforge.segmented.NativeSegmentedDoorSettings;
import com.vandorlabs.neoforge.segmented.NativeSegmentedGeometry;
import com.vandorlabs.neoforge.segmented.NativeSegmentedVisual;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.neoforge.trapdoor.NativeTrapdoorBlock;
import com.vandorlabs.neoforge.trapdoor.NativeTrapdoorEntity;
import com.vandorlabs.neoforge.trapdoor.NativeTrapdoorGeometry;
import com.vandorlabs.neoforge.trapdoor.NativeTrapdoorLifecycle;
import com.vandorlabs.neoforge.trapdoor.NativeTrapdoorLinks;
import com.vandorlabs.neoforge.trapdoor.NativeTrapdoorSettings;
import com.vandorlabs.neoforge.trapdoor.NativeTrapdoorVisual;
import com.vandorlabs.persistence.SegmentedWindowLayout;
import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.render.IrisShutter;
import com.vandorlabs.render.LargeDoorJoin;
import com.vandorlabs.render.SpaceDoorControlPanel;
import com.vandorlabs.segmented.SegmentedCellArtwork;
import com.vandorlabs.segmented.SegmentedPanelCollision;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.phys.AABB;

import static com.vandorlabs.neoforge.door.NativeProgrammableDoorBlock.HALF;
import static com.vandorlabs.neoforge.door.NativeProgrammableDoorBlock.HINGE;
import static com.vandorlabs.neoforge.door.NativeProgrammableDoorBlock.OPEN;
import static com.vandorlabs.neoforge.door.NativeProgrammableDoorBlock.PAIRED;

/** A bounded, detached view of captured mechanisms. No world block entity owns a moving control. */
public final class NativeVehicleMechanisms {
    private static final int MAX_SHAPES = 8192;
    private enum Kind { DOOR, LARGE, SEGMENTED, TRAPDOOR }
    private record Cell(BlockPos pos, BlockState state, CompoundTag data) {
        Kind kind() {
            return switch (state.getBlock()) {
                case NativeLargeDoorBlock ignored -> Kind.LARGE;
                case NativeSegmentedDoorBlock ignored -> Kind.SEGMENTED;
                case NativeTrapdoorBlock ignored -> Kind.TRAPDOOR;
                default -> Kind.DOOR;
            };
        }
        Direction facing() { return state.getValue(BlockStateProperties.HORIZONTAL_FACING); }
        boolean open() { return kind() == Kind.SEGMENTED ? data.getBoolean("SegmentedOpen") : state.getValue(OPEN); }
        boolean horizontal() { return data.getBoolean("LargeDoorHorizontal"); }
        int column() { return data.getInt(kind() == Kind.LARGE ? "LargeDoorColumn" : "SegmentedColumn"); }
        int row() { return data.getInt(kind() == Kind.LARGE ? "LargeDoorRow" : "SegmentedTopOffset"); }
        int width() { return data.contains("SegmentedColumns", Tag.TAG_INT) ? data.getInt("SegmentedColumns") : 1; }
        int height() { return data.getInt("SegmentedHeight"); }
        BlockPos root() {
            return switch (kind()) {
                case LARGE -> largeCell(pos, facing(), horizontal(), -column(), -row());
                case SEGMENTED -> pos.above(row()).relative(facing().getCounterClockWise(), column());
                case DOOR -> NativeDoorLifecycle.lower(state, pos);
                case TRAPDOOR -> pos;
            };
        }
        ChannelList channels() {
            return data.contains("RedstoneChannels", Tag.TAG_INT_ARRAY)
                ? ChannelList.of(data.getIntArray("RedstoneChannels"))
                : ChannelList.of(Math.max(0, data.getInt("RedstoneChannel")));
        }
    }

    public record Door(NativeProgrammableDoorEntity.Visual visual, boolean horizontal, int columns, int rows, boolean open) {}
    public record Segmented(NativeSegmentedVisual visual, NativeSegmentedVisual.Motion motion) {}

    private final Map<BlockPos, Cell> cells;
    private record Group(BlockPos root, List<BlockPos> parts, int columns, int rows) {}
    private record Motion(long started, int duration, double from, boolean open, long sequence) {
        double pose(long now) {
            double t = Math.max(0, Math.min(1, ((double) now - started) / duration));
            return from + ((open ? 1 : 0) - from) * t;
        }
    }
    private final Map<BlockPos, Group> members = new HashMap<>();
    private final Map<BlockPos, Group> roots = new LinkedHashMap<>();
    private final Map<BlockPos, NativeTrapdoorEntity> trapEntities = new HashMap<>();
    private final Map<BlockPos, DoorAnimation> irises = new HashMap<>();
    private final Map<BlockPos, Motion> moving = new HashMap<>();
    private final Map<BlockPos, Motion> updates = new LinkedHashMap<>();
    private final Map<BlockPos, NativeRawCell> saved = new HashMap<>();
    private Map<BlockPos, List<AABB>> collisionView = Map.of();
    private NativeTransferSnapshot saveInput, saveOutput;
    private long revision;
    private final Map<BlockPos, Door> doors = new HashMap<>();
    private final Map<BlockPos, Segmented> segments = new HashMap<>();
    private final Map<BlockPos, NativeTrapdoorVisual> trapdoors = new HashMap<>();
    private final Map<BlockPos, List<AABB>> collision = new HashMap<>();
    private final Map<BlockPos, List<AABB>> selection = new HashMap<>();

    private NativeVehicleMechanisms(Map<BlockPos, Cell> cells, HolderLookup.Provider registries, long now) {
        this.cells = cells;
        for (var cell : cells.values()) if (cell.kind() == Kind.TRAPDOOR) {
            var tile = (NativeTrapdoorEntity) ((NativeTrapdoorBlock) cell.state.getBlock()).newBlockEntity(cell.pos, cell.state);
            tile.loadWithComponents(cell.data, registries);
            if (tile.inert()) throw new IllegalArgumentException("Invalid carried Trapdoor");
            trapEntities.put(cell.pos, tile);
        }
        var trapAccess = trapAccess(trapEntities);
        for (var cell : cells.values()) {
            if (members.containsKey(cell.pos)) continue;
            var group = switch (cell.kind()) {
                case DOOR -> new Group(cell.root(), ordinaryGroup(cell, cells), 1, 1);
                case LARGE -> joinedLargeGroup(cells.get(cell.root()), cells);
                case SEGMENTED -> new Group(cell.root(), sectionGroup(cell, cells), cell.width(), cell.height());
                case TRAPDOOR -> {
                    var parts = trapGroup(cell, trapAccess);
                    yield new Group(parts.stream().min(BlockPos::compareTo).orElseThrow(), parts, 1, 1);
                }
            };
            roots.put(group.root, group);
            for (var pos : group.parts) {
                var old = members.put(pos, group);
                if (old != null) throw new IllegalArgumentException("Overlapping carried mechanism assemblies");
            }
            var owner = cells.get(group.root);
            if (owner.kind() == Kind.SEGMENTED) {
                var motion = segmentMotion(owner);
                if (motion.pose(now) != (motion.open ? 1 : 0)) moving.put(group.root, motion);
            }
            refresh(group, now);
        }
        collisionView = Map.copyOf(collision);
        if (collision.values().stream().mapToInt(List::size).sum() > MAX_SHAPES
                || selection.values().stream().mapToInt(List::size).sum() > MAX_SHAPES)
            throw new IllegalArgumentException("Carried door shape limit");
    }

    static NativeVehicleMechanisms server(NativeTransferSnapshot snapshot, HolderLookup.Provider registries, long now) {
        var cells = new HashMap<BlockPos, Cell>();
        for (var row : snapshot.cells()) if (block(row.state)) cells.put(row.pos, new Cell(row.pos, row.state, row.tile()));
        return new NativeVehicleMechanisms(cells, registries, now);
    }

    static NativeVehicleMechanisms client(NativeVehicleVisual visual, HolderLookup.Provider registries, long now) {
        var cells = new HashMap<BlockPos, Cell>();
        for (var row : visual.cells()) if (block(row.state())) cells.put(row.pos(), new Cell(row.pos(), row.state(), row.appearance()));
        return new NativeVehicleMechanisms(cells, registries, now);
    }

    public static boolean block(BlockState state) {
        return state.getBlock() instanceof NativeProgrammableDoorBlock || state.getBlock() instanceof NativeLargeDoorBlock
            || state.getBlock() instanceof NativeSegmentedDoorBlock || state.getBlock() instanceof NativeTrapdoorBlock;
    }

    static boolean factory(BlockEntity tile) {
        return tile instanceof NativeProgrammableDoorEntity || tile instanceof NativeTrapdoorEntity
            || tile instanceof NativeSegmentedDoorEntity || tile instanceof NativeRampEntity;
    }

    static boolean supports(BlockEntity tile) {
        if (tile instanceof ContainedFluidHost fluid && fluid.containedFluids().snapshot().any()) return false;
        if (tile instanceof NativeProgrammableDoorEntity door) return !door.placementRecovery() && door.waterOutlets() == 0;
        if (tile instanceof NativeSegmentedDoorEntity section) return !section.inert() && section.formed();
        if (tile instanceof NativeTrapdoorEntity trapdoor) return !trapdoor.inert();
        return tile instanceof NativeRampEntity ramp && ramp.canCarryWithVehicle();
    }

    static List<BlockPos> links(NativeRawCell raw) {
        if (!block(raw.state)) return List.of();
        var cell = new Cell(raw.pos, raw.state, raw.tile());
        if (cell.kind() == Kind.TRAPDOOR) {
            var leaf = trapLeaf(cell);
            var links = leaf.links();
            var positions = new LinkedHashSet<>(links.assembly());
            positions.addAll(NativeTrapdoorLifecycle.squareCells(leaf));
            if (links.partner() != null) positions.add(links.partner());
            positions.remove(cell.pos);
            return List.copyOf(positions);
        }
        var positions = switch (cell.kind()) {
            case DOOR -> List.of(cell.root(), cell.root().above());
            case LARGE -> largeCells(cell);
            case SEGMENTED -> segmentCells(cell);
            default -> throw new IllegalArgumentException("Unknown vehicle mechanism");
        };
        return positions.stream().filter(pos -> !pos.equals(cell.pos)).toList();
    }

    static void validate(Map<BlockPos, NativeRawCell> raw, HolderLookup.Provider registries) {
        var mechanisms = new HashMap<BlockPos, Cell>();
        for (var row : raw.values()) if (block(row.state)) mechanisms.put(row.pos, new Cell(row.pos, row.state, row.tile()));
        new NativeVehicleMechanisms(mechanisms, registries, 0);
    }

    private static List<BlockPos> ordinaryGroup(Cell cell, Map<BlockPos, Cell> cells) {
        var root = cell.root();
        var lower = cells.get(root);
        var upper = cells.get(root.above());
        if (!same(cell, lower) || !same(cell, upper) || lower.state.getValue(HALF) != DoubleBlockHalf.LOWER
                || upper.state.getValue(HALF) != DoubleBlockHalf.UPPER || lower.open() != upper.open())
            throw new IllegalArgumentException("Include both matching halves of each Door");
        return List.of(root, root.above());
    }

    private static Group joinedLargeGroup(Cell owner, Map<BlockPos, Cell> cells) {
        if (owner == null) throw new IllegalArgumentException("Missing Large Door anchor");
        var settings = NativeDoorSettings.read(owner.data);
        var joined = owner.data.getBoolean(LargeDoorJoin.TAG) && settings.securityMode() == 0
            ? LargeDoorJoin.resolve(owner, (x, y) -> {
                var next = cells.get(largeCell(owner.pos, owner.facing(), owner.horizontal(),
                    x * LargeDoorJoin.PITCH, y * LargeDoorJoin.PITCH));
                if (!same(owner, next) || !next.pos.equals(next.root()) || owner.facing() != next.facing()
                        || owner.horizontal() != next.horizontal() || !next.data.getBoolean(LargeDoorJoin.TAG)) return null;
                return com.vandorlabs.neoforge.door.NativeLargeDoorJoins.compatible(settings,
                    NativeDoorSettings.read(next.data)) ? next : null;
            }) : LargeDoorJoin.singleton(owner);
        var parts = new ArrayList<BlockPos>();
        for (var member : joined.members) parts.addAll(largeGroup(member, cells));
        return new Group(joined.anchor.pos, List.copyOf(parts), joined.columns, joined.rows);
    }

    private static List<BlockPos> largeGroup(Cell cell, Map<BlockPos, Cell> cells) {
        var root = cell.root();
        for (var pos : largeCells(cell)) {
            var peer = cells.get(pos);
            if (!same(cell, peer) || cell.facing() != peer.facing() || cell.horizontal() != peer.horizontal()
                    || !peer.root().equals(root) || peer.open() != cell.open())
                throw new IllegalArgumentException("Include all nine matching cells of each Large Door");
        }
        return largeCells(cell);
    }

    private static List<BlockPos> sectionGroup(Cell cell, Map<BlockPos, Cell> cells) {
        var root = cell.root();
        for (var pos : segmentCells(cell)) {
            var peer = cells.get(pos);
            if (!same(cell, peer) || cell.facing() != peer.facing() || !peer.root().equals(root)
                    || cell.width() != peer.width() || cell.height() != peer.height())
                throw new IllegalArgumentException("Include the complete Segmented Door span");
        }
        return segmentCells(cell);
    }

    private static List<BlockPos> trapGroup(Cell cell, NativeTrapdoorLifecycle.Loaded access) {
        var leaf = access.leaf(cell.pos);
        var group = NativeTrapdoorLifecycle.group(leaf, access).stream().map(NativeTrapdoorLifecycle.Leaf::position).toList();
        var links = leaf.links();
        if (links.partner() != null && NativeTrapdoorLifecycle.mate(leaf, access) == null
                || !group.containsAll(links.assembly()) || !group.containsAll(NativeTrapdoorLifecycle.squareCells(leaf)))
            throw new IllegalArgumentException("Include the complete linked Trapdoor assembly");
        return group;
    }

    private static NativeTrapdoorLifecycle.Loaded trapAccess(Map<BlockPos, NativeTrapdoorEntity> cells) {
        return new NativeTrapdoorLifecycle.Loaded() {
            public boolean loaded(BlockPos pos) { return cells.containsKey(pos); }
            public NativeTrapdoorLifecycle.Leaf leaf(BlockPos pos) { return cells.get(pos); }
        };
    }

    private static NativeTrapdoorLifecycle.Leaf trapLeaf(Cell cell) {
        boolean diagonal = ((NativeTrapdoorBlock) cell.state.getBlock()).diagonal();
        var settings = NativeTrapdoorSettings.read(cell.data, diagonal).choices();
        var relation = NativeTrapdoorLinks.read(cell.data, diagonal);
        return new NativeTrapdoorLifecycle.Leaf() {
            public BlockPos position() { return cell.pos; }
            public NativeTrapdoorLinks links() { return relation; }
            public boolean diagonal() { return diagonal; }
            public boolean cover() { return settings.cover; }
            public int geometryPosition() { return settings.position; }
            public boolean sliding() { return settings.sliding; }
        };
    }

    private static boolean same(Cell a, Cell b) {
        return b != null && a.state.getBlock() == b.state.getBlock();
    }

    private static List<BlockPos> largeCells(Cell cell) {
        if (!cell.data.getBoolean("LargeDoorAssigned") || cell.column() < 0 || cell.column() > 2
                || cell.row() < 0 || cell.row() > 2 || cell.data.contains("NativeSeatedArm"))
            throw new IllegalArgumentException("Large Door has unresolved or seated Arm ownership");
        var root = cell.root();
        var cells = new ArrayList<BlockPos>(9);
        for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++)
            cells.add(largeCell(root, cell.facing(), cell.horizontal(), x, y));
        return cells;
    }

    private static BlockPos largeCell(BlockPos root, Direction face, boolean horizontal, int x, int y) {
        return root.relative(face.getCounterClockWise(), x).relative(horizontal ? face : Direction.UP, y);
    }

    private static List<BlockPos> segmentCells(Cell cell) {
        if (!cell.data.getBoolean("SegmentedFormed") || cell.width() < 1 || cell.width() > 32
                || cell.height() < 1 || cell.height() > 32 || cell.row() < 0 || cell.row() >= cell.height()
                || cell.column() < 0 || cell.column() >= cell.width())
            throw new IllegalArgumentException("Segmented Door has unresolved column ownership");
        var root = cell.root();
        var cells = new ArrayList<BlockPos>(cell.width() * cell.height());
        for (int column = 0; column < cell.width(); column++) for (int row = 0; row < cell.height(); row++)
            cells.add(root.relative(cell.facing().getClockWise(), column).below(row));
        return cells;
    }

    static BlockState rotate(BlockState state, Rotation rotation) {
        return block(state) ? state.setValue(BlockStateProperties.HORIZONTAL_FACING,
            rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING))) : state.rotate(rotation);
    }

    static void translate(NativeRawCell source, CompoundTag tag, BlockPos destination, Rotation rotation) {
        if (!(source.state.getBlock() instanceof NativeTrapdoorBlock trapdoor)) return;
        var links = NativeTrapdoorLinks.read(tag, trapdoor.diagonal());
        var square = links.square();
        if (square != null && !trapdoor.diagonal()) {
            var points = NativeTrapdoorLifecycle.squareCells(trapLeaf(new Cell(source.pos, source.state, tag)))
                .stream().map(pos -> move(pos, source.pos, destination, rotation)).toList();
            square = new BlockPos(points.stream().mapToInt(BlockPos::getX).min().orElseThrow(), points.getFirst().getY(),
                points.stream().mapToInt(BlockPos::getZ).min().orElseThrow());
        } else square = move(square, source.pos, destination, rotation);
        new NativeTrapdoorLinks(move(links.partner(), source.pos, destination, rotation), square,
                links.assembly().stream().map(pos -> move(pos, source.pos, destination, rotation)).toList(), links.hinge(),
                links.travel(), trapdoor.diagonal() ? rotation.rotate(links.groupFacing()) : links.groupFacing(),
                links.reverse(), links.inverted(), links.channelSignal(), links.powerKnown(), links.lastPower()).write(tag);
        for (var key : List.of("TrapdoorCoverFacing", "DiagonalFacing")) if (tag.contains(key, Tag.TAG_INT)) {
            var face = Direction.from2DDataValue(tag.getInt(key));
            tag.putInt(key, rotation.rotate(face).get2DDataValue());
        }
    }

    private static BlockPos move(BlockPos pos, BlockPos source, BlockPos destination, Rotation rotation) {
        return pos == null ? null : destination.offset(pos.subtract(source).rotate(rotation));
    }

    static CompoundTag appearance(BlockState state, CompoundTag raw) {
        var result = new CompoundTag();
        if (state.getBlock() instanceof NativeTrapdoorBlock trapdoor) {
            var settings = NativeTrapdoorSettings.read(raw, trapdoor.diagonal());
            var safe = new NativeTrapdoorSettings(settings.choices(), ChannelList.EMPTY, settings.facing(), settings.hingeSide(),
                settings.rotationFlipped(), settings.diagonal());
            result.merge(safe.item(raw.contains("TrapdoorCoverFacing", Tag.TAG_INT)));
            var links = NativeTrapdoorLinks.read(raw, trapdoor.diagonal());
            links.power(false, false, false).write(result);
            result.remove("RedstoneChannels");
            result.remove("RedstoneChannel");
        } else if (state.getBlock() instanceof NativeSegmentedDoorBlock) {
            NativeSegmentedDoorSettings.read(raw).write(result);
            copy(raw, result, "SegmentedColumn", "SegmentedColumns", "SegmentedTopOffset", "SegmentedHeight",
                "SegmentedTexture", SegmentedCellArtwork.FIELD, "SegmentedSpeed", "SegmentedOpen", "SegmentedFormed",
                "SegmentedIdentity", "SegmentedMotion", "SegmentedSequence", "SegmentedStarted", "SegmentedFrom", "SegmentedDuration");
        } else {
            NativeDoorSettings.read(raw).write(result);
            result.remove("DoorSecurityAllowed");
            if (state.getBlock() instanceof NativeLargeDoorBlock)
                copy(raw, result, "LargeDoorAssigned", "LargeDoorColumn", "LargeDoorRow", "LargeDoorHorizontal", LargeDoorJoin.TAG);
        }
        return result;
    }

    private static void copy(CompoundTag source, CompoundTag target, String... keys) {
        for (String key : keys) {
            Tag value = source.get(key);
            if (value != null) target.put(key, value.copy());
        }
    }

    private void refresh(Group group, long now) {
        var owner = cells.get(group.root);
        switch (owner.kind()) {
            case DOOR -> prepareDoor(owner, group.root, now);
            case LARGE -> prepareLarge(owner, group, now);
            case SEGMENTED -> prepareSegments(owner, now);
            case TRAPDOOR -> prepareTrapdoors(group.parts, trapEntities);
        }
    }

    private int irisStep(Cell owner, NativeDoorSettings settings, long now) {
        if (!settings.iris()) return 0;
        var iris = irises.computeIfAbsent(owner.pos, ignored ->
            new DoorAnimation(settings.openingTicks(owner.kind() == Kind.LARGE), settings.closingTicks(owner.kind() == Kind.LARGE)));
        return (int) Math.round(iris.sample(owner.open(), now) * IrisShutter.STEPS);
    }

    private void prepareDoor(Cell owner, BlockPos root, long now) {
        var top = cells.get(root.above());
        var state = owner.state.setValue(HINGE, top.state.getValue(HINGE));
        var settings = NativeDoorSettings.read(owner.data);
        var face = owner.facing();
        boolean left = state.getValue(HINGE) == DoorHingeSide.LEFT;
        boolean paired = state.getValue(PAIRED);
        var side = settings.door().panel ? SpaceDoorControlPanel.side(!left, settings.door().sliding, paired,
            beside(owner, root.relative(face.getClockWise())), beside(owner, root.relative(face.getCounterClockWise())))
            : SpaceDoorControlPanel.Side.NONE;
        doors.put(root, new Door(new NativeProgrammableDoorEntity.Visual(settings, state, side, false, false), false, 1, 1, owner.open()));
        for (var pos : List.of(root, root.above())) {
            boolean upper = !pos.equals(root);
            int step = irisStep(owner, settings, now);
            var solid = NativeDoorGeometry.shape(settings, face, owner.open(), left, paired, upper, step, true);
            var outline = NativeDoorGeometry.shape(settings, face, owner.open(), left, paired, upper, step, false);
            collision.put(pos, shifted(pos, solid.toAabbs()));
            selection.put(pos, shifted(pos, outline.toAabbs()));
        }
    }

    private boolean beside(Cell owner, BlockPos position) {
        var cell = cells.get(position);
        return same(owner, cell) && cell.facing() == owner.facing();
    }

    private void prepareLarge(Cell owner, Group group, long now) {
        var root = owner.pos;
        var settings = NativeDoorSettings.read(owner.data);
        var state = owner.state.setValue(PAIRED, true).setValue(HINGE, DoorHingeSide.RIGHT);
        doors.put(root, new Door(new NativeProgrammableDoorEntity.Visual(settings, state, SpaceDoorControlPanel.Side.NONE,
            true, false), owner.horizontal(), group.columns, group.rows, owner.open()));
        var key = NativeLargeDoorGeometry.key(settings, owner.facing(), owner.open(), owner.horizontal(), irisStep(owner, settings, now));
        var geometry = NativeLargeDoorGeometry.build(key, root, group.columns, group.rows);
        var across = owner.facing().getCounterClockWise();
        var up = owner.horizontal() ? owner.facing() : Direction.UP;
        for (var pos : group.parts) {
            var offset = pos.subtract(root);
            int x = offset.getX() * across.getStepX() + offset.getZ() * across.getStepZ();
            int y = offset.getX() * up.getStepX() + offset.getY() * up.getStepY() + offset.getZ() * up.getStepZ();
            var shape = geometry.part(x, y);
            collision.put(pos, shape.collision().stream().map(box -> box.move(-.5, 0, -.5)).toList());
            selection.put(pos, shifted(pos, shape.outlineShape().toAabbs()));
        }
    }

    private void prepareTrapdoors(List<BlockPos> group, Map<BlockPos, NativeTrapdoorEntity> tiles) {
        var leaves = group.stream().map(tiles::get).toList();
        for (var tile : leaves) {
            var pos = tile.getBlockPos();
            var visual = tile.carriedVisual(leaves);
            trapdoors.put(pos, visual);
            var geometry = NativeTrapdoorGeometry.snapshot(visual.pose(), visual.open());
            var boxes = new ArrayList<AABB>(geometry.collisionCount());
            for (int i = 0; i < geometry.collisionCount(); i++) boxes.add(geometry.collision(i));
            collision.put(pos, shifted(pos, boxes));
            selection.put(pos, shifted(pos, geometry.outlineShape().toAabbs()));
        }
    }

    private void prepareSegments(Cell owner, long now) {
        var right = owner.facing().getClockWise();
        var layouts = SegmentedWindowLayout.derive(owner.width(), owner.height(), new SegmentedWindowLayout.Cells() {
            private Cell at(int x, int y) {
                return cells.get(owner.pos.relative(right, x).below(owner.height() - 1 - y));
            }
            public boolean joined(int x, int y) {
                var cell = at(x, y);
                var settings = NativeSegmentedDoorSettings.read(cell.data);
                return NativeSegmentedArtwork.gate(texture(cell)) < 0 && settings.window && settings.join;
            }
            public int shape(int x, int y) { return NativeSegmentedDoorSettings.read(at(x, y).data).shape; }
            public int facing(int x, int y) { return owner.facing().get3DDataValue(); }
        });
        for (int column = 0; column < owner.width(); column++) {
            var top = owner.pos.relative(right, column);
            var root = cells.get(top);
            var settings = NativeSegmentedDoorSettings.read(root.data);
            var rows = new ArrayList<NativeSegmentedDoorSettings>();
            var windows = new ArrayList<SegmentedWindowLayout>();
            var artwork = new ArrayList<Integer>();
            var motion = segmentMotion(root);
            double progress = motion.pose(now);
            int rotation = switch (owner.facing()) {
                case WEST -> 1;
                case SOUTH -> 2;
                case EAST -> 3;
                default -> 0;
            };
            var builder = new SegmentedPanelCollision.Builder();
            for (int row = 0; row < owner.height(); row++) {
                var at = top.below(row);
                var cell = cells.get(at);
                var part = NativeSegmentedDoorSettings.read(cell.data);
                rows.add(part);
                windows.add(layouts[(owner.height() - row - 1) * owner.width() + column]);
                artwork.add(texture(cell));
                var box = NativeSegmentedGeometry.header(owner.facing(), settings.direction, settings.position,
                    owner.height(), row, column, owner.width());
                var fixed = new ArrayList<AABB>(2);
                if (!root.open() && progress <= 0) fixed.add(NativeSegmentedGeometry.closedPanel(owner.facing(), settings.position));
                else SegmentedPanelCollision.append(builder, top.getX(), top.getY(), top.getZ(), rotation, row,
                    owner.height(), column, owner.width(), progress, settings.direction, settings.straight,
                    settings.treadPixels, settings.depthOffset());
                if (box != null) fixed.add(box);
                collision.put(at, shifted(at, fixed));
                var geometry = NativeSegmentedGeometry.snapshot(top, owner.facing(), settings.position, row, owner.height(),
                    column, owner.width(), progress, settings.direction, settings.straight, settings.treadPixels);
                var outline = geometry.header() == null ? List.of(geometry.bounds()) : List.of(geometry.bounds(), geometry.header());
                selection.put(at, outline.stream().map(piece -> piece.move(-.5, 0, -.5)).toList());
            }
            if (!builder.boxes().isEmpty()) {
                var boxes = new ArrayList<>(collision.get(top));
                for (var b : builder.boxes()) boxes.add(new AABB(b[0] - .5, b[1], b[2] - .5, b[3] - .5, b[4], b[5] - .5));
                collision.put(top, List.copyOf(boxes));
            }
            var identity = root.data.hasUUID("SegmentedIdentity") ? root.data.getUUID("SegmentedIdentity") : new UUID(0, top.asLong());
            var projection = new NativeSegmentedVisual.Motion(identity, null, motion.sequence, root.open(), progress,
                Math.max(1, root.data.getInt("SegmentedSpeed")), motion.started, motion.duration);
            var visual = new NativeSegmentedVisual(owner.width(), owner.height(), column, owner.facing(),
                root.data.getInt("SegmentedTexture"), settings, rows, windows, true, false, false, false, false, artwork);
            segments.put(top, new Segmented(visual, projection));
        }
    }

    private static int texture(Cell cell) {
        int texture = cell.data.contains(SegmentedCellArtwork.FIELD, Tag.TAG_INT)
            ? cell.data.getInt(SegmentedCellArtwork.FIELD) : cell.data.getInt("SegmentedTexture");
        return NativeSegmentedDoorEntity.validTexture(texture) ? texture : -1;
    }

    private static Motion segmentMotion(Cell cell) {
        return new Motion(cell.data.getLong("SegmentedStarted"), Math.clamp(cell.data.getInt("SegmentedDuration"), 1, 960),
            cell.data.getDouble("SegmentedFrom"), cell.open(), cell.data.getLong("SegmentedSequence"));
    }

    private static List<AABB> shifted(BlockPos pos, List<AABB> boxes) {
        return boxes.stream().map(box -> box.move(pos.getX() - .5, pos.getY(), pos.getZ() - .5)).toList();
    }

    InteractionResult interact(NativeGroundVehicle craft, BlockPos at, Player actor) {
        var selected = members.get(at);
        if (selected == null) return InteractionResult.PASS;
        if (actor.getMainHandItem().is(com.vandorlabs.neoforge.VandorLabsBootstrap.CONFIGURIZER.get()))
            return InteractionResult.FAIL;
        if (actor.isShiftKeyDown() || !actor.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        var owner = cells.get(selected.root);
        boolean manual = switch (owner.kind()) {
            case DOOR, LARGE -> {
                var settings = NativeDoorSettings.read(owner.data);
                yield settings.securityMode() == 0 && settings.door().trigger == SpaceDoorData.TRIGGER_DISABLED;
            }
            case SEGMENTED -> NativeSegmentedDoorSettings.read(owner.data).activation <= 0;
            case TRAPDOOR -> true;
        };
        if (!manual) return InteractionResult.FAIL;
        if (craft.level().isClientSide) return InteractionResult.SUCCESS;
        if (!permitted(craft, actor, selected)) return InteractionResult.FAIL;
        Group paired = owner.kind() == Kind.DOOR ? ordinaryMate(owner) : null;
        if (paired != null && !permitted(craft, actor, paired)) return InteractionResult.FAIL;
        long now = craft.level().getGameTime();
        change(selected, !owner.open(), now);
        if (paired != null) change(paired, !owner.open(), now);
        craft.level().playSound(null, BlockPos.containing(craft.toWorld(at)),
            owner.open() ? net.minecraft.sounds.SoundEvents.IRON_DOOR_CLOSE : net.minecraft.sounds.SoundEvents.IRON_DOOR_OPEN,
            net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
        return InteractionResult.CONSUME;
    }

    private static boolean permitted(NativeGroundVehicle craft, Player actor, Group group) {
        for (var part : group.parts) {
            var position = BlockPos.containing(craft.toWorld(part));
            if (!craft.level().mayInteract(actor, position) || !actor.mayUseItemAt(position, Direction.UP, actor.getMainHandItem()))
                return false;
        }
        return true;
    }

    private Group ordinaryMate(Cell owner) {
        var hinge = cells.get(owner.pos.above()).state.getValue(HINGE);
        var position = owner.pos.relative(hinge == DoorHingeSide.LEFT
            ? owner.facing().getClockWise() : owner.facing().getCounterClockWise());
        var peer = cells.get(position);
        if (!same(owner, peer) || !peer.pos.equals(peer.root()) || peer.facing() != owner.facing()
                || cells.get(position.above()).state.getValue(HINGE) == hinge) return null;
        var settings = NativeDoorSettings.read(peer.data);
        return settings.securityMode() == 0 && settings.door().trigger == SpaceDoorData.TRIGGER_DISABLED
            ? members.get(position) : null;
    }

    void tick(NativeGroundVehicle craft, NativeVehicleResources resources, long now) {
        for (var group : roots.values()) {
            var owner = cells.get(group.root);
            switch (owner.kind()) {
                case DOOR, LARGE -> {
                    var settings = NativeDoorSettings.read(owner.data);
                    if (settings.securityMode() != 0 || settings.door().trigger == SpaceDoorData.TRIGGER_DISABLED) continue;
                    boolean powered = localPower(resources, group) || channelPower(craft, resources, group);
                    change(group, SpaceDoorData.openForSignal(settings.door().trigger, powered), now);
                }
                case SEGMENTED -> {
                    int activation = NativeSegmentedDoorSettings.read(owner.data).activation;
                    if (activation == 0) continue;
                    boolean local = !owner.data.contains("SegmentedLocalRedstone") || owner.data.getBoolean("SegmentedLocalRedstone");
                    if (activation < 0 && !local && owner.channels().isEmpty()) continue;
                    boolean powered = local && localPower(resources, group) || channelPower(craft, resources, group);
                    boolean opens = activation < 0 ? !owner.data.contains("SegmentedSignalOpens")
                        || owner.data.getBoolean("SegmentedSignalOpens") : activation == 1;
                    change(group, powered == opens, now);
                }
                case TRAPDOOR -> {
                    var tile = trapEntities.get(owner.pos);
                    if (tile.trigger() == 0) continue;
                    boolean powered = localPower(resources, group) || channelPower(craft, resources, group);
                    var links = tile.links();
                    if (!links.powerKnown() || links.lastPower() != powered) {
                        for (var part : group.parts) {
                            var leaf = trapEntities.get(part);
                            leaf.installLinks(leaf.links().power(false, true, powered));
                            remember(cells.get(part));
                        }
                        change(group, tile.trigger() == 1 ? powered : !powered, now);
                    }
                }
            }
        }
        advance(now);
    }

    private boolean localPower(NativeVehicleResources resources, Group group) {
        for (var part : group.parts) if (resources.localLevel(part) > 0) return true;
        return false;
    }

    private boolean channelPower(NativeGroundVehicle craft, NativeVehicleResources resources, Group group) {
        for (var part : group.parts) {
            var cell = cells.get(part);
            if (cell.kind() == Kind.DOOR && !part.equals(cell.root())
                    || cell.kind() == Kind.LARGE && !part.equals(cell.root())) continue;
            if (resources.channelLevel(craft, part, cell.channels()) > 0) return true;
        }
        return false;
    }

    private void change(Group group, boolean open, long now) {
        var owner = cells.get(group.root);
        if (owner.open() == open && group.parts.stream().allMatch(part -> cells.get(part).open() == open)) return;
        int duration = 1;
        double from = owner.open() ? 1 : 0;
        long sequence = updates.containsKey(group.root) ? updates.get(group.root).sequence + 1 : 1;
        if (owner.kind() == Kind.SEGMENTED) {
            var before = segmentMotion(owner);
            from = before.pose(now);
            sequence = Math.max(sequence, before.sequence + 1);
            var settings = NativeSegmentedDoorSettings.read(owner.data);
            int span = settings.direction < 2 ? owner.height() : owner.width();
            int speed = Math.clamp(owner.data.getInt("SegmentedSpeed"), 5, 30);
            duration = Math.max(1, (int) Math.ceil(span * speed * Math.abs((open ? 1 : 0) - from)));
        } else if (irises.containsKey(group.root)) {
            var settings = NativeDoorSettings.read(owner.data);
            duration = open ? settings.openingTicks(owner.kind() == Kind.LARGE) : settings.closingTicks(owner.kind() == Kind.LARGE);
            irisStep(owner, settings, now);
        }
        var motion = new Motion(now, duration, from, open, sequence);
        apply(group, motion, now, true);
        updates.put(group.root, motion);
        revision++;
    }

    private void apply(Group group, Motion motion, long now, boolean record) {
        var owner = cells.get(group.root);
        for (var part : group.parts) {
            var cell = cells.get(part);
            var state = cell.state;
            var data = cell.data;
            if (owner.kind() == Kind.SEGMENTED) {
                data = data.copy();
                data.putBoolean("SegmentedOpen", motion.open);
                data.putDouble("SegmentedFrom", motion.from);
                data.putLong("SegmentedStarted", motion.started);
                data.putInt("SegmentedDuration", motion.duration);
                data.putLong("SegmentedSequence", motion.sequence);
                data.remove("SegmentedMotion");
            } else {
                state = state.setValue(OPEN, motion.open);
                if (owner.kind() == Kind.TRAPDOOR) trapEntities.get(part).installOpen(motion.open);
            }
            var next = new Cell(part, state, data);
            cells.put(part, next);
            if (record) remember(next);
        }
        if (owner.kind() == Kind.SEGMENTED || irises.containsKey(group.root)) moving.put(group.root, motion);
        refresh(group, now);
        collisionView = Map.copyOf(collision);
    }

    void advance(long now) {
        if (moving.isEmpty()) return;
        for (var iterator = moving.entrySet().iterator(); iterator.hasNext();) {
            var entry = iterator.next();
            refresh(roots.get(entry.getKey()), now);
            if (now >= entry.getValue().started + entry.getValue().duration) iterator.remove();
        }
        collisionView = Map.copyOf(collision);
    }

    boolean contains(BlockPos at) { return members.containsKey(at); }
    long revision() { return revision; }

    CompoundTag publicData() {
        var tag = new CompoundTag();
        var rows = new ListTag();
        for (var entry : updates.entrySet()) {
            var value = entry.getValue();
            var row = new CompoundTag();
            row.putLong("Root", entry.getKey().asLong());
            row.putLong("Started", value.started);
            row.putInt("Duration", value.duration);
            row.putDouble("From", value.from);
            row.putBoolean("Open", value.open);
            row.putLong("Sequence", value.sequence);
            rows.add(row);
        }
        tag.put("Doors", rows);
        return tag;
    }

    void receive(CompoundTag tag, long now) {
        var rows = tag.getList("Doors", Tag.TAG_COMPOUND);
        if (rows.size() > roots.size()) return;
        for (var element : rows) {
            var row = (CompoundTag) element;
            var at = BlockPos.of(row.getLong("Root"));
            var group = roots.get(at);
            if (group == null) continue;
            var prior = updates.get(at);
            long sequence = row.getLong("Sequence");
            int duration = row.getInt("Duration");
            double from = row.getDouble("From");
            if (sequence <= 0 || prior != null && sequence <= prior.sequence
                    || duration < 1 || duration > 960 || !Double.isFinite(from) || from < 0 || from > 1) continue;
            var next = new Motion(row.getLong("Started"), duration, from, row.getBoolean("Open"), sequence);
            apply(group, next, now, false);
            updates.put(at, next);
        }
    }

    private void remember(Cell cell) {
        var data = cell.data;
        if (cell.kind() == Kind.TRAPDOOR) {
            data = data.copy();
            trapEntities.get(cell.pos).links().write(data);
        }
        saved.put(cell.pos, new NativeRawCell(cell.pos, cell.state, data, NativeVehicleStructure.LIMITS.tileBytes()));
        saveInput = null;
    }

    NativeTransferSnapshot snapshot(NativeTransferSnapshot source) {
        if (source == null || saved.isEmpty()) return source;
        if (saveInput != source) {
            saveOutput = new NativeTransferSnapshot(source.cells().stream()
                .map(cell -> saved.getOrDefault(cell.pos, cell)).toList(), NativeVehicleStructure.LIMITS);
            saveInput = source;
        }
        return saveOutput;
    }

    java.util.function.Supplier<Map<BlockPos, List<AABB>>> collisionWith(
            java.util.function.Supplier<Map<BlockPos, List<AABB>>> other) {
        if (cells.isEmpty()) return other;
        return new java.util.function.Supplier<>() {
            private Map<BlockPos, List<AABB>> lastOther, lastOwn, merged;
            public Map<BlockPos, List<AABB>> get() {
                var next = other.get();
                if (lastOther != next || lastOwn != collisionView) {
                    lastOther = next;
                    lastOwn = collisionView;
                    merged = combine(next, collisionView);
                }
                return merged;
            }
        };
    }

    private static Map<BlockPos, List<AABB>> combine(Map<BlockPos, List<AABB>> first, Map<BlockPos, List<AABB>> second) {
        if (first.isEmpty()) return second;
        if (second.isEmpty()) return first;
        var result = new HashMap<>(first);
        result.putAll(second);
        return Map.copyOf(result);
    }

    Map<BlockPos, List<AABB>> collision() { return collisionView; }
    Map<BlockPos, List<AABB>> selection() { return selection; }
    public Door door(BlockPos pos) { return doors.get(pos); }
    public Segmented segmented(BlockPos pos) { return segments.get(pos); }
    public NativeTrapdoorVisual trapdoor(BlockPos pos) { return trapdoors.get(pos); }
}
