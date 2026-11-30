package com.vandorlabs.neoforge.glass;

import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.neoforge.ProgrammableMenu;
import com.vandorlabs.neoforge.shape.NativeWallEntity;
import com.vandorlabs.redstone.ChannelList;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public record GlassNavigationChannelsPayload(BlockPos pos, int window, ChannelList channels) implements CustomPacketPayload {
    public static final Type<GlassNavigationChannelsPayload> TYPE =
            new Type<>(ResourceLocation.parse("vandorlabs:glass_navigation_channels"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GlassNavigationChannelsPayload> CODEC = new StreamCodec<>() {
        @Override public GlassNavigationChannelsPayload decode(RegistryFriendlyByteBuf buffer) {
            if (buffer.readableBytes() < 13) throw new IllegalArgumentException("Glass Navigation settings length");
            BlockPos pos = buffer.readBlockPos();
            int window = buffer.readInt();
            int count = buffer.readUnsignedByte();
            if (count > ChannelList.MAX_CHANNELS || buffer.readableBytes() != count * 4)
                throw new IllegalArgumentException("Glass Navigation channel count");
            int[] channels = new int[count];
            for (int i = 0; i < count; i++) channels[i] = buffer.readInt();
            return new GlassNavigationChannelsPayload(pos, window, ChannelList.of(channels));
        }

        @Override public void encode(RegistryFriendlyByteBuf buffer, GlassNavigationChannelsPayload payload) {
            buffer.writeBlockPos(payload.pos);
            buffer.writeInt(payload.window);
            buffer.writeByte(payload.channels.size());
            for (int channel : payload.channels.toArray()) buffer.writeInt(channel);
        }
    };

    public boolean apply(ServerPlayer player) {
        var flat = NativeGlassMenu.editing(player, pos, window);
        if (flat != null && NativeGlassDisplay.isFlat(flat.tile.getBlockState())) {
            var current = flat.tile.settings();
            return current.vehicleDisplay() == NativeGlassNavigation.CHOICE
                    && flat.tile.configure(current.withNavigationChannels(channels),
                            flat.tile.getBlockState().getValue(NativeGlassBlock.SIZE));
        }
        return player.getServer().isSameThread() && NativeConfigurationAccess.canConfigure(player)
                && player.containerMenu instanceof ProgrammableMenu menu && menu.containerId == window
                && menu.stillValid(player) && menu.tile.getBlockPos().equals(pos)
                && menu.tile instanceof NativeWallEntity diagonal && diagonal.configureNavigationChannels(channels);
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(TYPE, CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) payload.apply(player);
        }));
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
