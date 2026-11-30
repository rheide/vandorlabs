package com.vandorlabs.neoforge.vehicle.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.neoforge.vehicle.NativeVehicleBindings;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import static com.vandorlabs.neoforge.vehicle.NativeVehicleArticulationFixture.*;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeVehicleArticulationPlayer {
    private static String message = "";
    private static int ticks;
    private static int stage;
    private static boolean movingRender;
    private static boolean seated;
    private static boolean gapChecked;

    @SubscribeEvent public static void message(ClientChatReceivedEvent.System event) {
        String text = event.getMessage().getString();
        if (phase().isEmpty() || !text.startsWith("Articulation fixture")) return;
        message = text;
        System.out.println("[vandorlabs][vehicle-articulation-player] " + message);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (phase().isEmpty() || stage == 5) return;
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof AccessibilityOnboardingScreen intro) { intro.onClose(); return; }
        var player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null) return;
        require(++ticks < 1200, "client stage=" + stage + " message=" + message + " pos=" + player.position()
                + " mode=" + mc.gameMode.getPlayerMode() + " slot=" + player.getInventory().selected
                + " hand=" + player.getMainHandItem());
        if (mc.gameMode.getPlayerMode() != GameType.SURVIVAL || player.getInventory().selected != 0
                || !player.getMainHandItem().isEmpty()) return;
        if (message.equals(BRAKE)) {
            mc.options.keyUp.setDown(false);
            mc.options.keyRight.setDown(false);
            mc.options.keyJump.setDown(true);
        }
        if (!cold() && stage == 0) {
            if (mc.screen == null && mc.level.getBlockState(ROOT).is(NativeVehicleBindings.CONTROLLER)
                    && player.getZ() < ROOT.getZ()) {
                var goal = Vec3.atCenterOf(ROOT).add(0, 0, -.5);
                aim(mc, goal);
                mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(goal, Direction.NORTH, ROOT, false));
                stage = 1;
            }
            return;
        }
        if (stage == 1) {
            if (mc.screen instanceof NativeVehicleControllerScreen dialog) {
                var button = dialog.actionButton();
                require(dialog.mouseClicked(button.getX() + 3, button.getY() + 3, 0), "ordinary Controller assembly click");
                stage = 2;
            }
            return;
        }
        var available = mc.level.getEntitiesOfClass(NativeGroundVehicle.class, SEARCH);
        if (available.size() != 1 || mc.screen != null) return;
        var craft = available.getFirst();
        if (!craft.admitted() || craft.visual() == null || craft.bodyCount() != 2) return;
        if (message.equals(COMPLETE)) {
            require(cold() || movingRender && seated && gapChecked,
                    "captured interpolated geometry, a replicated passenger and terrain visible through the bend");
            require(craft.bodyTransform(1, 1F).angle() >= TURN - 1, "the client sees the saved joint angle");
            verifyRender(mc, craft, 1F);
            stage = 5;
            System.out.println("[vandorlabs][vehicle-articulation-player] client PASS " + phase());
            mc.stop();
            return;
        }
        if (cold()) return;
        if (stage == 2 && message.equals(PILOT_READY) && ticks % 5 == 0 && clickSeat(mc, craft, PILOT)) stage = 3;
        if (stage == 3 && player.getVehicle() == craft && craft.isPilot(player)) {
            if (message.equals(PILOT_READY)) {
                mc.options.keyUp.setDown(true);
                mc.options.keyRight.setDown(true);
            }
            if (!movingRender && changingPose(craft)) {
                verifyRender(mc, craft, .5F);
                movingRender = true;
            }
        }
        if (message.equals(CHAIR_READY) && !player.isPassenger()) {
            mc.options.keyUp.setDown(false);
            mc.options.keyRight.setDown(false);
            mc.options.keyJump.setDown(false);
            if (!gapChecked) {
                verifyGapPick(mc, craft);
                gapChecked = true;
            }
            if (ticks % 5 == 0 && clickSeat(mc, craft, CHAIR)) stage = 4;
        }
        if (stage == 4 && player.getVehicle() == craft && !craft.isPilot(player)) {
            var chair = craft.visual().cells().stream().filter(cell -> cell.pos().equals(CHAIR)).findFirst().orElseThrow();
            var point = NativeCarriedSeat.cushion(chair.state(), chair.appearance())
                    .add(CHAIR.getX() - .5, CHAIR.getY(), CHAIR.getZ() - .5);
            var expected = craft.getPosition(1).add(drawOffset(craft, CHAIR, point, 1F))
                    .subtract(player.getVehicleAttachmentPoint(craft));
            if (player.position().distanceTo(expected) < .04) seated = true;
        }
    }

    private static boolean clickSeat(Minecraft mc, NativeGroundVehicle craft, BlockPos seat) {
        var local = Vec3.atLowerCornerOf(seat).add(0, .38, 0);
        var goal = craft.getPosition(1).add(drawOffset(craft, seat, local, 1F));
        if (goal.distanceTo(mc.player.getEyePosition()) > mc.player.entityInteractionRange()) return false;
        aim(mc, goal);
        var selected = craft.hit(mc.player);
        if (!seat.equals(selected) && !seat.above().equals(selected)) return false;
        mc.gameRenderer.pick(1F);
        if (!(mc.hitResult instanceof EntityHitResult hit) || hit.getEntity() != craft) return false;
        mc.gameMode.interactAt(mc.player, craft, hit, InteractionHand.MAIN_HAND);
        return true;
    }

    private static void aim(Minecraft mc, Vec3 goal) {
        var player = mc.player;
        var ray = goal.subtract(player.getEyePosition());
        player.setYRot((float) (Math.atan2(-ray.x, ray.z) * Mth.RAD_TO_DEG));
        player.setXRot((float) (-Math.atan2(ray.y, ray.horizontalDistance()) * Mth.RAD_TO_DEG));
        player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround()));
    }

    private static Vec3 drawOffset(NativeGroundVehicle craft, BlockPos owner, Vec3 point, float partial) {
        var body = craft.bodyTransform(craft.bodyAt(owner), partial).point(point.x, point.y, point.z);
        float yaw = Mth.rotLerp(partial, craft.yRotO, craft.getYRot());
        return craft.rotateLocalDirection(new Vec3(body[0], body[1], body[2]), yaw,
                craft.renderPitch(partial), craft.renderBank(partial));
    }

    private static boolean changingPose(NativeGroundVehicle craft) {
        var before = craft.bodyTransform(1, 0F).point(MARKER.getX(), MARKER.getY(), MARKER.getZ());
        var next = craft.bodyTransform(1, 1F).point(MARKER.getX(), MARKER.getY(), MARKER.getZ());
        return new Vec3(before[0], before[1], before[2]).distanceToSqr(new Vec3(next[0], next[1], next[2])) > .0001;
    }

    private static void verifyGapPick(Minecraft mc, NativeGroundVehicle craft) {
        var player = mc.player;
        var original = player.position();
        float yaw = player.getYRot(), pitch = player.getXRot();
        var bounds = craft.getBoundingBox();
        double floor = ROOT.getY() - 2;
        try {
            player.setYRot(0);
            player.setXRot(90);
            for (int column = 1; column < 8; column++) {
                for (int row = 1; row < 8; row++) {
                    double x = Mth.lerp(column / 8D, bounds.minX, bounds.maxX);
                    double z = Mth.lerp(row / 8D, bounds.minZ, bounds.maxZ);
                    var target = BlockPos.containing(x, floor, z);
                    if (!mc.level.getBlockState(target).is(Blocks.STONE)) continue;
                    player.setPos(x, bounds.maxY + .1 - player.getEyeHeight(), z);
                    var start = player.getEyePosition();
                    var end = new Vec3(x, floor + 1, z);
                    var coarse = ProjectileUtil.getEntityHitResult(player, start, end,
                            player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1),
                            entity -> entity == craft, start.distanceToSqr(end));
                    if (coarse == null || craft.hit(player) != null) continue;
                    mc.gameRenderer.pick(1F);
                    require(mc.hitResult instanceof BlockHitResult hit && target.equals(hit.getBlockPos()),
                            "normal crosshair picks the road through the bent hull's empty space at " + target
                                    + ", result=" + mc.hitResult);
                    System.out.println("[vandorlabs][vehicle-articulation-player] articulated crosshair gap PASS");
                    return;
                }
            }
            throw new AssertionError("The articulation fixture has no empty space inside the vehicle's coarse bounds");
        } finally {
            player.setPos(original);
            player.setYRot(yaw);
            player.setXRot(pitch);
            mc.gameRenderer.pick(1F);
        }
    }

    private static void verifyRender(Minecraft mc, NativeGroundVehicle craft, float partial) {
        var collector = new Vertices();
        mc.getEntityRenderDispatcher().getRenderer(craft).render(craft, craft.getYRot(), partial,
                new PoseStack(), ignored -> collector, LightTexture.FULL_BRIGHT);
        var origin = craft.getPosition(partial);
        var bounds = craft.getBoundingBoxForCulling().inflate(.1);
        for (double x : new double[]{-.5, .5}) {
            for (double y : new double[]{0, 1}) {
                for (double z : new double[]{-.5, .5}) {
                    var corner = Vec3.atLowerCornerOf(MARKER).add(x, y, z);
                    var expected = drawOffset(craft, MARKER, corner, partial);
                    require(collector.points.stream().anyMatch(point -> point.distanceToSqr(expected) < 1e-6),
                            "renderer emitted a translated and rotated gold block corner at " + expected + " partial=" + partial);
                    require(bounds.contains(origin.add(expected)), "renderer culling included the posed gold block");
                }
            }
        }
    }

    private static final class Vertices implements VertexConsumer {
        private final ArrayList<Vec3> points = new ArrayList<>();
        @Override public VertexConsumer addVertex(float x, float y, float z) {
            points.add(new Vec3(x, y, z));
            return this;
        }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    private NativeVehicleArticulationPlayer() {}
}
