package com.vandorlabs.neoforge.screen;

import com.vandorlabs.display.AlignifierMotion;
import com.vandorlabs.display.AlignifierMotion.Fixture;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import com.vandorlabs.neoforge.NativeBinaryControlBlockEntity;
import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.neoforge.NativeMountedControl;
import com.vandorlabs.neoforge.NativeMountedSwitchBlock;
import com.vandorlabs.neoforge.NativeOwnsBlockInteraction;
import com.vandorlabs.neoforge.NativePowerLeverBlock;
import com.vandorlabs.neoforge.NativeSignalControlBlock;
import com.vandorlabs.neoforge.credentials.NativeCredentialReaderBlock;
import com.vandorlabs.neoforge.credentials.NativeCredentialReaderEntity;
import com.vandorlabs.neoforge.door.NativeDoorTargets;
import com.vandorlabs.neoforge.seating.NativeChairEntity;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.persistence.ControlMountSettings;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The active drag is server owned, derived from the real reach, held item and current view. */
public final class NativeAlignifierItem extends Item implements NativeOwnsBlockInteraction {
    private record Target(BlockEntity owner, BlockHitResult hit) {}
    private record Drag(Target target, ItemStack stack, PoseEdit edit) {}
    private interface PoseEdit { boolean apply(ServerPlayer player); }

    private final Map<Player, Drag> drags = new WeakHashMap<>();

    NativeAlignifierItem(Properties properties) { super(properties.stacksTo(1)); }

    public static int mode(ItemStack stack) {
        return AlignifierMotion.mode(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt("AlignmentMode"));
    }

    @Override public Component getName(ItemStack stack) {
        return super.getName(stack).copy().append(" (" + AlignifierMotion.label(mode(stack)) + ")");
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }

