package com.vandorlabs.client;

import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import java.lang.reflect.Field;
import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.ViewFrustum;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Programmable block, slab and stair housings are chunk meshes and their tiles never draw in
 * either render pass unless they hold fluids. Vanilla still lists every tile with a renderer
 * in its section, so tens of thousands were visited each pass, shadow pass included. Each
 * newly compiled section is pruned of those housings once; a housing that gains fluids
 * returns to its section's list until the next compile re-evaluates it.
 */
@Mod.EventBusSubscriber(modid="vandorlabs",value=Side.CLIENT)
public final class HousingTileFilter {
    private static final boolean ENABLED=!Boolean.getBoolean("vandorlabs.housingTileFilterOff");
    private static final Field FRUSTUM=ReflectionHelper.findField(RenderGlobal.class,"viewFrustum","field_175008_n");
    /** Last compiled section seen at each index of the frustum's section array. */
    private static CompiledChunk[] seen=new CompiledChunk[0];
    private static final Map<CompiledChunk,List<TileEntityAnimatedScreenSelector>> REMOVED=new WeakHashMap<>();
    private static ViewFrustum frustum;
    private static int ticks;
    static long pruned,restored;
    static String diagnostics(){return "housing-filter pruned="+pruned+" restored="+restored+" sections="+REMOVED.size();}

    static boolean housing(TileEntity tile){
        if(!(tile instanceof TileEntityAnimatedScreenSelector)||tile.isInvalid()||tile.getWorld()==null)return false;
        TileEntityAnimatedScreenSelector screen=(TileEntityAnimatedScreenSelector)tile;
        if(screen.fluids.any())return false;
        Block block=tile.getBlockType();
        return block!=null&&(block.getClass()==com.vandorlabs.blocks.BlockProgrammableBlock.class
                ||block instanceof com.vandorlabs.blocks.BlockProgrammableStairs
                ||block instanceof com.vandorlabs.blocks.BlockProgrammableSlab);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(!ENABLED||event.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getMinecraft();
        if(mc.world==null||mc.renderGlobal==null){seen=new CompiledChunk[0];REMOVED.clear();frustum=null;return;}
        ViewFrustum view;
        try{view=(ViewFrustum)FRUSTUM.get(mc.renderGlobal);}catch(IllegalAccessException e){return;}
        if(view==null)return;
        RenderChunk[] sections=view.renderChunks;
        if(view!=frustum||seen.length!=sections.length){seen=new CompiledChunk[sections.length];REMOVED.clear();frustum=view;}
        for(int i=0;i<sections.length;i++){
            CompiledChunk compiled=sections[i].getCompiledChunk();
            if(compiled==CompiledChunk.DUMMY||seen[i]==compiled)continue;
            seen[i]=compiled;
            List<TileEntityAnimatedScreenSelector> removed=null;
            Iterator<TileEntity> tiles=compiled.getTileEntities().iterator();
            while(tiles.hasNext()){
                TileEntity tile=tiles.next();
                if(!housing(tile))continue;
                tiles.remove();pruned++;
                if(removed==null)removed=new ArrayList<>();
                removed.add((TileEntityAnimatedScreenSelector)tile);
            }
            if(removed!=null)REMOVED.put(compiled,removed);
        }
        if(++ticks%10!=0)return;
        for(Map.Entry<CompiledChunk,List<TileEntityAnimatedScreenSelector>> entry:REMOVED.entrySet()){
            Iterator<TileEntityAnimatedScreenSelector> it=entry.getValue().iterator();
            while(it.hasNext()){
                TileEntityAnimatedScreenSelector tile=it.next();
                if(tile.isInvalid()){it.remove();continue;}
                if(tile.fluids.any()){entry.getKey().getTileEntities().add(tile);it.remove();restored++;}
            }
        }
    }
    private HousingTileFilter(){}
}
