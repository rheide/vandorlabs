package com.vandorlabs.neoforge.seating;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.redstone.TransmissionSettings;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Saved settings for the shared parts of the cockpit editor. */
public record NativeCockpitOptions(int casing, int range, String leftLabel, String rightLabel) {
    public static final String CASING = "SideTexture";
    private static final String RANGE = "CockpitTransmitRange", LEFT = "CockpitLeftLabel", RIGHT = "CockpitRightLabel";
    public static final NativeCockpitOptions DEFAULT = new NativeCockpitOptions(-1, TransmissionSettings.DEFAULT_RANGE, "", "");

    public NativeCockpitOptions {
        if (casing != -1 && !validCasing(casing) || !TransmissionSettings.validRange(range)
                || leftLabel == null || rightLabel == null || leftLabel.length() > 64 || rightLabel.length() > 64)
            throw new IllegalArgumentException("Invalid cockpit options");
    }

    public static boolean validCasing(int choice) {
        return ModernFinishCatalog.validChoice(choice) && ModernFinishCatalog.option(choice).general();
    }

    public static int transmissionRange(CompoundTag tag) {
        return TransmissionSettings.readRange(tag.contains(RANGE, Tag.TAG_INT), tag.getInt(RANGE), true);
    }

    static NativeCockpitOptions read(CompoundTag tag) {
        int casing = tag.contains(CASING, Tag.TAG_INT) ? tag.getInt(CASING) : -1;
        return new NativeCockpitOptions(validCasing(casing) ? casing : -1,
            transmissionRange(tag),
            com.vandorlabs.programmer.JournalText.bounded(tag.getString(LEFT),64),
            com.vandorlabs.programmer.JournalText.bounded(tag.getString(RIGHT),64));
    }

    void write(CompoundTag tag) {
        if (casing >= 0) tag.putInt(CASING, casing);
        if (range != TransmissionSettings.DEFAULT_RANGE) tag.putInt(RANGE, range);
        if (!leftLabel.isBlank()) tag.putString(LEFT, leftLabel);
        if (!rightLabel.isBlank()) tag.putString(RIGHT, rightLabel);
    }

    void replace(CompoundTag tag) {
        for (var key : new String[]{CASING, RANGE, LEFT, RIGHT}) tag.remove(key);
        write(tag);
    }

    public NativeCockpitOptions casing(int choice) { return new NativeCockpitOptions(choice, range, leftLabel, rightLabel); }
    public NativeCockpitOptions range(int value) { return new NativeCockpitOptions(casing, value, leftLabel, rightLabel); }
    public NativeCockpitOptions label(int side, String value) {
        return new NativeCockpitOptions(casing, range, side == 0 ? value : leftLabel, side == 1 ? value : rightLabel);
    }
}
