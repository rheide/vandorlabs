package com.vandorlabs.neoforge.seating;

import com.vandorlabs.neoforge.screen.NativeScreenMenu;
import com.vandorlabs.redstone.ChannelList;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record NativeCockpitOptionsPayload(BlockPos pos, int window, NativeCockpitOptions options) implements CustomPacketPayload {
    private static final Type<NativeCockpitOptionsPayload> TYPE = new Type<>(ResourceLocation.parse("vandorlabs:cockpit_options"));
    private static final StreamCodec<RegistryFriendlyByteBuf, NativeCockpitOptionsPayload> CODEC = new StreamCodec<>() {
        @Override public NativeCockpitOptionsPayload decode(RegistryFriendlyByteBuf buffer) {
            var pos = buffer.readBlockPos();
            int window = buffer.readVarInt();
            var options = new NativeCockpitOptions(buffer.readInt(), buffer.readUnsignedShort(), buffer.readUtf(64), buffer.readUtf(64),
                ChannelList.of(buffer.readVarIntArray(ChannelList.MAX_CHANNELS)), buffer.readBoolean());
            if (buffer.isReadable()) throw new IllegalArgumentException("Trailing cockpit options");
            return new NativeCockpitOptionsPayload(pos, window, options);
        }

        @Override public void encode(RegistryFriendlyByteBuf buffer, NativeCockpitOptionsPayload value) {
            buffer.writeBlockPos(value.pos);
            buffer.writeVarInt(value.window);
            buffer.writeInt(value.options.casing());
            buffer.writeShort(value.options.range());
            buffer.writeUtf(value.options.leftLabel(), 64);
            buffer.writeUtf(value.options.rightLabel(), 64);
            buffer.writeVarIntArray(value.options.defaults().toArray());
            buffer.writeBoolean(value.options.local());
        }
    };

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (message, context) -> context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            var menu = NativeScreenMenu.editing(player, message.pos, message.window);
            if (menu != null && menu.programmableCockpit()) menu.cockpitOwner().configureCockpitOptions(message.options);
        }));
    }
}
