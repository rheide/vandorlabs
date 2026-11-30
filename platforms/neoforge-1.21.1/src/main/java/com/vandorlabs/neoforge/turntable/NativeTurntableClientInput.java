package com.vandorlabs.neoforge.turntable;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
final class NativeTurntableClientInput {
    @SubscribeEvent
    public static void use(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND) return;
        var mc = Minecraft.getInstance();
        var actor = mc.player;
        if (actor == null || mc.level == null || mc.getCameraEntity() != actor || actor.isSpectator()) return;
        var start = actor.getEyePosition();
        double reach = actor.blockInteractionRange();
        if (!(reach > 0 && reach <= 64)) return;
        var end = start.add(Vec3.directionFromRotation(actor.getXRot(), actor.getYRot()).scale(reach));
        var hit = NativeTurntableTargets.nearest(actor, start, end, null, 0, mc.hitResult);
        if (hit == null || !NativeTurntableInteraction.supported(actor, hit)) return;

        event.setCanceled(true);
        event.setSwingHand(true);
        actor.connection.send(new ServerboundMovePlayerPacket.Rot(actor.getYRot(), actor.getXRot(), actor.onGround()));
        PacketDistributor.sendToServer(new NativeTurntableInteraction.Use(hit.owner().getBlockPos(),
                hit.owner().interactionId(), hit.cell().source(), hit.angle()));
    }

    private NativeTurntableClientInput() {}
}
