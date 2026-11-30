package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.rack.NativeRackBindings;
import com.vandorlabs.neoforge.waypoint.NativeWaypointEntity;
import com.vandorlabs.neoforge.waypoint.NativeWaypointSettings;
import com.vandorlabs.physics.WaypointRoute;
import com.vandorlabs.rack.AutopilotModuleSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Locally steers a carried rack's ground sensor along the loaded marker line. */
final class NativeVehicleAutonavigation {
    record Module(BlockPos rack, Block marker, AutopilotModuleSettings settings) {}

    enum Status {
        OFF("Autonavigation off"), FOLLOWING("Following route"), WAYPOINT("Waiting at waypoint"),
        NO_ROUTE("No route below the Module Rack"), END("End of route"), AMBIGUOUS("Ambiguous route"),
        BLOCKED("Route blocked"), COLD("Waiting for route terrain"),
        ADJUSTING("Adjusting waypoint altitude"), HOVER_BLOCKED("Waypoint altitude unavailable"), PARKING("Waiting for waypoint parking");
        final String label;
        Status(String label) { this.label = label; }
    }

    private static final Status[] STATUSES = Status.values();
    private static final Direction[] HEADINGS = {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST};
    private static final double ARRIVAL = .025;
    private final NativeGroundVehicle craft;
    private final Module module;
    private final BlockPos[] lookaheadPath = new BlockPos[WaypointRoute.LOOKAHEAD_CELLS + 1];
    private final int[] lookaheadHeadings = new int[WaypointRoute.LOOKAHEAD_CELLS];
    private BlockPos previous, target, departed;
    private Direction direction;
    private long arrived = -1, retryParking;
    private boolean departurePulsed, departureRequested, previousPower, powerKnown;
    private Status status = Status.OFF;

    NativeVehicleAutonavigation(NativeGroundVehicle craft, Module module) {
        this.craft = craft;
        this.module = module;
    }

    boolean installed() { return module != null; }
    boolean active() { return target != null; }
    int status() { return status.ordinal(); }
    boolean waiting() { return active() && arrived >= 0; }
    static boolean running(int index) {
        return index == Status.FOLLOWING.ordinal() || index == Status.WAYPOINT.ordinal()
                || index == Status.BLOCKED.ordinal() || index == Status.COLD.ordinal()
                || index == Status.ADJUSTING.ordinal() || index == Status.HOVER_BLOCKED.ordinal() || index == Status.PARKING.ordinal();
    }
    static String label(int status) { return STATUSES[Math.clamp(status, 0, STATUSES.length - 1)].label; }

    void toggle() {
        if (active()) stop(Status.OFF);
        else start();
    }

    void next() {
        if (!active()) start();
        if (active() && waypoint(target) && (arrived >= 0 || previous == null
                || status == Status.ADJUSTING || status == Status.HOVER_BLOCKED || status == Status.PARKING)) departureRequested = true;
    }

    void resume(NativeWaypointDeparture route) {
        if (!installed() || !route.root().offset(module.rack).equals(route.rack()))
            throw new IllegalArgumentException("The parked Autonavigation cassette is no longer at its waypoint sensor");
        previous = route.from();
        target = route.marker();
        direction = route.heading();
        departureRequested = true;
        status = Status.ADJUSTING;
    }

    private void start() {
        if (!installed() || !canTravel() || Math.abs(craft.driveSpeed()) > .005) return;
        var track = ground(sensor());
        if (track == null || !onRoute(track)) {
            stop(Status.NO_ROUTE);
            return;
        }
        target = track;
        var front = craft.facing();
        var heading = craft.rotateLocalDirection(new Vec3(front.getStepX(), 0, front.getStepZ()), craft.getYRot(), 0);
        direction = Direction.getNearest((float)heading.x, 0, (float)heading.z);
        status = Status.FOLLOWING;
    }

    private boolean canTravel() {
        return craft.mode() == NativeGroundVehicle.HOVER
                || craft.mode() == NativeGroundVehicle.TAXI && craft.onGround();
    }

    void stop(Status reason) {
        previous = target = departed = null;
        direction = null;
        arrived = -1;
        departurePulsed = departureRequested = false;
        craft.parkedWaypoint(null);
        status = reason;
        craft.brakeAutonavigation();
    }

