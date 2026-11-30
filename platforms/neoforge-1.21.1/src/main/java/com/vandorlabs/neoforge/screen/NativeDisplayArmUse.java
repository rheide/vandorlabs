package com.vandorlabs.neoforge.screen;

import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.neoforge.door.NativeDoorTargets;
import com.vandorlabs.neoforge.world.NativeBlockUse;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Server recomputes exact component reach before routing displaced clicks through the normal block. */
public record NativeDisplayArmUse(BlockPos root) implements CustomPacketPayload {
    private static final Type<NativeDisplayArmUse> TYPE = new Type<>(ResourceLocation.parse("vandorlabs:display_arm_use"));
    private static final StreamCodec<RegistryFriendlyByteBuf, NativeDisplayArmUse> CODEC = new StreamCodec<>() {
        @Override public NativeDisplayArmUse decode(RegistryFriendlyByteBuf buffer) {
            if (buffer.readableBytes() != Long.BYTES) throw new IllegalArgumentException("Display Arm use length");
            return new NativeDisplayArmUse(buffer.readBlockPos());
        }
        @Override public void encode(RegistryFriendlyByteBuf buffer, NativeDisplayArmUse value) { buffer.writeBlockPos(value.root); }
    };

    @Override public Type<NativeDisplayArmUse> type() { return TYPE; }

    public boolean apply(ServerPlayer player) {
        var level = player.serverLevel();
        if (!player.getServer().isSameThread() || !(player.blockInteractionRange() > 0 && player.blockInteractionRange() <= 64)
                || !NativeConfigurationAccess.canEditDialog(player, level, root)) return false;
        if (!(level.getBlockEntity(root) instanceof NativeScreenEntity owner) || !owner.displayArm() || owner.inert()) return false;
        var start = player.getEyePosition();
        var target = NativeDoorTargets.pick(level, player, start, start.add(player.getViewVector(1).scale(player.blockInteractionRange())));
        return target != null && root.equals(target.root()) && NativeConfigurationAccess.canEditDialog(player, level, root, target.hit().getDirection())
                && NativeBlockUse.apply(player, InteractionHand.MAIN_HAND, target.hit()).consumesAction();
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) payload.apply(player);
        }));
    }
}
