package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vandorlabs.display.DisplayArmGeometry;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import com.vandorlabs.segmented.SegmentedPanelMesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/** Pack the portable arm boxes with the selected housing and the released metal colors. */
final class NativeDisplayArmMesh {
    static final ResourceLocation WHITE = ResourceLocation.parse("vandorlabs:block/display_arm_white");
    static final int[] TINT = {0x596269, 0xa3adb5, 0x29353d, 0xffffff};
    private static final double[] TO_BLOCK = {1D/16,0,0,0, 0,1D/16,0,0, 0,0,1D/16,0, 0,0,0,1};
    private final NativeScreenMesh[] parts = new NativeScreenMesh[4];

    NativeDisplayArmMesh(DisplayArmGeometry geometry, SegmentedPanelMesh.Texture housing) {
        var white = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
        var metal = new SegmentedPanelMesh.Texture() {
            @Override public float u(double pixel) { return white.getU((float) pixel / 16); }
            @Override public float v(double pixel) { return white.getV((float) pixel / 16); }
        };
        for (int i = 0; i < parts.length; i++) {
            int kind = i;
            parts[i] = NativeScreenMesh.build(7, TO_BLOCK, false, kind == DisplayArmGeometry.HOUSING ? housing : metal, sink -> {
                for (var box : geometry.boxes) if (box.kind == kind) {
                    var corners = box.corners();
                    var axes = new Vec[]{box.xAxis, box.yAxis, box.zAxis};
                    for (int face = 0; face < 6; face++) {
                        var normal = axes[face / 2].scale(face % 2 == 0 ? -1 : 1);
                        var faceCorners = DisplayArmGeometry.FACES[face];
                        for (int v = 0; v < 4; v++) {
                            var point = corners[faceCorners[v]];
                            sink.vertex(point.x, point.y, point.z, v == 0 || v == 3 ? 0 : 16, v < 2 ? 0 : 16,
                                    (float) normal.x, (float) normal.y, (float) normal.z);
                        }
                    }
                }
            });
        }
    }

    void emit(PoseStack.Pose pose, MultiBufferSource buffers, int light, int overlay) {
        var target = buffers.getBuffer(NativeScreenLayers.body());
        for (int i = 0; i < parts.length; i++) parts[i].emit(pose, target, light, overlay, 0, 1, TINT[i]);
    }

    long retainedBytes() {
        long bytes = 64;
        for (var part : parts) bytes += part.retainedBytes();
        return bytes;
    }

    static void transform(DisplayArmGeometry.Pose pose, double[] result) {
        setColumn(result, 0, pose.xAxis);
        setColumn(result, 4, pose.yAxis);
        setColumn(result, 8, pose.zAxis);
        setColumn(result, 12, pose.center);
        result[15] = 1;
    }

    private static void setColumn(double[] result, int i, Vec value) {
        result[i] = value.x / 16;
        result[i + 1] = value.y / 16;
        result[i + 2] = value.z / 16;
    }
}
