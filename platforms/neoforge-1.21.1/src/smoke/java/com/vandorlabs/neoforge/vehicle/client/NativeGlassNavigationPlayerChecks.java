package com.vandorlabs.neoforge.vehicle.client;

import com.vandorlabs.neoforge.NativeNavigationClient;
import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.client.NativeCubeScreen;
import com.vandorlabs.neoforge.client.NativeGlassScreen;
import com.vandorlabs.neoforge.client.NativeMaterialPicker;
import com.vandorlabs.neoforge.glass.NativeGlassNavigation;
import com.vandorlabs.neoforge.navigation.NativeNavigationImage;
import com.vandorlabs.neoforge.vehicle.NativeGlassNavigationFixture;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.ui.ProgrammableDialogLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeGlassNavigationPlayerChecks {
    private static final BlockPos ROOT = NativeGlassNavigationFixture.ROOT;
    private static final BlockPos FLAT = NativeGlassNavigationFixture.FLAT;
    private static final BlockPos DIAGONAL = NativeGlassNavigationFixture.DIAGONAL;
    private static int stage, ticks;
    private static NativeNavigationImage before;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!NativeGlassNavigationFixture.enabled() || stage < 0) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.gameMode == null || mc.getOverlay() != null) return;
        if (++ticks > 380) {
            var craft = craft(mc);
            capture(mc, "timeout-stage-" + stage);
            throw new AssertionError("Glass Navigation timeout stage=" + stage + " pos=" + mc.player.position()
                + " held=" + mc.player.getMainHandItem() + " mode=" + mc.gameMode.getPlayerMode() + " screen=" + mc.screen
                + " hit=" + mc.hitResult + " flatMap=" + NativeNavigationClient.image(FLAT, 0)
                + " diagonalMap=" + NativeNavigationClient.image(DIAGONAL, 0)
                + (craft == null ? " no craft" : " carriedHit=" + craft.hit(mc.player) + " carriedControl=" + craft.pointsAtMountedControl(mc.player)
                + " carriedFlat=" + NativeNavigationClient.image(craft.getId(), FLAT.subtract(ROOT), 0)
                + " carriedDiagonal=" + NativeNavigationClient.image(craft.getId(), DIAGONAL.subtract(ROOT), 0)));
        }
        switch (stage) {
            case 0 -> {
                if (!ack(mc, 0) || !editing(mc) || !clickPane(mc, FLAT)) return;
                next();
            }
            case 1 -> {
                if (!(mc.screen instanceof NativeGlassScreen screen)) return;
                choose(screen, screen.activePicker(), screen.panel());
                next();
            }
            case 2 -> {
                if (!channels(mc)) return;
                advance(0);
            }
            case 3 -> {
                if (!ack(mc, 1) || !editing(mc) || !clickPane(mc, DIAGONAL)) return;
                next();
            }
            case 4 -> {
                if (!(mc.screen instanceof NativeCubeScreen screen)) return;
                choose(screen, screen.activePicker(), screen.panel());
                next();
            }
            case 5 -> {
                if (!channels(mc)) return;
                advance(1);
            }
            case 6 -> {
                if (!ack(mc, 2) || !playing(mc)) return;
                before = image(0, FLAT);
                if (before == null || !clickPane(mc, FLAT)) return;
                next();
            }
            case 7 -> {
                var image = image(0, FLAT);
                if (image == null || image.zoom() != before.zoom() - 1) return;
                capture(mc, "flat-parked-navigation");
                advance(2);
            }
            case 8 -> {
                if (!ack(mc, 3) || !playing(mc)) return;
                before = image(0, DIAGONAL);
                if (before == null || !clickPane(mc, DIAGONAL)) return;
                next();
            }
            case 9 -> {
                var image = image(0, DIAGONAL);
                if (image == null || image.x() <= before.x()) return;
                capture(mc, "diagonal-parked-navigation");
                advance(3);
            }
            case 10 -> {
                if (!ack(mc, 4) || !playing(mc)) return;
                advance(4);
            }
            case 11 -> {
                var craft = craft(mc);
                if (!ack(mc, 5) || !playing(mc) || craft == null) return;
                var local = DIAGONAL.subtract(ROOT);
                before = image(craft.getId(), local);
                if (before == null || !clickCarried(mc, craft, local)) return;
                next();
            }
            case 12 -> {
                var craft = craft(mc);
                if (craft == null) return;
                var image = image(craft.getId(), DIAGONAL.subtract(ROOT));
                if (image == null || image.zoom() != before.zoom() - 1) return;
                if (image.x() != Math.round(craft.routeX()) || image.z() != Math.round(craft.routeZ()))
                    throw new AssertionError("Carried readout did not follow the vehicle’s relocated position");
                capture(mc, "diagonal-carried-navigation");
                advance(5);
            }
            case 13 -> {
                var craft = craft(mc);
                if (!ack(mc, 6) || !playing(mc) || craft == null) return;
                var local = FLAT.subtract(ROOT);
                before = image(craft.getId(), local);
                if (before == null || !clickCarried(mc, craft, local)) return;
                next();
            }
            case 14 -> {
                var craft = craft(mc);
                if (craft == null) return;
                var image = image(craft.getId(), FLAT.subtract(ROOT));
                if (image == null || image.zoom() != before.zoom() - 1) return;
                capture(mc, "flat-carried-navigation");
                advance(6);
            }
            case 15 -> {
                if (!ack(mc, 7) || craft(mc) != null) return;
                System.out.println("[vandorlabs][glass-navigation-player] client PASS two real pickers/channel edits/nonempty rasters/physical two-sided pan and zoom/moving addresses");
                stage = -1;
                mc.stop();
            }
        }
    }

    private static boolean editing(Minecraft mc) {
        return mc.screen == null && mc.player.getInventory().selected == 0 && mc.gameMode.getPlayerMode() == GameType.CREATIVE
                && mc.player.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get());
    }

    private static boolean playing(Minecraft mc) {
        return mc.screen == null && mc.player.getInventory().selected == 0 && mc.gameMode.getPlayerMode() == GameType.SURVIVAL
                && mc.player.getMainHandItem().isEmpty();
    }

    private static boolean clickPane(Minecraft mc, BlockPos pos) {
        if (!(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)) return false;
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        return true;
    }

    private static boolean clickCarried(Minecraft mc, NativeGroundVehicle craft, BlockPos local) {
        if (!local.equals(craft.hit(mc.player)) || !craft.pointsAtMountedControl(mc.player)) return false;
        mc.gameMode.interact(mc.player, craft, InteractionHand.MAIN_HAND);
        return true;
    }

    private static void choose(AbstractContainerScreen<?> screen, NativeMaterialPicker picker, ProgrammableDialogLayout panel) {
        picker.searchField().setValue("Navigation");
        int index = picker.rows().indexOf(NativeGlassNavigation.CHOICE);
        if (index < 0 || index >= picker.visible() || !screen.mouseClicked(panel.listX + 30, picker.top() + index * 22 + 11, 0))
            throw new AssertionError("Navigation choice missing from actual pane picker");
    }

    private static boolean channels(Minecraft mc) {
        if (!(mc.screen instanceof AbstractContainerScreen<?> screen)) return false;
        var tab = screen.children().stream()
                .filter(child -> child instanceof net.minecraft.client.gui.components.Button button
                        && button.getMessage().getString().equals("Navigation"))
                .map(net.minecraft.client.gui.components.Button.class::cast).findFirst().orElseThrow();
        if (!screen.mouseClicked(tab.getX() + 2, tab.getY() + 2, 0)) return false;
        var field = screen.children().stream().filter(child -> child instanceof EditBox box
                && box.getMessage().getString().equals(com.vandorlabs.ui.GlassNavigationDialog.LABEL)).map(EditBox.class::cast).findFirst().orElseThrow();
        field.setValue("71");
        return true;
    }

    private static NativeNavigationImage image(int craftId, BlockPos pos) {
        var image = NativeNavigationClient.image(craftId, pos, 0);
        return image != null && !image.empty() && !image.writable() && !image.unlinked() ? image : null;
    }

    private static NativeGroundVehicle craft(Minecraft mc) {
        return mc.level.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(ROOT).inflate(12)).stream()
                .filter(NativeGroundVehicle::admitted).findFirst().orElse(null);
    }

    private static boolean ack(Minecraft mc, int op) {
        return mc.level.getBlockState(NativeGlassNavigationFixture.ACK.east(op)).is(Blocks.GOLD_BLOCK);
    }

    private static void capture(Minecraft mc, String name) {
        try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(mc.gameDirectory.toPath().toAbsolutePath().normalize().getParent().resolve(name + ".png"));
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("Glass Navigation screenshot", failure);
        }
    }

    private static void advance(int operation) {
        PacketDistributor.sendToServer(new NativeGlassNavigationFixture.Advance(operation));
        next();
    }

    private static void next() { ticks = 0; stage++; }

    private NativeGlassNavigationPlayerChecks() {}
}
