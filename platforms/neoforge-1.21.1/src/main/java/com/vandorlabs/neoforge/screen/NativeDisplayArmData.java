package com.vandorlabs.neoforge.screen;

import com.vandorlabs.display.DisplayArmSettings;
import com.vandorlabs.display.DisplayArmGeometry;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;

/** Screen width is independent of the arm's height and input deck. Mount is block state. */
public record NativeDisplayArmData(DisplayArmSettings pose, boolean small) {
    public static final NativeDisplayArmData DEFAULT = new NativeDisplayArmData(DisplayArmSettings.DEFAULT, false);
    static final String KEY = "DisplayArm";

    public NativeDisplayArmData { java.util.Objects.requireNonNull(pose); }

    public DisplayArmGeometry geometry(BlockState state) {
        return DisplayArmGeometry.create(state.getValue(NativeDisplayArmBlock.MOUNT).get3DDataValue(),
                state.getValue(NativeScreenBlock.HORIZONTAL_FACING).get3DDataValue(), pose, small);
    }

    public static void project(CompoundTag raw, BlockState state, CompoundTag target) {
        read(raw).write(target, state.getValue(NativeScreenBlock.HORIZONTAL_FACING));
    }

    public static NativeDisplayArmData read(CompoundTag root) {
        if (!root.contains(KEY)) return DEFAULT;
        if (!root.contains(KEY, Tag.TAG_COMPOUND)) throw new IllegalArgumentException("Display Arm data");
        var tag = root.getCompound(KEY);
        return new NativeDisplayArmData(new DisplayArmSettings(tag.getBoolean("Half"), tag.getBoolean("Input"),
                tag.getInt("Right"), tag.getInt("Height"), tag.contains("Forward") ? tag.getInt("Forward") : DisplayArmSettings.DEFAULT.forward,
                tag.getInt("Yaw"), tag.getInt("Pitch"), tag.getInt("Roll")), tag.getBoolean("Small"));
    }

    public static Direction placedFacing(CompoundTag root, Direction fallback) {
        if (root == null) return fallback;
        var tag = root.getCompound(KEY);
        int facing = tag.getByte("Facing");
        return tag.contains("Facing", Tag.TAG_BYTE) && facing >= 2 && facing <= 5 ? Direction.from3DDataValue(facing) : fallback;
    }

    void write(CompoundTag root, Direction facing) {
        var tag = new CompoundTag();
        tag.putByte("Facing", (byte) facing.get3DDataValue());
        tag.putBoolean("Half", pose.half);
        tag.putBoolean("Input", pose.input);
        tag.putBoolean("Small", small);
        tag.putInt("Right", pose.right);
        tag.putInt("Height", pose.height);
        tag.putInt("Forward", pose.forward);
        tag.putInt("Yaw", pose.yaw);
        tag.putInt("Pitch", pose.pitch);
        tag.putInt("Roll", pose.roll);
        root.put(KEY, tag);
    }
}
