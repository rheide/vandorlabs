package com.vandorlabs.neoforge.vehicle.client;

import com.vandorlabs.neoforge.glass.NativeGlassDisplay;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.neoforge.vehicle.NativeVehicleTransferChecks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Captures both sides of the carried glazing from the actual entity renderer. */
@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeVehicleGlassPlayerChecks {
    private static int side, frames;

    @SubscribeEvent public static void frame(RenderFrameEvent.Post event) {
        if (!NativeVehicleTransferChecks.glassGallery()) return;
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null || !client.player.isSpectator()
                || client.screen != null || client.getOverlay() != null) return;
        client.options.hideGui = true;
        var mark = NativeVehicleTransferChecks.GLASS_GALLERY_MARK;
        var signal = client.level.getBlockState(mark);
        if (signal.is(Blocks.GOLD_BLOCK)) {
            if (side != 2) throw new AssertionError("Expected two carried glass captures, got " + side);
            System.out.println("[vandorlabs][vehicle-glass-player] client PASS public vehicle projection/two-sided glazing");
            client.stop();
            return;
        }
        if (side >= 2 || !signal.is(side == 0 ? Blocks.EMERALD_BLOCK : Blocks.DIAMOND_BLOCK)) return;
        var vehicles = client.level.getEntitiesOfClass(NativeGroundVehicle.class, new AABB(mark).inflate(10));
        if (vehicles.isEmpty() || !vehicles.getFirst().admitted() || vehicles.getFirst().visual() == null) return;
        var panels = vehicles.getFirst().visual().cells().stream()
                .filter(cell -> NativeGlassDisplay.fromSnapshot(cell.pos(), cell.state(), cell.appearance()) != null).count();
        if (panels != 2) throw new AssertionError("Expected two public moving glass displays, got " + panels);
        if (++frames < 10) return;
        var file = client.gameDirectory.toPath().toAbsolutePath().getParent()
                .resolve(side == 0 ? "carried-glass-front.png" : "carried-glass-back.png");
        try (var image = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
            image.writeToFile(file);
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("Cannot capture native carried glass", failure);
        }
        side++;
        frames = 0;
    }

    private NativeVehicleGlassPlayerChecks() {}
}
