package com.vandorlabs.neoforge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import java.util.function.Predicate;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Resolve a provisional articulated entity pick against the same section poses used to draw it. */
@Mixin(GameRenderer.class)
public abstract class NativeVehiclePickMixin {
    @WrapOperation(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/ProjectileUtil;getEntityHitResult("
                    + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;"
                    + "Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;"))
    private EntityHitResult vandorlabs$posePick(Entity actor, Vec3 start, Vec3 end, AABB area,
                                               Predicate<Entity> eligible, double limit,
                                               Operation<EntityHitResult> original, @Local(argsOnly = true) float partial) {
        var broad = original.call(actor, start, end, area, eligible, limit);
        if (broad == null || !articulated(broad.getEntity())) return broad;

        // An empty corner of the combined bounds may conceal a closer entity or a terrain hit.
        var closest = original.call(actor, start, end, area, eligible.and(candidate -> !articulated(candidate)), limit);
        double distance = closest == null ? limit : start.distanceToSqr(closest.getLocation());
        for (var candidate : actor.level().getEntities(actor, area, eligible.and(NativeVehiclePickMixin::articulated))) {
            var craft = (NativeGroundVehicle) candidate;
            if (actor.getRootVehicle() == craft.getRootVehicle() && !craft.canRiderInteract()
                    && !craft.getBoundingBox().contains(start)) continue;
            var point = craft.pickBody(actor, start, end, partial);
            if (point == null) continue;
            double hitDistance = start.distanceToSqr(point);
            if (hitDistance < distance) {
                closest = new EntityHitResult(craft, point);
                distance = hitDistance;
            }
        }
        return closest;
    }

    private static boolean articulated(Entity candidate) {
        return candidate instanceof NativeGroundVehicle craft && craft.bodyCount() > 1;
    }
}
