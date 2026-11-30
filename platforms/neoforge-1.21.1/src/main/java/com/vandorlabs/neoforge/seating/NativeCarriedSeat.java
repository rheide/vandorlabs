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

/** The portable shape and appearance of a native vehicle seat, including each reserved cell. */
public final class NativeCarriedSeat {
    public static boolean supports(BlockState state) {
        return state != null && state.getBlock() instanceof NativeSeatBlock block
                && (block.kind == NativeSeatKind.CHAIR || block.kind == NativeSeatKind.PILOT || block.kind == NativeSeatKind.ADVANCED || block.kind == NativeSeatKind.COCKPIT);
    }

    public static boolean root(BlockState state) {
        return supports(state) && !NativeSeatBlock.proxy(state);
    }

    public static boolean pilot(BlockState state) {
        return root(state) && ((NativeSeatBlock) state.getBlock()).kind != NativeSeatKind.CHAIR;
    }

    public static List<BlockPos> cells(BlockPos pos, BlockState state) {return cells(pos,state,null);}

    public static List<BlockPos> cells(BlockPos pos, BlockState state, CompoundTag owner) {
        if (!supports(state)) return List.of();
        var root = NativeSeatBlock.lower(state, pos);
        if (!(state.getBlock() instanceof NativeAdvancedChairBlock assembly)) return List.of(root, root.above());
        var facing = state.getValue(NativeSeatBlock.FACING);
        int count=assembly.kind==NativeSeatKind.COCKPIT&&withdrawn(owner)?assembly.ownedCells():assembly.cells();
        var result = new ArrayList<BlockPos>(count);
        for (int part = 0; part < count; part++) result.add(root.offset(assembly.offset(part, facing)));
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
        if (!supports(tile.getBlockState()) || tile.inert()) return false;
        if (NativeSeatBlock.proxy(tile.getBlockState())) return tile.kind()==NativeSeatKind.PILOT||tile.proxyShareable();
        return tile.kind()!=NativeSeatKind.COCKPIT||tile.getLevel()==null
                ||!tile.lift().moving(tile.getLevel().getGameTime())&&!tile.slideTimeline().moving(tile.getLevel().getGameTime());
    }

    public static boolean cockpit(BlockState state) {
        return state.getBlock() instanceof NativeCockpitBlock && !NativeSeatBlock.proxy(state);
    }

    /** A written Cockpit may be constructed in a world with an earlier game clock. */
    public static void settleCopiedPose(CompoundTag saved) {
        for (String key : List.of(NativeCockpitLift.KEY, NativeCockpitLift.SEAT_KEY)) {
            if (!saved.contains(key)) continue;
            var motion = NativeCockpitLift.read(saved, key);
            new NativeCockpitLift(motion.retracted(), motion.retracted() ? 1 : 0, 0, motion.revision()).write(saved, key);
        }
    }

    public static double monitorPosition(CompoundTag owner) {
        return owner != null && NativeCockpitLift.read(owner).retracted() ? 1 : 0;
    }

    public static boolean rearReservation(BlockState state) {
        return state.getBlock() instanceof NativeCockpitBlock cockpit&&cockpit.partIndex(state)>=cockpit.cells();
    }

    public static boolean withdrawn(CompoundTag owner) {
        return owner!=null&&NativeCockpitLift.read(owner,NativeCockpitLift.SEAT_KEY).retracted();
    }

    public static Vec3 cushion(BlockState state, CompoundTag data) {
        int height = pilotHeight(data);
        var block = (NativeSeatBlock) state.getBlock();
        var facing=state.getValue(NativeSeatBlock.FACING);
        return switch(block.kind){
            case CHAIR -> new Vec3(.5, ChairSettings.cushion(style(data), height(data)), .5);
            case ADVANCED -> NativeAdvancedChairGeometry.cushion(facing,height);
            case COCKPIT -> NativeCockpitGeometry.cushion(facing,withdrawn(data)?1:0);
            default -> new Vec3(.5,ChairSettings.pilotCushion(height),.5);
        };
    }

