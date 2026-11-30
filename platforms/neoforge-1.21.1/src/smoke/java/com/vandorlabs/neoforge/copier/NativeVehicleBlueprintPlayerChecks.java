package com.vandorlabs.neoforge.copier;

import static com.vandorlabs.neoforge.copier.NativeVehicleBlueprintFixture.*;

import com.vandorlabs.neoforge.copier.client.NativeCopyScreen;
import com.vandorlabs.neoforge.screen.NativeChipJournal;
import com.vandorlabs.neoforge.screen.NativeScreenEntity;
import com.vandorlabs.neoforge.vehicle.NativeVehicleBindings;
import com.vandorlabs.neoforge.vehicle.client.NativeVehicleControllerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeVehicleBlueprintPlayerChecks {
    private static int stage, frames, ticks;
    private static String message = "";
    private static boolean stationReady;

    @SubscribeEvent public static void chat(ClientChatReceivedEvent.System event) {
        if (enabled()) {
            message = event.getMessage().getString();
            if (message.equals("Source hull ready")) stationReady = true;
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!enabled()) return;
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof AccessibilityOnboardingScreen intro) { intro.onClose(); return; }
        var player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null) return;
        var world = mc.level;
        require(++ticks < 1500, "Vehicle Chip construction stage=" + stage + " mode=" + mc.gameMode.getPlayerMode()
                + " held=" + player.getMainHandItem() + " slot=" + player.getInventory().selected + " pos=" + player.position()
                + " screen=" + mc.screen + " message=" + message + " ready=" + (world.getBlockEntity(COPY) instanceof NativeCopyControllerEntity copy
                ? copy.status() + "/" + copy.error() : "no copy controller"));
        mc.getToasts().clear();
        mc.gui.getChat().clearMessages(false);
        frames++;
        switch (stage) {
            case 0 -> {
                if (mc.screen != null || !player.onGround() || mc.gameMode.getPlayerMode() != GameType.SURVIVAL
                        || mount(world, SOURCE_MOUNT) == null || !NativeChipJournal.vehicle(player.getMainHandItem())) return;
                use(mc, SOURCE_MOUNT, Direction.WEST);
                next();
            }
            case 1 -> {
                if (!player.getMainHandItem().isEmpty() || !mount(world, SOURCE_MOUNT).visual().contents().occupied()) return;
                use(mc, SOURCE, Direction.SOUTH);
                next();
            }
            case 2 -> {
                if (!(mc.screen instanceof NativeVehicleControllerScreen screen) || !screen.getMenu().mayChangeSecurity()
                        || awaitsHull() && !stationReady) return;
                click(screen, screen.scanButton());
                next();
            }
            case 3 -> {
                if (!(mc.screen instanceof NativeVehicleControllerScreen screen) || screen.getMenu().blocks() == 0) return;
                require(screen.getMenu().blocks() == CELLS, "complete hull scan at stage " + stage + ": "
                        + screen.getMenu().blocks() + " " + message);
                click(screen, screen.designTab());
                screen.designName().setValue(NAME);
                click(screen, screen.writeDesignButton());
                next();
            }
            case 4 -> {
                if (!message.equals("Wrote Vehicle Chip")) return;
                player.closeContainer();
                next();
            }
            case 5 -> {
                if (mc.screen != null || frames < 5 || !player.getMainHandItem().isEmpty()) return;
                use(mc, SOURCE_MOUNT, Direction.WEST);
                next();
            }
            case 6 -> {
                if (!NAME.equals(NativeChipJournal.vehicleName(player.getMainHandItem()))) {
                    for (int slot = 0; slot < 9; slot++) if (NAME.equals(NativeChipJournal.vehicleName(player.getInventory().getItem(slot))))
                        player.getInventory().selected = slot;
                    return;
                }
                if (frames < 5) return;
                use(mc, COPY_MOUNT, Direction.UP);
                next();
            }
            case 7 -> {
                if (!player.getMainHandItem().isEmpty() || !mount(world, COPY_MOUNT).visual().contents().occupied()) return;
                use(mc, COPY, Direction.NORTH);
                next();
            }
            case 8 -> {
                if (!(mc.screen instanceof NativeCopyScreen screen)) return;
                click(screen, screen.control(11));
                var slider = screen.heightSlider();
                double x = slider.getX() + 4 + (slider.getWidth() - 8) * (HEIGHT - 1) / 15.0;
                double y = slider.getY() + 5;
                require(screen.mouseClicked(x, y, 0), "set Copy height through its slider");
                screen.mouseReleased(x, y, 0);
                require(slider.getIntValue() == HEIGHT, "set the full hull height");
                screen.incrementField().setValue("7");
                next();
            }
            case 9 -> {
                if (!(mc.screen instanceof NativeCopyScreen screen)
                        || !(world.getBlockEntity(COPY) instanceof NativeCopyControllerEntity copy)
                        || copy.output() == null || !copy.settings().chip || copy.settings().height != HEIGHT || copy.settings().increment != 7) return;
                click(screen, screen.control(1));
                next();
            }
            case 10 -> {
                if (!(mc.screen instanceof NativeCopyScreen screen)) return;
                var error = screen.getMenu().tile.error();
                require(error.isEmpty() || error.startsWith("Missing material:"), "copy refusal: " + error);
                if (!message.equals("Exact journal supplied")) return;
                click(screen, screen.control(1));
                next();
            }
            case 11 -> {
                if (!(world.getBlockEntity(COPY) instanceof NativeCopyControllerEntity copy)) return;
                require(frames < 20 || copy.busy() || copy.error().isEmpty(), "copy after exact supplies: " + copy.error());
                if (copy.busy()
                        || !copy.status().equals("Copy complete") || !world.getBlockState(OUTPUT).is(NativeVehicleBindings.CONTROLLER)
                        || !(world.getBlockEntity(OUTPUT.offset(CONSOLE)) instanceof NativeScreenEntity panel)
                        || panel.chipView() == null || panel.chipView().journal == null) return;
                require(panel.chipView().journal.title.equals("Survey log"), "copied Console shows its exact physical journal");
                player.closeContainer();
                aim(mc, OUTPUT.getCenter());
                next();
            }
            case 12 -> {
                if (frames < 6 || mc.screen != null) return;
                capture(mc);
                use(mc, OUTPUT, Direction.EAST);
                next();
            }
            case 13 -> {
                if (!(mc.screen instanceof NativeVehicleControllerScreen screen) || !screen.getMenu().mayChangeSecurity()) return;
                require(screen.getMenu().designName.equals(NAME), "the new Controller opens for its constructing owner");
                click(screen, screen.scanButton());
                next();
            }
            case 14 -> {
                if (!(mc.screen instanceof NativeVehicleControllerScreen screen) || screen.getMenu().blocks() == 0) return;
                require(screen.getMenu().blocks() == CELLS, "complete hull scan at stage " + stage + ": "
                        + screen.getMenu().blocks() + " " + message);
                System.out.println("[vandorlabs][vehicle-blueprint-player] client PASS write, withdraw, mount, exact Survival construction and restored Controller scan");
                mc.stop();
            }
            default -> {}
        }
    }

    private static void next() { stage++; frames = 0; }

    private static void use(Minecraft mc, BlockPos pos, Direction face) {
        var point = pos.getCenter().add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5));
        aim(mc, point);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(point, face, pos, false));
    }

    private static void aim(Minecraft mc, Vec3 point) {
        var player = mc.player;
        var direction = point.subtract(player.getEyePosition());
        player.setYRot((float)Math.toDegrees(Math.atan2(-direction.x, direction.z)));
        player.setXRot((float)-Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance())));
        player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround()));
    }

    private static void click(Screen screen, Button button) {
        require(screen.mouseClicked(button.getX() + button.getWidth() / 2D, button.getY() + 10, 0), "ordinary dialog click " + button.getMessage());
    }

    private static void capture(Minecraft mc) {
        try (var picture = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            picture.writeToFile(mc.gameDirectory.toPath().toAbsolutePath().getParent().resolve("copied-vehicle-blueprint.png"));
        } catch (java.io.IOException failure) { throw new IllegalStateException("Capture copied vehicle", failure); }
    }

    private NativeVehicleBlueprintPlayerChecks() {}
}
