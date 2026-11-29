package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockConfigurableSpaceDoor;
import com.vandorlabs.blocks.BlockVandorDoor;
import com.vandorlabs.blocks.DoorChunkState;
import com.vandorlabs.tiles.TileEntitySpaceDoor;
import java.util.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Configurable Space Doors at rest are chunk geometry. Their tile renderer prepares the
 * rest pose once (the same vertices as the opaque tile batch), stores it on the tile and
 * requests a section rebuild; it keeps drawing until that section has been built, then the
 * tile leaves the opaque pass. Moving, configured-artwork, glazed and secured doors keep the
 * tile renderer. A periodic sweep returns any door whose surroundings changed.
 */
@Mod.EventBusSubscriber(modid="vandorlabs",value=Side.CLIENT)
public final class DoorChunkBake {
    private static volatile boolean enabled=!Boolean.getBoolean("vandorlabs.doorChunkBakeOff");
    /** Diagnostic switch: disabling returns every prepared door to its tile renderer. */
    static void setEnabled(boolean value){
        enabled=value;
        if(!value){for(TileEntitySpaceDoor tile:new ArrayList<>(PREPARED))tile.dropChunkState();PREPARED.clear();}
    }
    public static void clear(){
        PREPARED.forEach(tile->tile.dropChunkState());
        PREPARED.clear();
    }
    private static final int SWEEP_TICKS=10;
    private static final Set<TileEntitySpaceDoor> PREPARED=Collections.newSetFromMap(new WeakHashMap<>());
    private static int ticks;
    static long prepared,skipped,ineligible,returned,uncontained;
    private static final Map<net.minecraft.util.math.BlockPos,String> REASONS=new HashMap<>();
    static String diagnostics(){
        Map<String,Integer> counts=new TreeMap<>();for(String r:REASONS.values())counts.merge(String.valueOf(r),1,Integer::sum);
        return "door-chunk prepared="+prepared+" uncontained="+uncontained+" skippedDraws="+skipped+" ineligibleDraws="+ineligible+" returned="+returned+" tracked="+PREPARED.size()+" sampleReasons="+counts;
    }

    /** @return true when the section already shows this door at rest, so the tile may skip drawing. */
    static boolean covered(TileEntitySpaceDoor tile,IBlockState actual,float progress){
        if(!enabled||tile.getWorld()!=Minecraft.getMinecraft().world||tile.getClass()!=TileEntitySpaceDoor.class&&tile.getClass()!=com.vandorlabs.tiles.TileEntityLargeProgrammableDoor.class)return false;
        boolean open=actual.getValue(BlockVandorDoor.OPEN);
        DoorChunkState prepared=tile.chunkState;
        if(progress!=(open?1F:0F)||!OpaqueDoorBatch.chunkEligible(tile)){
            ineligible++;
            if(SceneProfile.enabled()&&(REASONS.size()<64||REASONS.containsKey(tile.getPos()))){String reason=progress!=(open?1F:0F)?"progress "+progress:OpaqueDoorBatch.chunkReason(tile);REASONS.put(tile.getPos().toImmutable(),reason);}
            tile.dropChunkState();return false;
        }
        int panel=BlockConfigurableSpaceDoor.panelSide(tile.getWorld(),tile.getPos(),actual).ordinal();
        if(prepared==null||!prepared.matches(actual)||prepared.panelSide!=panel){
            List<BakedQuad> quads=capture(tile,actual,open),glass=null;
            boolean large=tile instanceof com.vandorlabs.tiles.TileEntityLargeProgrammableDoor;
            if(quads!=null&&!large&&tile.hasGlass()&&!tile.opaqueGlass()){
                List<int[]> records=new ArrayList<>();
                if(OpaqueDoorBatch.drawGlass(tile,actual,open?1F:0F,vertices->records.add(vertices.clone()))){
                    int total=0;for(int[] r:records)total+=r.length;int[] all=new int[total];int at=0;
                    for(int[] r:records){System.arraycopy(r,0,all,at,r.length);at+=r.length;}
                    glass=ChunkQuads.contained(all,tile.getPos())?ChunkQuads.fromRecords(all):null;
                }
            }
            // A door whose geometry leaves its section keeps its tile renderer; the empty snapshot
            // records that for this state so the door is not captured again every frame.
            tile.chunkState=new DoorChunkState(actual,panel,quads,quads==null?null:glass);
            if(quads!=null){PREPARED.add(tile);DoorChunkBake.prepared++;}else uncontained++;
            if(quads!=null)SceneChunkUploads.published(tile.getPos(),tile.chunkState::uploaded);
            else if(prepared!=null)tile.getWorld().markBlockRangeForRenderUpdate(tile.getPos(),tile.getPos());
            return false;
        }
        if(prepared.mesh!=null&&prepared.settled()){skipped++;return true;}
        return false;
    }

    private static List<BakedQuad> capture(TileEntitySpaceDoor tile,IBlockState actual,boolean open){
        List<int[]> records=new ArrayList<>();
        OpaqueDoorBatch.drawAll(tile,actual,open?1F:0F,vertices->records.add(vertices.clone()));
        int total=0;for(int[] r:records)total+=r.length;
        int[] all=new int[total];int at=0;for(int[] r:records){System.arraycopy(r,0,all,at,r.length);at+=r.length;}
        return ChunkQuads.contained(all,tile.getPos())?ChunkQuads.fromRecords(all):null;
    }

    /** Return doors whose eligibility, pairing, panel or state no longer matches their geometry. */
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END||++ticks%SWEEP_TICKS!=0||PREPARED.isEmpty())return;
        net.minecraft.world.World world=Minecraft.getMinecraft().world;
        Iterator<TileEntitySpaceDoor> it=PREPARED.iterator();
        while(it.hasNext()){
            TileEntitySpaceDoor tile=it.next();DoorChunkState prepared=tile.chunkState;
            if(prepared==null||tile.isInvalid()||tile.getWorld()!=world){it.remove();continue;}
            if(!world.isBlockLoaded(tile.getPos()))continue;
            IBlockState state=world.getBlockState(tile.getPos());
            if(!(state.getBlock() instanceof BlockConfigurableSpaceDoor)){tile.dropChunkState();it.remove();continue;}
            IBlockState actual=state.getBlock().getActualState(state,world,tile.getPos());
            if(!prepared.matches(actual)||!OpaqueDoorBatch.chunkEligible(tile)
                    ||BlockConfigurableSpaceDoor.panelSide(world,tile.getPos(),actual).ordinal()!=prepared.panelSide){returned++;tile.dropChunkState();it.remove();}
        }
    }
    private DoorChunkBake(){}
}
