package com.vandorlabs.neoforge.vehicle.client;

import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.physics.FlightEnvelope;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** JourneyMap reads a geographic camera while vanilla keeps the rider in its physical chunk. */
public final class NativeCruiseMapView {
    public static Vec3 project(Entity viewer, Vec3 physical) {
        var minecraft = Minecraft.getInstance();
        if (viewer == null || viewer != minecraft.player || minecraft.getCameraEntity() != viewer
                || !(viewer.getVehicle() instanceof NativeGroundVehicle craft) || !craft.highFlight()) return physical;
        return new Vec3(FlightEnvelope.mapCoordinate(physical.x, craft.getX(), craft.routeX()),
                FlightEnvelope.mapCoordinate(physical.y, craft.getY(), craft.flightAltitude()),
                FlightEnvelope.mapCoordinate(physical.z, craft.getZ(), craft.routeZ()));
    }

    public static Vec3 position(Entity viewer) {
        return project(viewer, viewer.position());
    }

    public static Vec3 cameraPosition(Camera camera) {
        return project(camera.getEntity(), camera.getPosition());
    }

    public static AABB bounds(Entity viewer) {
        var physical = viewer.position();
        var geographic = project(viewer, physical);
        var bounds = viewer.getBoundingBox();
        return physical == geographic ? bounds : bounds.move(geographic.subtract(physical));
    }

    private NativeCruiseMapView() {}
}
