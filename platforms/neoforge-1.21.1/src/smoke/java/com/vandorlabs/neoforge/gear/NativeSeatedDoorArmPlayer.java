package com.vandorlabs.neoforge.gear;

import com.vandorlabs.neoforge.door.NativeLargeDoorBlock;
import com.vandorlabs.neoforge.surface.NativeSurfaceBindings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.world.level.GameType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import static com.vandorlabs.neoforge.gear.NativeSeatedDoorArmFixture.*;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeSeatedDoorArmPlayer {
    private static boolean ready, finished;
    private static int ticks;

    @SubscribeEvent public static void message(ClientChatReceivedEvent.System event) {
        if (!phase().isEmpty() && event.getMessage().getString().equals(DONE)) ready = true;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (phase().isEmpty() || finished) return;
        var game = Minecraft.getInstance();
        if (game.screen instanceof AccessibilityOnboardingScreen intro) { intro.onClose(); return; }
        var player = game.player;
        if (player == null || game.level == null || game.gameMode == null) return;
        require(++ticks < 1100, "player timeout pos=" + player.position() + " mode=" + game.gameMode.getPlayerMode()
                + " slot=" + player.getInventory().selected + " hand=" + player.getMainHandItem() + " ready=" + ready);
        if (!ready || game.gameMode.getPlayerMode() != GameType.SURVIVAL || !player.getMainHandItem().isEmpty()) return;
        var crossing = game.level.getBlockState(HATCH).getBlock();
        if (phase().equals("prepare") ? !(crossing instanceof NativeLargeDoorBlock) : !(crossing instanceof NativeGearBlock)) return;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (!game.level.getBlockState(BOTTOM.offset(x, 0, z)).is(NativeSurfaceBindings.BLOCK)) return;
        }
        finished = true;
        System.out.println("[vandorlabs][seated-door-arm-player] client PASS " + phase());
        game.stop();
    }

    private NativeSeatedDoorArmPlayer() {}
}
