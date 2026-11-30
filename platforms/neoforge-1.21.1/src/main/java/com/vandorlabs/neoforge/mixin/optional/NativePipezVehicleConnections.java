package com.vandorlabs.neoforge.mixin.optional;

import com.vandorlabs.neoforge.vehicle.NativeVehiclePipez;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep the captured pipe arms while the terrain transaction temporarily hides endpoint capabilities. */
@Pseudo
@Mixin(targets = "de.maxhenkel.pipez.blocks.PipeBlock", remap = false)
public abstract class NativePipezVehicleConnections {
    @Inject(method = "neighborChanged", at = @At("HEAD"), cancellable = true, remap = false)
    private void vandorlabs$freezeConnections(BlockState state, Level level, BlockPos pos, Block block,
                                               BlockPos neighbor, boolean moving, CallbackInfo result) {
        if (NativeVehiclePipez.terrainHeld(level, pos, state)) result.cancel();
    }
}
