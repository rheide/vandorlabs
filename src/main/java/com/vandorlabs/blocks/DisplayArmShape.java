package com.vandorlabs.blocks;

import com.vandorlabs.display.DisplayArmGeometry;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Exact component picking and small collision slices, cached with the tile's pose. */
public final class DisplayArmShape {
    private final List<DisplayArmGeometry.Box> parts;
    public final AxisAlignedBB bounds;
    public final List<AxisAlignedBB> collision;

    public DisplayArmShape(DisplayArmGeometry geometry) {
        this(geometry.boxes,geometry.bounds);
    }

    public DisplayArmShape(List<DisplayArmGeometry.Box> parts,DisplayArmGeometry.Bounds b) {
        this.parts = parts;
        bounds = new AxisAlignedBB(b.minX / 16, b.minY / 16, b.minZ / 16,
                b.maxX / 16, b.maxY / 16, b.maxZ / 16);
        List<AxisAlignedBB> boxes = new ArrayList<>();
        for (DisplayArmGeometry.Bounds box : DisplayArmGeometry.collisionSlices(parts))
            boxes.add(new AxisAlignedBB(box.minX / 16, box.minY / 16, box.minZ / 16, box.maxX / 16, box.maxY / 16, box.maxZ / 16));
        collision = Collections.unmodifiableList(boxes);
    }

    public void addCollisions(BlockPos pos, AxisAlignedBB query, List<AxisAlignedBB> boxes) {
        if (!bounds.offset(pos).intersects(query)) return;
        for (AxisAlignedBB local : collision) {
            AxisAlignedBB placed = local.offset(pos);
            if (placed.intersects(query) && !boxes.contains(placed)) boxes.add(placed);
        }
    }

    public RayTraceResult trace(BlockPos pos, Vec3d start, Vec3d end) {
        Vec a = new Vec((start.x - pos.getX()) * 16, (start.y - pos.getY()) * 16,
                (start.z - pos.getZ()) * 16);
        Vec b = new Vec((end.x - pos.getX()) * 16, (end.y - pos.getY()) * 16,
                (end.z - pos.getZ()) * 16);
        DisplayArmGeometry.Hit hit = DisplayArmGeometry.trace(parts,a,b);
        if (hit == null) return null;
        Vec normal = hit.normal;
        EnumFacing face = EnumFacing.getFacingFromVector((float) normal.x, (float) normal.y, (float) normal.z);
        return new RayTraceResult(new Vec3d(pos.getX() + hit.point.x / 16, pos.getY() + hit.point.y / 16,
                pos.getZ() + hit.point.z / 16), face, pos);
    }
}
