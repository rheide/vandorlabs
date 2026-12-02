package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.vehicle.TaxiWheelLayout;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Steering geometry derived from the lowest standalone wheel contacts in the native hull. */
final class NativeTaxiWheels {
    record Wheel(AABB box, int size) {
        double radiusFactor() { return size == 2 ? 1 : size == 1 ? .65 : .45; }
    }

    private final Map<BlockPos, Wheel> wheels;
    private final Map<BlockPos, Integer> roles;
    private final double turnRadius;
    private final int frontWheels;
    final Vec3 pivot;

    NativeTaxiWheels(Map<BlockPos, Wheel> wheels, double floor, Direction facing) {
        this.wheels = wheels;
        var ground = wheels.entrySet().stream().filter(entry -> entry.getValue().box.minY - floor <= .250001).toList();
        var coordinates = new double[ground.size()];
        double sum = 0, min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < coordinates.length; i++) {
            var wheel = ground.get(i).getValue();
            var centre = wheel.box.getCenter();
            double coordinate = facing.getAxis().choose(centre.x, centre.y, centre.z);
            coordinates[i] = coordinate;
            min = Math.min(min, coordinate);
            max = Math.max(max, coordinate);
            sum += wheel.radiusFactor();
        }
        turnRadius = coordinates.length == 0 ? 1 : sum / coordinates.length * Math.max(1, max - min) / 4;
        var layout = TaxiWheelLayout.of(coordinates, facing.getAxisDirection().getStep());
        frontWheels = layout.frontWheels;
        if (layout.centred()) {
            roles = Map.of();
            pivot = Vec3.ZERO;
        } else {
            var active = new HashMap<BlockPos, Integer>();
            for (int i = 0; i < coordinates.length; i++) active.put(ground.get(i).getKey(), layout.role(i));
            roles = Map.copyOf(active);
            pivot = facing.getAxis() == Direction.Axis.X ? new Vec3(layout.pivotForward, 0, 0)
                    : new Vec3(0, 0, layout.pivotForward);
        }
    }

    int role(BlockPos root) {
        return roles.isEmpty() ? TaxiWheelLayout.STEER : roles.getOrDefault(root, TaxiWheelLayout.FIXED);
    }

    Vec3 centre(BlockPos root) {
        var wheel = wheels.get(root);
        return wheel == null ? new Vec3(.5, 0, .5) : wheel.box.getCenter().add(.5 - root.getX(), 0, .5 - root.getZ());
    }

    float wheelAngle(double speed) {
        return TaxiWheelLayout.wheelAngle(turnRadius, speed, frontWheels);
    }

    float turn(float steering, double speed) {
        double travel = Math.abs(speed);
        double turn = Math.abs(speed * 11 * (1 - .45 * travel / .28) / turnRadius);
        turn *= TaxiWheelLayout.crawlGain(turnRadius, speed, frontWheels);
        if (turnRadius < 1) {
            double blend = Math.min(1, travel / .24);
            blend = blend * blend * (3 - 2 * blend);
            turn = Math.min(turn * (.35 + .65 * blend), .6 + 2.6 * blend);
        }
        return (float)(steering * Math.copySign(Math.min(8, turn), speed));
    }
}
