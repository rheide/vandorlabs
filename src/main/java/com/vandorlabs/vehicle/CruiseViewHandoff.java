package com.vandorlabs.vehicle;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.management.PlayerChunkMap;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** Shift the vanilla watch square without starting a view-distance worth of chunk loads in the relocation tick. */
@Mod.EventBusSubscriber(modid="vandorlabs")
public final class CruiseViewHandoff {
    private static final Field RADIUS=ReflectionHelper.findField(PlayerChunkMap.class,"playerViewRadius","field_72698_e");
    private static final Map<EntityPlayerMP,CruiseViewHandoff> pending=new WeakHashMap<>();
    private final ArrayDeque<ChunkPos> columns=new ArrayDeque<>();
    private final int dimension;

    private CruiseViewHandoff(int dimension){this.dimension=dimension;}

    static int radius(PlayerChunkMap watches){
        try{return RADIUS.getInt(watches);}
        catch(IllegalAccessException failure){throw new IllegalStateException("Cannot read player chunk radius",failure);}
    }

    static void move(EntityPlayerMP player){
        PlayerChunkMap watches=player.getServerWorld().getPlayerChunkMap();
        int radius=radius(watches);
        int oldX=(int)player.managedPosX>>4,oldZ=(int)player.managedPosZ>>4;
        int cx=(int)player.posX>>4,cz=(int)player.posZ>>4;
        if(oldX==cx&&oldZ==cz){watches.updateMovingPlayer(player);return;}
        // Release the anchor exactly as vanilla does. Watches in the overlap or prepared approach survive.
        for(int x=oldX-radius;x<=oldX+radius;x++)for(int z=oldZ-radius;z<=oldZ+radius;z++){
            if(Math.abs(x-cx)<=radius&&Math.abs(z-cz)<=radius)continue;
            PlayerChunkMapEntry entry=watches.getEntry(x,z);
            if(entry!=null)entry.removePlayer(player);
        }
        player.managedPosX=player.posX;
        player.managedPosZ=player.posZ;
        CruiseViewHandoff view=new CruiseViewHandoff(player.dimension);
        for(int ring=0;ring<=radius;ring++){
            for(int dx=-ring;dx<=ring;dx++){
                view.enqueue(watches,player,cx+dx,cz-ring);
                if(ring>0)view.enqueue(watches,player,cx+dx,cz+ring);
            }
            for(int dz=1-ring;dz<ring;dz++){
                view.enqueue(watches,player,cx-ring,cz+dz);
                view.enqueue(watches,player,cx+ring,cz+dz);
            }
        }
        pending.put(player,view);
    }

    private void enqueue(PlayerChunkMap watches,EntityPlayerMP player,int x,int z){
        PlayerChunkMapEntry entry=watches.getEntry(x,z);
        if(entry==null||!entry.containsPlayer(player))columns.add(new ChunkPos(x,z));
    }

    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent tick){
        if(tick.phase!=TickEvent.Phase.END||!(tick.player instanceof EntityPlayerMP))return;
        EntityPlayerMP player=(EntityPlayerMP)tick.player;
        CruiseViewHandoff view=pending.get(player);
        if(view==null)return;
        if(player.isDead||player.dimension!=view.dimension||player.connection==null){
            pending.remove(player);
            return;
        }
        WorldServer world=player.getServerWorld();
        PlayerChunkMap watches=world.getPlayerChunkMap();
        int radius=radius(watches),cx=(int)player.managedPosX>>4,cz=(int)player.managedPosZ>>4;
        while(!view.columns.isEmpty()){
            ChunkPos column=view.columns.peek();
            // Vanilla handles newly entered rows, view-distance changes, teleports and dismounts normally.
            if(Math.abs(column.x-cx)<=radius&&Math.abs(column.z-cz)<=radius){
                PlayerChunkMapEntry entry=watches.getEntry(column.x,column.z);
                if(entry==null||!entry.containsPlayer(player)){
                    if(!CruiseArrival.takeWatch(world))return;
                    CruiseArrival.watch(watches,column).addPlayer(player);
                }
            }
            view.columns.remove();
        }
        pending.remove(player);
    }

    static int remaining(EntityPlayerMP player){
        CruiseViewHandoff view=pending.get(player);
        return view==null?0:view.columns.size();
    }
}
