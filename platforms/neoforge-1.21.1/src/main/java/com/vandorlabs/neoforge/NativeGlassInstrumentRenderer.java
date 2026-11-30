package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vandorlabs.navigation.NavigationCanvas;
import com.vandorlabs.neoforge.glass.NativeGlassDisplay;
import com.vandorlabs.neoforge.glass.NativeGlassNavigation;
import net.minecraft.core.BlockPos;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.render.GlassRenderPolicy;
import com.vandorlabs.render.ScreenSurface;
import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.screen.VehicleInstrument;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Matrix4f;

/** A pane's translucent artwork is submitted before the nearer face's instrument. */
public final class NativeGlassInstrumentRenderer {
    private record Faces(NativeGlassDisplay.Panel panel, double[][] extents, ScreenSurface.Quad[] surfaces, NavigationCanvas canvas) {}
    private static NativeGlassInstrumentRenderer instance;
    private final WeakHashMap<BlockEntity, Faces> faces = new WeakHashMap<>();
    private final Matrix4f face = new Matrix4f(), camera = new Matrix4f(), ui = new Matrix4f(), surface = new Matrix4f();
    private final NativeFlightInstrumentRenderer instruments;
    private final NativeSpeedAutopilotRenderer speedAutopilot;
    private final NativeVehicleStatusRenderer status;
    private final NativeReservesRenderer reserves;

    private NativeGlassInstrumentRenderer() {
        var font = Minecraft.getInstance().font;
        instruments = new NativeFlightInstrumentRenderer(font);
        speedAutopilot = new NativeSpeedAutopilotRenderer(font);
        status = new NativeVehicleStatusRenderer(font);
        reserves = new NativeReservesRenderer(font);
    }

    /** Cached glyph UVs belong to the font atlas generation that produced them. */
    public static void clear() { instance = null; }

    public static void render(BlockEntity owner, NativeGroundVehicle craft, BlockPos local, PoseStack poses,
                              MultiBufferSource buffers, RenderType paneLayer) {
        var panel = NativeGlassDisplay.live(owner);
        if (panel == null) return;
        if (instance == null) instance = new NativeGlassInstrumentRenderer();
        if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(paneLayer);
        instance.draw(owner, panel, craft, local, poses, buffers);
    }

    private void draw(BlockEntity owner, NativeGlassDisplay.Panel panel, NativeGroundVehicle craft, BlockPos local,
                      PoseStack poses, MultiBufferSource buffers) {
        var cached = faces.get(owner);
        if (cached == null || !cached.panel().equals(panel)) {
            double[][] extents = panel.faces();
            cached = new Faces(panel, extents, new ScreenSurface.Quad[]{quad(extents[0]), quad(extents[1])},
                    panel.choice() == NativeGlassNavigation.CHOICE ? NativeGlassNavigation.canvas(panel) : null);
            faces.put(owner, cached);
        }
        float alpha = GlassRenderPolicy.opacity(0, panel.tint());
        var canvas = cached.canvas();
        boolean navigation = canvas != null;
        var player = Minecraft.getInstance().player;
        boolean request = navigation && player != null && (craft == null
                ? player.distanceToSqr(owner.getBlockPos().getCenter()) <= 64
                : craft.canReadNavigationGlass(player, local));
        VehicleInstrument instrument = VehicleInstrument.forChoice(panel.choice());
        face.set(poses.last().pose()).translate(.5f, 0, .5f)
                .rotateY((float) Math.toRadians(180 - panel.facing().toYRot())).translate(-.5f, 0, -.5f)
                .translate(0, 0, panel.depth() / 16f);
        for (int side = 0; side < 2; side++) {
            if (side == 1) face.translate(.5f, 0, .5f).rotateY((float) Math.PI).translate(-.5f, 0, -.5f);
            if ((navigation || alpha < 1) && !visible(cached.extents()[side])) continue;
            NativeOverlayCanvas.uiMatrix(cached.surfaces()[side], navigation ? canvas.width : 128,
                    navigation ? canvas.height : GlassVehicleDisplay.HEIGHT, ui);
            surface.set(face).mul(ui);
            if (navigation) NativeNavigationClient.draw(craft == null ? 0 : craft.getId(),
                    craft == null ? owner.getBlockPos() : local, 0, canvas, surface, buffers, alpha, request);
            else if (instrument == VehicleInstrument.STATUS) status.renderGlass(owner, reserves, craft, surface, buffers, alpha);
            else if (instrument == VehicleInstrument.AUTOPILOT) speedAutopilot.draw(craft, GlassVehicleDisplay.HEIGHT, surface, buffers, alpha);
            else if (instrument == VehicleInstrument.RESERVES) reserves.draw(
                    craft == null ? reserves.parked(owner) : reserves.carried(craft), GlassVehicleDisplay.HEIGHT, surface, buffers, alpha);
            else instruments.draw(instrument, GlassVehicleDisplay.HEIGHT, surface, buffers, craft,
                    owner.getBlockPos(), alpha, side == 0, panel.diagonal(), false);
        }
    }

    private boolean visible(double[] points) {
        camera.set(face).invert();
        double dy = points[4] - points[2], dz = points[5] - points[3];
        return (camera.m31() * 16 - points[2]) * dz - (camera.m32() * 16 - points[3]) * dy >= 0;
    }

    private static ScreenSurface.Quad quad(double[] f) {
        return ScreenSurface.quad(f[0] / 16, f[1] / 16, f[2] / 16, f[3] / 16, f[4] / 16, f[5] / 16);
    }
}
