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
    private static final int SWEEP_TICKS=10;
    private static final Set<TileEntitySpaceDoor> PREPARED=Collections.newSetFromMap(new WeakHashMap<>());
    private static int ticks;
    /** Vanilla item record layout; OptiFine widens 28-int quad data itself when shaders are active. */
    private static final net.minecraft.client.renderer.vertex.VertexFormat RECORD=new net.minecraft.client.renderer.vertex.VertexFormat()
            .addElement(DefaultVertexFormats.POSITION_3F).addElement(DefaultVertexFormats.COLOR_4UB)
            .addElement(DefaultVertexFormats.TEX_2F).addElement(DefaultVertexFormats.NORMAL_3B).addElement(DefaultVertexFormats.PADDING_1B);
    static long prepared,skipped,ineligible,returned;
    private static final Map<net.minecraft.util.math.BlockPos,String> REASONS=new HashMap<>();
    static String diagnostics(){
        Map<String,Integer> counts=new TreeMap<>();for(String r:REASONS.values())counts.merge(String.valueOf(r),1,Integer::sum);
        return "door-chunk prepared="+prepared+" skippedDraws="+skipped+" ineligibleDraws="+ineligible+" returned="+returned+" tracked="+PREPARED.size()+" sampleReasons="+counts;
    }

    /** @return true when the section already shows this door at rest, so the tile may skip drawing. */
    static boolean covered(TileEntitySpaceDoor tile,IBlockState actual,float progress){
        if(!enabled||tile.getClass()!=TileEntitySpaceDoor.class)return false;
        boolean open=actual.getValue(BlockVandorDoor.OPEN);
        DoorChunkState prepared=tile.chunkState;
        if(progress!=(open?1F:0F)||!OpaqueDoorBatch.chunkEligible(tile)){
            ineligible++;
            if(REASONS.size()<64||REASONS.containsKey(tile.getPos())){String reason=progress!=(open?1F:0F)?"progress "+progress:OpaqueDoorBatch.chunkReason(tile);REASONS.put(tile.getPos().toImmutable(),reason);}
            tile.dropChunkState();return false;
        }
        int panel=BlockConfigurableSpaceDoor.panelSide(tile.getWorld(),tile.getPos(),actual).ordinal();
        if(prepared==null||!prepared.matches(actual)||prepared.panelSide!=panel){
            List<BakedQuad> quads=capture(tile,actual,open);
            tile.chunkState=quads==null?null:new DoorChunkState(actual,panel,quads);
            if(quads!=null){PREPARED.add(tile);DoorChunkBake.prepared++;}
            tile.getWorld().markBlockRangeForRenderUpdate(tile.getPos(),tile.getPos());
            return false;
        }
        if(prepared.settled()){skipped++;return true;}
        return false;
    }

    private static List<BakedQuad> capture(TileEntitySpaceDoor tile,IBlockState actual,boolean open){
        List<int[]> records=new ArrayList<>();
        OpaqueDoorBatch.drawLeaf(tile,actual,open?1F:0F,0,0,0,vertices->records.add(vertices.clone()),1,0);
        int total=0;for(int[] r:records)total+=r.length;
        if(total==0||total%28!=0)return null;
        int[] all=new int[total];int at=0;for(int[] r:records){System.arraycopy(r,0,all,at,r.length);at+=r.length;}
        TextureAtlasSprite sprite=Minecraft.getMinecraft().getTextureMapBlocks().getMissingSprite();
        List<BakedQuad> quads=new ArrayList<>(total/28);
        for(int q=0;q<total;q+=28){
            int[] data=Arrays.copyOfRange(all,q,q+28);
            float[] n=normal(data);
            int packed=((int)(n[0]*127)&255)|((int)(n[1]*127)&255)<<8|((int)(n[2]*127)&255)<<16;
            for(int v=0;v<4;v++)data[v*7+6]=packed;
            // Unshaded, like the tile renderer, which draws with GL lighting disabled.
            quads.add(new BakedQuad(data,-1,EnumFacing.getFacingFromVector(n[0],n[1],n[2]),sprite,false,RECORD));
        }
        return Collections.unmodifiableList(quads);
    }
    private static float[] normal(int[] d){
        float ax=f(d,14)-f(d,0),ay=f(d,15)-f(d,1),az=f(d,16)-f(d,2),bx=f(d,21)-f(d,7),by=f(d,22)-f(d,8),bz=f(d,23)-f(d,9);
        float x=ay*bz-az*by,y=az*bx-ax*bz,z=ax*by-ay*bx,l=(float)Math.sqrt(x*x+y*y+z*z);
        return l<1e-9F?new float[]{0,1,0}:new float[]{x/l,y/l,z/l};
    }
    private static float f(int[] d,int i){return Float.intBitsToFloat(d[i]);}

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
            if(state.getBlock().getClass()!=BlockConfigurableSpaceDoor.class){tile.dropChunkState();it.remove();continue;}
            IBlockState actual=state.getBlock().getActualState(state,world,tile.getPos());
            if(!prepared.matches(actual)||!OpaqueDoorBatch.chunkEligible(tile)
                    ||BlockConfigurableSpaceDoor.panelSide(world,tile.getPos(),actual).ordinal()!=prepared.panelSide){returned++;tile.dropChunkState();it.remove();}
        }
    }
    private DoorChunkBake(){}
}
