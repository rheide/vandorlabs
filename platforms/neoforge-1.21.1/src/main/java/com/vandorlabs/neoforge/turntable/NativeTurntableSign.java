package com.vandorlabs.neoforge.turntable;

import com.vandorlabs.neoforge.transfer.NativeRawCell;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** A short-lived editor address binds the submitted sign text to its original capture and face. */
final class NativeTurntableSign {
    static final int MAX_LINE = 384;
    private static final long EDIT_TICKS = 2400;
    private record Edit(UUID token, UUID capture, NativeTurntableTargets.Hit hit, NativeRawCell source, SignText text, boolean front,
                        boolean filtering, long expires) {}

    // Server thread. A player can hold one editor. Values do not refer to the player.
    private static final WeakHashMap<ServerPlayer, Edit> EDITORS = new WeakHashMap<>();

    record Open(BlockPos root, UUID capture, UUID token, BlockPos source, boolean front) implements CustomPacketPayload {
        private static final Type<Open> TYPE = new Type<>(ResourceLocation.parse("vandorlabs:turntable_sign_open"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.of(
                (buf, packet) -> {
                    buf.writeBlockPos(packet.root);
                    buf.writeUUID(packet.capture);
                    buf.writeUUID(packet.token);
                    buf.writeBlockPos(packet.source);
                    buf.writeBoolean(packet.front);
                }, buf -> new Open(buf.readBlockPos(), buf.readUUID(), buf.readUUID(), buf.readBlockPos(), buf.readBoolean()));

        @Override public Type<Open> type() { return TYPE; }
    }

    record Commit(UUID token, String first, String second, String third, String fourth) implements CustomPacketPayload {
        private static final Type<Commit> TYPE = new Type<>(ResourceLocation.parse("vandorlabs:turntable_sign_commit"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Commit> CODEC = StreamCodec.of(
                (buf, packet) -> {
                    buf.writeUUID(packet.token);
                    for (var line : packet.lines()) buf.writeUtf(line, MAX_LINE);
                }, buf -> new Commit(buf.readUUID(), buf.readUtf(MAX_LINE), buf.readUtf(MAX_LINE),
                        buf.readUtf(MAX_LINE), buf.readUtf(MAX_LINE)));

        List<String> lines() { return List.of(first, second, third, fourth); }
        @Override public Type<Commit> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .playToClient(Open.TYPE, Open.CODEC, (packet, context) -> context.enqueueWork(() ->
                        NativeTurntableSignClient.open(packet)))
                .playToServer(Commit.TYPE, Commit.CODEC, (packet, context) -> {
                    if (context.player() instanceof ServerPlayer actor) commit(actor, packet);
                });
    }

    static boolean open(ServerPlayer actor, NativeTurntableTargets.Hit hit, SignBlockEntity sign) {
        if (sign.isWaxed() || !actor.mayBuild()) return false;
        var owner = hit.owner();
        var source = hit.cell().source();
        var state = hit.cell().state();
        var block = (SignBlock) state.getBlock();
        var point = owner.targets().rotate(actor.position(), -hit.angle());
        var offset = point.subtract(block.getSignHitboxCenterPosition(state)).subtract(source.getX(), source.getY(), source.getZ());
        float viewAngle = (float) Math.toDegrees(Mth.atan2(offset.z, offset.x)) - 90;
        boolean front = Mth.degreesDifferenceAbs(block.getYRotationDegrees(state), viewAngle) <= 90;
        var text = sign.getText(front);
        boolean filtering = actor.isTextFilteringEnabled();
        if (Arrays.stream(text.getMessages(filtering)).anyMatch(message ->
                !(message.getContents() instanceof PlainTextContents) || message.getString().length() > MAX_LINE)) return false;

        long now = actor.serverLevel().getGameTime();
        var capture = owner.interactionId();
        var open = EDITORS.get(actor);
        if (open != null && open.token == null && active(actor, open)) return false;
        for (var entry : EDITORS.entrySet()) {
            var editing = entry.getValue();
            if (entry.getKey() != actor && editing.capture.equals(capture) && editing.hit.cell().source().equals(source)
                    && active(entry.getKey(), editing)) return false;
        }
        var cell = owner.capture().blocks().cells().get(hit.cell().index());
        var edit = new Edit(UUID.randomUUID(), capture, hit, cell, text, front, filtering, now + EDIT_TICKS);
        EDITORS.put(actor, edit);
        PacketDistributor.sendToPlayer(actor, new Open(owner.getBlockPos(), capture, edit.token, source, front));
        return true;
    }

    private static boolean active(ServerPlayer actor, Edit edit) {
        return !actor.hasDisconnected() && actor.mayBuild()
                && actor.serverLevel().getGameTime() <= edit.expires
                && NativeTurntableInteraction.available(actor, edit.hit, edit.capture)
                && edit.hit.owner().capture().blocks().cells().get(edit.hit.cell().index()) == edit.source;
    }

    private static void commit(ServerPlayer actor, Commit packet) {
        var edit = EDITORS.get(actor);
        if (edit == null || !packet.token.equals(edit.token) || !active(actor, edit)) return;
        var lines = packet.lines().stream().map(ChatFormatting::stripFormatting).toList();
        var server = actor.getServer();
        if (server == null) return;
        // Consume the token before submitting filtering. A newer editor must invalidate this result.
        var pending = new Edit(null, edit.capture, edit.hit, edit.source, edit.text, edit.front, edit.filtering, edit.expires);
        EDITORS.put(actor, pending);
        actor.getTextFilter().processMessageBundle(lines).whenCompleteAsync((filtered, failure) -> {
            if (EDITORS.get(actor) != pending) return;
            EDITORS.remove(actor);
            if (failure != null || !active(actor, edit) || filtered.size() != 4) return;
            var owner = edit.hit.owner();
            var raw = edit.source.tile();
            if (raw.getBoolean("is_waxed")) return;
            var text = edit.text;
            boolean onlyFiltered = actor.isTextFilteringEnabled();
            for (int index = 0; index < filtered.size(); index++) {
                var line = filtered.get(index);
                if (line.raw().equals(edit.text.getMessage(index, edit.filtering).getString())) continue;
                var style = edit.text.getMessage(index, onlyFiltered).getStyle();
                var clean = Component.literal(line.filteredOrEmpty()).setStyle(style);
                text = onlyFiltered ? text.setMessage(index, clean)
                        : text.setMessage(index, Component.literal(line.raw()).setStyle(style), clean);
            }
            if (text == edit.text) return;
            try {
                raw.put(edit.front ? "front_text" : "back_text", SignText.DIRECT_CODEC.encodeStart(
                        actor.registryAccess().createSerializationContext(NbtOps.INSTANCE), text).getOrThrow());
                owner.replaceTile(edit.hit.cell().index(), raw, true);
            } catch (IllegalArgumentException | IllegalStateException refused) {
                actor.displayClientMessage(Component.literal("The Turntable could not store the edited Sign"), true);
            }
        }, server);
    }

    private NativeTurntableSign() {}
}
