package com.vandorlabs.drives;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;

/** Shared redstone controls for Core-mounted drives, plus the Maxwell Drive's cosmetic model. */
public final class DriveSettings {
    public static final DriveSettings DEFAULT=new DriveSettings(false,false,1,8);
    public static final int BYTES=5;
    public final boolean levels,inverted;public final int particles,threshold,model;
    public DriveSettings(boolean levels,boolean inverted,int particles,int threshold){this(levels,inverted,particles,threshold,0);}
    public DriveSettings(boolean levels,boolean inverted,int particles,int threshold,int model){if(particles<0||particles>3||threshold<0||threshold>15||model<0||model>=MaxwellModels.COUNT)throw new IllegalArgumentException("Invalid drive settings");this.levels=levels;this.inverted=inverted;this.particles=particles;this.threshold=threshold;this.model=model;}
    public DriveSettings withLevels(boolean next){return new DriveSettings(next,inverted,particles,threshold,model);}
    public DriveSettings withInverted(boolean next){return new DriveSettings(levels,next,particles,threshold,model);}
    public DriveSettings withParticles(int next){return new DriveSettings(levels,inverted,next,threshold,model);}
    public DriveSettings withModel(int next){return new DriveSettings(levels,inverted,particles,threshold,next);}
    public int activation(boolean redstone,int raw){return DriveControlPolicy.activation(redstone,inverted,raw);}
    public boolean plume(boolean active,int level){return DriveControlPolicy.plume(active,levels,particles,threshold,level);}
    public int count(int level){return DriveControlPolicy.plumeCount(particles);}
    public static int clamp(int level){return DriveControlPolicy.clampLevel(level);}
    /** The model tag is written only when a non-classic model is chosen, so earlier saves stay identical. */
    public void write(NBTTagCompound tag){tag.setBoolean("DriveSignalLevels",levels);tag.setBoolean("DriveInverted",inverted);tag.setInteger("DriveParticles",particles);tag.setInteger("DriveParticleThreshold",threshold);if(model!=0)tag.setInteger("DriveModel",model);else tag.removeTag("DriveModel");}
    public static DriveSettings read(NBTTagCompound tag){return new DriveSettings(tag.getBoolean("DriveSignalLevels"),tag.getBoolean("DriveInverted"),tag.hasKey("DriveParticles",3)?Math.max(0,Math.min(3,tag.getInteger("DriveParticles"))):1,tag.hasKey("DriveParticleThreshold",3)?Math.max(0,Math.min(15,tag.getInteger("DriveParticleThreshold"))):8,MaxwellModels.clamp(tag.getInteger("DriveModel")));}
    public void write(ByteBuf buffer){buffer.writeBoolean(levels);buffer.writeBoolean(inverted);buffer.writeByte(particles);buffer.writeByte(threshold);buffer.writeByte(model);}
    public static DriveSettings read(ByteBuf buffer){if(buffer.readableBytes()!=BYTES)throw new IllegalArgumentException("Invalid drive settings length");return new DriveSettings(buffer.readBoolean(),buffer.readBoolean(),buffer.readUnsignedByte(),buffer.readUnsignedByte(),buffer.readUnsignedByte());}
}
