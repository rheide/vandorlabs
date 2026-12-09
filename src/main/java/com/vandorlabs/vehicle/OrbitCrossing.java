package com.vandorlabs.vehicle;

import com.vandorlabs.network.*;
import com.vandorlabs.orbit.*;
import com.vandorlabs.physics.FlightEnvelope;
import java.util.ArrayList;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketSetPassengers;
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
        WorldServer target = craft.world.getMinecraftServer().getWorld(orbit ? 0 : OrbitPlanet.dimension);
        double x = orbit ? map.ground(craft.posX + dx) : map.orbit(craft.cruise.x() + dx);
        double z = orbit ? map.ground(craft.posZ + dz) : map.orbit(craft.cruise.z() + dz);
        double altitude = craft.flightAltitude() + dy;
        double y = orbit ? VehicleCruise.SKY_OFFSET + altitude : map.orbitHeight(altitude);
        if (!target.getWorldBorder().contains(new BlockPos(x, 64, z))) return true;
        AxisAlignedBB box = craft.getEntityBoundingBox().offset(x-craft.posX,y-craft.posY,z-craft.posZ).grow(2);
        for (int cx=MathHelper.floor(box.minX)>>4; cx<=MathHelper.floor(box.maxX)>>4; cx++)
            for (int cz=MathHelper.floor(box.minZ)>>4; cz<=MathHelper.floor(box.maxZ)>>4; cz++)
                target.getChunkProvider().provideChunk(cx,cz);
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
        if (orbit) next.cruise.restoreOrbitArrival(x,z);
        next.motionX=craft.motionX; next.motionY=craft.motionY; next.motionZ=craft.motionZ;
        if (!target.spawnEntity(next)) { next.setDead(); return true; }
        for (Entity rider : new ArrayList<>(craft.getPassengers())) {
            float riderYaw=rider.rotationYaw, riderPitch=rider.rotationPitch;
            double vx=rider.motionX, vy=rider.motionY, vz=rider.motionZ;
            craft.teleportingPassenger=rider;
            rider.dismountRidingEntity();
            craft.teleportingPassenger=null;
            ITeleporter place=(world,entity,angle)->entity.setLocationAndAngles(x,y,z,riderYaw,riderPitch);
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
        craft.setDead();
        for (Entity rider : next.getPassengers()) if (rider instanceof EntityPlayerMP)
            ((EntityPlayerMP)rider).connection.sendPacket(new SPacketSetPassengers(next));
        return true;
    }
}
