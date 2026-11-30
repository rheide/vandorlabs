package com.vandorlabs.neoforge.screen;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.screen.ScreenFamily;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The screen's facing can change independently of the face supporting the plate. */
public final class NativeDisplayArmBlock extends NativeScreenBlock {
    public static final DirectionProperty MOUNT = DirectionProperty.create("mount");

    NativeDisplayArmBlock(Properties properties) {
        super(ScreenFamily.CONSOLE, properties, VandorLabsBootstrap.PROGRAMMABLE_ENTITY, NativeScreenRegistrations.MENU);
        registerDefaultState(defaultBlockState().setValue(MOUNT, Direction.UP));
    }

    @Override protected DirectionProperty facingProperty() { return HORIZONTAL_FACING; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HORIZONTAL_FACING, MOUNT);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var data = NativeScreenItemSettings.configuration(context.getItemInHand());
        var facing = NativeDisplayArmData.placedFacing(data, context.getHorizontalDirection().getOpposite());
        return defaultBlockState().setValue(HORIZONTAL_FACING, facing).setValue(MOUNT, context.getClickedFace());
    }

    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var face = state.getValue(MOUNT);
        var support = pos.relative(face.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level, support, face);
    }

    @Override protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level,
                                               BlockPos pos, BlockPos other) {
        return side == state.getValue(MOUNT).getOpposite() && !canSurvive(state, level, pos)
                ? Blocks.AIR.defaultBlockState() : super.updateShape(state, side, neighbor, level, pos, other);
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return super.rotate(state, rotation).setValue(MOUNT, rotation.rotate(state.getValue(MOUNT)));
    }

    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(HORIZONTAL_FACING, mirror.mirror(state.getValue(HORIZONTAL_FACING)))
                .setValue(MOUNT, mirror.mirror(state.getValue(MOUNT)));
    }

    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return Shapes.empty(); }
    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return Shapes.empty(); }
}
