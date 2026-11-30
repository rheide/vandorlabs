package com.vandorlabs.neoforge.waypoint;

import com.vandorlabs.redstone.ChannelList;
import net.minecraft.nbt.CompoundTag;

/** The released waypoint delay is stored in game ticks. Parked blocks never run an idle ticker. */
public record NativeWaypointSettings(boolean automatic, boolean direct, int delay, ChannelList channels) {
    public static final int MAX_DELAY = 72000;
    public static final NativeWaypointSettings DEFAULT = new NativeWaypointSettings(true, true, 100, ChannelList.EMPTY);

    public NativeWaypointSettings {
        java.util.Objects.requireNonNull(channels);
        if (delay < 0 || delay > MAX_DELAY) throw new IllegalArgumentException("Invalid waypoint delay");
    }

    static NativeWaypointSettings read(CompoundTag tag) {
        return new NativeWaypointSettings(!tag.contains("WaypointAuto") || tag.getBoolean("WaypointAuto"),
                !tag.contains("WaypointDirect") || tag.getBoolean("WaypointDirect"),
                tag.contains("WaypointDelay") ? Math.clamp(tag.getInt("WaypointDelay"), 0, MAX_DELAY) : 100,
                ChannelList.of(tag.getIntArray("RedstoneChannels")));
    }

    void write(CompoundTag tag) {
        tag.putBoolean("WaypointAuto", automatic);
        tag.putBoolean("WaypointDirect", direct);
        tag.putInt("WaypointDelay", delay);
        tag.putIntArray("RedstoneChannels", channels.toArray());
    }
}
