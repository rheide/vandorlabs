package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.canopy.NativeCanopyBlock;
import com.vandorlabs.neoforge.canopy.NativeCanopyEntity;
import com.vandorlabs.neoforge.canopy.NativeCanopyFootprint;
import com.vandorlabs.neoforge.canopy.NativeCanopyGeometry;
import com.vandorlabs.neoforge.canopy.NativeCanopyLinks;
import com.vandorlabs.neoforge.canopy.NativeCanopyModels;
import com.vandorlabs.neoforge.canopy.NativeCanopyRenderSnapshot;
import com.vandorlabs.neoforge.canopy.NativeCanopySettings;
import com.vandorlabs.neoforge.seating.NativeSeatBackrests;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.persistence.CanopyFootprintData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Linked canopy constituents and their separately owned helpers stay intact inside a carried snapshot. */
public final class NativeVehicleCanopies {
    private static final String DRAW = "NativeVehicleCanopyDraw";
    private static final int MAX_SHAPES = 8192;

    public record Visual(NativeCanopyRenderSnapshot canopy, float progress) {}
    private record Cell(BlockPos pos, BlockState state, NativeCanopyBlock block, NativeCanopyLinks links, NativeCanopySettings settings) {
        Direction facing() { return state.getValue(NativeCanopyBlock.FACING); }
        boolean helper() { return links.anchor() != null && !links.anchor().equals(pos); }
        boolean draws() { return !helper() && (links.pair() == null || links.pair().equals(pos)); }
        List<BlockPos> footprint() { return NativeCanopyFootprint.cells(block.kind(), pos, facing(), settings, links); }
    }

    private NativeVehicleCanopies() {}

    public static boolean block(BlockState state) { return state.getBlock() instanceof NativeCanopyBlock; }

    static boolean sharesPilotUpper(BlockState seat, BlockState upper) {
        return seat.getBlock() instanceof NativeSeatBlock block && block.kind == NativeSeatKind.PILOT
                && !seat.getValue(NativeSeatBlock.UPPER) && upper.getBlock() instanceof NativeCanopyBlock canopy
                && NativeSeatBackrests.supports(canopy.kind());
    }

    private static Cell read(BlockPos pos, BlockState state, CompoundTag raw) {
        if (!(state.getBlock() instanceof NativeCanopyBlock canopy) || raw == null || raw.contains(NativeCanopyEntity.RECOVERY)
                || raw.getBoolean(NativeCanopyEntity.UNINITIALIZED)) throw new IllegalArgumentException("Missing carried canopy data");
        if (raw.contains("CanopyFootprint") && (!raw.contains("CanopyFootprint", Tag.TAG_INT_ARRAY)
                || CanopyFootprintData.decode(raw.getIntArray("CanopyFootprint")) == null))
            throw new IllegalArgumentException("Invalid canopy footprint offsets");
        if (raw.contains("CanopyReleasedHelpers") && !raw.contains("CanopyReleasedHelpers", Tag.TAG_INT_ARRAY))
            throw new IllegalArgumentException("Invalid canopy release indices");
        var links = NativeCanopyLinks.read(raw, pos);
        var cell = new Cell(pos, state, canopy, links, NativeCanopySettings.read(raw));
        if (!cell.helper()) {
            var footprint = cell.footprint();
            if (!footprint.contains(pos) || footprint.size() > NativeVehicleStructure.LIMITS.cells()
                    || java.util.Arrays.stream(raw.getIntArray("CanopyReleasedHelpers"))
                            .anyMatch(index -> index < 0 || index >= footprint.size() || footprint.get(index).equals(pos)))
                throw new IllegalArgumentException("Invalid canopy reservation set");
        }
        return cell;
    }

    static boolean helper(NativeRawCell cell) { return block(cell.state) && read(cell.pos, cell.state, cell.tile()).helper(); }

    static List<BlockPos> links(NativeRawCell raw, boolean capture) {
        if (!block(raw.state)) return List.of();
        var cell = read(raw.pos, raw.state, raw.tile());
        var links = cell.links;
        if (cell.helper()) return List.of(links.anchor());
        if (capture && cell.draws() && (links.waiting() || links.progress() != (links.open() ? 1 : 0)))
            throw new IllegalArgumentException("Wait for the canopy to settle before assembly");
        var result = new LinkedHashSet<>(NativeCanopyFootprint.reserved(cell.footprint(), links.released()));
        if (links.pair() != null) {
            if (cell.draws()) for (int i = 1; i < links.joinedWidth(); i++) result.add(cell.pos.relative(cell.facing().getClockWise(), i));
            else result.add(links.pair());
        }
        result.remove(cell.pos);
        return List.copyOf(result);
    }

