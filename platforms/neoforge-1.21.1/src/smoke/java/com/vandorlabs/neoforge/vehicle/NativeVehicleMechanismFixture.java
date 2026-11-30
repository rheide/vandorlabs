package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.door.NativeDoorRegistrations;
import com.vandorlabs.neoforge.door.NativeLargeDoorLifecycle;
import com.vandorlabs.neoforge.door.NativeLargeDoorRegistrations;
import com.vandorlabs.neoforge.door.NativeProgrammableDoorBlock;
import com.vandorlabs.neoforge.ramp.NativeRampBindings;
import com.vandorlabs.neoforge.ramp.NativeRampBlock;
import com.vandorlabs.neoforge.segmented.NativeSegmentedDoorEntity;
import com.vandorlabs.neoforge.segmented.NativeSegmentedRegistrations;
import com.vandorlabs.neoforge.trapdoor.NativeTrapdoorBlock;
import com.vandorlabs.neoforge.trapdoor.NativeTrapdoorRegistrations;
import com.vandorlabs.persistence.SpaceDoorData;
import java.util.List;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class NativeVehicleMechanismFixture {
    private final ServerLevel world;
    private final BlockPos root, ordinary, largeCenter, trap, segmented, ramp;
    private BlockPos large;

    NativeVehicleMechanismFixture(ServerLevel world, BlockPos root, Player actor) {
        this.world = world;
        this.root = root;
        ordinary = root.north(2);
        largeCenter = root.west(3);
        trap = root.east(2).north(2);
        segmented = root.south(2);
        ramp = root.east(3).south();
        for (int x = -4; x <= 3; x++) for (int z = -2; z <= 2; z++)
            world.setBlock(root.offset(x, -1, z), Blocks.STONE_SLAB.defaultBlockState()
                .setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP), Block.UPDATE_KNOWN_SHAPE);
        place(actor, ordinary, new ItemStack(NativeDoorRegistrations.ITEM.get()), Direction.SOUTH);
        var iris = new ItemStack(NativeLargeDoorRegistrations.ITEM.get());
        var settings = new CompoundTag();
        settings.putInt("SpaceDoorSchema", 4);
        settings.putInt("SpaceSlideDirection", SpaceDoorData.IRIS_FULL);
        settings.putBoolean("SpaceDoorSliding", true);
        settings.putInt("IrisBlades", 6);
        var envelope = new CompoundTag();
        envelope.put("SpaceDoorSettings", settings);
        iris.set(DataComponents.CUSTOM_DATA, CustomData.of(envelope));
        place(actor, largeCenter, iris, Direction.SOUTH);
        large = NativeLargeDoorLifecycle.root(world, largeCenter).getBlockPos();
        place(actor, trap, new ItemStack(NativeTrapdoorRegistrations.ITEM.get()), Direction.SOUTH);
        place(actor, segmented, new ItemStack(NativeSegmentedRegistrations.ITEM.get()), Direction.SOUTH);
        place(actor, segmented.above(), new ItemStack(NativeSegmentedRegistrations.ITEM.get()), Direction.SOUTH);
        place(actor, ramp, new ItemStack(NativeRampBindings.SLAB_ITEM), Direction.WEST);
        actor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private void place(Player actor, BlockPos at, ItemStack stack, Direction facing) {
        actor.setPos(at.getX() + .5, at.getY(), at.getZ() - 2.5);
        actor.setYRot(facing.toYRot());
        actor.setYHeadRot(facing.toYRot());
        actor.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var clicked = at.below();
        var hit = new BlockHitResult(Vec3.atCenterOf(clicked).add(0,.5,0), Direction.UP, clicked, false);
        need(stack.useOn(new UseOnContext(actor, InteractionHand.MAIN_HAND, hit)).consumesAction() && stack.isEmpty(),
            "survival item placement at " + at.toShortString());
    }

    void carried(NativeGroundVehicle craft, Player actor) {
        for (var pos : List.of(ordinary, ordinary.above(), largeCenter, trap, segmented, segmented.above(), ramp))
            need(world.getBlockState(pos).isAir(), "stationary owner removed at " + pos.toShortString());
        var mechanism = craft.mechanisms();
        var largeVisual = mechanism.door(local(large));
        need(largeVisual != null && largeVisual.visual().settings().irisBlades() == 6
            && largeVisual.visual().settings().iris() && mechanism.collision().containsKey(local(large)), "Large Iris projection");
        need(mechanism.trapdoor(local(trap)) != null && mechanism.segmented(local(segmented.above())) != null,
            "Trapdoor and Segmented Door each have detached projections");
        var closed = mechanism.collision().get(local(ordinary));
        var eye = new Vec3(ordinary.getX() + .5, ordinary.getY() + .5, ordinary.getZ() - 1.5);
        actor.setPos(eye.x, eye.y - actor.getEyeHeight(), eye.z);
        actor.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(ordinary));
        need(local(ordinary).equals(craft.hit(actor)), "authored Door picked from the carried hull");
        need(craft.interact(actor, InteractionHand.MAIN_HAND).consumesAction(), "ordinary Door operated by the vehicle interaction path");
        need(mechanism.door(local(ordinary)).open() && !closed.equals(mechanism.collision().get(local(ordinary))),
            "carried Door changes its collision with its open state");
        need(mechanism.interact(craft, local(large), actor).consumesAction(), "Large Iris control reaches its assembly");
        need(mechanism.interact(craft, local(trap), actor).consumesAction(), "carried Trapdoor operates");
        need(mechanism.interact(craft, local(segmented), actor).consumesAction(), "carried Segmented Door operates");
        var before = craft.snapshot();
        for (var turn : Rotation.values()) {
            var inverse = turn == Rotation.CLOCKWISE_90 ? Rotation.COUNTERCLOCKWISE_90
                : turn == Rotation.COUNTERCLOCKWISE_90 ? Rotation.CLOCKWISE_90 : turn;
            var rotated = NativeVehicleStructure.translate(before, BlockPos.ZERO, turn, world.registryAccess());
            var returned = NativeVehicleStructure.translate(rotated, BlockPos.ZERO, inverse, world.registryAccess());
            for (int i = 0; i < before.cells().size(); i++)
                need(before.cells().get(i).identical(returned.cells().get(i)), "mechanism round-trip rotation " + turn);
        }
    }

    void parked(BlockPos anchor) {
        var door = world.getBlockState(parked(ordinary, anchor));
        need(door.getValue(NativeProgrammableDoorBlock.OPEN)
            && door.getValue(NativeProgrammableDoorBlock.FACING) == Direction.EAST, "opened ordinary Door parked facing east");
        var largeDoor = NativeLargeDoorLifecycle.root(world, parked(largeCenter, anchor));
        need(largeDoor != null && NativeLargeDoorLifecycle.complete(world, largeDoor) && largeDoor.settings().irisBlades() == 6
            && largeDoor.getBlockState().getValue(NativeProgrammableDoorBlock.OPEN), "Large Iris intact after parking");
        need(world.getBlockState(parked(trap, anchor)).getValue(NativeTrapdoorBlock.OPEN), "Trapdoor open state parked");
        var panel = (NativeSegmentedDoorEntity) world.getBlockEntity(parked(segmented, anchor));
        need(panel != null && panel.height() == 2 && panel.targetOpen(), "Segmented Door span and target restored");
        var slab = world.getBlockState(parked(ramp, anchor));
        need(slab.is(NativeRampBindings.SLAB) && NativeRampBlock.scanFacing(slab).getAxis().isHorizontal()
            && !slab.getValue(NativeRampBlock.ACTIVE), "retracted Ramp Controller Slab restored");
    }

    private BlockPos parked(BlockPos pos, BlockPos base) {
        return base.offset(local(pos).rotate(Rotation.CLOCKWISE_90));
    }

    private BlockPos local(BlockPos pos) { return pos.subtract(root); }

    private static void need(boolean value, String problem) {
        if (!value) throw new AssertionError("Carried mechanisms: " + problem);
    }
}
