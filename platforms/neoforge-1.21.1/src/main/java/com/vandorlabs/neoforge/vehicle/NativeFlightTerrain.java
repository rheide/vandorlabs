package com.vandorlabs.neoforge.vehicle;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Keep a short, bounded strip of terrain ready ahead of the physical aircraft. */
final class NativeFlightTerrain {
    private static final TicketType<Integer> FLIGHT = TicketType.create("vandorlabs.flight", Comparator.<Integer>naturalOrder(), 40);
    private static final int TICKET_RADIUS = 0;
    private static final int TICKS_AHEAD = 120;
    private static final int MAX_REQUESTS_PER_TICK = 2;
    private static final Map<ServerLevel, Budget> BUDGETS = new WeakHashMap<>();

    private static final class Budget {
        private long tick = Long.MIN_VALUE;
        private int used;

        boolean take(long now) {
            if (tick != now) {
                tick = now;
                used = 0;
            }
            if (used >= MAX_REQUESTS_PER_TICK) return false;
            used++;
            return true;
        }
    }

    private final NativeGroundVehicle craft;
    private final Set<ChunkPos> held = new HashSet<>();

    NativeFlightTerrain(NativeGroundVehicle craft) { this.craft = craft; }

    void update() {
        if (!(craft.level() instanceof ServerLevel level) || craft.tickCount % 2 != 0) return;
        var motion = craft.getDeltaMovement();
        double speed = motion.horizontalDistance();
        if (speed < .05) {
            close();
            return;
        }
        double dx = motion.x / speed, dz = motion.z / speed;
        int range = Mth.clamp(Mth.ceil(TICKS_AHEAD * speed / 16), 3,
                level.getServer().getPlayerList().getViewDistance() + 4);
        Set<ChunkPos> required = new LinkedHashSet<>();
        for (int step = 2; step <= range; step++) {
            for (int lane : new int[]{0, -1, 1}) {
                int x = Mth.floor(craft.getX() + 16 * (step * dx - lane * dz)) >> 4;
                int z = Mth.floor(craft.getZ() + 16 * (step * dz + lane * dx)) >> 4;
                var chunk = new ChunkPos(x, z);
                if (level.getWorldBorder().isWithinBounds(chunk)) required.add(chunk);
            }
        }
        request(level, required);
    }

    /** Warm the destination hull and two columns of usable terrain in its direction of travel. */
    boolean arrivalReady(ServerLevel level, double x, double z, AABB hull, Vec3 motion) {
        var required = new LinkedHashSet<ChunkPos>();
        var before = new ChunkPos(BlockPos.containing(hull.minX, 0, hull.minZ));
        var after = new ChunkPos(BlockPos.containing(hull.maxX, 0, hull.maxZ));
        var speed = motion.horizontalDistance();
        double dx = speed < .05 ? 0 : motion.x / speed;
        double dz = speed < .05 ? 0 : motion.z / speed;
        var lead = new ChunkPos(BlockPos.containing(x + 32 * dx, 0, z + 32 * dz));
        var center = new ChunkPos(BlockPos.containing(x, 0, z));
        if (level.getWorldBorder().isWithinBounds(lead)) required.add(lead);
        required.add(center);
        for (int chunkX = before.x; chunkX <= after.x; chunkX++) {
            for (int chunkZ = before.z; chunkZ <= after.z; chunkZ++) {
                required.add(new ChunkPos(chunkX, chunkZ));
            }
        }
        var next = new ChunkPos(BlockPos.containing(x + 16 * dx, 0, z + 16 * dz));
        if (level.getWorldBorder().isWithinBounds(next)) required.add(next);
        request(level, required);
        var chunks = level.getChunkSource();
        return required.stream().allMatch(chunk -> chunks.getChunkNow(chunk.x, chunk.z) != null);
    }

    private void request(ServerLevel level, Set<ChunkPos> required) {
        var chunks = level.getChunkSource();
        held.removeIf(chunk -> {
            if (required.contains(chunk)) return false;
            chunks.removeRegionTicket(FLIGHT, chunk, TICKET_RADIUS, craft.getId());
            return true;
        });
        var budget = BUDGETS.computeIfAbsent(level, unused -> new Budget());
        for (var chunk : required) {
            if (held.contains(chunk)) {
                if (craft.tickCount % 10 == 0) chunks.addRegionTicket(FLIGHT, chunk, TICKET_RADIUS, craft.getId());
            } else if (chunks.getChunkNow(chunk.x, chunk.z) == null && budget.take(level.getGameTime())) {
                chunks.addRegionTicket(FLIGHT, chunk, TICKET_RADIUS, craft.getId());
                held.add(chunk);
            }
        }
    }

    void close() {
        if (held.isEmpty() || !(craft.level() instanceof ServerLevel level)) return;
        var chunks = level.getChunkSource();
        for (var chunk : held) chunks.removeRegionTicket(FLIGHT, chunk, TICKET_RADIUS, craft.getId());
        held.clear();
    }
}
