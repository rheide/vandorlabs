package com.vandorlabs.neoforge.vehicle.client;

import com.vandorlabs.neoforge.coupler.NativeCouplerBlock;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.neoforge.vehicle.NativeVehicleBindings;
import com.vandorlabs.neoforge.vehicle.NativeVehicleCouplingFixture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import static com.vandorlabs.neoforge.vehicle.NativeVehicleCouplingFixture.*;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeVehicleCouplingPlayer {
    private static String message = "";
    private static int ticks;
    private static int stage;

    @SubscribeEvent public static void message(ClientChatReceivedEvent.System event) {
        if (phase().isEmpty()) return;
        message = event.getMessage().getString();
        System.out.println("[vandorlabs][vehicle-coupler-player] " + message);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (phase().isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof AccessibilityOnboardingScreen intro) { intro.onClose(); return; }
        var player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null || stage == 9) return;
        require(++ticks < 1000, "client stage=" + stage + " pos=" + player.position() + " mode=" + mc.gameMode.getPlayerMode()
                + " slot=" + player.getInventory().selected + " hand=" + player.getMainHandItem() + " message=" + message);
        if (mc.gameMode.getPlayerMode() != GameType.SURVIVAL || player.getInventory().selected != 0 || !player.getMainHandItem().isEmpty()) return;
        var barrel = ROOT.offset(BARREL);
        var mate = ROOT.offset(MATE);
        if ((phase().equals("attach") || phase().equals("split-assemble")) && stage == 0) {
            if (mc.level.getBlockState(ROOT).is(NativeVehicleBindings.CONTROLLER) && player.position().z < ROOT.getZ() && mc.screen == null) {
                var hit = Vec3.atCenterOf(ROOT).add(0, 0, -.5);
                aim(mc, hit);
                mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.NORTH, ROOT, false));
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
        if (splitPhase()) {
            split(mc);
            return;
        }
        if (player.position().z < ROOT.getZ() + 2 || mc.screen != null) return;
        var vehicles = mc.level.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(7));
        if (vehicles.size() != 1 || !vehicles.getFirst().admitted() || vehicles.getFirst().visual() == null) return;
        var craft = vehicles.getFirst();
        var visual = craft.visual();
        boolean locked = visual.cells().stream().anyMatch(cell -> cell.pos().equals(HEAD)
                && cell.state().getValue(NativeCouplerBlock.LOCKED));
        if (phase().equals("attach")) {
            if (stage == 2 && !locked && mc.level.getBlockState(barrel).is(Blocks.BARREL) && click(mc, craft)) stage = 3;
            if (stage == 3 && locked && mc.level.isEmptyBlock(barrel) && message.equals("Coupler fixture complete")) done(mc);
        } else {
            if (stage == 0 && locked && mc.level.getBlockState(barrel).is(Blocks.STONE) && click(mc, craft)) stage = 3;
            if (stage == 3 && message.contains("Parking is obstructed") && mc.level.isEmptyBlock(barrel) && click(mc, craft)) stage = 4;
            if (stage == 4 && !locked && mc.level.getBlockState(barrel).is(Blocks.BARREL)
                    && !mc.level.getBlockState(mate).getValue(NativeCouplerBlock.LOCKED) && message.equals("Coupler fixture complete")) done(mc);
        }
    }

    private static void split(Minecraft mc) {
        if (message.equals("Coupler fixture complete")) {
            mc.options.keyUp.setDown(false);
            done(mc);
            return;
        }
        if (phase().equals("split-assemble") || mc.screen != null) return;
        var player = mc.player;
        var vehicles = mc.level.getEntitiesOfClass(NativeGroundVehicle.class,new AABB(ROOT).inflate(14));
        if (vehicles.size()==1 && stage==0 && message.equals("Rigid split rollback recovered")
                && player.getZ()>ROOT.getZ()+2 && click(mc,vehicles.getFirst())) {
            stage=3;
            return;
        }
        if (vehicles.size()!=2 || stage!=3 || vehicles.stream().anyMatch(craft->!craft.admitted())) return;
        if (player.getVehicle() instanceof NativeGroundVehicle mounted) {
            mc.options.keyUp.setDown(mounted.isPilot(player));
            return;
        }
        mc.options.keyUp.setDown(false);
        for (var craft : vehicles) {
            var seat=craft.pilotSeat();
            var goal=craft.position().add(craft.rotateLocalDirection(new Vec3(seat.getX(),seat.getY()+.45,seat.getZ()),
                    craft.getYRot(),craft.hullPitch()));
            if (Math.abs(goal.x-player.getX())>.1 || Math.abs(player.getZ()-goal.z-2.2)>.3) continue;
            aim(mc,goal);
            var target=craft.hit(player);
            if ((seat.equals(target) || seat.above().equals(target)) && ticks%5==0) {
                mc.gameMode.interact(player,craft,InteractionHand.MAIN_HAND);
                return;
            }
        }
    }

    private static boolean click(Minecraft mc, NativeGroundVehicle craft) {
        var goal = bentSplit() ? craft.toWorld(HEAD, new Vec3(HEAD.getX() - .35, .5, HEAD.getZ()))
                : craft.position().add(HEAD.getX() - .35, .5, HEAD.getZ());
        aim(mc, goal);
        if (!HEAD.equals(craft.hit(mc.player))) return false;
        mc.gameMode.interact(mc.player, craft, InteractionHand.MAIN_HAND);
        return true;
    }

    private static void aim(Minecraft mc, Vec3 goal) {
        var player = mc.player;
        var ray = goal.subtract(player.getEyePosition());
        player.setYRot((float) (Math.atan2(-ray.x, ray.z) * Mth.RAD_TO_DEG));
        player.setXRot((float) (-Math.atan2(ray.y, ray.horizontalDistance()) * Mth.RAD_TO_DEG));
        player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround()));
    }

    private static void done(Minecraft mc) {
        stage = 9;
        System.out.println("[vandorlabs][vehicle-coupler-player] client PASS " + phase());
        mc.stop();
    }

    private NativeVehicleCouplingPlayer() {}
}
