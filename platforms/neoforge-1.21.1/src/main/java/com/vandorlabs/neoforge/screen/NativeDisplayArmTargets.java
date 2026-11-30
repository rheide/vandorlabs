package com.vandorlabs.neoforge.screen;

import com.vandorlabs.neoforge.world.NativeLoadedTileIndex;
import java.util.ArrayList;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Loaded-only hits and collisions for the parts extending from the owner cell. */
public final class NativeDisplayArmTargets {
    private static final NativeLoadedTileIndex<NativeScreenEntity> INDEX = new NativeLoadedTileIndex<>(NativeScreenEntity.class);
    private static final double EXTENT = 4;

    private NativeDisplayArmTargets() {}

    static void add(NativeScreenEntity owner) { INDEX.add(owner); }
    static void remove(NativeScreenEntity owner) { INDEX.remove(owner); }

    public static BlockHitResult trace(Level level, Vec3 start, Vec3 end) {
        if (!INDEX.hasMembers(level)) return null;
        BlockHitResult result = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var owner : INDEX.query(level, new AABB(start, end).inflate(EXTENT))) {
            if (owner.inert() || !owner.displayArm()) continue;
            var hit = owner.armShape().trace(owner.getBlockPos(), start, end);
            if (hit == null) continue;
            double distance = start.distanceToSqr(hit.getLocation());
            if (distance < nearest) { nearest = distance; result = hit; }
        }
        return result;
    }

    public static Iterable<VoxelShape> blockCollisions(Level level, AABB query, Iterable<VoxelShape> vanilla) {
        if (!INDEX.hasNearbyBuckets(level, query, EXTENT)) return vanilla;
        var result = new ArrayList<VoxelShape>();
        INDEX.visit(level, query.inflate(EXTENT), owner -> owner.displayArm() && !owner.inert(),
                owner -> owner.armShape().collisions(query, result));
        return result.isEmpty() ? vanilla : com.google.common.collect.Iterables.concat(vanilla, result);
    }
}
