package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.screen.NativeScreenControls;
import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.seating.NativeCockpitSurfaceEdit;
import com.vandorlabs.neoforge.seating.NativeCockpitThrottle;
import com.vandorlabs.neoforge.seating.NativeCockpitTouch;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.persistence.SignalControlData;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.screen.VehicleInstrument;
import java.util.HashMap;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Coordinates and saved configuration of a complete, settled Cockpit inside a vehicle. */
final class NativeVehicleCockpit {
    private static final String THROTTLES = "CockpitControls";
    static final int FIRST_THROTTLE = NativeCockpitTouch.MAX_SURFACES;
    private final Direction facing;
    private final double bank, seat;
    private final VehicleInstrument[] instruments = new VehicleInstrument[NativeCockpitTouch.MAX_SURFACES];
    final int splits;
    final int throttleCount;

    NativeVehicleCockpit(BlockState state, CompoundTag tag) {
        facing = state.getValue(NativeSeatBlock.FACING);
        bank = NativeCarriedSeat.monitorPosition(tag);
        seat = NativeCarriedSeat.withdrawn(tag) ? 1 : 0;
        throttleCount = tag.getInt("CockpitThrottles") == 1 ? 1 : 2;
        splits = NativeCockpitTouch.splitFlags(tag);
        for(int slot=0;slot<instruments.length;slot++){
            if(!NativeCockpitTouch.present(splits,slot))continue;
            var surface=NativeCockpitTouch.cockpitSurfaceData(tag,slot);
            if(surface.getInt("Playback")!=0)instruments[slot]=NativeCockpitSurfaceEdit.instrument(surface.getInt("Artwork"));
        }
    }

    static boolean throttle(int slot) { return slot >= FIRST_THROTTLE; }

    static NativeScreenControls controls(CompoundTag tag, int slot) {
        var surface = NativeCockpitTouch.cockpitSurfaceData(tag, slot);
        if (surface.contains("Artwork", Tag.TAG_INT)
                && (surface.getInt("Artwork") != NativeCockpitSurfaceEdit.REDSTONE || surface.getInt("Playback") == 0))
            return null;
        var rows = NativeScreenControls.read(tag.getCompound(NativeCockpitTouch.cockpitRowKey(slot)),
                NativeCockpitTouch.cockpitRowCapacity(slot));
        if (!rows.enabled() || rows.rows().isEmpty()) return null;
        int capacity = NativeCockpitTouch.monitorSplit(NativeCockpitTouch.splitFlags(tag),slot) ? 3 : rows.rows().size();
        return rows.rows().size() <= capacity ? rows : new NativeScreenControls(rows.enabled(),rows.title(),rows.rows().subList(0,capacity));
    }

    NativeVehicleMeters.CockpitClick touch(int slot, int rows, Vec3 start, Vec3 end) {
        var sample = NativeCockpitTouch.cockpitSample(NativeCockpitTouch.cockpitFace(facing, slot, bank, seat, splits),
                slot, start, end, rows);
        if (sample == null) return null;
        return new NativeVehicleMeters.CockpitClick(new NativeVehicleMeters.Click(slot, sample.row(), sample.sliderStep()),
                start.distanceToSqr(start.lerp(end, sample.time())));
    }

    NativeVehicleMeters.CockpitClick instrument(int slot,Vec3 start,Vec3 end){
        var instrument=instruments[slot];
        if(instrument==null)return null;
        var face=NativeCockpitTouch.cockpitFace(facing,slot,bank,seat,splits);
        var sample=NativeCockpitTouch.cockpitSample(face,slot,start,end,1);
        if(sample==null)return null;
        int base=NativeCockpitTouch.baseSurface(slot);
        boolean touch=base<1||base>3;
        int action=NativeCockpitTouch.instrumentAction(instrument,NativeCockpitTouch.monitorSplit(splits,slot),touch,face,sample);
        return new NativeVehicleMeters.CockpitClick(null,action,start.distanceToSqr(start.lerp(end,sample.time())));
    }

    NativeVehicleMeters.CockpitClick grip(int slot, NativeScreenControls.Row row, int level, Vec3 start, Vec3 end) {
        int step = SignalControlData.stepForLevel(level, row.min(), row.max());
        var point = NativeCockpitThrottle.contact(facing, throttleCount, slot - FIRST_THROTTLE, step, seat, start, end);
        if (point == null) return null;
        int next = (step + 1) % 4;
        if (row.segmentValue(next) == row.segmentValue(step)) next = (step + 2) % 4;
        return new NativeVehicleMeters.CockpitClick(new NativeVehicleMeters.Click(slot, 0, next), point.distanceToSqr(start));
    }

    private static String throttleId(int slot) { return slot == FIRST_THROTTLE ? "throttle_left" : "throttle_right"; }

    static NativeScreenControls.Row readThrottle(CompoundTag tag, int slot) {
        var data = new CompoundTag();
        for (var entry : tag.getList(THROTTLES, Tag.TAG_COMPOUND)) {
            var saved = (CompoundTag) entry;
            if (saved.getString("Id").equals(throttleId(slot))) {
                data = saved;
                break;
            }
        }
        int min = Math.clamp(data.contains("Min", Tag.TAG_INT) ? data.getInt("Min") : 5, 0, 13);
        int max = Math.clamp(data.contains("Max", Tag.TAG_INT) ? data.getInt("Max") : 15, min + 2, 15);
        int level = Math.clamp(data.getInt("Level"), 0, 15);
        var channels = data.contains("RedstoneChannels", Tag.TAG_INT_ARRAY)
                ? ChannelList.of(data.getIntArray("RedstoneChannels")) : ChannelList.of(data.getInt("Channel"));
        var targets=channels.isEmpty()?com.vandorlabs.neoforge.seating.NativeCockpitOptions.transmissionDefaults(tag):channels;
        var levels = new HashMap<Integer, Integer>();
        int[] keys = data.contains("LevelChannels", Tag.TAG_INT_ARRAY) ? data.getIntArray("LevelChannels") : targets.toArray();
        int[] values = data.getIntArray("Levels");
        for (int i = 0; i < keys.length; i++) if (targets.contains(keys[i])) {
            levels.put(keys[i], i < values.length ? Math.clamp(values[i], 0, 15) : level);
        }
        return new NativeScreenControls.Row("", channels, true, false, min, max, level, levels, ChannelList.EMPTY, false, 0);
    }

    static void writeThrottle(CompoundTag tag, int slot, NativeScreenControls.Row row) {
        var controls = tag.getList(THROTTLES, Tag.TAG_COMPOUND);
        int index = 0;
        while (index < controls.size() && !controls.getCompound(index).getString("Id").equals(throttleId(slot))) index++;
        var data = index == controls.size() ? new CompoundTag() : controls.getCompound(index);
        data.putString("Id", throttleId(slot));
        data.putInt("Kind", 1);
        data.putInt("Min", row.min());
        data.putInt("Max", row.max());
        data.putInt("Level", row.level());
        int[] channels = (row.channels().isEmpty()?com.vandorlabs.neoforge.seating.NativeCockpitOptions.transmissionDefaults(tag):row.channels()).toArray();
        int[] values = new int[channels.length];
        for (int i = 0; i < channels.length; i++) values[i] = row.latchedLevel(channels[i]);
        data.putIntArray("RedstoneChannels",row.channels().toArray());
        data.putIntArray("LevelChannels", channels);
        data.putIntArray("Levels", values);
        if (index == controls.size()) controls.add(data);
        tag.put(THROTTLES, controls);
    }
}
