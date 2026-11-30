package com.vandorlabs.neoforge.screen;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.client.NativeScreenScreen;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeDisplayArmPlayerChecks {
    private static final BlockPos ROOT = NativeDisplayArmPlayerFixture.ROOT;
    private static int stage, ticks, settle;
    private static String screenshot;
    private static boolean shot;
    private static final java.util.Set<net.minecraft.client.resources.model.BakedModel> alignifierModels = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private static int defaultQuads;

    @SubscribeEvent public static void frame(RenderFrameEvent.Post event) throws java.io.IOException {
        if (screenshot == null) return;
        var mc = Minecraft.getInstance();
        var target = mc.gameDirectory.toPath().resolve("screenshots/" + screenshot + ".png");
        Files.createDirectories(target.getParent());
        try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { image.writeToFile(target); }
        screenshot = null;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!NativeDisplayArmPlayerFixture.enabled()) return;
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen intro) { intro.onClose(); return; }
        if (mc.player == null || mc.gameMode == null || mc.level == null) return;
        need(++ticks < 1200, "timeout mode=" + mc.gameMode.getPlayerMode() + " slot=" + mc.player.getInventory().selected
                + " held=" + mc.player.getMainHandItem() + " pos=" + mc.player.position() + " screen=" + mc.screen);
        var player = mc.player;
        var tile = mc.level.getBlockEntity(ROOT) instanceof NativeScreenEntity owner && owner.displayArm() ? owner : null;
        switch (stage) {
            case 0 -> {
                if (mc.gameMode.getPlayerMode() != GameType.SURVIVAL || player.getInventory().selected != 0
                        || !player.getMainHandItem().is(NativeScreenRegistrations.DISPLAY_ARM_ITEM.get())
                        || player.position().distanceToSqr(.5, 96, -3) > .01) return;
                defaultQuads = itemModel(mc).getQuads(null,null,net.minecraft.util.RandomSource.create(73)).size();
                need(defaultQuads > 0, "actual default inventory geometry");
                place(mc, ROOT.below(), Direction.UP);
                next();
            }
            case 1 -> {
                if (tile == null || !player.getMainHandItem().isEmpty()) return;
                var surface = tile.armShape().geometry().surface(0);
                need(surface.topRight.x - surface.topLeft.x == 16, "fresh full-width screen");
                notifyServer(0); next();
            }
            case 2 -> {
                if (!ack(mc, 0) || mc.gameMode.getPlayerMode() != GameType.CREATIVE || !aim(mc,tile)) return;
                use(mc); next();
            }
            case 3 -> {
                if (!(mc.screen instanceof NativeScreenScreen screen)) return;
                need(screen.page() == 0, "ordinary right-click opens Displays");
                click(screen, 104, 0);
                click(screen, 95, 0);
                click(screen, 1700, 0);
                click(screen, 1701, 0);
                click(screen, 1702, 0);
                click(screen, 1702, 1);
                var fields = screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
                fields.get(0).setValue("2"); fields.get(1).setValue("8"); fields.get(4).setValue("12");
                screenshot = "display-arm-configuration";
                next();
            }
            case 4 -> {
                if (screenshot != null || tile == null || !tile.arm().small() || tile.arm().pose().height != 8) return;
                var arm = tile.armShape().geometry();
                need(arm.surface(0).topRight.x - arm.surface(0).topLeft.x == 12 && arm.hasSurface(1), "small, half-height input assembly");
                player.closeContainer(); notifyServer(1); next();
            }
            case 5 -> {
                if (!ack(mc, 1) || mc.gameMode.getPlayerMode() != GameType.SURVIVAL
                        || !player.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get()) || !aim(mc,tile)) return;
                use(mc); next();
            }
            case 6 -> {
                if (!(mc.screen instanceof NativeScreenScreen screen)) return;
                need(screen.page() == 0 && screen.button(104).getMessage().getString().equals("Size: Small"), "Configurator reopens same dedicated Displays tab");
                player.closeContainer(); notifyServer(2); next();
            }
            case 7 -> {
                if (!ack(mc,2) || !player.getMainHandItem().is(NativeScreenRegistrations.ALIGNIFIER.get()) || !aim(mc,tile)) return;
                alignifierModels.add(itemModel(mc));
                mc.options.keyUse.setDown(true); use(mc); next();
            }
            case 8 -> {
                if (!player.isUsingItem()) return;
                if (tile.arm().pose().forward == 4) { mc.options.keyUp.setDown(true); return; }
                mc.options.keyUp.setDown(false);
                stop(mc); mc.options.keyShift.setDown(true); next();
            }
            case 9, 13 -> {
                if (++settle < 4) return;
                mc.gameMode.useItem(player, InteractionHand.MAIN_HAND); next();
            }
            case 10, 14 -> {
                int mode = stage == 10 ? 1 : 2;
                if (NativeAlignifierItem.mode(player.getMainHandItem()) != mode) return;
                alignifierModels.add(itemModel(mc));
                mc.options.keyShift.setDown(false); next();
            }
            case 11, 15 -> {
                if (!aim(mc,tile)) return;
                mc.options.keyUse.setDown(true); use(mc); next();
            }
            case 12, 16 -> {
                if (!player.isUsingItem()) return;
                if (++settle == 1) { player.setYRot(player.getYRot()+12); player.setXRot(player.getXRot()-6); }
                if (stage==12?tile.arm().pose().yaw==0:tile.arm().pose().roll==0) return;
                stop(mc);
                if(stage==12)mc.options.keyShift.setDown(true);
                next();
            }
            case 17 -> {
                if (!shot) { shot = true; screenshot = "display-arm-posed-world"; return; }
                if (screenshot != null) return;
                need(alignifierModels.size()==3,"three authored Alignifier icons are selected by the held mode");
                notifyServer(3); next();
            }
            case 18 -> {
                if (!ack(mc,3) || !player.getMainHandItem().is(NativeScreenRegistrations.DISPLAY_ARM_ITEM.get())
                        || player.position().distanceToSqr(4.5,96,-2)>.01) return;
                need(itemModel(mc).getQuads(null,null,net.minecraft.util.RandomSource.create(73)).size()>defaultQuads,
                        "configured inventory geometry includes the optional input deck");
                place(mc,NativeDisplayArmPlayerFixture.REPLACED.south(),Direction.NORTH); next();
            }
            case 19 -> {
                if (!(mc.level.getBlockEntity(NativeDisplayArmPlayerFixture.REPLACED) instanceof NativeScreenEntity)) return;
                notifyServer(4); next();
            }
            case 20 -> {
                if (!ack(mc,4)) return;
                System.out.println("[vandorlabs][display-arm-player] client PASS Displays and Arm tabs, Configurizer, real drag input and configured remount");
                mc.stop(); next();
            }
            default -> {}
        }
    }

    private static net.minecraft.client.resources.model.BakedModel itemModel(Minecraft mc) {
        var model = mc.getItemRenderer().getModel(mc.player.getMainHandItem(),mc.level,mc.player,0);
        need(model!=mc.getModelManager().getMissingModel(),"held item uses real baked artwork");
        return model;
    }

    private static void place(Minecraft mc,BlockPos support,Direction face) {
        var hit=support.getCenter().add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5));
        mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,new BlockHitResult(hit,face,support,false));
    }

    private static boolean aim(Minecraft mc, NativeScreenEntity tile) {
        if (tile == null || mc.screen != null) return false;
        var p = tile.armShape().geometry().display.point(0,0,-1.02);
        var direction = new Vec3(p.x/16,p.y/16,p.z/16).add(Vec3.atLowerCornerOf(ROOT)).subtract(mc.player.getEyePosition()).normalize();
        mc.player.setYRot((float)Math.toDegrees(Math.atan2(-direction.x,direction.z)));
        mc.player.setXRot((float)-Math.toDegrees(Math.asin(direction.y)));
        return ++settle >= 5;
    }

    private static void use(Minecraft mc) {
        mc.gameRenderer.pick(1);
        var event = new InputEvent.InteractionKeyMappingTriggered(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
        NeoForge.EVENT_BUS.post(event);
        need(event.isCanceled(), "actual use input picked the posed arm");
    }

    private static void stop(Minecraft mc) { mc.options.keyUse.setDown(false); mc.gameMode.releaseUsingItem(mc.player); }
    private static void next() { stage++; settle = 0; }
    private static void notifyServer(int step) { PacketDistributor.sendToServer(new NativeDisplayArmPlayerFixture.Step(step)); }
    private static boolean ack(Minecraft mc,int step) { return mc.level.getBlockState(NativeDisplayArmPlayerFixture.ACK.east(step)).is(Blocks.EMERALD_BLOCK); }
    private static void click(NativeScreenScreen screen,int id,int mouse) {
        var button=screen.button(id);
        need(button!=null&&screen.mouseClicked(button.getX()+button.getWidth()*.5,button.getY()+8,mouse),"click option " + id);
    }
    private static void need(boolean ok,String message) { if(!ok)throw new AssertionError("Display Arm client stage " + stage + ": " + message); }
    private NativeDisplayArmPlayerChecks() {}
}