    @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return context.getPlayer() == null ? InteractionResult.PASS : grab(context.getPlayer(), context.getHand());
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return new InteractionResultHolder<>(grab(player, hand), player.getItemInHand(hand));
    }

    private InteractionResult grab(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !player.isAlive()) return InteractionResult.PASS;
        var level = player.level();
        var stack = player.getItemInHand(hand);
        if (!stack.is(this)) return InteractionResult.PASS;
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                int mode = (mode(stack) + 1) % AlignifierMotion.MODES;
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt("AlignmentMode", mode));
                player.getInventory().setChanged();
                player.displayClientMessage(getName(stack), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        double reach = player.blockInteractionRange();
        if (!(reach > 0 && reach <= 64)) return InteractionResult.FAIL;
        var eye = player.getEyePosition();
        var target = pick(player, level, eye, eye.add(player.getViewVector(1).scale(reach)));
        if (target == null) return InteractionResult.PASS;
        if (!allowed(player, target)) return InteractionResult.FAIL;
        int mode = mode(stack);
        var fixture = fixture(target.owner());
        if (fixture != null && !fixture.supports(mode)) {
            if (!level.isClientSide) player.displayClientMessage(Component.literal(fixture.supports(AlignifierMotion.AIM)
                    ? "This fixture supports Position and Aim." : "This fixture supports Position."), true);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (player instanceof ServerPlayer server) {
            double distance = eye.distanceTo(target.hit().getLocation());
            drags.put(server, new Drag(target, stack, begin(server, target.owner(), fixture, distance, mode)));
        }
        player.startUsingItem(hand);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void onUseTick(Level level, LivingEntity user, ItemStack stack, int ticks) {
        if (!(user instanceof ServerPlayer player)) return;
        var drag = drags.get(player);
        if (drag == null || stack != drag.stack() || player.getMainHandItem() != stack
                || !allowed(player, drag.target()) || !drag.edit().apply(player)) {
            drags.remove(player);
            player.stopUsingItem();
        }
    }

    @Override public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!level.isClientSide) drags.remove(user);
    }

    private static Target pick(Player player, Level level, Vec3 eye, Vec3 end) {
        var authored = NativeDoorTargets.pick(level, player, eye, end);
        if (authored != null) {
            var owner = ownerAt(level, authored.root());
            return owner == null ? null : new Target(owner, authored.hit());
        }
        var context = new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player);
        var hit = BlockGetter.traverseBlocks(eye, end, context, (ray, pos) -> {
            if (!level.hasChunkAt(pos)) return BlockHitResult.miss(eye, Direction.UP, pos);
            var state = level.getBlockState(pos);
            return level.clipWithInteractionOverride(eye, end, pos, ray.getBlockShape(state, level, pos), state);
        }, ray -> null);
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) return null;
        var owner = ownerAt(level, hit.getBlockPos());
        return owner == null ? null : new Target(owner, hit);
    }

    private static BlockEntity ownerAt(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        var state = level.getBlockState(pos);
        var block = state.getBlock();
        if (block instanceof NativeSeatBlock seat && seat.kind != NativeSeatKind.COCKPIT) {
            var owner = NativeSeatBlock.owner(level, pos);
            return owner != null && seat.complete(level, owner.getBlockPos()) ? owner : null;
        }
        var tile = level.getBlockEntity(pos);
        if (tile instanceof NativeScreenEntity screen && screen.displayArm() && !screen.inert()) return screen;
        if (block instanceof NativeMountedSwitchBlock || block instanceof NativePowerLeverBlock
                || block instanceof NativeSignalControlBlock || block instanceof NativeCredentialReaderBlock) {
            if (!((NativeMountedControl)block).supported(state, level, pos)) return null;
            if (tile instanceof NativeBinaryControlBlockEntity) return tile;
            if (tile instanceof NativeCredentialReaderEntity reader && !reader.inert()) return reader;
        }
        return null;
    }

    private static boolean allowed(Player player, Target target) {
        var owner = target.owner();
        var level = player.level();
        var hit = target.hit();
        double reach = player.blockInteractionRange();
        if (owner.isRemoved() || owner.getLevel() != level || !(reach > 0 && reach <= 64)
                || player.getEyePosition().distanceToSqr(hit.getLocation()) > reach * reach) return false;
        var pos = hit.getBlockPos();
        var face = hit.getDirection();
        return NativeConfigurationAccess.canEditDialog(player, level, pos, face)
                && (pos.equals(owner.getBlockPos())
                    || NativeConfigurationAccess.canEditDialog(player, level, owner.getBlockPos(), face))
                && ownerAt(level, pos) == owner;
    }

    private static Fixture fixture(BlockEntity owner) {
        if (owner instanceof NativeScreenEntity) return null;
        if (owner instanceof NativeChairEntity chair) {
            return switch (chair.kind()) {
                case CHAIR -> Fixture.CHAIR;
                case LUXURY, MILITARY -> Fixture.SEAT;
                case PILOT, ADVANCED -> Fixture.PILOT;
                case COCKPIT -> throw new IllegalArgumentException("Cockpit is not an alignment fixture");
            };
        }
        return Fixture.MOUNT;
    }

    private static PoseEdit begin(ServerPlayer player, BlockEntity owner, Fixture fixture, double distance, int mode) {
        var eye = vector(player.getEyePosition());
        if (owner instanceof NativeScreenEntity arm) {
            var motion = new AlignifierMotion.Drag(eye, distance, arm.arm().pose(), player.getYRot(), player.getXRot(), mode);
            return actor -> {
                var facing = arm.displayFacing();
                var next = motion.adjust(arm.arm().pose(), vector(actor.getEyePosition()),
                        new Vec(facing.getStepX(), facing.getStepY(), facing.getStepZ()), actor.getYRot(), actor.getXRot());
                return arm.setDisplayArm(new NativeDisplayArmData(next, arm.arm().small()), facing);
            };
        }
        var motion = new AlignifierMotion.FixtureDrag(eye, distance, player.getYRot(), player.getXRot());
        if (owner instanceof NativeChairEntity chair) return seatEdit(chair, motion, fixture, mode);
        return mountEdit(owner, motion, mode);
    }

    private static PoseEdit seatEdit(NativeChairEntity chair, AlignifierMotion.FixtureDrag motion, Fixture fixture, int mode) {
        int initialHeight = seatHeight(chair, fixture);
        int initialAngle = chair.settings().angle;
        return player -> {
            var settings = chair.settings();
            int height = seatHeight(chair, fixture);
            int nextHeight = mode == AlignifierMotion.POSITION
                    ? motion.height(initialHeight, fixture, vector(player.getEyePosition()), player.getXRot()) : height;
            int nextAngle = mode == AlignifierMotion.AIM
                    ? motion.direction(initialAngle, fixture, player.getYRot()) : settings.angle;
            return height == nextHeight && settings.angle == nextAngle
                    || chair.configure(player, settings.style, nextHeight, nextAngle, settings.join);
        };
    }

    private static int seatHeight(NativeChairEntity chair, Fixture fixture) {
        return fixture == Fixture.PILOT ? chair.pilotHeight() : chair.settings().height;
    }

    private static PoseEdit mountEdit(BlockEntity owner, AlignifierMotion.FixtureDrag motion, int mode) {
        var initial = mount(owner);
        return player -> {
            var current = mount(owner);
            int height = current.height, tilt = current.tilt, direction = current.direction;
            if (mode == AlignifierMotion.POSITION) {
                height = motion.height(initial.height, Fixture.MOUNT, vector(player.getEyePosition()), player.getXRot());
            } else {
                tilt = motion.tilt(initial.tilt, player.getXRot());
                direction = motion.direction(initial.direction, Fixture.MOUNT, player.getYRot());
            }
            if (height == current.height && tilt == current.tilt && direction == current.direction) return true;
            var next = ControlMountSettings.of(height, tilt, direction);
            return owner instanceof NativeBinaryControlBlockEntity control ? control.configureMount(next)
                    : ((NativeCredentialReaderEntity)owner).configureMount(player, next);
        };
    }

    private static ControlMountSettings mount(BlockEntity owner) {
        return owner instanceof NativeBinaryControlBlockEntity control ? control.mountSettings()
                : ((NativeCredentialReaderEntity)owner).mountSettings();
    }

    private static Vec vector(Vec3 value) { return new Vec(value.x, value.y, value.z); }
}
