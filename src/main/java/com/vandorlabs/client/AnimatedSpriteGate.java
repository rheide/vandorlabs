package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockConstructorCore;
import com.vandorlabs.programmer.ProgrammerTile;
import com.vandorlabs.tiles.TileEntityConstructor;
import java.lang.reflect.Field;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Large machine animations are uploaded to the block atlas every few ticks even when no such
 * machine is loaded. Each owner below pauses its sprites until one of its machines is in the
 * client world. Screens stay animated while a GUI is open, so documentation previews still move.
 */
@Mod.EventBusSubscriber(modid="vandorlabs",value=Side.CLIENT)
public final class AnimatedSpriteGate {
    static final String PROGRAMMER="data_chip_programmer";
    /** Sprite name prefix to the frame machine design (or programmer) that draws it. */
    private static final String[][] OWNERS={
        {"vandorlabs:blocks/radar/survey_dish_","standalone_dish"},
        {"vandorlabs:blocks/radar/sentinel_array_","standalone_antenna"},
        {"vandorlabs:blocks/oculus_drive/pinnacle_","oculus_drive"},
        {"vandorlabs:blocks/navigation_computer_core/seyr_","seyr_navigation_computer"},
        {"vandorlabs:blocks/navigation_computer_core/paladyne_","paladyne_navigation_computer"},
        {"vandorlabs:blocks/longburn_drive/maxwell_bell_heat","longburn_drive"},
        {"vandorlabs:blocks/data_chip_programmer/programmer_writing",PROGRAMMER},
    };
    private static final int SCAN_TICKS=20;
    private static final Map<TextureAtlasSprite,String> PAUSED=new IdentityHashMap<>();
    private static final Set<String> RENDERED_PAYLOADS=new HashSet<>();
    private static Field animated;
    private static boolean unavailable;
    private static int ticks;
    static volatile boolean enabled=!Boolean.getBoolean("vandorlabs.animationGateOff");

    static String owner(String sprite){
        for(String[] owner:OWNERS)if(sprite.startsWith(owner[0]))return owner[1];
        return null;
    }

    /** Carried tiles render from a snapshot world and are absent from the loaded tile list. */
    public static void rendered(TileEntity tile,String owner){
        if(enabled&&tile.getWorld()!=Minecraft.getMinecraft().world)RENDERED_PAYLOADS.add(owner);
    }

    @SubscribeEvent public static void stitching(TextureStitchEvent.Pre event){
        // A reload replaces every sprite; the paused ones belong to the old atlas.
        if(event.getMap()==Minecraft.getMinecraft().getTextureMapBlocks())PAUSED.clear();
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END||unavailable||++ticks%SCAN_TICKS!=0)return;
        Minecraft mc=Minecraft.getMinecraft();
        List<TextureAtlasSprite> sprites=sprites(mc.getTextureMapBlocks());
        if(sprites==null)return;
        Set<String> present=new HashSet<>(RENDERED_PAYLOADS);
        RENDERED_PAYLOADS.clear();
        boolean everything=!enabled||mc.world==null||mc.currentScreen!=null;
        if(!everything)for(TileEntity tile:mc.world.loadedTileEntityList){
            if(tile instanceof TileEntityConstructor){BlockConstructorCore core=((TileEntityConstructor)tile).core();if(core!=null)present.add(core.design);}
            else if(tile instanceof ProgrammerTile)present.add(PROGRAMMER);
        }
        for(Iterator<Map.Entry<TextureAtlasSprite,String>> it=PAUSED.entrySet().iterator();it.hasNext();){
            Map.Entry<TextureAtlasSprite,String> entry=it.next();
            if(everything||present.contains(entry.getValue())){sprites.add(entry.getKey());it.remove();}
        }
        if(everything)return;
        for(Iterator<TextureAtlasSprite> it=sprites.iterator();it.hasNext();){
            TextureAtlasSprite sprite=it.next();String owner=owner(sprite.getIconName());
            if(owner!=null&&!present.contains(owner)){PAUSED.put(sprite,owner);it.remove();}
        }
    }

    @SuppressWarnings("unchecked")
    private static List<TextureAtlasSprite> sprites(TextureMap map){
        try{
            if(animated==null)animated=ReflectionHelper.findField(TextureMap.class,"listAnimatedSprites","field_94258_i");
            return (List<TextureAtlasSprite>)animated.get(map);
        }catch(ReflectiveOperationException|RuntimeException failure){
            unavailable=true;com.vandorlabs.VandorLabs.logger.warn("Animated sprite pausing unavailable",failure);return null;
        }
    }

    static int paused(){return PAUSED.size();}
    private AnimatedSpriteGate(){}
}
