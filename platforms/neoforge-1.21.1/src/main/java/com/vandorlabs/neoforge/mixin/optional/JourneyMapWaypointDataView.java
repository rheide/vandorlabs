package com.vandorlabs.neoforge.mixin.optional;

import com.vandorlabs.neoforge.vehicle.client.NativeCruiseMapView;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Waypoints taken from the player and distances calculated in the waypoint list. */
@Pseudo
@Mixin(targets = {"journeymap.api.client.waypoint.ClientWaypointFactoryImpl",
        "journeymap.client.ui.waypointmanager.WaypointManagerQueryService"}, remap = false)
abstract class JourneyMapWaypointDataView {
    @Redirect(method = "of", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getX()D"), require = 0)
    private static double vandorlabs$waypointX(LocalPlayer player) {
        return NativeCruiseMapView.position(player).x;
    }

    @Redirect(method = "of", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getY()D"), require = 0)
    private static double vandorlabs$waypointY(LocalPlayer player) {
        return NativeCruiseMapView.position(player).y;
    }

    @Redirect(method = "of", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getZ()D"), require = 0)
    private static double vandorlabs$waypointZ(LocalPlayer player) {
        return NativeCruiseMapView.position(player).z;
    }

    @Redirect(method = "lambda$buildWaypointRows$7", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;position()Lnet/minecraft/world/phys/Vec3;"), require = 0)
    private static Vec3 vandorlabs$waypointDistanceOrigin(LocalPlayer player) {
        return NativeCruiseMapView.position(player);
    }
}