    static void validate(Map<BlockPos, NativeRawCell> hull) {
        var canopies = new HashMap<BlockPos, Cell>();
        for (var raw : hull.values()) if (block(raw.state)) canopies.put(raw.pos, read(raw.pos, raw.state, raw.tile()));
        for (var cell : canopies.values()) {
            if (cell.helper()) {
                var parent = canopies.get(cell.links.anchor());
                if (!same(cell, parent) || parent.helper()
                        || !NativeCanopyFootprint.reserved(parent.footprint(), parent.links.released()).contains(cell.pos))
                    throw new IllegalArgumentException("Canopy helper has no matching captured root");
                continue;
            }
            if (cell.links.pair() != null) {
                var root = canopies.get(cell.links.pair());
                if (!(cell.block.kind().equals("canopy") || cell.block.kind().equals("long_canopy"))
                        || !same(cell, root) || !root.draws() || root.links.pair() == null
                        || root.links.joinedWidth() != cell.links.joinedWidth()
                        || !validatePair(canopies, root, cell)) throw new IllegalArgumentException("Incomplete joined canopy");
            }
            for (var part : NativeCanopyFootprint.reserved(cell.footprint(), cell.links.released())) {
                if (part.equals(cell.pos)) continue;
                var helper = canopies.get(part);
                if (same(cell, helper) && cell.pos.equals(helper.links.anchor())) continue;
                var shared = hull.get(part);
                if (shared == null || !NativeSeatBackrests.supports(cell.block.kind()) || !(shared.state.getBlock() instanceof NativeSeatBlock seat)
                        || seat.kind != NativeSeatKind.PILOT || !shared.state.getValue(NativeSeatBlock.UPPER))
                    throw new IllegalArgumentException("Include each canopy reservation in the vehicle");
            }
        }
    }

    private static boolean same(Cell source, Cell other) {
        return other != null && source.block == other.block && source.facing() == other.facing();
    }

    private static boolean validatePair(Map<BlockPos, Cell> canopies, Cell root, Cell member) {
        boolean found = false;
        for (int i = 0; i < root.links.joinedWidth(); i++) {
            var cell = canopies.get(root.pos.relative(root.facing().getClockWise(), i));
            if (!same(root, cell) || cell.helper() || !root.pos.equals(cell.links.pair())
                    || cell.links.joinedWidth() != root.links.joinedWidth()) return false;
            found |= cell == member;
        }
        return found;
    }

    static void canonicalizeHelper(CompoundTag tag) {
        if (!tag.getString("id").equals("vandorlabs:canopy")) return;
        var pos = new BlockPos(tag.getInt("x"), tag.getInt("y"), tag.getInt("z"));
        var anchor = NativeCanopyLinks.read(tag, pos).anchor();
        // Helpers serialize their owner's rendering width, which changes as the owner is detached or staged.
        if (anchor != null && !anchor.equals(pos)) tag.remove("CanopyWidth");
    }

    static void translate(NativeRawCell raw, CompoundTag tag, BlockPos target, Rotation rotation) {
        var old = NativeCanopyLinks.read(tag, raw.pos);
        var moved = new NativeCanopyLinks(position(old.anchor(), raw.pos, target, rotation),
                position(old.pair(), raw.pos, target, rotation), old.joinedWidth(), old.centered(), old.hollow(),
                old.footprint() == null ? null : old.footprint().stream().map(p -> position(p, raw.pos, target, rotation)).toList(),
                old.released(), old.waiting(), old.open(), old.progress(), old.powerKnown(), old.lastPower(), old.lastPolarity());
        int width = tag.contains("CanopyWidth", Tag.TAG_INT) ? tag.getInt("CanopyWidth")
                : NativeCanopyModels.builtin().dimensions(((NativeCanopyBlock)raw.state.getBlock()).kind()).width();
        moved.write(tag, target, tag.getInt("CanopyMask"), tag.getInt("CanopyRoofMask"), width);
    }

    private static BlockPos position(BlockPos value, BlockPos source, BlockPos target, Rotation rotation) {
        return value == null ? null : target.offset(value.subtract(source).rotate(rotation));
    }

