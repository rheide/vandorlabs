package com.vandorlabs.neoforge.mixin;

import com.vandorlabs.neoforge.door.NativeLargeDoorTargets;
import com.vandorlabs.neoforge.trapdoor.NativeTrapdoorTargets;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/** Released moved-leaf collision discovery, including panels beyond vanilla's cell scan. */
@Mixin(CollisionGetter.class)
public interface LargeDoorCollisionMixin {
    @ModifyReturnValue(method="getBlockCollisions",at=@At("RETURN"),require=1)
    private Iterable<VoxelShape> vandorlabs$largePanels(Iterable<VoxelShape> vanilla,Entity entity,AABB query){
        if (!((Object)this instanceof Level level)) return vanilla;
        var moved = com.vandorlabs.neoforge.gear.NativeGearTargets.blockCollisions(level,entity,query,com.vandorlabs.neoforge.ramp.NativeRampRiders.recentCollisions(level,entity,com.vandorlabs.neoforge.canopy.NativeCanopyTargets.blockCollisions(level,query,NativeTrapdoorTargets.blockCollisions(level,query,NativeLargeDoorTargets.blockCollisions(level,query,com.vandorlabs.neoforge.segmented.NativeSegmentedCollisions.blockCollisions(level,query,vanilla))))));
        return com.vandorlabs.neoforge.screen.NativeDisplayArmTargets.blockCollisions(level,query,moved);
    }
}
