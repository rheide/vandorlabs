package com.vandorlabs.neoforge.vehicle.client;

import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.apu.NativeApuBlock;
import com.vandorlabs.neoforge.apu.client.NativeApuScreen;
import com.vandorlabs.neoforge.vehicle.NativeApuPlayerFixture;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeApuPlayerChecks {
    private static int stage, ticks, reopenTicks, displayTicks;
    private static boolean wired, carried, parked;
    private static int priorCharge;
    private static NativeGroundVehicle craft;

    @SubscribeEvent public static void message(ClientChatReceivedEvent.System event) {
        if (!NativeApuPlayerFixture.enabled()) return;
        String text = event.getMessage().getString();
        wired |= text.equals(NativeApuPlayerFixture.WIRED);
        carried |= text.equals(NativeApuPlayerFixture.CARRIED);
        parked |= text.equals(NativeApuPlayerFixture.PARKED);
        System.out.println("[vandorlabs][apu-player] stage=" + stage + " " + text);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!NativeApuPlayerFixture.enabled()) return;
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof AccessibilityOnboardingScreen onboarding) { onboarding.onClose(); return; }
        var player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null || mc.getOverlay() != null) return;
        NativeApuPlayerFixture.require(++ticks < 1500, "client stage " + stage + ", screen=" + mc.screen
                + ", slot=" + player.getInventory().selected + ", held=" + player.getMainHandItem());
        var screen = mc.screen instanceof NativeApuScreen apu ? apu : null;
        switch (stage) {
            case 0 -> {
                if (!wired || mc.screen != null || !player.getMainHandItem().isEmpty()) return;
                var animation = net.minecraft.resources.ResourceLocation.parse("vandorlabs:block/apu/fan_running");
                var atlas = mc.getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
                NativeApuPlayerFixture.require(atlas.apply(animation).contents().name().equals(animation)
                        && atlas.apply(net.minecraft.resources.ResourceLocation.parse("vandorlabs:housing/apu_fan")).contents().name()
                                .equals(net.minecraft.resources.ResourceLocation.parse("vandorlabs:housing/apu_fan")),
                        "authored stationary and animated faces stitch on the block atlas");
                NativeVehicleFlightPlayerChecks.aim(mc, Vec3.atCenterOf(NativeApuPlayerFixture.APU));
                if (++displayTicks < 6) return;
                save(mc, "apu-world.png");
                usePlaced(mc);
                stage++;
            }
            case 1 -> {
                if (screen == null || !screen.getMenu().running() || screen.getMenu().fuel() == 0) return;
                NativeApuPlayerFixture.require(mc.level.getBlockState(NativeApuPlayerFixture.APU).getValue(NativeApuBlock.RUNNING)
                                && mc.level.getBlockState(NativeApuPlayerFixture.APU).getValue(NativeApuBlock.INLET) && screen.getMenu().inlet(),
                        "placed renderer uses the running fan model");
                if (++displayTicks < 12) return;
                save(mc, "apu-generator.png");
                press(screen, button(screen, "Run:"), 1);
                press(screen, button(screen, "Redstone"), 0);
                stage++;
            }
            case 2 -> {
                if (screen == null || screen.getMenu().running()) return;
                List<EditBox> settings = screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
                NativeApuPlayerFixture.require(settings.size() == 3, "Redstone has three independent channel fields");
                settings.get(1).setValue(Integer.toString(NativeApuPlayerFixture.POWER_SIGNAL));
                settings.get(2).setValue(Integer.toString(NativeApuPlayerFixture.FUEL_SIGNAL));
                press(screen, button(screen, "Apply"), 0);
                player.closeContainer();
                player.getInventory().selected = 1;
                reopenTicks = ticks + 6;
                stage++;
            }
            case 3 -> {
                if (ticks < reopenTicks || mc.screen != null || !player.getMainHandItem().is(VandorLabsBootstrap.CONFIGURIZER.get())) return;
                usePlaced(mc);
                stage++;
            }
            case 4 -> {
                if (screen == null) return;
                NativeApuPlayerFixture.require(screen.getMenu().initial.mode() == ApuRules.OFF
                        && screen.getMenu().initial.power().contains(NativeApuPlayerFixture.POWER_SIGNAL),
                        "Configurator opens the same saved APU dialog");
                if (ticks < reopenTicks + 20) return;
                player.closeContainer();
                player.getInventory().selected = 0;
                stage++;
            }
            case 5 -> {
                if (!carried || mc.screen != null || !player.getMainHandItem().isEmpty()) return;
                var found = mc.level.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(NativeApuPlayerFixture.ROOT).inflate(10));
                if (found.size() != 1 || !found.getFirst().admitted()) return;
                craft = found.getFirst();
                var local = NativeApuPlayerFixture.APU.subtract(NativeApuPlayerFixture.ROOT);
                var point = craft.position().add(craft.rotateLocalDirection(new Vec3(local.getX(), local.getY() + .5, local.getZ()),
                        craft.getYRot(), craft.hullPitch()));
                NativeVehicleFlightPlayerChecks.aim(mc, point);
                if (!local.equals(craft.hit(player))) return;
                mc.gameMode.interact(player, craft, InteractionHand.MAIN_HAND);
                stage++;
            }
            case 6 -> {
                if (screen == null) return;
                priorCharge = craft.batteryCharge();
                press(screen, button(screen, "Run:"), 0);
                stage++;
            }
            case 7 -> {
                if (screen == null || !screen.getMenu().running() || craft.batteryCharge() <= priorCharge) return;
                save(mc, "apu-carried.png");
                player.closeContainer();
                stage++;
            }
            case 8 -> {
                if (!parked) return;
                System.out.println("[vandorlabs][apu-player] client PASS shared placed and carried dialogs and synchronized rack charge");
                mc.stop();
            }
            default -> throw new IllegalStateException("Unknown APU fixture stage");
        }
    }

    private static void usePlaced(Minecraft mc) {
        var pos = NativeApuPlayerFixture.APU;
        var point = Vec3.atCenterOf(pos).add(0, 0, -.5);
        NativeVehicleFlightPlayerChecks.aim(mc, point);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(point, Direction.NORTH, pos, false));
    }

    private static Button button(NativeApuScreen screen, String label) {
        return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.active && button.getMessage().getString().startsWith(label)).findFirst().orElseThrow();
    }

    private static void press(NativeApuScreen screen, Button button, int mouse) {
        NativeApuPlayerFixture.require(screen.mouseClicked(button.getX() + 5, button.getY() + 5, mouse), "click " + button.getMessage());
    }

    private static void save(Minecraft mc, String name) {
        try (var capture = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            capture.writeToFile(mc.gameDirectory.toPath().toAbsolutePath().getParent().resolve(name));
        } catch (java.io.IOException failed) {
            throw new IllegalStateException("APU fixture capture", failed);
        }
    }

    private NativeApuPlayerChecks() {}
}
