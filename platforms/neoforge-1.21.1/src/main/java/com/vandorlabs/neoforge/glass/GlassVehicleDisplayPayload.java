package com.vandorlabs.neoforge.glass;

import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.neoforge.ProgrammableMenu;
import com.vandorlabs.neoforge.shape.NativeWallEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Independent display selection keeps the existing glass and frame edit packets unchanged. */
public record GlassVehicleDisplayPayload(BlockPos pos, int window, int choice) implements CustomPacketPayload {
    public static final Type<GlassVehicleDisplayPayload> TYPE =
            new Type<>(ResourceLocation.parse("vandorlabs:glass_vehicle_display"));

    public GlassVehicleDisplayPayload {
        if (pos == null || window < 0 || NativeGlassDisplay.sanitize(choice) != choice)
            throw new IllegalArgumentException("Invalid Glass vehicle display selection");
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, GlassVehicleDisplayPayload> CODEC = new StreamCodec<>() {
        @Override public GlassVehicleDisplayPayload decode(RegistryFriendlyByteBuf buf) {
            if (buf.readableBytes() != 16) throw new IllegalArgumentException("Invalid Glass display packet length");
            return new GlassVehicleDisplayPayload(buf.readBlockPos(), buf.readInt(), buf.readInt());
        }

        @Override public void encode(RegistryFriendlyByteBuf buf, GlassVehicleDisplayPayload value) {
            buf.writeBlockPos(value.pos);
            buf.writeInt(value.window);
            buf.writeInt(value.choice);
        }
    };

    public boolean apply(ServerPlayer actor) {
        var flat = NativeGlassMenu.editing(actor, pos, window);
        if (flat != null && NativeGlassDisplay.isFlat(flat.tile.getBlockState())) {
            return flat.tile.configure(flat.tile.settings().withVehicleDisplay(choice),
                    flat.tile.getBlockState().getValue(NativeGlassBlock.SIZE));
        }
        return actor.getServer().isSameThread() && NativeConfigurationAccess.canConfigure(actor)
                && actor.containerMenu instanceof ProgrammableMenu menu && menu.containerId == window
                && menu.stillValid(actor) && menu.tile.getBlockPos().equals(pos)
                && menu.tile instanceof NativeWallEntity diagonal && diagonal.configureVehicleDisplay(choice);
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
