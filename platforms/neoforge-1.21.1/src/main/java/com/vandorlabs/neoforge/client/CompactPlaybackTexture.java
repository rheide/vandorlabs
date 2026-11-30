package com.vandorlabs.neoforge.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.vandorlabs.animation.CompactAnimationDecoder;
import java.io.IOException;
import javax.imageio.ImageIO;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

/** Supplies Minecraft's normal upload path with a decoded image on first use or reload. */
public final class CompactPlaybackTexture extends SimpleTexture {
    private CompactPlaybackTexture(ResourceLocation location) { super(location); }

    public static TextureImage fallback(ResourceManager resources, ResourceLocation id) {
        String path = id.getPath();
        if (!id.getNamespace().equals("vandorlabs") || !path.endsWith("_animated.png")
                || !(path.startsWith("textures/playback/") || path.startsWith("textures/screen_media/"))) return null;
        if (resources.getResource(id).isPresent()) return null;
        var packed = resources.getResource(id.withPath(path.substring(0, path.length() - 4) + ".anim"));
        if (packed.isEmpty()) return null;
        var base = id.withPath(path.substring(0, path.length() - "_animated.png".length()) + "_static.png");
        // Deltas refer to this pack's base. A static-only resource-pack override must not tint the animation.
        var provider = packed.get().source().getResource(PackType.CLIENT_RESOURCES, base);
        try (var stationary = provider == null ? resources.open(base) : provider.get();
             var encoded = packed.get().open()) {
            var baseImage = ImageIO.read(stationary);
            if (baseImage == null) throw new IOException("Invalid playback base " + base);
            var image = CompactAnimationDecoder.decode(baseImage, encoded).strip;
            var result = new NativeImage(image.getWidth(), image.getHeight(), false);
            int[] row = new int[image.getWidth()];
            for (int y = 0; y < image.getHeight(); y++) {
                image.getRGB(0, y, row.length, 1, row, 0, row.length);
                for (int x = 0; x < row.length; x++) {
                    int argb = row[x];
                    result.setPixelRGBA(x, y, net.minecraft.util.FastColor.ABGR32.fromArgb32(argb));
                }
            }
            return new TextureImage(null, result);
        } catch (IOException | IllegalArgumentException invalid) {
            return new TextureImage(new IOException("Invalid compact animation " + id, invalid));
        }
    }
}
