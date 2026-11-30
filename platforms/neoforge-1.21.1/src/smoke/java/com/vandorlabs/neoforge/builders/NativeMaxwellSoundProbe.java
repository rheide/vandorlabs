package com.vandorlabs.neoforge.builders;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;

/** The event is posted on the sound thread after OpenAL attaches the actual PCM stream. */
@EventBusSubscriber(modid = "vandorlabs", value = Dist.CLIENT)
public final class NativeMaxwellSoundProbe {
    private static final ResourceLocation ID = ResourceLocation.parse("vandorlabs:maxwell_engine");
    private static volatile SoundInstance engine, preview;

    @SubscribeEvent public static void play(PlayStreamingSourceEvent event) {
        var sound = event.getSound();
        if (!sound.getLocation().equals(ID)) return;
        if (sound.isRelative()) preview = sound;
        else engine = sound;
    }

    public static boolean enginePlaying() { return playing(engine, SoundInstance.Attenuation.LINEAR); }
    public static boolean previewPlaying() { return playing(preview, SoundInstance.Attenuation.NONE); }

    private static boolean playing(SoundInstance sound, SoundInstance.Attenuation attenuation) {
        return sound != null && sound.getAttenuation() == attenuation && Minecraft.getInstance().getSoundManager().isActive(sound);
    }

    private NativeMaxwellSoundProbe() {}
}
