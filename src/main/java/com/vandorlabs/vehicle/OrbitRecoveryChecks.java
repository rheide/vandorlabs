package com.vandorlabs.vehicle;

import com.vandorlabs.orbit.OrbitPlanet;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Two independent partial Anvil saves, reopened by a second Forge process. */
@net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
public final class OrbitRecoveryChecks {
    public static void run(EntityPlayerMP player,boolean write)throws Exception{
        WorldServer from=player.getServerWorld(),to=player.getServer().getWorld(OrbitPlanet.dimension);
        NBTTagCompound template=null;
        if(write){
            EntityGroundVehicle sample=CabinWalkChecks.aircraft(player,false);
            template=sample.writeToNBT(new NBTTagCompound());sample.setDead();
        }
        for(int i=0;i<2;i++){
            int x=320+i*64;
            from.getChunkProvider().provideChunk(x>>4,0);to.getChunkProvider().provideChunk(x>>4,0);
            UUID id=UUID.nameUUIDFromBytes(("orbit-partial-save-"+i).getBytes(StandardCharsets.UTF_8));
            if(write){
                EntityGroundVehicle a=new EntityGroundVehicle(from);
                a.readFromNBT(template.copy());a.setUniqueId(id);a.setPosition(x,90,5);
                a.getEntityData().setInteger("OrbitCargoProof",12345+i);
                if(!from.spawnEntity(a))throw new IllegalStateException("Cannot stage departure hull");
                EntityGroundVehicle b=new EntityGroundVehicle(to);
                b.readFromNBT(a.writeToNBT(new NBTTagCompound()));b.dimension=to.provider.getDimension();b.setPosition(x,-128,5);
                OrbitTransfer.begin(a,b,OrbitPlanet.mapping(from));
                OrbitTransfer.leavePreparedForColdCheck(a);
                if(i==0)a.setDead(); // Source removal saved while destination publication is missing.
                else{
                    // Both hulls saved; the source chunk contains an older pre-transfer value.
                    a.getEntityData().setInteger("OrbitCargoProof",12);
                    if(!to.spawnEntity(b))throw new IllegalStateException("Cannot stage duplicate destination hull");
                }
            }else{
                Entity source=from.getEntityFromUuid(id),target=to.getEntityFromUuid(id);
                if(OrbitTransfer.pending(id)||!(source instanceof EntityGroundVehicle)||source.isDead
                        ||((EntityGroundVehicle)source).structure==null||((EntityGroundVehicle)source).transferInProgress
                        ||source.getEntityData().getInteger("OrbitCargoProof")!=12345+i||target!=null&&!target.isDead)
                    throw new IllegalStateException("Partial save did not recover its sole original owner, case "+i);
            }
        }
        if(write){from.saveAllChunks(true,null);to.saveAllChunks(true,null);from.getChunkProvider().flushToDisk();to.getChunkProvider().flushToDisk();}
    }
    public static boolean recovering(){
        for(int i=0;i<2;i++)if(OrbitTransfer.pending(UUID.nameUUIDFromBytes(("orbit-partial-save-"+i).getBytes(StandardCharsets.UTF_8))))return true;
        return false;
    }
    private OrbitRecoveryChecks(){}
}
