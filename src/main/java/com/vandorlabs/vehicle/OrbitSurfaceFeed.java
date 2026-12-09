package com.vandorlabs.vehicle;

import com.vandorlabs.navigation.CruiseAtlas;
import com.vandorlabs.navigation.CruiseAtlas.Tile;
import com.vandorlabs.network.*;
import com.vandorlabs.orbit.*;
import java.util.*;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** The Overworld owns the atlas even when its observers are in another dimension. */
@Mod.EventBusSubscriber(modid="vandorlabs")
public final class OrbitSurfaceFeed {
    private static final Map<EntityPlayerMP,OrbitSurfaceFeed> observers = new WeakHashMap<>();
    private final Set<Tile> sent = new LinkedHashSet<>();
    private List<Tile> tiles = Collections.emptyList();
    private int col,row,step;

    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase!=TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) return;
        EntityPlayerMP player=(EntityPlayerMP)event.player;
        if (!(player.world.provider instanceof OrbitProvider)) { observers.remove(player); return; }
        OrbitMapping map=OrbitPlanet.mapping(player.world);
        OrbitSurfaceFeed observer=observers.get(player);
        if(observer==null) {
            observer=new OrbitSurfaceFeed();
            observers.put(player,observer);
            PacketHandler.INSTANCE.sendTo(new MessageOrbit(map,false),player);
        }
        observer.update(player,map);
    }
    private void update(EntityPlayerMP player, OrbitMapping map) {
        double x=map.ground(player.posX), z=map.ground(player.posZ);
        int near=Math.min(64,CruiseAtlas.nearStep(map.altitude(player.posY)));
        int span=near*CruiseAtlas.SIZE;
        int cx=(int)Math.floor(x/span), cz=(int)Math.floor(z/span);
        if(cx!=col || cz!=row || near!=step) {
            col=cx; row=cz; step=near;
            tiles=CruiseTiles.footprint(x,z,step,x,z);
            // Cover the entire horizon before refining the patch below the camera.
            tiles.sort(Comparator.comparingInt((Tile tile)->tile.step).reversed());
        }
        WorldServer surface=player.getServer().getWorld(0);
        CruiseAtlas atlas=CruiseAtlas.forWorld(surface);
        int requests=0;
        for(Tile tile:tiles) {
            if(sent.contains(tile))continue;
            MessageCruiseTerrain data=atlas.request(surface,tile);
            if(data!=null) {
                PacketHandler.INSTANCE.sendTo(new MessageCruiseTerrain(player.getEntityId(),tile.x,tile.z,tile.step,data.pixels,null),player);
                sent.add(tile);
                if(sent.size()>CruiseAtlas.RESIDENT_TILES)sent.remove(sent.iterator().next());
            }
            if(++requests==3)break;
        }
    }
}
