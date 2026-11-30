package com.vandorlabs.neoforge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Choose the model's riding pose for this rider, including when nearby crew are seated. */
@Mixin(LivingEntityRenderer.class)
public abstract class NativeCabinRiderRenderMixin {
    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;shouldRiderSit()Z"))
    private boolean vandorlabs$cabinPose(Entity vehicle, Operation<Boolean> original,
                                         @Local(argsOnly = true) LivingEntity rider) {
        return (!(vehicle instanceof NativeGroundVehicle craft) || !craft.walkingInCabin(rider)) && original.call(vehicle);
    }
}
