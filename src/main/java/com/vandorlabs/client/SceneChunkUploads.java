package com.vandorlabs.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

/** Resting walls and doors keep drawing until Minecraft installs the replacement section. */
@Mod.EventBusSubscriber(modid="vandorlabs",value=Side.CLIENT)
public final class SceneChunkUploads {
    private static World world;
    private static final Map<BlockPos,Pending> sections=new HashMap<>();
    private static final class Pending {
        GlassFrameChunks.Section upload;
        final Map<BlockPos,Runnable> owners=new HashMap<>();
    }

    static void published(BlockPos pos,Runnable uploaded){
        World current=Minecraft.getMinecraft().world;
        if(world!=current){sections.clear();world=current;}
        BlockPos origin=new BlockPos(pos.getX()&~15,pos.getY()&~15,pos.getZ()&~15);
        Pending pending=sections.computeIfAbsent(origin,key->new Pending());
        pending.owners.put(pos,uploaded);
        pending.upload=new GlassFrameChunks.Section(origin);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getMinecraft();
        if(mc.world!=world){sections.clear();world=mc.world;}
        Iterator<Map.Entry<BlockPos,Pending>> it=sections.entrySet().iterator();
        while(it.hasNext()){
            Map.Entry<BlockPos,Pending> entry=it.next();
            if(!world.isBlockLoaded(entry.getKey())){it.remove();continue;}
            Pending pending=entry.getValue();
            if(pending.upload.uploaded(mc)){
                pending.owners.values().forEach(Runnable::run);
                it.remove();
            }
        }
    }
    private SceneChunkUploads(){}
}
