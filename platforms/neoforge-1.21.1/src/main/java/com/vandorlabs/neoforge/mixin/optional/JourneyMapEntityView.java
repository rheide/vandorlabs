package com.vandorlabs.neoforge.mixin.optional;

import com.vandorlabs.neoforge.vehicle.client.NativeCruiseMapView;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets="journeymap.client.model.entity.EntityDTO", remap=false)
abstract class JourneyMapEntityView {
    @Redirect(method="update", at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;position()Lnet/minecraft/world/phys/Vec3;"),require=0)
    private Vec3 vandorlabs$route(LivingEntity entity) {
        return NativeCruiseMapView.project(entity, entity.position());
    }

    @Redirect(method="getPosition", at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;position()Lnet/minecraft/world/phys/Vec3;"),require=0)
    private Vec3 vandorlabs$currentRoute(Entity entity) {
        return NativeCruiseMapView.project(entity, entity.position());
    }

    @Redirect(method="update", at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;chunkPosition()Lnet/minecraft/world/level/ChunkPos;"),require=0)
    private ChunkPos vandorlabs$routeChunk(LivingEntity entity) {
        var physical = entity.position();
        var route = NativeCruiseMapView.project(entity, physical);
        return physical == route ? entity.chunkPosition() : new ChunkPos(BlockPos.containing(route));
    }

    @Redirect(method="update", at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;getBlockY()I"),require=0)
    private int vandorlabs$routeAltitude(LivingEntity entity) {
        return net.minecraft.util.Mth.floor(NativeCruiseMapView.project(entity, entity.position()).y);
    }
}
