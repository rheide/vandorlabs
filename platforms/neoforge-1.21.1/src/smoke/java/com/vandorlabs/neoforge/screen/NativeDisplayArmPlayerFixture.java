package com.vandorlabs.neoforge.screen;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeDisplayArmPlayerFixture {
    public static final BlockPos ROOT = new BlockPos(0, 96, 0), REPLACED = ROOT.east(4), ACK = ROOT.offset(3, -1, 2);
    private static UUID actor;
    private static int step;

    public static boolean enabled() { return Boolean.getBoolean("vandorlabs.displayArmPlayer"); }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        var level = player.serverLevel();
        actor = player.getUUID();
        for (int x = -5; x < 10; x++) for (int z = -9; z < 5; z++) {
            level.setBlockAndUpdate(new BlockPos(x, 95, z), Blocks.STONE.defaultBlockState());
            for (int y = 96; y < 101; y++) level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
        }
        level.setBlockAndUpdate(REPLACED.south(), Blocks.STONE.defaultBlockState());
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        held(player, new ItemStack(NativeScreenRegistrations.DISPLAY_ARM_ITEM.get()));
        player.connection.teleport(.5, 96, -3, 0, 33);
    }

    private static void held(ServerPlayer actor, ItemStack stack) {
        actor.getInventory().selected = 0;
        actor.setItemInHand(InteractionHand.MAIN_HAND, stack);
        actor.connection.send(new ClientboundSetCarriedItemPacket(0));
        actor.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, 0, stack.copy()));
        actor.inventoryMenu.broadcastChanges();
    }

    private static NativeScreenEntity installed(ServerPlayer player, BlockPos pos, Direction mount) {
        if (!(player.serverLevel().getBlockEntity(pos) instanceof NativeScreenEntity tile) || !tile.displayArm() || tile.inert()
                || tile.getBlockState().getValue(NativeDisplayArmBlock.MOUNT) != mount) throw new AssertionError("Native Display Arm owner " + pos);
        return tile;
    }

    private static void fixtureStep(ServerPlayer player, int operation) {
        if (!player.getUUID().equals(actor) || operation != step) throw new AssertionError("Display Arm actor/step " + operation + "/" + step);
        var world = player.serverLevel();
        if (step == 0) {
            installed(player, ROOT, Direction.UP);
            if (!player.getMainHandItem().isEmpty()) throw new AssertionError("Ordinary Survival placement consumed the one item");
            player.setGameMode(GameType.CREATIVE);
        } else if (step == 1) {
            var arm = installed(player, ROOT, Direction.UP);
            var pose = arm.arm().pose();
            if (!arm.arm().small() || !pose.half || !pose.input || pose.height != 8 || pose.right != 2 || pose.pitch != 12)
                throw new AssertionError("Menu save: " + arm.getUpdateTag(world.registryAccess()));
            player.setGameMode(GameType.SURVIVAL);
            held(player, new ItemStack(VandorLabsBootstrap.CONFIGURIZER.get()));
        } else if (step == 2) {
            held(player, new ItemStack(NativeScreenRegistrations.ALIGNIFIER.get()));
        } else if (step == 3) {
            var arm = installed(player, ROOT, Direction.UP);
            var pose = arm.arm().pose();
            if (pose.forward == 4 || pose.yaw == 0 || pose.roll == 0 || NativeAlignifierItem.mode(player.getMainHandItem()) != 2)
                throw new AssertionError("All three drag modes: " + arm.getUpdateTag(world.registryAccess()));
            var saved = arm.saveWithoutMetadata(world.registryAccess());
            var detached = (NativeScreenEntity) NativeScreenRegistrations.DISPLAY_ARM.get().newBlockEntity(ROOT, arm.getBlockState());
            detached.loadWithComponents(saved, world.registryAccess());
            if (detached.inert() || !detached.arm().equals(arm.arm())) throw new AssertionError("Cold pose round trip");
            var rotated = arm.getBlockState().rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_90);
            var appearance = com.vandorlabs.neoforge.vehicle.NativeVehicleStatus.appearance(rotated, saved);
            if (!NativeDisplayArmData.read(appearance).equals(arm.arm())
                    || NativeDisplayArmData.placedFacing(appearance, Direction.NORTH) != arm.displayFacing().getClockWise())
                throw new AssertionError("Carried public projection preserves the pose and rotates its screen reference");
            held(player, arm.getBlockState().getCloneItemStack(new net.minecraft.world.phys.BlockHitResult(ROOT.getCenter(), Direction.UP, ROOT, false), world, ROOT, player));
            player.connection.teleport(4.5, 96, -2, 0, 0);
        } else if (step == 4) {
            var first = installed(player, ROOT, Direction.UP);
            var second = installed(player, REPLACED, Direction.NORTH);
            if (!first.arm().equals(second.arm()) || first.displayFacing() != second.displayFacing()) throw new AssertionError("New mounting face preserves configured item pose and size");
            world.destroyBlock(REPLACED.south(), false);
            if (!world.getBlockState(REPLACED).isAir()) throw new AssertionError("Support removal detaches the arm");
            long matching = world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(REPLACED).inflate(1))
                    .stream().map(net.minecraft.world.entity.item.ItemEntity::getItem).filter(item -> item.is(NativeScreenRegistrations.DISPLAY_ARM_ITEM.get()))
                    .filter(item -> NativeDisplayArmData.read(NativeScreenItemSettings.configuration(item)).equals(first.arm())).count();
            if (matching != 1) throw new AssertionError("Support removal drops one configured arm");
            System.out.println("[vandorlabs][display-arm-player] server PASS real placement, pose persistence, three drag modes and configured remount");
        }
        world.setBlockAndUpdate(ACK.east(step++), Blocks.EMERALD_BLOCK.defaultBlockState());
    }

    public record Step(int value) implements CustomPacketPayload {
        static final Type<Step> TYPE = new Type<>(ResourceLocation.parse("vandorlabs:display_arm_fixture_step"));
        @Override public Type<Step> type() { return TYPE; }
    }

    @EventBusSubscriber(modid = "vandorlabs", bus = EventBusSubscriber.Bus.MOD)
    public static final class Packets {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            if (!enabled()) return;
            event.registrar("1").playToServer(Step.TYPE, new StreamCodec<RegistryFriendlyByteBuf, Step>() {
                @Override public Step decode(RegistryFriendlyByteBuf buffer) { return new Step(buffer.readUnsignedByte()); }
                @Override public void encode(RegistryFriendlyByteBuf buffer, Step step) { buffer.writeByte(step.value); }
            }, (step, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) fixtureStep(player, step.value);
            }));
        }
    }

    private NativeDisplayArmPlayerFixture() {}
}
