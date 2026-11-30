package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.seating.NativeChairMount;
import com.vandorlabs.neoforge.transfer.NativeTransferJournalFiles;
import com.vandorlabs.persistence.JournalFiles;
import com.vandorlabs.persistence.JournalPublication;
import com.vandorlabs.persistence.JournalWorker;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;

/** A durable handoff lets a disconnected rider find the exact seat selected by recovery. */
final class NativeVehicleRiderReceipts {
    private static final String CONSUMED = "VandorLabsVehicleRiderHandoff";
    private static final int REACH = NativeVehicleStructure.RADIUS * 3;
    private static final Map<ServerPlayer, Pending> WAITING = new IdentityHashMap<>();

    record Target(UUID vehicle, BlockPos anchor, BlockPos seat) {}
    private record Handoff(UUID operation, String dimension, Target target) {}

    private static final class Pending {
        final long expires;
        final UUID expected;
        Future<CompoundTag> read;
        Handoff handoff;
        Pending(long expires, UUID expected) {
            this.expires = expires;
            this.expected = expected;
        }
    }

    static Future<Void> checkpoint(ServerLevel world, UUID operation, Map<UUID, Target> targets) {
        var dimension = world.dimension().location().toString();
        var records = new HashMap<Path, CompoundTag>();
        targets.forEach((rider, target) -> records.put(path(world, rider), write(new Handoff(operation, dimension, target))));
        return JournalWorker.submit(() -> {
            for (var entry : records.entrySet()) {
                var previous = readFile(entry.getKey());
                var next = entry.getValue();
                if (previous != null) read(previous);
                if (next.equals(previous)) JournalFiles.syncDirectory(entry.getKey().getParent());
                else JournalPublication.write(entry.getKey(), NativeTransferJournalFiles.encode(next), previous != null);
                if (!next.equals(readFile(entry.getKey()))) throw new IOException("Vehicle rider handoff did not roundtrip");
            }
            return null;
        });
    }

    static void released(ServerLevel world, Set<UUID> riders) {
        released(world, null, riders);
    }

    static void released(ServerLevel world, UUID operation, Set<UUID> riders) {
        for (var id : riders) {
            var rider = world.getServer().getPlayerList().getPlayer(id);
            if (rider != null && rider.level() == world) waitForHandoff(rider, operation);
        }
    }

    static void connect(ServerPlayer rider) { waitForHandoff(rider, null); }

    private static void waitForHandoff(ServerPlayer rider, UUID operation) {
        WAITING.put(rider, new Pending(rider.serverLevel().getGameTime() + 200, operation));
    }

    static void disconnect(ServerPlayer rider) { WAITING.remove(rider); }

    static void tick(net.minecraft.server.MinecraftServer server) {
        var entries = WAITING.entrySet().iterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            var rider = entry.getKey();
            if (rider.serverLevel().getServer() == server && complete(rider, entry.getValue())) entries.remove();
        }
    }

    private static boolean complete(ServerPlayer rider, Pending pending) {
        var world = rider.serverLevel();
        if (!rider.isAlive() || rider.isRemoved() || rider.isSpectator() || world.getGameTime() >= pending.expires) return true;
        var path = path(world, rider.getUUID());
        try {
            if (pending.read == null) pending.read = JournalWorker.submit(() -> readFile(path));
            if (!pending.read.isDone()) return false;
            if (pending.handoff == null) {
                var saved = pending.read.get();
                if (saved == null) return true;
                pending.handoff = read(saved);
                if (pending.expected != null && !pending.expected.equals(pending.handoff.operation())) return true;
                var data = rider.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
                if (data.hasUUID(CONSUMED) && data.getUUID(CONSUMED).equals(pending.handoff.operation())) {
                    // This player file already recorded the successful mount in an ordinary player save.
                    NativeTransferJournalFiles.delete(path, saved);
                    return true;
                }
            }
            var handoff = pending.handoff;
            if (!handoff.dimension().equals(world.dimension().location().toString())) return true;
            var target = handoff.target();
            if (rider.distanceToSqr(target.anchor().getCenter()) > REACH * REACH
                    || !world.getWorldBorder().isWithinBounds(target.anchor())) return true;
            if (NativeVehicleTransfer.holdsScreenChannels(world, target.anchor())) return false;
            boolean mounted;
            if (target.vehicle() == null) mounted = NativeChairMount.restoreVehicleRider(rider, target.seat());
            else mounted = world.getEntity(target.vehicle()) instanceof NativeGroundVehicle craft
                && NativeVehicleTransfer.anchor(craft).distSqr(target.anchor()) <= 4
                && craft.restoreTransferSeat(rider, target.seat());
            if (!mounted) return false;
            var persistent = rider.getPersistentData();
            var saved = persistent.getCompound(Player.PERSISTED_NBT_TAG);
            saved.putUUID(CONSUMED, handoff.operation());
            persistent.put(Player.PERSISTED_NBT_TAG, saved);
            return true;
        } catch (RejectedExecutionException busy) {
            return false;
        } catch (ExecutionException | IOException | IllegalArgumentException invalid) {
            com.mojang.logging.LogUtils.getLogger().warn("Vehicle rider handoff retained for {}", rider.getUUID(), invalid);
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static CompoundTag write(Handoff handoff) {
        var tag = new CompoundTag();
        tag.putInt("Schema", 1);
        tag.putUUID("Operation", handoff.operation());
        tag.putString("Dimension", handoff.dimension());
        tag.putLong("Anchor", handoff.target().anchor().asLong());
        tag.putLong("Seat", handoff.target().seat().asLong());
        if (handoff.target().vehicle() != null) tag.putUUID("Vehicle", handoff.target().vehicle());
        return tag;
    }

    private static Handoff read(CompoundTag tag) throws IOException {
        boolean vehicle = tag.contains("Vehicle");
        if (tag.size() != (vehicle ? 6 : 5) || !tag.contains("Schema", Tag.TAG_INT)
                || tag.getInt("Schema") != 1 || !tag.hasUUID("Operation") || vehicle && !tag.hasUUID("Vehicle")
                || !tag.contains("Dimension", Tag.TAG_STRING) || tag.getString("Dimension").length() > 256
                || !tag.contains("Anchor", Tag.TAG_LONG)
                || !tag.contains("Seat", Tag.TAG_LONG)) throw new IOException("Invalid vehicle rider handoff");
        return new Handoff(tag.getUUID("Operation"), tag.getString("Dimension"),
            new Target(vehicle ? tag.getUUID("Vehicle") : null, BlockPos.of(tag.getLong("Anchor")), BlockPos.of(tag.getLong("Seat"))));
    }

    private static CompoundTag readFile(Path path) throws IOException {
        try {
            if (java.nio.file.Files.size(path) > 512) throw new IOException("Vehicle rider handoff byte bound");
            return NbtIo.readCompressed(path, NbtAccounter.create(4 * 1024));
        } catch (NoSuchFileException absent) {
            return null;
        }
    }

    private static Path path(ServerLevel world, UUID rider) {
        var name = rider.toString();
        return world.getServer().getWorldPath(LevelResource.ROOT).resolve("vandorlabs/vehicle-riders")
            .resolve(name.substring(0, 2)).resolve(name + ".nbt");
    }

    private NativeVehicleRiderReceipts() {}
}
