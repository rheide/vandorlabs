package com.vandorlabs.client;

import com.vandorlabs.network.MessageOrbit;
import com.vandorlabs.orbit.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

@Mod.EventBusSubscriber(modid="vandorlabs", value=Side.CLIENT)
public final class OrbitView {
    private static OrbitMapping mapping;
    private static long suppressUntil;
    public static void accept(MessageOrbit msg) {
        mapping = msg.mapping;
        if (msg.crossing) suppressUntil = System.nanoTime() + 5_000_000_000L;
        apply();
    }
    private static void apply() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mapping != null && mc.world != null && mc.world.provider instanceof OrbitProvider)
            ((OrbitProvider)mc.world.provider).mapping = mapping;
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) { apply(); }
    @SubscribeEvent public static void gui(GuiOpenEvent event) {
        if (event.getGui() instanceof GuiDownloadTerrain && System.nanoTime() < suppressUntil) {
            suppressUntil = 0;
            event.setCanceled(true);
        }
    }
}