    public static List<AABB> collision(BlockState state, CompoundTag owner) {
        if (state.getBlock() instanceof NativeAdvancedChairBlock assembly && assembly.kind == NativeSeatKind.ADVANCED)
            return NativeAdvancedChairGeometry.shape(state.getValue(NativeSeatBlock.FACING),
                    pilotHeight(owner), assembly.partIndex(state)).toAabbs();
        if(state.getBlock() instanceof NativeCockpitBlock cockpit)
            return NativeCockpitGeometry.shape(cockpit.partIndex(state),state.getValue(NativeSeatBlock.FACING),
                    NativeCockpitLift.read(owner).retracted()?1:0,withdrawn(owner)?1:0).toAabbs();
        if (state.getBlock() instanceof NativeSeatBlock block && block.kind == NativeSeatKind.CHAIR
                && state.getValue(NativeSeatBlock.UPPER))
            return List.of(new AABB(0, 0, 0, 1, ChairSettings.back(style(owner), height(owner)) - 1, 1));
        return null;
    }

    private static int style(CompoundTag data) {
        return data == null ? 0 : ChairSettings.style(data.getInt(ChairSettings.STYLE));
    }

    private static int height(CompoundTag data) {
        return ChairSettings.height(data != null && data.contains(ChairSettings.HEIGHT, Tag.TAG_INT),
                data == null ? 0 : data.getInt(ChairSettings.HEIGHT));
    }

    private static int pilotHeight(CompoundTag data) {
        return data == null ? 0 : ChairSettings.pilotHeight(data.getInt(ChairSettings.PILOT_HEIGHT));
    }

    public static CompoundTag appearance(BlockState state, CompoundTag raw) {
        var out = new CompoundTag();
        if (NativeSeatBlock.proxy(state)) return out;
        var kind = ((NativeSeatBlock) state.getBlock()).kind;
        if (kind == NativeSeatKind.CHAIR) {
            out.putInt(ChairSettings.STYLE, style(raw));
            out.putInt(ChairSettings.HEIGHT, height(raw));
            int angle = ChairSettings.angle(raw.getInt(ChairSettings.ANGLE));
            if (angle != 0) out.putInt(ChairSettings.ANGLE, angle);
            return out;
        }
        if (raw.contains(ChairSettings.PILOT_HEIGHT, Tag.TAG_INT)) out.putInt(ChairSettings.PILOT_HEIGHT, pilotHeight(raw));
        if(kind==NativeSeatKind.PILOT)return out;
        int casing=raw.getInt(NativeCockpitOptions.CASING);
        if(raw.contains(NativeCockpitOptions.CASING,Tag.TAG_INT)&&NativeCockpitOptions.validCasing(casing))
            out.putInt(NativeCockpitOptions.CASING,casing);
        if(kind==NativeSeatKind.COCKPIT){
            out.putInt("CockpitThrottles",raw.getInt("CockpitThrottles")==1?1:2);
            for(String key:List.of(NativeCockpitLift.KEY,NativeCockpitLift.SEAT_KEY)){
                boolean target=NativeCockpitLift.read(raw,key).retracted();
                new NativeCockpitLift(target,target?1:0,0,0).write(out,key);
            }
        }
        NativeCockpitTouch.project(kind,raw,out);
        var controls = new ListTag();
        for (var entry : raw.getList("CockpitControls", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            String id = row.getString("Id");
            if (kind==NativeSeatKind.COCKPIT ? !id.equals("throttle_left")&&!id.equals("throttle_right")
                    : !id.equals("slider_left")&&!id.equals("slider_right")) continue;
            var visible = new CompoundTag();
            visible.putString("Id", id);
            if(row.contains("Kind",Tag.TAG_INT))visible.putInt("Kind",row.getInt("Kind"));
            if(row.contains("Until",Tag.TAG_LONG))visible.putLong("Until",row.getLong("Until"));
            visible.putInt("Level",Math.clamp(row.getInt("Level"),0,15));
            int low=Math.clamp(row.contains("Min",Tag.TAG_INT)?row.getInt("Min"):5,0,13);
            visible.putInt("Min",low);
            visible.putInt("Max",Math.clamp(row.contains("Max",Tag.TAG_INT)?row.getInt("Max"):15,low+2,15));
            controls.add(visible);
        }
        if (!controls.isEmpty()) out.put("CockpitControls", controls);
        return out;
    }

    private NativeCarriedSeat() {}
}
