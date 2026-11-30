package com.vandorlabs.neoforge.mixin.optional;

import com.vandorlabs.neoforge.vehicle.client.NativeCruiseMapView;
import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Map centering, coordinate captions and cave-layer selection use the same geographic frame. */
@Pseudo
@Mixin(targets = {"journeymap.client.ui.minimap.MiniMap", "journeymap.client.ui.fullscreen.Fullscreen"}, remap = false)
abstract class JourneyMapCartographyView {
    @Redirect(method = "drawMap", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;getPosition()Lnet/minecraft/world/phys/Vec3;"), require = 0)
    private Vec3 vandorlabs$cameraPosition(Camera camera) {
        return NativeCruiseMapView.cameraPosition(camera);
    }

    @Redirect(method = {"getLocation", "refreshState"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getX()D"), require = 0)
    private double vandorlabs$locationX(LocalPlayer player) {
        return NativeCruiseMapView.position(player).x;
    }

    @Redirect(method = {"getLocation", "refreshState"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getZ()D"), require = 0)
    private double vandorlabs$locationZ(LocalPlayer player) {
        return NativeCruiseMapView.position(player).z;
    }

    @Redirect(method = {"getLocation", "refreshState", "toggleFollow"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getBlockY()I"), require = 0)
    private int vandorlabs$locationY(LocalPlayer player) {
        return Mth.floor(NativeCruiseMapView.position(player).y);
    }

    @Redirect(method = {"getLocation", "refreshState"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getBoundingBox()Lnet/minecraft/world/phys/AABB;"), require = 0)
    private AABB vandorlabs$locationBounds(LocalPlayer player) {
        return NativeCruiseMapView.bounds(player);
    }
}
