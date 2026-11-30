package com.vandorlabs.neoforge.seating;

import com.vandorlabs.redstone.ChannelList;
import java.util.List;
import com.vandorlabs.persistence.ChairSettings;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

public record NativeCockpitPilot(boolean taxi, int activation, List<ChannelList> banks) {
    public static final NativeCockpitPilot DEFAULT = new NativeCockpitPilot(ChairSettings.DEFAULT_TAXI_ON_BOARDING, 1,
        List.of(ChannelList.EMPTY, ChannelList.EMPTY, ChannelList.EMPTY, ChannelList.EMPTY));

    public NativeCockpitPilot {
        banks = List.copyOf(banks);
        if (activation < 0 || activation > 2 || banks.size() != 4)
            throw new IllegalArgumentException("Cockpit pilot options");
    }

    static NativeCockpitPilot read(CompoundTag tag) {
        return new NativeCockpitPilot(ChairSettings.taxiOnBoarding(tag.contains("TaxiMode", Tag.TAG_BYTE), tag.getBoolean("TaxiMode")),
            tag.contains("PilotRedstoneMode", Tag.TAG_INT) ? Math.clamp(tag.getInt("PilotRedstoneMode"),0,2) : 1,
            List.of(bank(tag), bank(tag.getCompound("VehicleModeChannels0")),
                bank(tag.getCompound("VehicleModeChannels1")), bank(tag.getCompound("VehicleModeChannels2"))));
    }

    private static ChannelList bank(CompoundTag tag) {
        try {
            return tag.contains("RedstoneChannels",Tag.TAG_INT_ARRAY) ? ChannelList.of(tag.getIntArray("RedstoneChannels"))
                : ChannelList.of(Math.max(0,tag.getInt("RedstoneChannel")));
        } catch (IllegalArgumentException malformed) {
            return ChannelList.EMPTY;
        }
    }

    void write(CompoundTag tag) {
        tag.putBoolean("TaxiMode",taxi);
        tag.putInt("PilotRedstoneMode",activation);
        tag.putIntArray("RedstoneChannels",banks.getFirst().toArray());
        for (int i=0;i<3;i++) {
            String key="VehicleModeChannels"+i;
            var data=tag.getCompound(key);
            data.putIntArray("RedstoneChannels",banks.get(i+1).toArray());
            tag.put(key,data);
        }
    }
}
