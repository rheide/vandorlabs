package com.vandorlabs.neoforge.screen;

import com.vandorlabs.display.DisplayArmSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Save a bounded pose only while the corresponding authorized Screen menu is open. */
public record NativeDisplayArmEdit(BlockPos pos, int window, Direction facing, NativeDisplayArmData settings) implements CustomPacketPayload {
    private static final int BYTES = 26;
    private static final Type<NativeDisplayArmEdit> TYPE = new Type<>(ResourceLocation.parse("vandorlabs:display_arm_edit"));
    private static final StreamCodec<RegistryFriendlyByteBuf, NativeDisplayArmEdit> CODEC = new StreamCodec<>() {
        @Override public NativeDisplayArmEdit decode(RegistryFriendlyByteBuf buffer) {
            if (buffer.readableBytes() != BYTES) throw new IllegalArgumentException("Display Arm edit length");
            var pos = buffer.readBlockPos();
            int window = buffer.readInt(), face = buffer.readUnsignedByte(), flags = buffer.readUnsignedByte();
            boolean half = (flags & 1) != 0, input = (flags & 2) != 0;
            int right = buffer.readShort(), height = buffer.readShort(), forward = buffer.readShort();
            int yaw = buffer.readShort(), pitch = buffer.readShort(), roll = buffer.readShort();
            if (face < 2 || face > 5 || flags > 7 || !DisplayArmSettings.valid(half, input, right, height, forward, yaw, pitch, roll))
                throw new IllegalArgumentException("Display Arm edit bounds");
            var pose = new DisplayArmSettings(half, input, right, height, forward, yaw, pitch, roll);
            return new NativeDisplayArmEdit(pos, window, Direction.from3DDataValue(face), new NativeDisplayArmData(pose, (flags & 4) != 0));
        }

        @Override public void encode(RegistryFriendlyByteBuf buffer, NativeDisplayArmEdit value) {
            var pose = value.settings.pose();
            buffer.writeBlockPos(value.pos);
            buffer.writeInt(value.window).writeByte(value.facing.get3DDataValue())
                    .writeByte((pose.half ? 1 : 0) | (pose.input ? 2 : 0) | (value.settings.small() ? 4 : 0));
            buffer.writeShort(pose.right).writeShort(pose.height).writeShort(pose.forward);
            buffer.writeShort(pose.yaw).writeShort(pose.pitch).writeShort(pose.roll);
        }
    };

    public NativeDisplayArmEdit {
        if (pos == null || window < 0 || facing == null || !facing.getAxis().isHorizontal() || settings == null)
            throw new IllegalArgumentException("Display Arm edit context");
        pos = pos.immutable();
    }

    @Override public Type<NativeDisplayArmEdit> type() { return TYPE; }

    public boolean apply(ServerPlayer player) {
        var menu = NativeScreenMenu.editing(player, pos, window);
        return menu != null && menu.tile() != null && menu.tile().setDisplayArm(settings, facing);
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) payload.apply(player);
        }));
    }
}
