package com.vandorlabs.neoforge.gear;

import com.vandorlabs.neoforge.transfer.NativeRawCell;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Read-only bridge from the native Arm's durable ownership to a vehicle transfer recipe. */
public final class NativeCarriedArmOwnership {
    public static final String PAYLOAD = "NativeGearPayload";
    public static final String SECTIONS = "NativeGearStoredSections";

    private NativeCarriedArmOwnership() {}

    public static NativeGearEntity detached(NativeRawCell cell, HolderLookup.Provider registries) {
        if (!(cell.state.getBlock() instanceof NativeGearBlock block)
            || !(block.newBlockEntity(cell.pos, cell.state) instanceof NativeGearEntity gear)) {
            throw new IllegalArgumentException("Missing carried Arm factory");
        }
        gear.loadWithComponents(cell.tile(), registries);
        if (gear.inert() || !gear.controller() || !gear.canTransferResources()) {
            throw new IllegalArgumentException("Invalid native carried Arm owner");
        }
        return gear;
    }

    /** Stage a terrain cell known to belong to a native Arm recipe. */
    public static BlockEntity stagePayload(ServerLevel world, NativeRawCell raw) {
        requirePayloadState(raw.state);
        var cell = new NativeGearSnapshot.Cell(raw.pos, raw.state, raw.tile());
        var tile = NativeGearSnapshot.stage(world.registryAccess(), cell, false);
        if (tile != null) tile.setLevel(world);
        return tile;
    }

    public static List<BlockPos> nativePayloadCells(NativeGearEntity gear) {
        var payload = gear.payload();
        return payload != null && payload.materialized() ? payload.cells().stream().map(cell -> cell.pos).toList() : List.of();
    }

    public static List<NativeRawCell> hidden(NativeGearEntity gear, int tileBytes) {
        return gear.sections() == null ? List.of() : gear.sections().cells().stream().map(cell -> raw(cell, tileBytes)).toList();
    }

    public static List<NativeRawCell> captured(NativeGearEntity gear, int tileBytes) {
        var payload = gear.payload();
        if (payload == null || payload.materialized()) return List.of();
        return payload.cells().stream().map(cell -> raw(cell, tileBytes)).toList();
    }

    public static List<BlockPos> endpointSupportCells(NativeGearEntity gear) {
        if (gear.mode() == com.vandorlabs.gear.core.GearMotion.Mode.STATIC
            || gear.progress() != 0 && gear.progress() != 1) return List.of();
        var frame = NativeGearPayload.frame(gear, gear.progress());
        try {
            return gear.columns().stream().map(column -> {
                var at = gear.getBlockPos().offset(column).relative(gear.mount(), gear.assembly().columnHeight());
                return NativeGearPayloadService.nativeCell(gear, at, frame);
            }).toList();
        } catch (IllegalArgumentException fractional) {
            return List.of();
        }
    }

    public static Set<BlockPos> joinedPlatform(NativeGearEntity gear, Predicate<BlockPos> occupied) {
        var frame = NativeGearPayload.frame(gear, gear.progress());
        try {
            return NativeGearJoined.platform(gear, at -> NativeGearPayloadService.nativeCell(gear, at, frame), occupied);
        } catch (IllegalArgumentException fractional) {
            return Set.of();
        }
    }

    private static void requirePayloadState(BlockState state) {
        if (state.getBlock() instanceof FallingBlock || state.getBlock() instanceof TntBlock
            || !state.getFluidState().isEmpty() || state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 0)
            throw new IllegalArgumentException("Unsupported dynamic Arm attachment");
    }

    public static CompoundTag capture(NativeGearEntity gear, List<NativeRawCell> selected, HolderLookup.Provider registries) {
        var prior = gear.payload();
        if (prior != null && !prior.materialized()) throw new IllegalArgumentException("Arm already owns a captured attachment");
        var tag = gear.saveWithFullMetadata(registries);
        if (selected.isEmpty()) {
            tag.remove(PAYLOAD);
            tag.remove(NativeGearEntity.PARKING_HOLD);
            return tag;
        }
        var cells = new ArrayList<NativeGearSnapshot.Cell>(selected.size());
        var shapes = new ArrayList<List<AABB>>(selected.size());
        for (var raw : selected) {
            requirePayloadState(raw.state);
            var tile = raw.tile();
            if (tile != null && (!tile.contains("x") || tile.getInt("x") != raw.pos.getX()
                || !tile.contains("y") || tile.getInt("y") != raw.pos.getY()
                || !tile.contains("z") || tile.getInt("z") != raw.pos.getZ())) {
                throw new IllegalArgumentException("Carried attachment tile coordinates differ from its cell");
            }
            var cell = new NativeGearSnapshot.Cell(raw.pos, raw.state, tile);
            NativeGearSnapshot.stage(registries, cell, false);
            var boxes = raw.state.getCollisionShape(EmptyBlockGetter.INSTANCE, raw.pos).toAabbs();
            if (prior != null) {
                for (int i = 0; i < prior.size(); i++) {
                    var template = prior.cells().get(i);
                    if (!template.pos.equals(raw.pos)) continue;
                    if (template.state == raw.state) boxes = prior.shapes(i);
                    break;
                }
            }
            cells.add(cell);
            shapes.add(boxes.isEmpty() ? List.of(new AABB(0, 0, 0, 1, 1, 1)) : boxes);
        }
        var payload = new NativeGearPayload(prior == null ? gear.identity() : prior.id(), cells, shapes,
            gear.progress(), false, NativeGearPayload.frame(gear, gear.progress()));
        NativeGearBuilderCapture.checkStroke(gear, payload);
        payload.view(gear.getBlockPos(), registries);
        tag.put(PAYLOAD, payload.write());
        return tag;
    }

