package com.vandorlabs.neoforge.mixin.optional;

import com.vandorlabs.neoforge.vehicle.client.NativeCruiseMapView;
import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = {"journeymap.client.render.ingame.WaypointRenderer",
        "journeymap.client.ui.waypointmanager.waypoint.WaypointEditor"}, remap = false)
abstract class JourneyMapWaypointView {
    @Redirect(method="renderWaypoint", at=@At(value="INVOKE",target="Lnet/minecraft/client/player/LocalPlayer;position()Lnet/minecraft/world/phys/Vec3;"),require=0)
    private Vec3 vandorlabs$waypointOrigin(LocalPlayer player) {
        return NativeCruiseMapView.position(player);
    }

    @Redirect(method="renderWaypoint", at=@At(value="INVOKE",target="Lnet/minecraft/client/Camera;getPosition()Lnet/minecraft/world/phys/Vec3;"),require=0)
    private Vec3 vandorlabs$waypointCamera(Camera camera) {
        return NativeCruiseMapView.cameraPosition(camera);
    }

    @Redirect(method = "buildNewWaypoint", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;blockPosition()Lnet/minecraft/core/BlockPos;"), require = 0)
    private BlockPos vandorlabs$waypointPosition(LocalPlayer player) {
        return BlockPos.containing(NativeCruiseMapView.position(player));
    }
}
