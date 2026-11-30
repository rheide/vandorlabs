package com.vandorlabs.neoforge.seating;

import com.vandorlabs.persistence.ChairSettings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The portable shape and appearance of a native pilot station, including each reserved cell. */
public final class NativeCarriedSeat {
    public static boolean supports(BlockState state) {
        return state != null && state.getBlock() instanceof NativeSeatBlock block
                && (block.kind == NativeSeatKind.PILOT || block.kind == NativeSeatKind.ADVANCED);
    }

    public static boolean pilot(BlockState state) {
        return supports(state) && !NativeSeatBlock.proxy(state);
    }

    public static List<BlockPos> cells(BlockPos pos, BlockState state) {
        if (!supports(state)) return List.of();
        var root = NativeSeatBlock.lower(state, pos);
        if (!(state.getBlock() instanceof NativeAdvancedChairBlock assembly)) return List.of(root, root.above());
        var facing = state.getValue(NativeSeatBlock.FACING);
        var result = new ArrayList<BlockPos>(assembly.cells());
        for (int part = 0; part < assembly.cells(); part++) result.add(root.offset(assembly.offset(part, facing)));
        return List.copyOf(result);
    }

    public static boolean sameAssembly(BlockPos first, BlockState a, BlockPos second, BlockState b) {
        if (!b.is(a.getBlock()) || a.getValue(NativeSeatBlock.FACING) != b.getValue(NativeSeatBlock.FACING)
                || !NativeSeatBlock.lower(a, first).equals(NativeSeatBlock.lower(b, second))) return false;
        if (!(a.getBlock() instanceof NativeAdvancedChairBlock assembly))
            return a.getValue(NativeSeatBlock.UPPER) != b.getValue(NativeSeatBlock.UPPER);
        int firstPart = assembly.partIndex(a), secondPart = assembly.partIndex(b);
        return firstPart != secondPart && assembly.stateFor(a, firstPart) == a && assembly.stateFor(a, secondPart) == b;
    }

    public static boolean carries(NativeChairEntity tile) {
        return supports(tile.getBlockState()) && !tile.inert()
                && (tile.kind() == NativeSeatKind.PILOT || !NativeSeatBlock.proxy(tile.getBlockState()) || tile.proxyShareable());
    }

    public static Vec3 cushion(BlockState state, CompoundTag data) {
        int height = pilotHeight(data);
        var block = (NativeSeatBlock) state.getBlock();
        return block.kind == NativeSeatKind.ADVANCED
                ? NativeAdvancedChairGeometry.cushion(state.getValue(NativeSeatBlock.FACING), height)
                : new Vec3(.5, ChairSettings.pilotCushion(height), .5);
    }

    public static List<AABB> collision(BlockState state, CompoundTag owner) {
        if (state.getBlock() instanceof NativeAdvancedChairBlock assembly && assembly.kind == NativeSeatKind.ADVANCED)
            return NativeAdvancedChairGeometry.shape(state.getValue(NativeSeatBlock.FACING),
                    pilotHeight(owner), assembly.partIndex(state)).toAabbs();
        return null;
    }

    private static int pilotHeight(CompoundTag data) {
        return data == null ? 0 : ChairSettings.pilotHeight(data.getInt(ChairSettings.PILOT_HEIGHT));
    }

    public static CompoundTag appearance(BlockState state, CompoundTag raw) {
        var out = new CompoundTag();
        if (NativeSeatBlock.proxy(state)) return out;
        if (raw.contains(ChairSettings.PILOT_HEIGHT, Tag.TAG_INT)) out.putInt(ChairSettings.PILOT_HEIGHT, pilotHeight(raw));
        if (((NativeSeatBlock) state.getBlock()).kind != NativeSeatKind.ADVANCED) return out;
        var controls = new ListTag();
        for (var entry : raw.getList("CockpitControls", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            String id = row.getString("Id");
            if (!id.equals("slider_left") && !id.equals("slider_right")) continue;
            var visible = new CompoundTag();
            visible.putString("Id", id);
            visible.putInt("Level", Math.clamp(row.getInt("Level"), 0, 15));
            controls.add(visible);
        }
        if (!controls.isEmpty()) out.put("CockpitControls", controls);
        return out;
    }

    private NativeCarriedSeat() {}
}
