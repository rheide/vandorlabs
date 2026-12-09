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
    private static long suppressUntil, crossingStart;
    private static Integer expectedDimension;
    private static net.minecraft.util.math.Vec3d surfaceSky, surfaceFog;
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
            crossingStart=System.nanoTime();
            suppressUntil = crossingStart + 5_000_000_000L;
            Minecraft mc=Minecraft.getMinecraft();
            expectedDimension=mc.world!=null&&mc.world.provider instanceof OrbitProvider?0:OrbitPlanet.dimension;
            if(mc.world!=null && mc.world.provider.getDimension()==0 && mc.player!=null){
                float partial=mc.getRenderPartialTicks();
                surfaceSky=mc.world.getSkyColor(mc.player,partial);
                surfaceFog=mc.world.getFogColor(partial);
            }
            OrbitSurface.beginCrossing();
        }
        apply();
    }
    public static int shaderDimension(int dimension,java.util.List<Integer> packDimensions){
        return OrbitPlanet.type!=null && dimension==OrbitPlanet.dimension && !packDimensions.contains(dimension)
                && packDimensions.contains(0)?0:dimension;
    }
    public static void worldLoadCollection(net.minecraft.client.multiplayer.WorldClient destination){
        boolean crossing=destination!=null && expectedDimension!=null &&
                destination.provider.getDimension()==expectedDimension && System.nanoTime()-crossingStart<30_000_000_000L;
        expectedDimension=null;
        if(!crossing){System.gc();return;}
        if(Boolean.getBoolean("vandorlabs.orbitChecks")){
            long before=System.nanoTime();
            if(Boolean.getBoolean("vandorlabs.measureVanillaOrbitCollection"))System.gc();
            com.vandorlabs.VandorLabs.logger.info("Orbit client world loaded in {} ms; explicit collection {} ms",
                    (before-crossingStart)/1_000_000,(System.nanoTime()-before)/1_000_000);
        }
    }
    private static void apply() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mapping != null && mc.world != null && mc.world.provider instanceof OrbitProvider)
        {
            OrbitProvider provider=(OrbitProvider)mc.world.provider;
            provider.mapping=mapping;
            if(surfaceSky!=null && surfaceFog!=null){
                provider.entrySky=surfaceSky;
                provider.entryFog=surfaceFog;
            }
            if(mc.getRenderViewEntity()!=null)provider.skyBlend=Math.min(1,Math.max(0,
                    (mapping.altitude(mc.getRenderViewEntity().posY)-com.vandorlabs.physics.FlightEnvelope.MAX_ALTITUDE)/512));
        }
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
