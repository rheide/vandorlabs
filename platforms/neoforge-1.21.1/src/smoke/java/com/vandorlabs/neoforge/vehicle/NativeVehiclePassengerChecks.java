package com.vandorlabs.neoforge.vehicle;

import com.mojang.authlib.GameProfile;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.persistence.ChairSettings;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import static com.vandorlabs.neoforge.vehicle.NativeVehicleFlightFixture.require;

/** The ordinary Flight fixture drives from a connected client. A second server player records rider packets. */
final class NativeVehiclePassengerChecks {
    private static final BlockPos CHAIR = new BlockPos(0, 0, 2);
    private static final ChairSettings SETTINGS = new ChairSettings(4, 0, 3, false);
    private static Passenger passenger;
    private static int terrainPackets;

    private static final class Passenger extends ServerPlayer {
        boolean disconnected;

        Passenger(ServerLevel level, GameProfile profile) {
            super(level.getServer(), level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND),
                    this, CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet) {
                    if (packet instanceof ClientboundCustomPayloadPacket data && data.payload() instanceof NativeCruiseTerrain)
                        terrainPackets++;
                }
            };
        }

        @Override public boolean hasDisconnected() { return disconnected; }
    }

    static void placeChair(ServerLevel world, BlockPos controller) {
        var root = controller.offset(CHAIR);
        var chair = NativeSeatBindings.BLOCKS.get(NativeSeatKind.CHAIR).defaultBlockState()
                .setValue(NativeSeatBlock.FACING, Direction.WEST);
        world.setBlockAndUpdate(root, chair);
        world.setBlockAndUpdate(root.above(), chair.setValue(NativeSeatBlock.UPPER, true));
        require(NativeSeatBlock.owner(world, root).configureCopied(SETTINGS, 0, null), "configure the passenger chair");
    }

    static void board(ServerLevel world, NativeGroundVehicle craft) {
        passenger = new Passenger(world, new GameProfile(new UUID(0, 725), "FlightPassenger"));
        passenger.setGameMode(GameType.SURVIVAL);
        require(!passenger.startRiding(craft, true), "a passenger cannot force an owner-restricted Pilot Seat");
        var target = craft.toWorld(CHAIR);
        var west = craft.rotateLocalDirection(new Vec3(-2.25, 0, 0), craft.getYRot(), craft.hullPitch());
        var start = target.add(west).add(0, -1.5, 0);
        passenger.setPos(start);
        var ray = target.subtract(passenger.getEyePosition());
        passenger.setYRot((float) Math.atan2(-ray.x, ray.z) * Mth.RAD_TO_DEG);
        passenger.setXRot((float) -Math.atan2(ray.y, ray.horizontalDistance()) * Mth.RAD_TO_DEG);
        var hit = craft.hit(passenger);
        require(CHAIR.equals(hit) || CHAIR.above().equals(hit), "aim at the passenger chair, hit=" + hit);
        require(craft.interact(passenger, InteractionHand.MAIN_HAND).consumesAction() && passenger.getVehicle() == craft,
                "a non-owner boards the carried Programmable Chair");
        require(!craft.isPilot(passenger), "the first rider in a Programmable Chair has no flight controls");
        require(Math.abs(craft.getPassengerRidingPosition(passenger).y - craft.getY()
                - ChairSettings.cushion(SETTINGS.style, SETTINGS.height)) < 1e-6, "passenger uses the configured chair cushion");
        var projected = NativeVehicleVisual.read(NativeVehicleVisual.project(craft.snapshot(), world.registryAccess()),
                world.registryAccess()).cells().stream().filter(cell -> cell.pos().equals(CHAIR)).findFirst().orElseThrow().appearance();
        require(projected.getInt(ChairSettings.STYLE) == SETTINGS.style && projected.getInt(ChairSettings.HEIGHT) == SETTINGS.height
                && projected.getInt(ChairSettings.ANGLE) == SETTINGS.angle, "passenger chair's configured appearance reaches the client");
    }

    static void reconnect(NativeGroundVehicle craft) {
        require(passenger.getVehicle() == craft && !craft.isPilot(passenger), "cruise carries the chair occupant alongside the pilot");
        passenger.disconnected = true;
        passenger.stopRiding();
        require(!craft.hasExactlyOnePlayerPassenger(), "disconnecting one rider leaves the high-flight entity in world storage");
        passenger.disconnected = false;
        passenger.setPos(passenger.position().add(0, 512, 0));
        require(NativeVehicleRiders.restoreNearbySeat(passenger) && passenger.getVehicle() == craft && !craft.isPilot(passenger),
                "reconnect at a previous cruise altitude resumes the same passenger role");
    }

    static void saved(NativeGroundVehicle craft, ServerPlayer pilot, CompoundTag entityTag, NativeGroundVehicle.SavedVehicle saved) {
        require(craft.isPilot(pilot) && terrainPackets > 0
                && saved.seatAssignments().getLong(passenger.getStringUUID()) == CHAIR.asLong(),
                "group receives cruise terrain with separate pilot and passenger assignments saved");
        var old = entityTag.copy();
        var vehicle = old.getCompound("Vehicle");
        vehicle.remove(NativeVehicleSeats.ASSIGNMENTS);
        vehicle.putUUID("PilotAssignment", pilot.getUUID());
        var legacy = NativeGroundVehicle.readSavedVehicle(old, craft.level().registryAccess());
        require(legacy.seatAssignments().getLong(pilot.getStringUUID()) == craft.pilotSeat().asLong(),
                "a previous single-pilot save restores its original assignment");
    }

    static void arrived(NativeGroundVehicle craft) {
        var seat = new Vec3(0, ChairSettings.cushion(SETTINGS.style, SETTINGS.height), CHAIR.getZ());
        var expected = craft.position().add(craft.rotateLocalDirection(seat, craft.getYRot(), craft.hullPitch()))
                .subtract(passenger.getVehicleAttachmentPoint(craft));
        require(passenger.getVehicle() == craft && passenger.position().distanceToSqr(expected) < 1e-6,
                "group reentry relocates the passenger to the same chair at the geographic destination");
        passenger.stopRiding();
        require(!passenger.isPassenger(), "the flight fixture can release its second rider");
        System.out.println("[vandorlabs][vehicle-flight-player] group passenger PASS");
    }
}
