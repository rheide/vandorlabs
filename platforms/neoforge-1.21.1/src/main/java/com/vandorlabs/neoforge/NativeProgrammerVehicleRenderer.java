package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vandorlabs.neoforge.programmer.client.NativeProgrammerJournalFrame;
import com.vandorlabs.programmer.JournalOverlay;
import com.vandorlabs.vehicle.VehiclePreviewShape;
import java.util.LinkedHashMap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;

/** The physical Programmer shows the same bounded preview inside its authored screen. */
final class NativeProgrammerVehicleRenderer {
    private final NativeVehiclePreviewRenderer preview = new NativeVehiclePreviewRenderer();
    private final NativeOverlayCanvas canvas;
    private final LinkedHashMap<String, NativeOverlayCanvas.Mesh> nameMeshes = new LinkedHashMap<>(16, .75F, true);
    private final Matrix4f frame = new Matrix4f();

    NativeProgrammerVehicleRenderer(Font font) { canvas = new NativeOverlayCanvas(font); }

    void render(VehiclePreviewShape shape, String name, int company, Direction facing, PoseStack poses, MultiBufferSource buffers) {
        int width = JournalOverlay.WIDTH, height = JournalOverlay.MIN_HEIGHT;
        frame.set(poses.last().pose()).mul(NativeProgrammerJournalFrame.matrix(facing));
        var target = NativeOverlayCanvas.solid(buffers);
        NativeOverlayCanvas.rectangle(target, frame, 0, 0, width, height, 0, 0xff000000);
        NativeOverlayCanvas.rectangle(target, frame, 3, 3, width - 3, 20, .01, 0xff152330);
        preview.draw(shape, company, frame, buffers, width / 2F, (height + 20) / 2F, width - 40, height - 31, .20F, .003F);
        String label = name.isEmpty() ? "Blank Vehicle Chip" : name;
        var mesh = nameMeshes.computeIfAbsent(label, text -> canvas.build(ink -> ink.fitted(text, 7, 8, 306, 0xc8eeff)));
        if (nameMeshes.size() > 32) nameMeshes.pollFirstEntry();
        NativeOverlayCanvas.draw(mesh, frame, buffers, 0x00f000f0);
    }
}
