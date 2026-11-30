package com.vandorlabs.neoforge.door;

import com.vandorlabs.render.IrisShutter;
import com.vandorlabs.render.LargeDoorMount;
import com.vandorlabs.render.LegacyBoxTrace;
import net.minecraft.core.Direction;

/** Selection of visible Iris tips outside the collision aperture. */
final class NativeIrisGeometry {
    private NativeIrisGeometry() {}

    static LegacyBoxTrace.Hit overhang(boolean full, int blades, double offset, Direction face, boolean horizontal,
            int step, int width, int height, int column, int row,
            double sx, double sy, double sz, double ex, double ey, double ez) {
        double startDepth = horizontal ? 1 - sy : depth(face, sx, sz);
        double endDepth = horizontal ? 1 - ey : depth(face, ex, ez);
        double delta = endDepth - startDepth;
        if (Math.abs(delta) < 1e-7 || step == 0) return null;
        double t = (.5 + offset - startDepth) / delta;
        if (t < 0 || t > 1) return null;
        double x = sx + t * (ex - sx), y = sy + t * (ey - sy), z = sz + t * (ez - sz);
        double modelX = widthCoordinate(face, x, z) + Math.max(column, 0);
        double modelY = horizontal ? LargeDoorMount.row(face.get2DDataValue(), x, z) : y + Math.max(row, 0);
        if (modelX >= 0 && modelX <= width && modelY >= 0 && modelY <= height) return null;
        // Only one half or leaf owns a park position across the internal seams.
        if (column >= 0 && width == 2 && (modelX >= 1) != (column == 1)) return null;
        if (row >= 0 && (modelY >= 1) != (row == 1)) return null;
        if (!IrisShutter.containsBlade(full, blades, step, width, height, modelX, modelY)) return null;
        Direction normal = horizontal ? Direction.DOWN : face;
        return new LegacyBoxTrace.Hit(x, y, z, (delta < 0 ? normal : normal.getOpposite()).get3DDataValue());
    }

    private static double depth(Direction face, double x, double z) {
        return switch (face) {
            case SOUTH -> z;
            case NORTH -> 1 - z;
            case EAST -> x;
            case WEST -> 1 - x;
            default -> throw new IllegalArgumentException("Iris facing must be horizontal");
        };
    }

    private static double widthCoordinate(Direction face, double x, double z) {
        return switch (face) {
            case SOUTH -> x;
            case NORTH -> 1 - x;
            case EAST -> 1 - z;
            case WEST -> z;
            default -> throw new IllegalArgumentException("Iris facing must be horizontal");
        };
    }
}
