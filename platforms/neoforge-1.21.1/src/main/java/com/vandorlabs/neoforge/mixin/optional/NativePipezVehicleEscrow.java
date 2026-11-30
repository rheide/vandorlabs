package com.vandorlabs.neoforge.mixin.optional;

import com.vandorlabs.neoforge.vehicle.NativeVehiclePipez;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The original parked pipe pauses while the vehicle journal holds its terrain. */
@Pseudo
@Mixin(targets = "de.maxhenkel.pipez.blocks.tileentity.PipeLogicTileEntity", remap = false)
public abstract class NativePipezVehicleEscrow {
    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true, remap = false)
    private void vandorlabs$freezePipe(CallbackInfo result) {
        if (NativeVehiclePipez.tickHeld((BlockEntity) (Object) this)) result.cancel();
    }
}
