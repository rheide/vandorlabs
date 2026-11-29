package com.vandorlabs.client;

import com.google.common.util.concurrent.ListenableFuture;
import com.vandorlabs.vehicle.*;
import java.util.concurrent.ExecutionException;
import net.minecraft.client.Minecraft;
import net.minecraft.world.WorldServer;

/** Check installed mod registrations in their native integrated server world. */
final class OptionalDecorLiveChecks {
    private static ListenableFuture<?> pending;

    static boolean tick(Minecraft mc) {
        if (pending == null) {
            if (mc.getIntegratedServer() == null || mc.player == null) return false;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.displayGuiScreen(null);
            pending = mc.getIntegratedServer().addScheduledTask(() -> {
                WorldServer world = mc.getIntegratedServer().getWorld(0);
                StructuralDecorChecks.verify(world);
                IndustrialDecorChecks.run(world);
                ScienceFictionBuildingChecks.run(world);
            });
        }
        if (!pending.isDone()) return false;
        try {
            pending.get();
            if (net.minecraftforge.fml.common.Loader.isModLoaded("fp") && !OptionalDecorTaxiChecks.tick(mc)) return false;
            System.out.println("[vandorlabs] optional-decor PASS");
            return true;
        } catch (ExecutionException failure) {
            throw new IllegalStateException("Optional decoration checks", failure.getCause());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }
}
