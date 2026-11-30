package com.vandorlabs.neoforge.turntable;

import com.vandorlabs.neoforge.surface.NativeSurfaceBindings;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.neoforge.vehicle.NativeVehiclePlayerFixture;
import com.vandorlabs.turntable.TurntableGeometry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The connected Survival pilot scans, boards, taxis onto the disc, turns and drives off. */
public final class NativeTurntableTaxiFixture {
    public static final BlockPos TABLE = new BlockPos(12, 65, 3);
    public static final Vec3 OPERATOR = new Vec3(13.5, 66, 3.5);
    public static final String SCANNED = "Taxi platform ready";
    public static final String PARKED = "Taxi vehicle stopped on platform";
    public static final String ROTATED = "Taxi platform heading verified";
    public static final String OFF = "Taxi vehicle clear of platform";

    private static Vec3 before, after;
    private static float heading;
    private static boolean scanned, rotated, left;

    public static boolean enabled() { return Boolean.getBoolean("vandorlabs.vehicleTurntableTaxi"); }
    public static boolean occupied() { return Boolean.getBoolean("vandorlabs.vehicleTurntableTaxiOccupied"); }

    public static void setup(ServerPlayer actor) {
        var world = actor.serverLevel();
        for (int x = 5; x <= 11; x++) {
            for (int z = 0; z <= 6; z++) {
                world.setBlockAndUpdate(new BlockPos(x, TABLE.getY(), z), NativeSurfaceBindings.BLOCK.defaultBlockState());
            }
        }
        world.setBlockAndUpdate(TABLE, NativeTurntableBindings.block.defaultBlockState()
                .setValue(NativeTurntableBlock.FACING, Direction.WEST));
        actor.teleportTo(OPERATOR.x, OPERATOR.y, OPERATOR.z);
    }

    public static boolean tick(ServerPlayer actor, NativeGroundVehicle craft) {
        var world = actor.serverLevel();
        if (!(world.getBlockEntity(TABLE) instanceof NativeTurntableEntity table) || table.busy()) return false;
        if (!scanned && table.hasCapture() && actor.containerMenu == actor.inventoryMenu) {
            var root = NativeVehiclePlayerFixture.ROOT;
            actor.teleportTo(root.getX() + 1.5, root.getY() - 1, root.getZ() - 1.7);
            scanned = true;
            tell(actor, SCANNED);
        }
        if (craft == null || !craft.admitted()) return false;
        if (before == null && craft.getZ() < 5 && craft.canRideTurntable()
                && (actor.getVehicle() == craft) == occupied()) {
            before = craft.position();
            heading = craft.getYRot();
            if (occupied()) NativeVehiclePlayerFixture.require(table.turn(1), "settled occupied Taxi can start rotation");
            else actor.teleportTo(OPERATOR.x, OPERATOR.y, OPERATOR.z);
            tell(actor, PARKED);
        }
        if (occupied() && before != null && !rotated) {
            NativeVehiclePlayerFixture.require(actor.getVehicle() == craft && craft.isPilot(actor)
                    && craft.getPassengerRidingPosition(actor).subtract(actor.getVehicleAttachmentPoint(craft))
                            .distanceToSqr(actor.position()) < .0001,
                    "rotation preserves the original pilot assignment and exact seat position");
        }
        if (before != null && !rotated && table.positionAngle() == 90 && !table.moving()) {
            var disc = table.capture().surface().geometry;
            var offset = TurntableGeometry.rotate(before.x - disc.pivotX, 0, before.z - disc.pivotZ, disc.face, 90);
            after = new Vec3(disc.pivotX + offset[0], before.y, disc.pivotZ + offset[2]);
            NativeVehiclePlayerFixture.require(craft.position().distanceToSqr(after) < .0001
                    && Math.abs(Mth.wrapDegrees(craft.getYRot() - heading - 90)) < .03
                    && craft.canRideTurntable() && actor.getUUID().equals(craft.owner()),
                    "Turntable rotates the admitted original Taxi vehicle and retains its support and owner, "
                            + "from=" + before + " expected=" + after + " actual=" + craft.position()
                            + " yaw=" + craft.getYRot());
            if (actor.containerMenu != actor.inventoryMenu) return false;
            rotated = true;
            if (!occupied()) {
                var seat = craft.position().add(craft.rotateLocalDirection(Vec3.atLowerCornerOf(craft.pilotSeat()), craft.getYRot(), 0));
                actor.teleportTo(seat.x, OPERATOR.y, seat.z + 2.2);
            }
            tell(actor, ROTATED);
        }
        if (rotated && !left && craft.canRideTurntable() && actor.getVehicle() == null && craft.getBoundingBox().minX > 12) {
            NativeVehiclePlayerFixture.require(craft.getX() > after.x + 4 && Math.abs(craft.getZ() - after.z) < .12,
                    "mounted forward input drives off in the rotated heading");
            left = true;
            actor.teleportTo(OPERATOR.x, OPERATOR.y, OPERATOR.z);
            tell(actor, OFF);
        }
        if (!left || table.hasCapture()) return false;
        System.out.println("[vandorlabs][vehicle-player] server PASS stopped Taxi rotates as one supported owner, drives off and restores Surface; occupied=" + occupied());
        return true;
    }

    private static void tell(ServerPlayer actor, String message) {
        actor.displayClientMessage(Component.literal(message), true);
    }

    private NativeTurntableTaxiFixture() {}
}