    public static List<NativeRawCell> endpoint(NativeGearEntity gear, int tileBytes) {
        var payload = gear.payload();
        if (payload == null || payload.materialized()) return List.of();
        try {
            return payload.endpoint(gear, gear.progress()).stream().map(cell -> raw(cell, tileBytes)).toList();
        } catch (IllegalArgumentException fractional) {
            return List.of();
        }
    }

    /** Builds the final parked owner and its preceding native endpoint images. */
    public static CompoundTag parked(NativeGearEntity gear, List<NativeRawCell> endpoint,
                                     List<NativeRawCell> hidden, HolderLookup.Provider registries) {
        var tag = gear.saveWithFullMetadata(registries);
        if (!endpoint.isEmpty()) {
            var payload = gear.payload();
            var blocks = endpoint.stream().map(cell -> new NativeGearSnapshot.Cell(cell.pos, cell.state, cell.tile())).toList();
            tag.put(PAYLOAD, payload.materialized(gear, gear.progress(), blocks).write());
            if (gear.progress() != (gear.target() ? 1 : 0)) {
                tag.putBoolean(NativeGearEntity.PARKING_HOLD, true);
                tag.putBoolean("GearSignalKnown", false);
            }
        }
        if (hidden.isEmpty()) tag.remove(SECTIONS);
        else {
            var sections = new NativeGearStoredSections(hidden.stream()
                .map(cell -> new NativeGearSnapshot.Cell(cell.pos, cell.state, cell.tile(), true)).toList());
            tag.put(SECTIONS, sections.write(gear.identity()));
        }
        return tag;
    }

    /** Native payload and hidden sections store absolute coordinates inside the root tile. */
    public static void rebase(NativeGearEntity prior, CompoundTag nextTag, NativeRawCell nextRoot,
                              Rotation rotation, HolderLookup.Provider registries, int tileBytes,
                              Function<NativeRawCell, NativeRawCell> move) {
        var payload = prior.payload();
        if (payload != null) {
            var reference = payload.reference();
            int quarter = switch (rotation) {
                case NONE -> 0;
                case CLOCKWISE_90 -> 1;
                case CLOCKWISE_180 -> 2;
                case COUNTERCLOCKWISE_90 -> 3;
            };
            if (rotation != Rotation.NONE) {
                var rootTag = nextTag.copy();
                rootTag.remove(PAYLOAD);
                rootTag.remove(SECTIONS);
                var owner = detached(new NativeRawCell(nextRoot.pos, nextRoot.state, rootTag, tileBytes), registries);
                var yaw = yaw(rotation);
                var oldFrame = NativeGearPayload.frame(prior, payload.capturePhase());
                var nextFrame = NativeGearPayload.frame(owner, payload.capturePhase());
                reference = yaw.compose(reference).compose(oldFrame.inverse()).compose(yaw.inverse()).compose(nextFrame);
            }
            var cells = new ArrayList<NativeGearSnapshot.Cell>();
            var shapes = new ArrayList<List<AABB>>();
            for (int i = 0; i < payload.size(); i++) {
                var next = move.apply(raw(payload.cells().get(i), tileBytes));
                cells.add(new NativeGearSnapshot.Cell(next.pos, next.state, next.tile()));
                shapes.add(quarter == 0 ? payload.shapes(i) : payload.shapes(i).stream()
                    .map(box -> NativeGearGeometry.yaw(box, quarter)).toList());
            }
            nextTag.put(PAYLOAD, new NativeGearPayload(payload.id(), cells, shapes, payload.capturePhase(),
                payload.materialized(), reference).write());
        }
        if (prior.sections() != null) {
            var cells = prior.sections().cells().stream().map(cell -> move.apply(raw(cell, tileBytes)))
                .map(cell -> new NativeGearSnapshot.Cell(cell.pos, cell.state, cell.tile(), true)).toList();
            nextTag.put(SECTIONS, new NativeGearStoredSections(cells).write(prior.identity()));
        }
    }

    private static NativeGearPayload.Transform yaw(Rotation rotation) {
        var x = Vec3.atLowerCornerOf(rotation.rotate(Direction.EAST).getNormal());
        var z = Vec3.atLowerCornerOf(rotation.rotate(Direction.SOUTH).getNormal());
        return new NativeGearPayload.Transform(x.x, 0, z.x, 0, 1, 0, x.z, 0, z.z,
            (1 - x.x - z.x) / 2, 0, (1 - x.z - z.z) / 2);
    }

    private static NativeRawCell raw(NativeGearSnapshot.Cell cell, int maximumTileBytes) {
        return new NativeRawCell(cell.pos, cell.state, cell.tile(), maximumTileBytes);
    }
}
