package com.vandorlabs.vehicle;

import com.vandorlabs.orbit.*;
import com.vandorlabs.physics.FlightEnvelope;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.*;
import net.minecraft.world.WorldServer;

/** Handoff at the top of geographic flight. Stage the destination before releasing the old hull. */
final class OrbitCrossing {
    static boolean move(EntityGroundVehicle craft, double dx, double dy, double dz, float yaw, float pitch, float bank) {
        if (!OrbitPlanet.enabled()) return false;
        boolean orbit = craft.world.provider instanceof OrbitProvider;
        if (!orbit && (!craft.cruise.active() || craft.dimension != 0 || dy <= 0 ||
                craft.flightAltitude() + dy <= FlightEnvelope.MAX_ALTITUDE)) return false;
        OrbitMapping map = OrbitPlanet.mapping(craft.world);
        if (orbit && (dy >= 0 || craft.posY + dy >= map.entry - 2)) return false;
        if(OrbitTransfer.busy(craft))return true;
        WorldServer target = craft.world.getMinecraftServer().getWorld(orbit ? 0 : OrbitPlanet.dimension);

        double x = orbit ? map.ground(craft.posX + dx) : map.orbit(craft.cruise.x() + dx);
        double z = orbit ? map.ground(craft.posZ + dz) : map.orbit(craft.cruise.z() + dz);
        double routeX=x, routeZ=z;
        if(orbit){
            // Keep player tracking on the original terrain column until the pilot actually descends.
            BlockPos spawn=target.getSpawnPoint();
            x=craft.getEntityData().hasKey("OrbitAnchorX",6)?craft.getEntityData().getDouble("OrbitAnchorX"):spawn.getX()+.5;
            z=craft.getEntityData().hasKey("OrbitAnchorZ",6)?craft.getEntityData().getDouble("OrbitAnchorZ"):spawn.getZ()+.5;
        }
        double altitude = craft.flightAltitude() + dy;
        double y = orbit ? VehicleCruise.SKY_OFFSET + altitude : map.orbitHeight(altitude);
        if (!target.getWorldBorder().contains(new BlockPos(routeX,64,routeZ)) || !target.getWorldBorder().contains(new BlockPos(x, 64, z))) return true;
        AxisAlignedBB box = craft.getEntityBoundingBox().offset(x-craft.posX,y-craft.posY,z-craft.posZ).grow(2);
        for (int cx=MathHelper.floor(box.minX)>>4; cx<=MathHelper.floor(box.maxX)>>4; cx++)
            for (int cz=MathHelper.floor(box.minZ)>>4; cz<=MathHelper.floor(box.maxZ)>>4; cz++)
                target.getChunkProvider().provideChunk(cx,cz);
        if (target.getEntityFromUuid(craft.getUniqueID())!=null) return true;

        NBTTagCompound state = craft.writeToNBT(new NBTTagCompound());
        state.removeTag("Passengers");
        state.removeTag("CruiseRouteX");
        state.removeTag("CruiseRouteZ");
        state.setInteger("Dimension",target.provider.getDimension());
        EntityGroundVehicle next = new EntityGroundVehicle(target);
        next.readFromNBT(state);
        if (next.structure == null) { next.setDead(); return true; }
        next.snapPosition(x,y,z,yaw);
        next.applyFlightPose(new VehiclePose(x,y,z,yaw,pitch,bank,next.structure.facing));
        if (orbit) {
            next.resumeCruiseFromOrbit();
            next.cruise.restoreOrbitArrival(routeX,routeZ,x,z);
            next.getEntityData().removeTag("OrbitAnchorX");
            next.getEntityData().removeTag("OrbitAnchorZ");
        } else {
            next.getEntityData().setDouble("OrbitAnchorX",craft.cruise.anchorX());
            next.getEntityData().setDouble("OrbitAnchorZ",craft.cruise.anchorZ());
        }
        next.inheritFlightMotion(craft);
        OrbitTransfer.begin(craft,next,map);
        return true;
    }
}