    /** Moving render data has no ownership pointers or private settings such as receive channels. */
    static CompoundTag project(BlockState state, CompoundTag raw) {
        var canopy = (NativeCanopyBlock) state.getBlock();
        boolean draws;
        if (raw.contains(DRAW, Tag.TAG_BYTE) && !raw.contains("x") && !raw.contains("y") && !raw.contains("z")) {
            draws = raw.getBoolean(DRAW);
        } else {
            var pos = new BlockPos(raw.getInt("x"), raw.getInt("y"), raw.getInt("z"));
            draws = read(pos, state, raw).draws();
        }
        var tag = new CompoundTag();
        tag.putBoolean(DRAW, draws);
        if (!draws) return tag;
        int width = raw.contains("CanopyWidth", Tag.TAG_INT) ? raw.getInt("CanopyWidth")
                : NativeCanopyModels.builtin().dimensions(canopy.kind()).width();
        int mask = raw.getInt("CanopyMask") & 15;
        int roof = raw.contains("CanopyRoofMask", Tag.TAG_INT) ? raw.getInt("CanopyRoofMask") & mask : mask;
        float progress = raw.getFloat("Progress");
        if (!Float.isFinite(progress) || progress < 0 || progress > 1) throw new IllegalArgumentException("Invalid canopy visual progress");
        var settings = NativeCanopySettings.read(raw);
        settings.write(tag);
        tag.remove("CanopyChannels");
        tag.putInt("CanopyWidth", width);
        tag.putInt("CanopyMask", mask);
        tag.putInt("CanopyRoofMask", roof);
        tag.putFloat("Progress", progress);
        tag.putBoolean("CenteredPlacement", raw.getBoolean("CenteredPlacement"));
        visual(state, tag);
        return tag;
    }

    static Visual visual(BlockState state, CompoundTag appearance) {
        if (!appearance.getBoolean(DRAW)) return null;
        var block = (NativeCanopyBlock) state.getBlock();
        int width = appearance.getInt("CanopyWidth");
        var visual = new NativeCanopyRenderSnapshot(block.kind(), state.getValue(NativeCanopyBlock.FACING).get3DDataValue(), width,
                appearance.getInt("CanopyMask"), appearance.getInt("CanopyRoofMask"), appearance.getBoolean("CenteredPlacement"),
                NativeCanopySettings.read(appearance));
        return new Visual(visual, appearance.getFloat("Progress"));
    }

    static Map<BlockPos, Visual> owners(NativeTransferSnapshot snapshot) {
        var result = new HashMap<BlockPos, Visual>();
        for (var cell : snapshot.cells()) if (block(cell.state)) {
            var appearance = project(cell.state, cell.tile());
            var visual = visual(cell.state, appearance);
            if (visual != null) result.put(cell.pos, visual);
        }
        return result;
    }

    static Map<BlockPos, List<AABB>> ownedCollision(Map<BlockPos, Visual> owners) {
        if (owners.isEmpty()) return Map.of();
        var cache = new NativeCanopyGeometry.Cache(0);
        var collision = new HashMap<BlockPos, List<AABB>>();
        int count = 0;
        for (var entry : owners.entrySet()) {
            var pos = entry.getKey();
            var visual = entry.getValue();
            var shape = cache.prepare(visual.canopy, visual.progress, pos.getX(), pos.getY(), pos.getZ());
            count += shape.boxes().size();
            if (count > MAX_SHAPES) throw new IllegalArgumentException("Carried canopy collision shape limit");
            collision.put(pos, shape.boxes().stream().map(box -> box.move(-.5, 0, -.5)).toList());
        }
        return Map.copyOf(collision);
    }

    static List<AABB> collision(Map<BlockPos, Visual> owners) {
        return ownedCollision(owners).values().stream().flatMap(List::stream).toList();
    }

    static void requireClearParking(ServerLevel world, NativeTransferSnapshot placed) {
        var owners = owners(placed);
        if (owners.isEmpty()) return;
        for (var box : collision(owners)) {
            var volume = box.move(.5, 0, .5).deflate(1e-6);
            for (var at : BlockPos.betweenClosed(BlockPos.containing(volume.minX, volume.minY, volume.minZ),
                    BlockPos.containing(volume.maxX, volume.maxY, volume.maxZ))) NativeVehicleScan.requireLoaded(world, at);
            if (world.getBlockCollisions(null, volume).iterator().hasNext())
                throw new IllegalArgumentException("Parking is obstructed by terrain in the canopy overhang");
        }
    }
}
