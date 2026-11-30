package com.vandorlabs.neoforge.turntable;

import com.vandorlabs.neoforge.ramp.NativeRampHeldOwners;
import com.vandorlabs.neoforge.transfer.NativeTransferHolds;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class NativeTurntableInteraction {
    record Use(BlockPos root, UUID capture, BlockPos source, float angle) implements CustomPacketPayload {
        private static final Type<Use> TYPE = new Type<>(ResourceLocation.parse("vandorlabs:turntable_use"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Use> CODEC = StreamCodec.of(
                (buf, packet) -> {
                    buf.writeBlockPos(packet.root);
                    buf.writeUUID(packet.capture);
                    buf.writeBlockPos(packet.source);
                    buf.writeFloat(packet.angle);
                }, buf -> {
                    if (buf.readableBytes() != 36) throw new IllegalArgumentException("Turntable interaction length");
                    return new Use(buf.readBlockPos(), buf.readUUID(), buf.readBlockPos(), buf.readFloat());
                });

        @Override public Type<Use> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Use.TYPE, Use.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer actor) use(actor, packet);
        });
        NativeTurntableSign.register(event);
    }

    static boolean supported(Player actor, NativeTurntableTargets.Hit hit) {
        var cell = hit.cell();
        if (cell.sign()) return actor.mayBuild() && actor.getMainHandItem().isEmpty();
        return cell.barrel() && (!actor.isSecondaryUseActive()
                || actor.getMainHandItem().isEmpty() && actor.getOffhandItem().isEmpty());
    }

    static boolean use(ServerPlayer actor, Use packet) {
        var world = actor.serverLevel();
        if (!world.getServer().isSameThread() || !actor.isAlive() || actor.isSpectator()
                || !Float.isFinite(packet.angle) || packet.angle < 0 || packet.angle > 360) return false;
        var start = actor.getEyePosition();
        double reach = actor.blockInteractionRange();
        if (!(reach > 0 && reach <= 64) || start.distanceToSqr(packet.root.getCenter()) > 140 * 140) return false;
        // The server's rendered head yaw can lag the rotation packet that precedes the click.
        var end = start.add(Vec3.directionFromRotation(actor.getXRot(), actor.getYRot()).scale(reach));
        if (!NativeTurntableMotion.loaded(world, new AABB(start, end))) return false;
        var chunk = world.getChunkSource().getChunkNow(packet.root.getX() >> 4, packet.root.getZ() >> 4);
        if (chunk == null || !(chunk.getBlockEntities().get(packet.root) instanceof NativeTurntableEntity owner)
                || !packet.capture.equals(owner.interactionId()) || owner.busy()
                || !owner.recentAngle(packet.angle, world.getGameTime())) return false;

        var obstruction = NativeTurntableTargets.obstruction(actor, start, end);
        var hit = NativeTurntableTargets.nearest(actor, start, end, owner, packet.angle, obstruction);
        if (hit == null || hit.owner() != owner || !hit.cell().source().equals(packet.source)
                || !supported(actor, hit) || !available(actor, hit, packet.capture)
                || !hook(actor, hit.cell().source(), hit.local(), hit.localFace())) return false;

        var physical = physical(hit);
        var point = owner.targets().rotate(hit.local(), owner.positionAngle());
        var face = owner.targets().rotate(hit.localFace(), owner.positionAngle());
        if (!physical.equals(hit.cell().source()) && !hook(actor, physical, point, face)) return false;
        if (!available(actor, hit, packet.capture) || !supported(actor, hit)) return false;

        var cell = owner.capture().blocks().cells().get(hit.cell().index());
        if (!cell.hasTile()) return false;
        var tile = BlockEntity.loadStatic(cell.pos, cell.state, cell.tile(), world.registryAccess());
        if (tile instanceof BarrelBlockEntity barrel && barrel.getLootTable() == null && barrel.canOpen(actor)) {
            return NativeTurntableBarrelMenu.open(actor, hit, barrel);
        }
        return tile instanceof SignBlockEntity sign && NativeTurntableSign.open(actor, hit, sign);
    }

    static boolean available(Player actor, NativeTurntableTargets.Hit hit, UUID capture) {
        if (!(actor.level() instanceof ServerLevel world) || !actor.isAlive() || actor.isSpectator()) return false;
        var owner = hit.owner();
        if (!owner.installed(world) || !capture.equals(owner.interactionId()) || owner.busy()) return false;
        var point = owner.targets().rotate(hit.local(), owner.positionAngle());
        double reach = actor.blockInteractionRange();
        // A client can receive its moving angle several ticks before its click arrives.
        if (!(reach > 0 && reach <= 64) || actor.getEyePosition().distanceToSqr(point) > (reach + .5) * (reach + .5)) return false;
        var face = owner.targets().rotate(hit.localFace(), owner.positionAngle());
        return permission(world, actor, hit.cell().source(), hit.localFace()) && permission(world, actor, physical(hit), face);
    }

    private static BlockPos physical(NativeTurntableTargets.Hit hit) {
        var owner = hit.owner();
        var inside = hit.local().subtract(Vec3.atLowerCornerOf(hit.localFace().getNormal()).scale(.0001));
        return BlockPos.containing(owner.targets().rotate(inside, owner.positionAngle()));
    }

    private static boolean permission(ServerLevel world, Player actor, BlockPos pos, Direction face) {
        return world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null
                && world.getWorldBorder().isWithinBounds(pos) && world.mayInteract(actor, pos)
                && actor.mayUseItemAt(pos, face, actor.getMainHandItem())
                && !NativeTransferHolds.reserved(world, pos) && !NativeRampHeldOwners.blocked(world, pos);
    }

    private static boolean hook(ServerPlayer actor, BlockPos pos, Vec3 point, Direction face) {
        var event = CommonHooks.onRightClickBlock(actor, InteractionHand.MAIN_HAND, pos,
                new BlockHitResult(point, face, pos, false));
        return !event.isCanceled() && event.getUseBlock() != TriState.FALSE;
    }

    private NativeTurntableInteraction() {}
}
