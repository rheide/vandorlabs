package com.vandorlabs.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Overlapping, softly edged gas parcels form a narrow, pulsing exhaust column. */
public final class ParticleMaxwellExhaust extends Particle {
    public static final String SPRITE="vandorlabs:blocks/longburn_drive/maxwell_exhaust_gas";
    private final float width,offset;

    public ParticleMaxwellExhaust(World world,Vec3d mouth,Vec3d axis,int width){
        super(world,mouth.x,mouth.y,mouth.z);
        this.width=width;
        Vec3d across=axis.crossProduct(Math.abs(axis.y)<.9?new Vec3d(0,1,0):new Vec3d(1,0,0)).normalize();
        Vec3d up=axis.crossProduct(across);
        double angle=rand.nextDouble()*2*Math.PI,r=Math.sqrt(rand.nextDouble())*width*.09;
        offset=rand.nextFloat();
        Vec3d start=mouth.add(across.scale(r*Math.cos(angle))).add(up.scale(r*Math.sin(angle))).add(axis.scale(width*.13*offset));
        setPosition(start.x,start.y,start.z);
        prevPosX=posX;prevPosY=posY;prevPosZ=posZ;
        Vec3d velocity=axis.scale(width*(.115+.015*offset));
        motionX=velocity.x;motionY=velocity.y;motionZ=velocity.z;
        particleMaxAge=14+rand.nextInt(4);canCollide=false;
        setParticleTexture(Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(SPRITE));
        colour();
    }
    private void colour(){
        float t=(particleAge+offset)/particleMaxAge;
        float cell=(float)(.5+.5*Math.cos(2*Math.PI*(particleAge+offset)/4.5));
        particleScale=width*(1.5F+1.6F*cell+t*.9F);
        particleAlpha=(1-t)*(1-t)*(.27F+.37F*(1-cell));
        particleRed=.76F+.24F*t;
        particleGreen=.90F-.31F*t;
        particleBlue=1F-.57F*t;
    }
    @Override public int getFXLayer(){return 1;}
    @Override public int getBrightnessForRender(float partial){return 0x00f000f0;}
    @Override public void onUpdate(){
        prevPosX=posX;prevPosY=posY;prevPosZ=posZ;
        if(++particleAge>=particleMaxAge){setExpired();return;}
        move(motionX,motionY,motionZ);
        colour();
    }
}
