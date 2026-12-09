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
    private static net.minecraft.client.LoadingScreenRenderer loading;
    @SubscribeEvent public static void unload(net.minecraftforge.event.world.WorldEvent.Unload event) {
        Minecraft mc=Minecraft.getMinecraft();
        if(event.getWorld()==mc.world && event.getWorld().isRemote && System.nanoTime()<suppressUntil && mc.loadingScreen!=null) {
            loading=mc.loadingScreen;
            mc.loadingScreen=null;
        }
    }
    private static void restoreLoading() {
        if(loading!=null){Minecraft.getMinecraft().loadingScreen=loading;loading=null;}
    }
    public static void accept(MessageOrbit msg) {
        mapping = msg.mapping;
        if (msg.crossing) {
            suppressUntil = System.nanoTime() + 5_000_000_000L;
            OrbitSurface.beginCrossing();
        }
        apply();
    }
    private static void apply() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mapping != null && mc.world != null && mc.world.provider instanceof OrbitProvider)
            ((OrbitProvider)mc.world.provider).mapping = mapping;
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) { apply(); restoreLoading(); }
    @SubscribeEvent public static void gui(GuiOpenEvent event) {
        if (event.getGui() instanceof GuiDownloadTerrain && System.nanoTime() < suppressUntil) {
            restoreLoading();
            suppressUntil = 0;
            event.setCanceled(true);
        }
    }
}
