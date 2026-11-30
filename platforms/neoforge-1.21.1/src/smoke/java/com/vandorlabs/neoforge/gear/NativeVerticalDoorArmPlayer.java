package com.vandorlabs.neoforge.gear;

import com.vandorlabs.neoforge.door.NativeLargeDoorBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import static com.vandorlabs.neoforge.gear.NativeVerticalDoorArmFixture.*;

@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeVerticalDoorArmPlayer {
    private static boolean ready, finished;
    private static int ticks;

    @SubscribeEvent public static void message(ClientChatReceivedEvent.System event) {
        if (enabled() && event.getMessage().getString().equals(DONE)) ready = true;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!enabled() || finished) return;
        var game = Minecraft.getInstance();
        if (game.screen instanceof AccessibilityOnboardingScreen intro) { intro.onClose(); return; }
        var player = game.player;
        if (player == null || game.level == null || game.gameMode == null) return;
        require(++ticks < 960, "player timeout pos=" + player.position() + " mode=" + game.gameMode.getPlayerMode()
                + " slot=" + player.getInventory().selected + " hand=" + player.getMainHandItem()
                + " door=" + game.level.getBlockState(CROSSING) + " ready=" + ready);
        if (!ready || game.gameMode.getPlayerMode() != GameType.SURVIVAL || !player.getMainHandItem().isEmpty()) return;
        var door = game.level.getBlockState(CROSSING);
        var peer = game.level.getBlockState(CROSSING.south());
        if (!(door.getBlock() instanceof NativeLargeDoorBlock) || !(peer.getBlock() instanceof NativeLargeDoorBlock)
                || !door.getValue(NativeLargeDoorBlock.OPEN) || !peer.getValue(NativeLargeDoorBlock.OPEN)) return;
        var material = wide() ? com.vandorlabs.neoforge.surface.NativeSurfaceBindings.BLOCK : Blocks.DIAMOND_BLOCK;
        if (payloadCells(END).stream().anyMatch(cell -> !game.level.getBlockState(cell).is(material))) return;
        finished = true;
        System.out.println("[vandorlabs][vertical-door-arm-player] client PASS visible joined doorway and returned payload");
        game.stop();
    }

    private NativeVerticalDoorArmPlayer() {}
}
