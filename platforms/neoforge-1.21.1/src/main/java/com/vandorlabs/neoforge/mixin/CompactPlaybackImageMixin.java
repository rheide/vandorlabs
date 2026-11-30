package com.vandorlabs.neoforge.mixin;

import com.vandorlabs.neoforge.client.CompactPlaybackTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** TextureImage is a protected nested type. Its normal PNG loading remains the fallback. */
@Mixin(targets = "net.minecraft.client.renderer.texture.SimpleTexture$TextureImage")
abstract class CompactPlaybackImageMixin {
    @Inject(method = "load", at = @At("HEAD"), cancellable = true)
    private static void vandorlabs$decodeAnimation(ResourceManager resources, ResourceLocation id,
                                                   CallbackInfoReturnable<Object> callback) {
        Object image = CompactPlaybackTexture.fallback(resources, id);
        if (image != null) callback.setReturnValue(image);
    }
}
