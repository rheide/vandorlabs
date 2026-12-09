package com.vandorlabs.vehicle;

import com.vandorlabs.network.*;
import com.vandorlabs.orbit.*;
import com.vandorlabs.physics.FlightEnvelope;
import java.util.ArrayList;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.*;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.ITeleporter;

/** Handoff at the top of geographic flight. Stage the destination before releasing the old hull. */
final class OrbitCrossing {
    static boolean move(EntityGroundVehicle craft, double dx, double dy, double dz, float yaw, float pitch, float bank) {
        boolean orbit = craft.world.provider instanceof OrbitProvider;
        if (!orbit && (!craft.cruise.active() || craft.dimension != 0 || dy <= 0 ||
                craft.flightAltitude() + dy <= FlightEnvelope.MAX_ALTITUDE)) return false;
        OrbitMapping map = OrbitPlanet.mapping(craft.world);
        if (orbit && (dy >= 0 || craft.posY + dy >= map.entry - 2)) return false;
        long start=System.nanoTime();
        WorldServer target = craft.world.getMinecraftServer().getWorld(orbit ? 0 : OrbitPlanet.dimension);
        long opened=System.nanoTime();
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
        long loaded=System.nanoTime();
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
        if (!target.spawnEntity(next)) { next.setDead(); return true; }
        long spawned=System.nanoTime();
        final double arrivalX=x,arrivalZ=z;
        for (Entity rider : new ArrayList<>(craft.getPassengers())) {
            float riderYaw=rider.rotationYaw, riderPitch=rider.rotationPitch;
            double vx=rider.motionX, vy=rider.motionY, vz=rider.motionZ;
            craft.teleportingPassenger=rider;
            rider.dismountRidingEntity();
            craft.teleportingPassenger=null;
            ITeleporter place=(world,entity,angle)->entity.setLocationAndAngles(arrivalX,y,arrivalZ,riderYaw,riderPitch);
            if (rider instanceof EntityPlayerMP) {
                EntityPlayerMP player=(EntityPlayerMP)rider;
                PacketHandler.INSTANCE.sendTo(new MessageOrbit(map,true),player);
                target.getMinecraftServer().getPlayerList().transferPlayerToDimension(player,next.dimension,place);
            } else rider=rider.changeDimension(next.dimension,place);
            if (rider != null) {
                rider.startRiding(next,true);
                next.updatePassenger(rider);
                rider.motionX=vx; rider.motionY=vy; rider.motionZ=vz;
                if (rider instanceof EntityPlayerMP) {
                    EntityPlayerMP player=(EntityPlayerMP)rider;
                    player.connection.setPlayerLocation(rider.posX,rider.posY,rider.posZ,riderYaw,riderPitch);
                    target.getPlayerChunkMap().updateMovingPlayer(player);
                }
            }
        }
        long crew=System.nanoTime();
        craft.setDead();
        VehicleNetwork.state(next,true);
        long end=System.nanoTime();
        if(end-start>50_000_000L||Boolean.getBoolean("vandorlabs.orbitChecks"))
            com.vandorlabs.VandorLabs.logger.info("Orbit transfer to {} in {} ms (open dimension {}, load hull chunks {}, reconstruct vehicle {}, transfer crew {}, publish {})",
                    next.dimension,(end-start)/1_000_000,(opened-start)/1_000_000,(loaded-opened)/1_000_000,
                    (spawned-loaded)/1_000_000,(crew-spawned)/1_000_000,(end-crew)/1_000_000);
        return true;
    }
}