    boolean tick(boolean brake) {
        if (!installed()) return false;
        var resources = craft.resources();
        var config = module.settings;
        boolean high = resources.localLevel(module.rack) > 0
                || resources.channelLevel(craft, module.rack, config.channels) > 0;
        boolean powered = AutopilotModuleSettings.powered(config.activation, high);
        boolean received = powerKnown && !previousPower && powered;
        powerKnown = true;
        previousPower = powered;
        if (brake) {
            if (active()) stop(Status.OFF);
            return false;
        }
        if (received && !active()) start();
        if (!active()) return false;
        if (!canTravel()) {
            if (departureRequested && craft.mode() == NativeGroundVehicle.TAXI) return false;
            stop(Status.OFF);
            return false;
        }
        var sensor = sensor();
        var base = ground(sensor);
        if (base == null || !loaded(target)) {
            status = Status.COLD;
            craft.brakeAutonavigation();
            return true;
        }
        if (!onRoute(base) || !onRoute(target)) {
            stop(Status.NO_ROUTE);
            return true;
        }
        if (!target.equals(departed) && departed != null && !departed.equals(base)) departed = null;
        if (horizontal(sensor, target) < ARRIVAL) {
            long now = craft.level().getGameTime();
            if (waypoint(target) && !target.equals(departed)) {
                if (!departWaypoint(powered, now)) return true;
                departed = target;
                arrived = -1;
                departureRequested = departurePulsed = false;
            }
            if (hasColdNeighbor(target)) {
                status = Status.COLD;
                craft.brakeAutonavigation();
                return true;
            }
            int exits = exits(target, previous);
            int continuation = WaypointRoute.next(exits, direction.get2DDataValue(), previous == null);
            if (continuation < 0) {
                stop(continuation == WaypointRoute.END ? Status.END : Status.AMBIGUOUS);
                return true;
            }
            previous = target;
            direction = HEADINGS[continuation];
            target = target.relative(direction);
        }
        var center = new Vec3(target.getX() + .5, sensor.y, target.getZ() + .5);
        var aim = headingTarget(sensor, center);
        status = craft.followAutonavigation(module.rack, center.subtract(sensor), aim.subtract(sensor)) ? Status.FOLLOWING : Status.BLOCKED;
        return true;
    }

    private boolean departWaypoint(boolean powered, long now) {
        var tile = craft.level().getBlockEntity(target) instanceof NativeWaypointEntity marker ? marker : null;
        var settings = tile == null ? NativeWaypointSettings.DEFAULT : tile.settings();
        if (powered) departureRequested = true;
        if (!departureRequested) {
            if (arrived < 0) {
                if (settings.stop() == NativeWaypointSettings.BLOCK) {
                    parkWaypoint();
                    return false;
                }
                if (!stabilize(settings.stop(), settings.height())) return false;
                arrived = now;
            }
            if (!waypointDeparture(tile, settings, now)) {
                status = Status.WAYPOINT;
                craft.brakeAutonavigation();
                return false;
            }
            departureRequested = true;
        }
        if (!stabilize(settings.depart(), settings.height())) return false;
        craft.parkedWaypoint(null);
        return true;
    }

    private void parkWaypoint() {
        if (!stabilize(NativeWaypointSettings.TAXI, 0)) return;
        craft.brakeAutonavigation();
        status = Status.PARKING;
        var world = (ServerLevel)craft.level();
        long now = world.getGameTime();
        if (now < retryParking) return;
        retryParking = now + 20;
        var player = world.getPlayerByUUID(craft.owner());
        if (!(player instanceof net.minecraft.server.level.ServerPlayer owner)
                || owner.distanceToSqr(craft) > 64 || owner.isSpectator() || !owner.isAlive()) return;
        if (craft.getPassengers().size() == 1 && owner.getVehicle() == craft) owner.stopRiding();
        if (!craft.getPassengers().isEmpty()) return;
        try {
            var rack = NativeVehicleTransfer.parkingRack(craft, module.rack);
            if (rack.getX() != target.getX() || rack.getZ() != target.getZ() || rack.getY() <= target.getY()
                    || rack.getY() > target.getY() + 17) return;
            var departure = new NativeWaypointDeparture(NativeVehicleTransfer.anchor(craft), rack, target, previous, direction);
            NativeVehicleTransfer.park(owner, craft, departure);
        } catch (IllegalArgumentException incomplete) {
            // A later, settled pose may clear the normal native parking conditions.
        }
    }

    private boolean stabilize(int mode, int height) {
        double desiredAltitude = target.getY() + 1 + height - module.rack.getY();
        switch (craft.waypointMode(mode == NativeWaypointSettings.HOVER, desiredAltitude)) {
            case READY -> { return true; }
            case MOVING -> status = Status.ADJUSTING;
            case BLOCKED -> status = Status.HOVER_BLOCKED;
        }
        return false;
    }

    private boolean waypointDeparture(NativeWaypointEntity tile, NativeWaypointSettings settings, long now) {
        if (!settings.automatic() || now - arrived < settings.delay()) return false;
        if (!departurePulsed) {
            departurePulsed = true;
            if (tile != null) tile.pulse();
        }
        return settings.direct();
    }

    private Vec3 headingTarget(Vec3 sensor, Vec3 center) {
        double distance = sensor.distanceTo(center);
        if (waypoint(target) || distance >= 4) return center;
        BlockPos from = previous, at = target;
        int count = 0;
        lookaheadPath[0] = target;
        while (count < WaypointRoute.LOOKAHEAD_CELLS && !waypoint(at)) {
            int choices = exits(at, from);
            if (Integer.bitCount(choices) != 1) break;
            int heading = Integer.numberOfTrailingZeros(choices);
            var next = at.relative(HEADINGS[heading]);
            boolean seen = false;
            for (int i = 0; i <= count; i++) seen |= next.equals(lookaheadPath[i]);
            if (seen) break;
            lookaheadHeadings[count] = heading;
            lookaheadPath[++count] = next;
            from = at;
            at = next;
        }
        double remaining = WaypointRoute.lookahead(lookaheadHeadings, count) - distance;
        for (int i = 0; i < count && remaining > 0; i++) {
            var side = HEADINGS[lookaheadHeadings[i]];
            double fraction = Math.min(remaining, 1);
            center = center.add(side.getStepX() * fraction, 0, side.getStepZ() * fraction);
            remaining -= fraction;
        }
        return center;
    }

