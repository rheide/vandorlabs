package com.vandorlabs.client;

import com.vandorlabs.drives.DriveSettings;
import com.vandorlabs.drives.MaxwellSoundSynth;
import com.vandorlabs.tiles.TileEntityConstructor;
import com.vandorlabs.vehicle.EntityGroundVehicle;
import com.vandorlabs.vehicle.VehicleLookup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import paulscode.sound.SoundSystem;

import javax.sound.sampled.AudioFormat;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Streams the procedural Maxwell Drive engine sound ({@link MaxwellSoundSynth}) for the nearest active drives,
 * placed or carried, as positional raw sources in Minecraft's sound system. Volume and audible distance grow
 * with drive size; the Engine tab's settings apply live.
 */
@Mod.EventBusSubscriber(modid="vandorlabs",value=Side.CLIENT)
public final class MaxwellSoundPlayer {
    static final int MAX_VOICES=4,BLOCK_SAMPLES=1024;
    /** Audio queued ahead of playback, in seconds. */
    private static final double LEAD=.20;
    private static final AudioFormat FORMAT=new AudioFormat(MaxwellSoundSynth.RATE,16,1,true,false);
    private static final Map<TileEntityConstructor,Voice> VOICES=new LinkedHashMap<>();
    private static Field managerField,systemField,loadedField;
    private static SoundSystem lastSystem;
    private static java.util.concurrent.ScheduledExecutorService audio;
    private static void startPump(){
        if(audio!=null)return;
        audio=java.util.concurrent.Executors.newSingleThreadScheduledExecutor(task->{
            Thread thread=new Thread(task,"Maxwell engine audio");thread.setDaemon(true);return thread;
        });
        audio.scheduleWithFixedDelay(MaxwellSoundPlayer::pump,25,25,java.util.concurrent.TimeUnit.MILLISECONDS);
    }
    private static synchronized void pump(){
        if(lastSystem==null)return;
        for(Voice voice:VOICES.values())if(voice.playing&&!voice.synth.silent())feed(lastSystem,voice);
    }
    private static int nextName;
    /** The drive whose Engine tab is previewing its sound at full throttle, or null. */
    static TileEntityConstructor preview;

    static final class Voice {
        final String name;final MaxwellSoundSynth synth;final int variant,width;
        long start;long fed;boolean playing;double gain,volume,distance;Vec3d position;boolean wanted;
        Voice(String name,int variant,int width){this.name=name;this.variant=variant;this.width=width;synth=new MaxwellSoundSynth(variant,width,name.hashCode());}
    }
    private static final class Candidate {
        final TileEntityConstructor tile;final Vec3d position;final double distance;
        Candidate(TileEntityConstructor tile,Vec3d position,double distance){this.tile=tile;this.position=position;this.distance=distance;}
    }

    private MaxwellSoundPlayer(){}

