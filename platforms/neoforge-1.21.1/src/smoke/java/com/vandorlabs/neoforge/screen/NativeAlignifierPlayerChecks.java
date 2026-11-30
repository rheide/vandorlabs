package com.vandorlabs.neoforge.screen;

import com.vandorlabs.neoforge.screen.NativeAlignifierPlayerFixture.Case;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeAlignifierPlayerChecks {
    private enum Phase { AIM, GRAB, MOVE, RELEASE, VERIFY, ACK }

    private static int index, ticks, settled;
    private static Phase phase = Phase.AIM;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!NativeAlignifierPlayerFixture.enabled()) return;
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof AccessibilityOnboardingScreen intro) {
            intro.onClose();
            return;
        }
        var player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null || index >= Case.values().length) return;
        var test = Case.values()[index];
        require(++ticks < 240, "timed out during " + test + " " + phase + " mode=" + mc.gameMode.getPlayerMode()
                + " slot=" + player.getInventory().selected + " held=" + player.getMainHandItem()
                + " pos=" + player.position() + " using=" + player.isUsingItem());
        switch (phase) {
            case AIM -> {
                if (mc.gameMode.getPlayerMode() != GameType.SURVIVAL || player.getInventory().selected != 0
                        || !player.getMainHandItem().is(NativeScreenRegistrations.ALIGNIFIER.get())
                        || NativeAlignifierItem.mode(player.getMainHandItem()) != test.mode
                        || player.position().distanceToSqr(test.start()) > .01) return;
                var pos = test.target;
                var shape = mc.level.getBlockState(pos).getShape(mc.level, pos);
                var center = shape.toAabbs().stream().max(Comparator.comparingDouble(AABB::getSize));
                if (center.isEmpty()) return;
                var direction = center.get().getCenter().add(Vec3.atLowerCornerOf(pos)).subtract(player.getEyePosition()).normalize();
                player.setYRot((float)Math.toDegrees(Math.atan2(-direction.x, direction.z)));
                player.setXRot((float)-Math.toDegrees(Math.asin(direction.y)));
                next(Phase.GRAB);
            }
            case GRAB -> {
                if (++settled < 5) return;
                mc.gameRenderer.pick(1);
                require(mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(test.expectedHit()),
                        "player ray for " + test + " expected " + test.expectedHit() + ", got " + mc.hitResult);
                mc.options.keyUse.setDown(true);
                mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, (BlockHitResult)mc.hitResult);
                next(Phase.MOVE);
            }
            case MOVE -> {
                if (++settled < 5) return;
                require(player.isUsingItem() == test.drag, "grab state " + test + " using=" + player.isUsingItem());
                player.setYRot(player.getYRot() + 30);
                player.setXRot(player.getXRot() - 15);
                next(Phase.RELEASE);
            }
            case RELEASE -> {
                if (++settled < 5 || !test.projected(mc.level)) return;
                mc.options.keyUse.setDown(false);
                if (player.isUsingItem()) mc.gameMode.releaseUsingItem(player);
                if (mc.screen != null) player.closeContainer();
                next(Phase.VERIFY);
            }
            case VERIFY -> {
                if (++settled < 4) return;
                require(!player.isUsingItem() && !player.isPassenger(), "release and unmounted actor " + test);
                PacketDistributor.sendToServer(new NativeAlignifierPlayerFixture.Step(index));
                next(Phase.ACK);
            }
            case ACK -> {
                if (!NativeAlignifierPlayerFixture.ack(mc.level, index)) return;
                index++;
                ticks = 0;
                next(Phase.AIM);
                if (index < Case.values().length) return;
                System.out.println("[vandorlabs][alignifier-player] client PASS right-click drags, projected pose, preserved signals and unaffected exclusions");
                mc.stop();
            }
        }
    }

    private static void next(Phase next) {
        phase = next;
        settled = 0;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError("Alignifier connected player " + message);
    }

    private NativeAlignifierPlayerChecks() {}
}
