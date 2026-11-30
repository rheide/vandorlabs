package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.rack.NativeRackBindings;
import com.vandorlabs.neoforge.rack.NativeRackData;
import com.vandorlabs.neoforge.rack.NativeRackEntity;
import com.vandorlabs.neoforge.waypoint.NativeWaypointEntity;
import com.vandorlabs.neoforge.waypoint.NativeWaypointSettings;
import com.vandorlabs.rack.AutopilotModuleSettings;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Parked routes are stored in the Controller's cell and cross the same durable transfer as the hull. */
@EventBusSubscriber(modid = "vandorlabs")
public record NativeWaypointDeparture(BlockPos root, BlockPos rack, BlockPos marker, BlockPos from,
                                      Direction heading, long parkedAt, long pulsedAt, long readyAt) {
    static final String KEY = "WaypointDeparture";
    private static final Map<ServerLevel, LinkedHashSet<NativeVehicleControllerEntity>> PENDING = new IdentityHashMap<>();

    NativeWaypointDeparture(BlockPos root, BlockPos rack, BlockPos marker, BlockPos from, Direction heading) {
        this(root, rack, marker, from, heading, -1, -1, -1);
    }

    static NativeWaypointDeparture read(CompoundTag controller) {
        if (!controller.contains(KEY)) return null;
        var tag = controller.getCompound(KEY);
        for (String field : List.of("Root", "Rack", "Marker", "ParkedAt", "PulsedAt", "ReadyAt")) {
            if (!tag.contains(field, Tag.TAG_LONG)) throw new IllegalArgumentException("Invalid parked waypoint route");
        }
        int facing = tag.getInt("Heading");
        if (!tag.contains("Heading", Tag.TAG_INT) || facing < 2 || facing > 5
                || tag.contains("From") && !tag.contains("From", Tag.TAG_LONG))
            throw new IllegalArgumentException("Invalid parked waypoint heading");
        var route = new NativeWaypointDeparture(BlockPos.of(tag.getLong("Root")), BlockPos.of(tag.getLong("Rack")),
                BlockPos.of(tag.getLong("Marker")), tag.contains("From", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("From")) : null,
                Direction.from3DDataValue(facing), tag.getLong("ParkedAt"), tag.getLong("PulsedAt"), tag.getLong("ReadyAt"));
        if (!NativeVehicleStructure.within(route.rack.subtract(route.root))
                || !route.marker.closerThan(route.rack, 18) || route.marker.getX() != route.rack.getX()
                || route.marker.getZ() != route.rack.getZ() || route.marker.getY() >= route.rack.getY()
                || route.from != null && !route.from.relative(route.heading).equals(route.marker)
                || route.parkedAt < -1 || route.pulsedAt < -1 || route.readyAt < -1)
            throw new IllegalArgumentException("Invalid parked waypoint geometry");
        return route;
    }

    CompoundTag write() {
        var tag = new CompoundTag();
        tag.putLong("Root", root.asLong());
        tag.putLong("Rack", rack.asLong());
        tag.putLong("Marker", marker.asLong());
        if (from != null) tag.putLong("From", from.asLong());
        tag.putInt("Heading", heading.get3DDataValue());
        tag.putLong("ParkedAt", parkedAt);
        tag.putLong("PulsedAt", pulsedAt);
        tag.putLong("ReadyAt", readyAt);
        return tag;
    }

    static void queue(NativeVehicleControllerEntity controller) {
        if (controller.getLevel() instanceof ServerLevel world && controller.waypointDeparture() != null)
            PENDING.computeIfAbsent(world, unused -> new LinkedHashSet<>()).add(controller);
    }

    static void remove(NativeVehicleControllerEntity controller) {
        if (!(controller.getLevel() instanceof ServerLevel world)) return;
        var pending = PENDING.get(world);
        if (pending != null && pending.remove(controller) && pending.isEmpty()) PENDING.remove(world);
    }

    @SubscribeEvent public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel world)) return;
        var pending = PENDING.get(world);
        if (pending == null) return;
        for (var controller : List.copyOf(pending)) {
            var route = controller.waypointDeparture();
            if (controller.isRemoved() || route == null || !world.hasChunkAt(controller.getBlockPos())
                    || world.getBlockEntity(controller.getBlockPos()) != controller) pending.remove(controller);
            else route.tick(world, controller);
        }
        if (pending.isEmpty()) PENDING.remove(world);
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel world) PENDING.remove(world);
    }

    NativeWaypointEntity waypoint(ServerLevel world, BlockPos controller) {
        return root.equals(controller) && world.hasChunkAt(marker) && world.getBlockEntity(marker) instanceof NativeWaypointEntity tile
                && tile.getBlockState().is(NativeRackBindings.WAYPOINT) ? tile : null;
    }

    private void tick(ServerLevel world, NativeVehicleControllerEntity controller) {
        if (NativeVehicleTransfer.holdsScreenChannels(world, root)) return;
        var waypoint = waypoint(world, controller.getBlockPos());
        if (waypoint == null || !world.hasChunkAt(rack) || !(world.getBlockEntity(rack) instanceof NativeRackEntity bank)) return;
        var cassette = List.of(bank.module(0), bank.module(1), bank.module(2), bank.module(3)).stream()
                .filter(item -> item.is(NativeRackBindings.AUTOPILOT)).findFirst().orElse(null);
        if (cassette == null) return;
        long now = world.getGameTime();
        if (parkedAt < 0) {
            controller.waypointDeparture(new NativeWaypointDeparture(root, rack, marker, from, heading, now, -1, -1));
            return;
        }
        NativeWaypointSettings settings = waypoint.settings();
        if (pulsedAt < 0 && settings.automatic() && now - parkedAt >= settings.delay()) {
            controller.waypointDeparture(new NativeWaypointDeparture(root, rack, marker, from, heading,
                    parkedAt, now, settings.direct() ? now + 5 : readyAt));
            waypoint.pulse();
            return;
        }
        int activation = NativeRackData.settings(cassette).activation;
        boolean high = NativeRackData.state(cassette).getBoolean("AutopilotHigh");
        boolean enabled = AutopilotModuleSettings.powered(activation, high);
        if (controller.waypointPowerEdge(enabled) && readyAt < 0) {
            controller.waypointDeparture(new NativeWaypointDeparture(root, rack, marker, from, heading, parkedAt, pulsedAt, now + 5));
            return;
        }
        if (readyAt < 0 || now < readyAt || now % 20 != 0) return;
        Player player = world.getPlayerByUUID(controller.ownerId());
        if (player instanceof ServerPlayer owner && controller.mayOperate(owner)
                && owner.distanceToSqr(root.getCenter()) <= 64) NativeVehicleTransfer.assemble(owner, root);
    }
}
