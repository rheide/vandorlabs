package com.vandorlabs.client;

import com.vandorlabs.vehicle.VehicleCollision;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Expires client vehicle prediction terrain when a block in the client world changes. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid="vandorlabs",value=net.minecraftforge.fml.relauncher.Side.CLIENT)
public final class VehicleTerrainChanges {
    private static World world;
    private static WorldRenderListener listener;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.START)return;
        World next=Minecraft.getMinecraft().world;if(next==world)return;
        if(world!=null&&listener!=null)world.removeEventListener(listener);
        world=next;listener=null;VehicleCollision.clientTerrainChanged();
        if(next!=null){listener=new WorldRenderListener(){
            @Override public void notifyBlockUpdate(World changed,BlockPos pos,IBlockState before,IBlockState after,int flags){VehicleCollision.clientTerrainChanged();}
            @Override public void markBlockRangeForRenderUpdate(int x0,int y0,int z0,int x1,int y1,int z1){VehicleCollision.clientTerrainChanged();}
        };next.addEventListener(listener);}
    }
    private VehicleTerrainChanges(){}
}
