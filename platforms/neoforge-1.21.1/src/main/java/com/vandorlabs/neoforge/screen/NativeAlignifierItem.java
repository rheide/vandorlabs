package com.vandorlabs.neoforge.screen;

import com.vandorlabs.display.AlignifierMotion;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.neoforge.NativeOwnsBlockInteraction;
import com.vandorlabs.neoforge.door.NativeDoorTargets;
import java.util.Map;
import java.util.WeakHashMap;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The active drag is server owned, derived from the real reach, held item and current view. */
public final class NativeAlignifierItem extends Item implements NativeOwnsBlockInteraction {
    private record Drag(NativeScreenEntity owner, AlignifierMotion.Drag motion) {}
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
        var target = NativeDoorTargets.pick(level, player, eye, eye.add(player.getViewVector(1).scale(reach)));
        if (target == null || !(level.getBlockEntity(target.root()) instanceof NativeScreenEntity owner) || !owner.displayArm())
            return InteractionResult.PASS;
        if (!NativeConfigurationAccess.canEditDialog(player, level, target.root(), target.hit().getDirection())) return InteractionResult.FAIL;
        if (player instanceof ServerPlayer) {
            var point = target.hit().getLocation();
            drags.put(player, new Drag(owner, new AlignifierMotion.Drag(vector(point), eye.distanceTo(point),
                    owner.arm().pose(), player.getYRot(), player.getXRot(), mode(stack))));
        }
        player.startUsingItem(hand);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void onUseTick(Level level, LivingEntity user, ItemStack stack, int ticks) {
        if (!(user instanceof ServerPlayer player)) return;
        var drag = drags.get(player);
        if (drag == null || drag.owner.isRemoved() || !NativeConfigurationAccess.canEditDialog(player, drag.owner)) {
            player.stopUsingItem();
            drags.remove(player);
            return;
        }
        var facing = drag.owner.displayFacing();
        var next = drag.motion.adjust(drag.owner.arm().pose(), vector(player.getEyePosition()), vector(player.getViewVector(1)),
                new Vec(facing.getStepX(), facing.getStepY(), facing.getStepZ()), player.getYRot(), player.getXRot());
        if (!drag.owner.setDisplayArm(new NativeDisplayArmData(next, drag.owner.arm().small()), facing)) player.stopUsingItem();
    }

    @Override public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!level.isClientSide) drags.remove(user);
    }

    private static Vec vector(Vec3 value) { return new Vec(value.x, value.y, value.z); }
}
