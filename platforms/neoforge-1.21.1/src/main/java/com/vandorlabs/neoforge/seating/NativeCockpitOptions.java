package com.vandorlabs.neoforge.seating;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.TransmissionSettings;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Saved settings for the shared parts of the cockpit editor. */
public record NativeCockpitOptions(int casing, int range, String leftLabel, String rightLabel, ChannelList defaults, boolean local) {
    public static final String CASING = "SideTexture";
    private static final String RANGE = "CockpitTransmitRange", LEFT = "CockpitLeftLabel", RIGHT = "CockpitRightLabel";
    public static final String DEFAULTS = "CockpitDefaultChannels";
    private static final String LOCAL = "CockpitLocalOutput";
    public static final NativeCockpitOptions DEFAULT = new NativeCockpitOptions(-1, TransmissionSettings.DEFAULT_RANGE, "", "", ChannelList.EMPTY, false);

    public NativeCockpitOptions {
        if (casing != -1 && !validCasing(casing) || !TransmissionSettings.validConfiguration(defaults,range)
                || defaults.size() > ChannelList.MAX_CHANNELS
                || leftLabel == null || rightLabel == null || leftLabel.length() > 64 || rightLabel.length() > 64)
            throw new IllegalArgumentException("Invalid cockpit options");
    }

    public static boolean validCasing(int choice) {
        return ModernFinishCatalog.validChoice(choice) && ModernFinishCatalog.option(choice).general();
    }

    public static int defaultCasingPreview() {
        for(int choice=0;choice<ModernFinishCatalog.ENTRIES.size();choice++)
            if(ModernFinishCatalog.option(choice).id().equals("dark_wall_panel"))return choice;
        return -1;
    }

    public static int transmissionRange(CompoundTag tag) {
        if (tag.contains(RANGE,Tag.TAG_INT)) return TransmissionSettings.readRange(true,tag.getInt(RANGE),true);
        var saved = sourceSettings(tag);
        return TransmissionSettings.readRange(saved.contains(TransmissionSettings.RANGE,Tag.TAG_INT),saved.getInt(TransmissionSettings.RANGE),true);
    }

    public static ChannelList transmissionDefaults(CompoundTag tag) {
        if (tag.contains(DEFAULTS,Tag.TAG_INT_ARRAY)) return TransmissionSettings.readChannels(true,tag.getIntArray(DEFAULTS),ChannelList.EMPTY);
        var saved = sourceSettings(tag);
        return TransmissionSettings.readChannels(saved.contains(TransmissionSettings.CHANNELS,Tag.TAG_INT_ARRAY),saved.getIntArray(TransmissionSettings.CHANNELS),ChannelList.EMPTY);
    }

    public static boolean transmissionLocal(CompoundTag tag) {
        return tag.contains(LOCAL,Tag.TAG_BYTE) ? tag.getBoolean(LOCAL) : sourceSettings(tag).getBoolean(TransmissionSettings.LOCAL);
    }

    private static CompoundTag sourceSettings(CompoundTag tag) {
        return tag.getCompound("ForgeData").getCompound(TransmissionSettings.SETTINGS).getCompound("main");
    }

    static NativeCockpitOptions read(CompoundTag tag) {
        int casing = tag.contains(CASING, Tag.TAG_INT) ? tag.getInt(CASING) : -1;
        return new NativeCockpitOptions(validCasing(casing) ? casing : -1,
            transmissionRange(tag),
            com.vandorlabs.programmer.JournalText.bounded(tag.getString(LEFT),64),
            com.vandorlabs.programmer.JournalText.bounded(tag.getString(RIGHT),64), transmissionDefaults(tag), transmissionLocal(tag));
    }

    void write(CompoundTag tag) {
        if (casing >= 0) tag.putInt(CASING, casing);
        if (range != TransmissionSettings.DEFAULT_RANGE || !sourceSettings(tag).isEmpty()) tag.putInt(RANGE, range);
        if (!defaults.isEmpty() || !sourceSettings(tag).isEmpty()) tag.putIntArray(DEFAULTS, defaults.toArray());
        if (local || !sourceSettings(tag).isEmpty()) tag.putBoolean(LOCAL,local);
        if (!leftLabel.isBlank()) tag.putString(LEFT, leftLabel);
        if (!rightLabel.isBlank()) tag.putString(RIGHT, rightLabel);
    }

    void replace(CompoundTag tag) {
        for (var key : new String[]{CASING, RANGE, LEFT, RIGHT, DEFAULTS, LOCAL}) tag.remove(key);
        write(tag);
    }

    public NativeCockpitOptions casing(int choice) { return new NativeCockpitOptions(choice, range, leftLabel, rightLabel, defaults, local); }
    public NativeCockpitOptions transmission(ChannelList channels,int value,boolean localOutput) {
        return new NativeCockpitOptions(casing,value,leftLabel,rightLabel,channels,localOutput);
    }
    public NativeCockpitOptions label(int side, String value) {
        return new NativeCockpitOptions(casing, range, side == 0 ? value : leftLabel, side == 1 ? value : rightLabel,defaults,local);
    }
}
