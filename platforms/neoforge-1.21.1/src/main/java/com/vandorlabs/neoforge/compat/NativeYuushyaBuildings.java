package com.vandorlabs.neoforge.compat;

import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/** Yuushya 2.3.0's detached decorative state families and native hinged doors. */
final class NativeYuushyaBuildings {
    private static final String FACTORY="com.yuushya.block.YuushyaBlockFactory$";
    private static final Set<String> DECORATION_CLASSES=Set.of(
            FACTORY+"BlockWithClassTypeNormal",FACTORY+"BlockWithClassTypeWaterLogged");
    private static final Set<String> SEATS=Set.of("classroom_chair","gaming_chair","monobloc","toilet");

    static boolean carries(BlockState state,ResourceLocation id){
        var block=state.getBlock();
        if(isDoor(state)||block instanceof SlabBlock||block instanceof StairBlock) return true;
        if(block.getClass()==Block.class) return state.getProperties().isEmpty();
        // This factory rotates both native facing types and native axes. Connections, multipart
        // position and attachment indices carry additional topology and require their own adapter.
        return DECORATION_CLASSES.contains(block.getClass().getName())&&!SEATS.contains(id.getPath())
                &&state.getProperties().stream().allMatch(NativeYuushyaBuildings::detachedProperty);
    }

    static boolean isDoor(BlockState state){
        // The factory's third native wrapper only adds the authored tooltip to DoorBlock.
        return state.getBlock() instanceof DoorBlock&&state.getBlock().getClass().getName().equals(FACTORY+"3");
    }

    private static boolean detachedProperty(Property<?> property){
        return property==BlockStateProperties.FACING||property==BlockStateProperties.HORIZONTAL_FACING
                ||property==BlockStateProperties.AXIS||property==BlockStateProperties.WATERLOGGED
                ||property instanceof IntegerProperty&&(property.getName().equals("form")||property.getName().equals("lit"));
    }

    private NativeYuushyaBuildings(){}
}
