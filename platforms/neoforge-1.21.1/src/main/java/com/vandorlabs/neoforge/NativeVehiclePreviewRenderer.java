package com.vandorlabs.neoforge;

import com.vandorlabs.animation.VisualClock;
import com.vandorlabs.vehicle.VehiclePreviewShape;
import java.util.Arrays;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** Shared shaded chip preview for GUI and physical pixel surfaces. */
public final class NativeVehiclePreviewRenderer {
    private static final int BUDGET = 512 * 1024;
    private static final int[] COLORS = {0xeeeeee, 0xffd34d, 0xff6868, 0x8aff75, 0xa78bff, 0xff9b45, 0xa5e0e6};
    private static final int[][] OFFSETS = {
        {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, -1, 0}
    };
    private static final int[][] CORNERS = {
        {0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0, 0}, {0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1},
        {0, 0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0}, {1, 0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1},
        {0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0}, {0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1}
    };
    private static final int[][] SHADES = {
        {85, 140, 165}, {112, 181, 200}, {65, 119, 150}, {90, 156, 180}, {165, 224, 230}, {50, 90, 110}
    };
    private static final int[][] INKS = colors();
    private static final VisualClock CLOCK = new VisualClock();
    private static final LinkedHashMap<VehiclePreviewShape, int[]> MESHES = new LinkedHashMap<>(32, .75F, true);
    private static int retainedBytes;
    private final Matrix4f draw = new Matrix4f();

    public void draw(VehiclePreviewShape shape, int company, Matrix4fc pixelFrame, MultiBufferSource buffers,
                     float centerX, float centerY, float width, float height, float depth, float depthScale) {
        if (shape == null) return;
        int[] faces = faces(shape);
        if (faces.length == 0) return;
        float scale = Math.min(width, height) / 20;
        float angle = (float)(CLOCK.sample(System.nanoTime(), Minecraft.getInstance().isPaused()) * Math.PI / 150D);
        draw.set(pixelFrame).translate(centerX, centerY, depth).scale(1, 1, depthScale)
            .scale(scale, -scale, scale).rotateX((float)Math.toRadians(22)).rotateY(angle)
            .translate(-shape.centerX, -shape.centerY, -shape.centerZ);
        int[] ink = INKS[company >= 0 && company < INKS.length ? company : 0];
        var target = NativeOverlayCanvas.solid(buffers);
        for (int packed : faces) {
            int x = packed & 15, y = packed >>> 4 & 15, z = packed >>> 8 & 15, side = packed >>> 12;
            int[] corners = CORNERS[side];
            for (int corner = 0; corner < corners.length; corner += 3) {
                NativeOverlayCanvas.vertex(target, draw, x + corners[corner], y + corners[corner + 1],
                        z + corners[corner + 2], ink[side], 0, 0, 0, false);
            }
        }
    }

    private static int[] faces(VehiclePreviewShape shape) {
        int[] cached = MESHES.get(shape);
        if (cached != null) return cached;
        int size = VehiclePreviewShape.SIZE;
        int[] faces = new int[size * size * size * OFFSETS.length];
        int count = 0;
        for (int y = 0; y < size; y++) for (int z = 0; z < size; z++) for (int x = 0; x < size; x++) {
            if (!shape.occupied(x, y, z)) continue;
            for (int side = 0; side < OFFSETS.length; side++) {
                int[] offset = OFFSETS[side];
                if (!occupied(shape, size, x + offset[0], y + offset[1], z + offset[2]))
                    faces[count++] = x | (y << 4) | (z << 8) | (side << 12);
            }
        }
        int[] mesh = Arrays.copyOf(faces, count);
        retainedBytes += weight(mesh);
        MESHES.put(shape, mesh);
        while (retainedBytes > BUDGET) {
            var iterator = MESHES.values().iterator();
            retainedBytes -= weight(iterator.next());
            iterator.remove();
        }
        return mesh;
    }

    private static boolean occupied(VehiclePreviewShape shape, int size, int x, int y, int z) {
        return x >= 0 && x < size && y >= 0 && y < size && z >= 0 && z < size && shape.occupied(x, y, z);
    }

    private static int weight(int[] faces) { return 384 + 4 * faces.length; }

    private static int[][] colors() {
        var colors = new int[COLORS.length][SHADES.length];
        for (int company = 0; company < COLORS.length; company++) for (int side = 0; side < SHADES.length; side++) {
            int base = COLORS[company];
            var shade = SHADES[side];
            int r = Math.min(255, (base >>> 16 & 255) * shade[0] / 165);
            int g = Math.min(255, (base >>> 8 & 255) * shade[1] / 224);
            int b = Math.min(255, (base & 255) * shade[2] / 230);
            colors[company][side] = 0xff000000 | (r << 16) | (g << 8) | b;
        }
        return colors;
    }
}