    @SubscribeEvent public static synchronized void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getMinecraft();
        SoundSystem system=soundSystem(mc);
        if(system!=lastSystem){VOICES.clear();lastSystem=system;}
        if(system==null)return;
        if(mc.world==null||mc.player==null){stopAll(system);return;}
        if(mc.isGamePaused()){stopAll(system);return;}
        for(Voice voice:VOICES.values())voice.wanted=false;
        for(Candidate candidate:nearest(mc)){
            DriveSettings settings=soundSettings(mc,candidate.tile);
            Voice voice=VOICES.get(candidate.tile);
            if(voice!=null&&(voice.variant!=settings.sound||voice.width!=candidate.tile.structureWidth())){release(system,voice);VOICES.remove(candidate.tile);voice=null;}
            if(voice==null){voice=new Voice("vandorlabs_maxwell_"+(nextName++),settings.sound,candidate.tile.structureWidth());VOICES.put(candidate.tile,voice);}
            voice.wanted=true;voice.position=candidate.tile==preview?mc.player.getPositionEyes(1):candidate.position;
            voice.synth.shape(settings.tone,settings.rumble);
            voice.synth.throttle(candidate.tile==preview?1:engineLevel(candidate.tile));
            voice.distance=MaxwellSoundSynth.fadeDistance(voice.width);
            voice.gain=Math.sqrt(settings.volume/15D)*MaxwellSoundSynth.sizeGain(voice.width);
            // The sound system already applies Master gain to its listener.
            voice.volume=Math.min(1,voice.gain*mc.gameSettings.getSoundLevel(SoundCategory.BLOCKS));
        }
        Iterator<Map.Entry<TileEntityConstructor,Voice>> entries=VOICES.entrySet().iterator();
        while(entries.hasNext()){
            Map.Entry<TileEntityConstructor,Voice> entry=entries.next();Voice voice=entry.getValue();
            if(!voice.wanted)voice.synth.throttle(0);
            if(voice.synth.silent()||voice.position==null){release(system,voice);entries.remove();continue;}
            if(!voice.playing){feed(system,voice);startPump();}
        }
    }

    /** Active (or previewed, or still spooling down) drives with sound, nearest first, within their audible distance. */
    private static List<Candidate> nearest(Minecraft mc){
        List<Candidate> found=new ArrayList<>();
        for(TileEntity tile:mc.world.loadedTileEntityList)consider(mc,found,tile,null);
        for(EntityGroundVehicle craft:VehicleLookup.loaded(mc.world))
            if(!craft.isDead&&craft.view!=null)for(TileEntity tile:craft.view.tiles.values())consider(mc,found,tile,craft);
        found.sort(java.util.Comparator.comparing((Candidate c)->c.tile!=preview).thenComparingDouble(c->c.distance));
        return found.size()>MAX_VOICES?found.subList(0,MAX_VOICES):found;
    }
    private static void consider(Minecraft mc,List<Candidate> found,TileEntity raw,EntityGroundVehicle craft){
        if(!(raw instanceof TileEntityConstructor))return;
        TileEntityConstructor tile=(TileEntityConstructor)raw;
        if(tile.isInvalid()||!tile.maxwell()||soundSettings(mc,tile).sound==MaxwellSoundSynth.OFF)return;
        Voice existing=VOICES.get(tile);
        if(engineLevel(tile)<=0&&tile!=preview&&existing==null)return;
        AxisAlignedBB box=tile.getRenderBoundingBox();
        Vec3d centre=new Vec3d((box.minX+box.maxX)/2,(box.minY+box.maxY)/2,(box.minZ+box.maxZ)/2);
        if(craft!=null)centre=craft.toWorld(centre);
        double distance=centre.distanceTo(mc.player.getPositionEyes(1));
        if(distance>MaxwellSoundSynth.fadeDistance(tile.structureWidth())&&tile!=preview)return;
        found.add(new Candidate(tile,centre,distance));
    }

    private static DriveSettings soundSettings(Minecraft mc,TileEntityConstructor tile){
        if(tile==preview && mc.currentScreen instanceof GuiNavigationTable)
            return ((GuiNavigationTable)mc.currentScreen).previewSettings();
        return tile.driveSettings();
    }

    private static double engineLevel(TileEntityConstructor tile){
        if(tile.maxwellActiveLevel()>0)return tile.maxwellActiveLevel()/15D;
        // Flight-demand control leaves a fueled, ready engine at idle on the ground.
        return tile.formed() && tile.maxwellFuel()>0 && !tile.screenSettings().redstone ? .32 : 0;
    }

    private static void feed(SoundSystem system,Voice voice){
        long now=System.nanoTime();
        if(!voice.playing){
            system.rawDataStream(FORMAT,false,voice.name,(float)voice.position.x,(float)voice.position.y,(float)voice.position.z,
                    paulscode.sound.SoundSystemConfig.ATTENUATION_LINEAR,(float)voice.distance);
            voice.start=now;voice.fed=0;
        }
        system.setPosition(voice.name,(float)voice.position.x,(float)voice.position.y,(float)voice.position.z);
        system.setDistOrRoll(voice.name,(float)voice.distance);
        system.setVolume(voice.name,(float)voice.volume);
        double played=(now-voice.start)/1e9*MaxwellSoundSynth.RATE;
        // Starved (a long frame or a pause): restart the clock so the lead is rebuilt.
        if(voice.playing&&voice.fed<played){voice.start=now-(long)(voice.fed/(double)MaxwellSoundSynth.RATE*1e9);played=voice.fed;}
        while(voice.fed<played+LEAD*MaxwellSoundSynth.RATE){
            byte[] block=new byte[BLOCK_SAMPLES*2];
            voice.synth.render(block);
            system.feedRawAudioData(voice.name,block);
            voice.fed+=BLOCK_SAMPLES;
        }
        if(!voice.playing){system.play(voice.name);voice.playing=true;}
    }

    private static void release(SoundSystem system,Voice voice){
        if(voice.playing){system.stop(voice.name);system.removeSource(voice.name);voice.playing=false;}
    }
    private static void stopAll(SoundSystem system){for(Voice voice:VOICES.values())release(system,voice);VOICES.clear();}

    /** Minecraft's loaded sound system, or null while sound is unavailable or reloading. */
    private static SoundSystem soundSystem(Minecraft mc){
        try{
            if(managerField==null){
                managerField=ReflectionHelper.findField(SoundHandler.class,"sndManager","field_147694_f");
                systemField=ReflectionHelper.findField(SoundManager.class,"sndSystem","field_148620_e");
                loadedField=ReflectionHelper.findField(SoundManager.class,"loaded","field_148617_f");
            }
            SoundManager manager=(SoundManager)managerField.get(mc.getSoundHandler());
            if(manager==null||!loadedField.getBoolean(manager))return null;
            return (SoundSystem)systemField.get(manager);
        }catch(ReflectiveOperationException|RuntimeException unavailable){return null;}
    }

    /** Diagnostics for live checks: per voice name, width, distance, volume and synth level. */
    static List<String> describe(){
        List<String> lines=new ArrayList<>();
        for(Voice voice:VOICES.values())lines.add(voice.name+" variant="+voice.variant+" width="+voice.width+" distance="+voice.distance+" gain="+String.format(java.util.Locale.ROOT,"%.2f",voice.gain)+" volume="+String.format(java.util.Locale.ROOT,"%.2f",voice.volume)+" level="+String.format(java.util.Locale.ROOT,"%.2f",voice.synth.level())+" playing="+voice.playing);
        return lines;
    }
    static int voices(){return VOICES.size();}
    static Voice voice(TileEntityConstructor tile){return VOICES.get(tile);}
}
