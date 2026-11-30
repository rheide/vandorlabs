package com.vandorlabs.neoforge.transfer.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Observes the actual moving renderers' layer and atlas bindings on a connected client. */
public final class NativeVanillaGlassMaterialProof {
    private static final Map<ResourceLocation, Block> SPRITES = Map.of(
            ResourceLocation.withDefaultNamespace("block/glass"), Blocks.GLASS,
            ResourceLocation.withDefaultNamespace("block/red_stained_glass"), Blocks.RED_STAINED_GLASS,
            ResourceLocation.withDefaultNamespace("block/tinted_glass"), Blocks.TINTED_GLASS);

    public static void verify(Consumer<MultiBufferSource> render) {
        var seen = new HashSet<ResourceLocation>();
        render.accept(layer -> (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (sink, method, args) -> {
                    if (method.getName().equals("putBulkData") && args != null && args.length > 1 && args[1] instanceof BakedQuad face) {
                        var sprite = face.getSprite().contents().name();
                        var block = SPRITES.get(sprite);
                        if (block != null) {
                            if (layer != ItemBlockRenderTypes.getChunkRenderType(block.defaultBlockState()))
                                throw new AssertionError("Vanilla palette layer mismatch for " + sprite + ": " + layer);
                            seen.add(sprite);
                        }
                    }
                    if (method.getReturnType() == VertexConsumer.class) return sink;
                    return null;
                }));
        if (!seen.equals(SPRITES.keySet())) throw new AssertionError("Expected all three vanilla glass materials, got " + seen);
    }

    private NativeVanillaGlassMaterialProof() {}
}
