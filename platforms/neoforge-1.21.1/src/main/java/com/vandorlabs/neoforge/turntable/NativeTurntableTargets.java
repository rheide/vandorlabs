package com.vandorlabs.neoforge.turntable;

import com.vandorlabs.turntable.TurntableGeometry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Uses each captured block's outline in its unrotated coordinates. */
final class NativeTurntableTargets {
    record Cell(int index, BlockPos source, BlockState state, VoxelShape outline, AABB bounds) {
        boolean barrel() { return state.is(Blocks.BARREL); }
        boolean sign() { return state.getBlock() instanceof SignBlock; }
    }

    record Hit(NativeTurntableEntity owner, Cell cell, Vec3 local, Direction localFace,
               Vec3 point, Direction face, double distance, float angle) {}

    private final Vec3 pivot;
    private final TurntableGeometry.Face normal;
    private final List<Cell> cells;
    private final AABB extent;

    private NativeTurntableTargets(Vec3 pivot, Direction normal, List<Cell> cells) {
        this.pivot = pivot;
        this.normal = TurntableGeometry.Face.values()[normal.get3DDataValue()];
        this.cells = List.copyOf(cells);
        AABB bounds = null;
        for (var cell : cells) {
            bounds = bounds == null ? cell.bounds : bounds.minmax(cell.bounds);
        }
        extent = bounds;
    }

    static NativeTurntableTargets server(NativeTurntableCapture capture) {
        var cells = new ArrayList<Cell>();
        var snapshot = capture.blocks().cells();
        for (int index = 0; index < snapshot.size(); index++) {
            var cell = snapshot.get(index);
            add(cells, index, cell.pos, cell.state);
        }
        var surface = capture.surface();
        var layout = surface.geometry;
        return new NativeTurntableTargets(new Vec3(layout.pivotX, layout.pivotY, layout.pivotZ), surface.normal, cells);
    }

    static NativeTurntableTargets client(NativeTurntableVisual visual, BlockPos root) {
        var cells = new ArrayList<Cell>();
        for (var cell : visual.cells()) add(cells, -1, root.offset(cell.offset()), cell.state());
        return new NativeTurntableTargets(visual.pivot().add(Vec3.atLowerCornerOf(root)), visual.normal(), cells);
    }

    private static void add(List<Cell> cells, int index, BlockPos source, BlockState state) {
        if (state.isAir()) return;
        var outline = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (!outline.isEmpty()) cells.add(new Cell(index, source, state, outline, outline.bounds().move(source)));
    }

    Vec3 rotate(Vec3 point, double angle) {
        return pivot.add(rotateVector(point.subtract(pivot), angle));
    }

    Direction rotate(Direction face, double angle) {
        var vector = rotateVector(Vec3.atLowerCornerOf(face.getNormal()), angle);
        return Direction.getNearest(vector.x, vector.y, vector.z);
    }

    private Vec3 rotateVector(Vec3 vector, double angle) {
        var result = TurntableGeometry.rotate(vector.x, vector.y, vector.z, normal, angle);
        return new Vec3(result[0], result[1], result[2]);
    }

    private Hit trace(NativeTurntableEntity owner, Vec3 start, Vec3 end, float angle, double limit) {
        if (extent == null) return null;
        var a = rotate(start, -angle);
        var b = rotate(end, -angle);
        var ray = new AABB(a, b).inflate(.001);
        if (!extent.intersects(ray)) return null;
        Hit nearest = null;
        for (var cell : cells) {
            if (!cell.bounds.intersects(ray)) continue;
            var hit = cell.outline.clip(a, b, cell.source);
            if (hit == null) continue;
            double distance = a.distanceToSqr(hit.getLocation());
            if (distance + 1e-8 >= limit) continue;
            limit = distance;
            nearest = new Hit(owner, cell, hit.getLocation(), hit.getDirection(), rotate(hit.getLocation(), angle),
                    rotate(hit.getDirection(), angle), distance, angle);
        }
        return nearest;
    }

    static Hit nearest(Player actor, Vec3 start, Vec3 end, NativeTurntableEntity requested,
                       float requestedAngle, HitResult obstruction) {
        double limit = start.distanceToSqr(end) + 1e-7;
        if (obstruction != null && obstruction.getType() != HitResult.Type.MISS) {
            limit = Math.min(limit, start.distanceToSqr(obstruction.getLocation()));
        }
        final double maximum = limit;
        Hit[] nearest = {null};
        NativeTurntableCollisions.visit(actor.level(), owner -> {
            var targets = owner.targets();
            if (targets == null || owner.interactionId() == null) return;
            float angle = owner == requested ? requestedAngle
                    : actor.level().isClientSide ? owner.visualAngle() : (float) owner.positionAngle();
            var hit = targets.trace(owner, start, end, angle, nearest[0] == null ? maximum : nearest[0].distance);
            if (hit != null) nearest[0] = hit;
        });
        return nearest[0];
    }

    static HitResult obstruction(Player actor, Vec3 start, Vec3 end) {
        var world = actor.level();
        var block = world.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, actor));
        double limit = block.getType() == HitResult.Type.MISS ? start.distanceToSqr(end)
                : start.distanceToSqr(block.getLocation());
        var entity = ProjectileUtil.getEntityHitResult(actor, start, end, new AABB(start, end).inflate(1),
                candidate -> !candidate.isSpectator() && candidate.isPickable(), limit);
        return entity == null ? block : entity;
    }
}