    private int exits(BlockPos at, BlockPos from) {
        int bits = 0;
        for (var side : HEADINGS) {
            var walk = at.relative(side);
            if (!walk.equals(from) && onRoute(walk)) bits |= 1 << side.get2DDataValue();
        }
        return bits;
    }

    private boolean hasColdNeighbor(BlockPos at) {
        for (var side : HEADINGS) if (!loaded(at.relative(side))) return true;
        return false;
    }

    private Vec3 sensor() {
        var local = new Vec3(module.rack.getX(), module.rack.getY(), module.rack.getZ());
        return craft.position().add(craft.rotateLocalDirection(local, craft.getYRot(), 0));
    }

    private BlockPos ground(Vec3 sensor) {
        var top = BlockPos.containing(sensor.x, sensor.y - .001, sensor.z);
        var level = (ServerLevel)craft.level();
        var chunk = level.getChunkSource().getChunkNow(top.getX() >> 4, top.getZ() >> 4);
        if (chunk == null) return null;
        for (int distance = 0; distance <= 16; distance++) {
            var pos = top.below(distance);
            var state = chunk.getBlockState(pos);
            if (!state.isAir() && !state.canBeReplaced()) return pos;
        }
        return null;
    }

    private boolean loaded(BlockPos pos) { return craft.level().hasChunkAt(pos); }
    private boolean onRoute(BlockPos pos) {
        return loaded(pos) && (waypoint(pos) || craft.level().getBlockState(pos).is(module.marker));
    }
    private boolean waypoint(BlockPos pos) {
        return loaded(pos) && craft.level().getBlockState(pos).is(NativeRackBindings.WAYPOINT);
    }
    private static double horizontal(Vec3 sensor, BlockPos pos) {
        return Math.hypot(pos.getX() + .5 - sensor.x, pos.getZ() + .5 - sensor.z);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        if (!active()) return tag;
        tag.putLong("Target", target.asLong());
        tag.putInt("Direction", direction.get2DDataValue());
        if (departureRequested) tag.putBoolean("DepartureRequested", true);
        if (previous != null) tag.putLong("Previous", previous.asLong());
        if (departed != null) tag.putLong("Departed", departed.asLong());
        if (arrived >= 0) {
            tag.putLong("Arrived", arrived);
            if (departurePulsed) tag.putBoolean("DeparturePulsed", true);
        }
        return tag;
    }

    void load(CompoundTag tag) {
        if (!installed() || tag.isEmpty()) return;
        if (!tag.contains("Target", Tag.TAG_LONG) || !tag.contains("Direction", Tag.TAG_INT)
                || tag.contains("Previous") && !tag.contains("Previous", Tag.TAG_LONG)
                || tag.contains("Departed") && !tag.contains("Departed", Tag.TAG_LONG)
                || tag.contains("DepartureRequested") && !tag.contains("DepartureRequested", Tag.TAG_BYTE)
                || tag.contains("DeparturePulsed") && !tag.contains("DeparturePulsed", Tag.TAG_BYTE)
                || tag.contains("Arrived") && (!tag.contains("Arrived", Tag.TAG_LONG) || tag.getLong("Arrived") < 0))
            throw new IllegalArgumentException("Invalid Autonavigation route");
        int heading = tag.getInt("Direction");
        if (heading < 0 || heading >= HEADINGS.length) throw new IllegalArgumentException("Invalid Autonavigation heading");
        var savedTarget = BlockPos.of(tag.getLong("Target"));
        var savedPrevious = tag.contains("Previous", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("Previous")) : null;
        var savedDeparted = tag.contains("Departed", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("Departed")) : null;
        var savedDirection = HEADINGS[heading];
        if (savedPrevious != null && !savedPrevious.relative(savedDirection).equals(savedTarget)
                || savedDeparted != null && !savedDeparted.equals(savedTarget) && !savedDeparted.equals(savedPrevious))
            throw new IllegalArgumentException("Invalid Autonavigation legs");
        target = savedTarget;
        direction = savedDirection;
        previous = savedPrevious;
        departed = savedDeparted;
        arrived = tag.contains("Arrived", Tag.TAG_LONG) ? Math.max(0, tag.getLong("Arrived")) : -1;
        departureRequested = tag.getBoolean("DepartureRequested");
        departurePulsed = arrived >= 0 && tag.getBoolean("DeparturePulsed");
        status = arrived >= 0 ? Status.WAYPOINT : Status.FOLLOWING;
    }
}
