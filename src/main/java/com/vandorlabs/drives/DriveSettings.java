package com.vandorlabs.drives;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;

/** Shared redstone controls for Core-mounted drives, plus the Maxwell Drive's cosmetic model and engine sound. */
public final class DriveSettings {
    public static final int DEFAULT_TONE=MaxwellSoundSynth.DEFAULT_TONE,DEFAULT_RUMBLE=MaxwellSoundSynth.DEFAULT_RUMBLE,
            DEFAULT_VOLUME=MaxwellSoundSynth.DEFAULT_VOLUME;
    public static final DriveSettings DEFAULT=new DriveSettings(false,false,1,8);
    public static final int BYTES=9;
    public final boolean levels,inverted;public final int particles,threshold,model;
    /** Maxwell engine sound: {@link MaxwellSoundSynth} variant, and tone, rumble and volume from 0 to 15. */
    public final int sound,tone,rumble,volume;
    public DriveSettings(boolean levels,boolean inverted,int particles,int threshold){this(levels,inverted,particles,threshold,0);}
    public DriveSettings(boolean levels,boolean inverted,int particles,int threshold,int model){this(levels,inverted,particles,threshold,model,MaxwellSoundSynth.ROCKET,DEFAULT_TONE,DEFAULT_RUMBLE,DEFAULT_VOLUME);}
    public DriveSettings(boolean levels,boolean inverted,int particles,int threshold,int model,int sound,int tone,int rumble,int volume){
        if(particles<0||particles>3||threshold<0||threshold>15||model<0||model>=MaxwellModels.COUNT||sound<0||sound>=MaxwellSoundSynth.VARIANTS
                ||tone<0||tone>15||rumble<0||rumble>15||volume<0||volume>15)throw new IllegalArgumentException("Invalid drive settings");
        this.levels=levels;this.inverted=inverted;this.particles=particles;this.threshold=threshold;this.model=model;
        this.sound=sound;this.tone=tone;this.rumble=rumble;this.volume=volume;
    }
    public DriveSettings withLevels(boolean next){return new DriveSettings(next,inverted,particles,threshold,model,sound,tone,rumble,volume);}
    public DriveSettings withInverted(boolean next){return new DriveSettings(levels,next,particles,threshold,model,sound,tone,rumble,volume);}
    public DriveSettings withParticles(int next){return new DriveSettings(levels,inverted,next,threshold,model,sound,tone,rumble,volume);}
    public DriveSettings withModel(int next){return new DriveSettings(levels,inverted,particles,threshold,next,sound,tone,rumble,volume);}
    public DriveSettings withSound(int nextSound,int nextTone,int nextRumble,int nextVolume){return new DriveSettings(levels,inverted,particles,threshold,model,nextSound,nextTone,nextRumble,nextVolume);}
    public int activation(boolean redstone,int raw){return DriveControlPolicy.activation(redstone,inverted,raw);}
    public boolean plume(boolean active,int level){return DriveControlPolicy.plume(active,levels,particles,threshold,level);}
    public int count(int level){return DriveControlPolicy.plumeCount(particles);}
    public static int clamp(int level){return DriveControlPolicy.clampLevel(level);}
    private static int range(NBTTagCompound tag,String key,int fallback,int max){return tag.hasKey(key,99)?Math.max(0,Math.min(max,tag.getInteger(key))):fallback;}
    private static void optional(NBTTagCompound tag,String key,int value,int fallback){if(value!=fallback)tag.setInteger(key,value);else tag.removeTag(key);}
    /** Model and sound tags are written only when they differ from the defaults, so earlier saves stay identical. */
    public void write(NBTTagCompound tag){tag.setBoolean("DriveSignalLevels",levels);tag.setBoolean("DriveInverted",inverted);tag.setInteger("DriveParticles",particles);tag.setInteger("DriveParticleThreshold",threshold);
        optional(tag,"DriveModel",model,0);optional(tag,"DriveSound",sound,MaxwellSoundSynth.ROCKET);optional(tag,"DriveTone",tone,DEFAULT_TONE);
        optional(tag,"DriveRumble",rumble,DEFAULT_RUMBLE);optional(tag,"DriveVolume",volume,DEFAULT_VOLUME);}
    public static DriveSettings read(NBTTagCompound tag){return new DriveSettings(tag.getBoolean("DriveSignalLevels"),tag.getBoolean("DriveInverted"),range(tag,"DriveParticles",1,3),range(tag,"DriveParticleThreshold",8,15),
            MaxwellModels.clamp(tag.getInteger("DriveModel")),range(tag,"DriveSound",MaxwellSoundSynth.ROCKET,MaxwellSoundSynth.VARIANTS-1),range(tag,"DriveTone",DEFAULT_TONE,15),range(tag,"DriveRumble",DEFAULT_RUMBLE,15),range(tag,"DriveVolume",DEFAULT_VOLUME,15));}
    public void write(ByteBuf buffer){buffer.writeBoolean(levels);buffer.writeBoolean(inverted);buffer.writeByte(particles);buffer.writeByte(threshold);buffer.writeByte(model);
        buffer.writeByte(sound);buffer.writeByte(tone);buffer.writeByte(rumble);buffer.writeByte(volume);}
    public static DriveSettings read(ByteBuf buffer){if(buffer.readableBytes()!=BYTES)throw new IllegalArgumentException("Invalid drive settings length");
        return new DriveSettings(buffer.readBoolean(),buffer.readBoolean(),buffer.readUnsignedByte(),buffer.readUnsignedByte(),buffer.readUnsignedByte(),
                buffer.readUnsignedByte(),buffer.readUnsignedByte(),buffer.readUnsignedByte(),buffer.readUnsignedByte());}
}
