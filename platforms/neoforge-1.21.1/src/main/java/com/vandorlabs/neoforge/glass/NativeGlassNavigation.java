package com.vandorlabs.neoforge.glass;

import com.vandorlabs.navigation.NavigationCanvas;
import com.vandorlabs.navigation.NavigationMap;
import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.neoforge.navigation.NativeNavigationRuntime;
import com.vandorlabs.neoforge.shape.NativeWallEntity;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.redstone.ChannelList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The read-only Navigation view and channel configuration of a programmable glass pane. */
public final class NativeGlassNavigation {
    public static final int CHOICE = NavigationMap.SURFACE;
    private static final String CHANNELS = "NavigationChannels";

    @FunctionalInterface
    public interface ClientAction {
        void pan(NativeGroundVehicle craft, BlockPos pos, int action);
    }

    public static ClientAction CLIENT = (craft, pos, action) -> {};

    public static ChannelList readChannels(CompoundTag tag, boolean diagonal) {
        try {
            if (tag.contains(CHANNELS, Tag.TAG_INT_ARRAY)) return ChannelList.of(tag.getIntArray(CHANNELS));
            if (diagonal) {
                if (tag.contains("RedstoneChannels", Tag.TAG_INT_ARRAY)) return ChannelList.of(tag.getIntArray("RedstoneChannels"));
                if (tag.contains("RedstoneChannel", Tag.TAG_ANY_NUMERIC)) return ChannelList.of(tag.getInt("RedstoneChannel"));
            }
        } catch (IllegalArgumentException malformed) {
            return ChannelList.EMPTY;
        }
        return ChannelList.EMPTY;
    }

    public static void writeChannels(CompoundTag tag, ChannelList channels) {
        if (channels.isEmpty() && !tag.contains("RedstoneChannels") && !tag.contains("RedstoneChannel")) tag.remove(CHANNELS);
        else tag.putIntArray(CHANNELS, channels.toArray());
    }

    public static ChannelList channels(BlockEntity owner) {
        if (owner instanceof NativeGlassEntity glass) return glass.settings().navigationChannels();
        if (owner instanceof NativeWallEntity diagonal) return diagonal.navigationChannels();
        return ChannelList.EMPTY;
    }

    public static NativeGlassDisplay.Panel selected(BlockEntity owner) {
        var panel = NativeGlassDisplay.live(owner);
        return panel != null && panel.choice() == CHOICE ? panel : null;
    }

    public static NavigationCanvas canvas(NativeGlassDisplay.Panel panel) {
        double[] face = panel.faces()[0];
        return new NavigationCanvas((face[1] - face[0]) / 16, Math.hypot(face[4] - face[2], face[5] - face[3]) / 16, false);
    }

    public static boolean use(Player actor, BlockEntity owner, int action) {
        if (!NativeConfigurationAccess.canEditDialog(actor, owner)) return false;
        if (actor.level().isClientSide) CLIENT.pan(null, owner.getBlockPos(), action);
        else if (actor instanceof ServerPlayer player) NativeNavigationRuntime.glassAction(player, owner, action);
        return true;
    }

    private NativeGlassNavigation() {}
}
