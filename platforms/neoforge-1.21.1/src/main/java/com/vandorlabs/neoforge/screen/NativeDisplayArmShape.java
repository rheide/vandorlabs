package com.vandorlabs.neoforge.screen;

import com.vandorlabs.display.DisplayArmGeometry;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Actual component rays and small collision slices from the shared model. */
public final class NativeDisplayArmShape {
    private final DisplayArmGeometry geometry;
    private final AABB bounds;
    private record Slice(AABB bounds, VoxelShape shape) {}
    private final List<Slice> slices;

    NativeDisplayArmShape(DisplayArmGeometry geometry, BlockPos pos) {
        this.geometry = geometry;
        bounds = box(geometry.bounds).move(pos);
        var next = new ArrayList<Slice>();
        for (var part : geometry.collisionSlices()) {
            var placed = box(part).move(pos);
            next.add(new Slice(placed, Shapes.create(placed)));
        }
        slices = List.copyOf(next);
    }

    public DisplayArmGeometry geometry() { return geometry; }
    public AABB bounds() { return bounds; }

    void collisions(AABB query, List<VoxelShape> output) {
        if (!bounds.intersects(query)) return;
        for (var slice : slices) if (slice.bounds.intersects(query)) output.add(slice.shape);
    }

    public BlockHitResult trace(BlockPos pos, Vec3 start, Vec3 end) {
        var hit = geometry.trace(pixels(start, pos), pixels(end, pos));
        if (hit == null) return null;
        var point = new Vec3(pos.getX() + hit.point.x / 16, pos.getY() + hit.point.y / 16, pos.getZ() + hit.point.z / 16);
        var face = Direction.getNearest(hit.normal.x, hit.normal.y, hit.normal.z);
        return new BlockHitResult(point, face, pos, false);
    }

    static Vec pixels(Vec3 point, BlockPos pos) {
        return new Vec((point.x - pos.getX()) * 16, (point.y - pos.getY()) * 16, (point.z - pos.getZ()) * 16);
    }

    private static AABB box(DisplayArmGeometry.Bounds box) {
        return new AABB(box.minX / 16, box.minY / 16, box.minZ / 16, box.maxX / 16, box.maxY / 16, box.maxZ / 16);
    }
}
