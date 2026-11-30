package com.vandorlabs.neoforge.vehicle.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.vandorlabs.neoforge.mixin.SegmentedLevelRendererAccessor;
import com.vandorlabs.neoforge.mixin.SegmentedViewAreaInvoker;
import com.vandorlabs.neoforge.vehicle.NativeCruiseTerrain;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.physics.FlightEnvelope;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;

/** A world-space terrain projection drawn after the sky and before the vehicle and level meshes. */
@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeCruiseSky {
    private static final ResourceLocation IMAGE = ResourceLocation.parse("vandorlabs:cruise_terrain");
    private static final float[] GRID = {0, .12F, .88F, 1};
    private static final int ARRIVAL_LIMIT = 60;
    private static final int MOUNT_RETRACK_LIMIT = 12;
    private static final int FADE_TICKS = 6;
    private static NativeCruiseTerrain terrain;
    private static NativeGroundVehicle owner;
    private static DynamicTexture texture;
    private static boolean emitted;
    private static boolean arrivalEmitted;
    private static int arrivalTicks, compiledTicks, untrackedTicks;

    static {
        NativeCruiseTerrain.receiver = NativeCruiseSky::receive;
    }

    static boolean ready(NativeGroundVehicle craft) {
        return owner == craft && emitted;
    }

    static boolean arrivalRendered(NativeGroundVehicle craft) {
        return owner == craft && arrivalEmitted;
    }

    private static void receive(NativeCruiseTerrain picture) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.getVehicle() instanceof NativeGroundVehicle craft)
                || craft.getId() != picture.vehicle()) return;
        if (texture == null) {
            texture = new DynamicTexture(NativeCruiseTerrain.SIZE, NativeCruiseTerrain.SIZE, false);
            texture.setFilter(true, false);
            mc.getTextureManager().register(IMAGE, texture);
        }
        terrain = picture;
        owner = craft;
        var image = texture.getPixels();
        for (int z = 0; z < NativeCruiseTerrain.SIZE; z++) {
            for (int x = 0; x < NativeCruiseTerrain.SIZE; x++) {
                int rgb = picture.pixels()[z * NativeCruiseTerrain.SIZE + x];
                image.setPixelRGBA(x, z, 0xff000000 | (rgb & 255) << 16 | rgb & 0xff00 | rgb >>> 16 & 255);
            }
        }
        texture.upload();
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (owner == null) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null) {
            clear();
            return;
        }
        var mounted = mc.player.getVehicle();
        // Long moves can replace the tracked entity before the passenger packet arrives.
        if (!bindOwner(mounted)) {
            if (mounted != null || ++untrackedTicks >= MOUNT_RETRACK_LIMIT) clear();
            return;
        }
        if (!inFlightView()) {
            clear();
        } else if (owner.highFlight()) {
            arrivalTicks = compiledTicks = 0;
            arrivalEmitted = false;
        } else {
            if (destinationCompiled(mc)) compiledTicks++;
            else compiledTicks = 0;
            if (++arrivalTicks >= ARRIVAL_LIMIT || compiledTicks >= FADE_TICKS) clear();
        }
    }

    private static boolean bindOwner(Entity mounted) {
        if (!(mounted instanceof NativeGroundVehicle craft) || !owner.getUUID().equals(craft.getUUID())) return false;
        owner = craft;
        untrackedTicks = 0;
        return true;
    }

    private static boolean inFlightView() {
        return owner.highFlight() || owner.flightAltitude() > FlightEnvelope.WORLD_CEILING;
    }

    private static boolean destinationCompiled(Minecraft mc) {
        var view = ((SegmentedLevelRendererAccessor)mc.levelRenderer).vandorlabs$segmentedViewArea();
        if (mc.level == null || view == null) return false;
        var heading = owner.facing();
        var ahead = owner.position().add(owner.rotateLocalDirection(new Vec3(heading.getStepX() * 16, 0,
                heading.getStepZ() * 16), owner.getYRot(), 0, 0));
        var sections = (SegmentedViewAreaInvoker)view;
        return compiled(mc, sections, owner.blockPosition()) && compiled(mc, sections, BlockPos.containing(ahead));
    }

    private static boolean compiled(Minecraft mc, SegmentedViewAreaInvoker sections, BlockPos column) {
        var chunk = mc.level.getChunkSource().getChunkNow(column.getX() >> 4, column.getZ() >> 4);
        if (chunk == null) return false;
        int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, column.getX(), column.getZ());
        if (y < mc.level.getMinBuildHeight()) return true;
        var origin = SectionPos.of(column.atY(y)).origin();
        var section = sections.vandorlabs$segmentedSection(origin);
        return section != null && origin.equals(section.getOrigin())
                && section.getCompiled() != SectionRenderDispatcher.CompiledSection.UNCOMPILED;
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) clear();
    }

    private static void clear() {
        if (texture != null) Minecraft.getInstance().getTextureManager().release(IMAGE);
        terrain = null;
        owner = null;
        emitted = false;
        arrivalEmitted = false;
        arrivalTicks = compiledTicks = untrackedTicks = 0;
        texture = null;
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || terrain == null || owner == null
                || event.getCamera().getEntity() == null || !bindOwner(event.getCamera().getEntity().getVehicle())
                || !inFlightView()) return;

        var mc = Minecraft.getInstance();
        float width = Math.max(40, mc.options.getEffectiveRenderDistance() * 12);
        double scale = width / (NativeCruiseTerrain.SIZE * (double)terrain.step());
        if (Math.abs(owner.routeX() - terrain.x()) * scale >= width / 3
                || Math.abs(owner.routeZ() - terrain.z()) * scale >= width / 3) return;
        var view = event.getCamera().getPosition();
        float x = (float)((terrain.x() - owner.routeX()) * scale - width / 2 + owner.getX() - view.x);
        float z = (float)((terrain.z() - owner.routeZ()) * scale - width / 2 + owner.getZ() - view.z);
        double height = owner.highFlight() ? owner.flightAltitude() : FlightEnvelope.WORLD_CEILING;
        float y = (float)(-Math.max(5, height * scale) + owner.getY() - view.y);
        int opacity = 255 * (FADE_TICKS - compiledTicks) / FADE_TICKS;
        var matrix = event.getModelViewMatrix();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, IMAGE);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        try {
            var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 3; column++) {
                    point(buffer, matrix, x, y, z, width, column, row, opacity);
                    point(buffer, matrix, x, y, z, width, column, row + 1, opacity);
                    point(buffer, matrix, x, y, z, width, column + 1, row + 1, opacity);
                    point(buffer, matrix, x, y, z, width, column + 1, row, opacity);
                }
            }
            BufferUploader.drawWithShader(buffer.buildOrThrow());
            emitted = true;
            if (!owner.highFlight()) arrivalEmitted = true;
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    private static void point(BufferBuilder buffer, Matrix4f matrix, float x, float y, float z, float width, int col, int row, int opacity) {
        float u = GRID[col], v = GRID[row];
        int alpha = col == 0 || row == 0 || col == 3 || row == 3 ? 0 : opacity;
        buffer.addVertex(matrix, x + u * width, y, z + v * width).setUv(u, v).setColor(255, 255, 255, alpha);
    }

    private NativeCruiseSky() {}
}
