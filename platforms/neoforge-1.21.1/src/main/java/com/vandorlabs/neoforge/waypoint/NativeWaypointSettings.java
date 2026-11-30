package com.vandorlabs.neoforge.waypoint;

import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.TransmissionSettings;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** The released waypoint delay is stored in game ticks. Parked blocks never run an idle ticker. */
public record NativeWaypointSettings(boolean automatic, boolean direct, int delay, ChannelList channels, int stop, int depart, int height) {
    public static final int MAX_DELAY = 72000;
    public static final int BLOCK = 0, TAXI = 1, HOVER = 2, MAX_HEIGHT = 16;

    public NativeWaypointSettings(boolean automatic, boolean direct, int delay, ChannelList channels) {
        this(automatic, direct, delay, channels, TAXI, TAXI, 0);
    }

    public static final NativeWaypointSettings DEFAULT = new NativeWaypointSettings(true, true, 100, ChannelList.EMPTY);

    public NativeWaypointSettings {
        Objects.requireNonNull(channels);
        if (delay < 0 || delay > MAX_DELAY || stop < BLOCK || stop > HOVER || depart < TAXI || depart > HOVER
                || height < 0 || height > MAX_HEIGHT) throw new IllegalArgumentException("Invalid waypoint settings");
    }

    static NativeWaypointSettings read(CompoundTag tag) {
        return new NativeWaypointSettings(!tag.contains("WaypointAuto") || tag.getBoolean("WaypointAuto"),
                !tag.contains("WaypointDirect") || tag.getBoolean("WaypointDirect"),
                tag.contains("WaypointDelay") ? Math.clamp(tag.getInt("WaypointDelay"), 0, MAX_DELAY) : 100,
                TransmissionSettings.readChannels(tag.contains("RedstoneChannels", Tag.TAG_INT_ARRAY),
                        tag.getIntArray("RedstoneChannels"), ChannelList.EMPTY),
                tag.contains("WaypointStop", Tag.TAG_INT) ? Math.clamp(tag.getInt("WaypointStop"), BLOCK, HOVER) : TAXI,
                Math.clamp(tag.getInt("WaypointDepart"), TAXI, HOVER),
                Math.clamp(tag.getInt("WaypointHeight"), 0, MAX_HEIGHT));
    }

    void write(CompoundTag tag) {
        tag.putBoolean("WaypointAuto", automatic);
        tag.putBoolean("WaypointDirect", direct);
        tag.putInt("WaypointDelay", delay);
        tag.putIntArray("RedstoneChannels", channels.toArray());
        tag.putInt("WaypointStop", stop);
        tag.putInt("WaypointDepart", depart);
        tag.putInt("WaypointHeight", height);
    }
}
