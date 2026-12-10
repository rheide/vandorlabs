package com.vandorlabs.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Overlapping, softly edged gas parcels form a narrow, pulsing exhaust column. */
public final class ParticleMaxwellExhaust extends Particle {
    public static final String SPRITE="vandorlabs:blocks/longburn_drive/maxwell_exhaust_gas";
    private final float width,offset;

    private final com.vandorlabs.vehicle.EntityGroundVehicle craft;
    private final net.minecraft.util.math.BlockPos core;
    private final Vec3d start,velocity;

    public ParticleMaxwellExhaust(World world,Vec3d mouth,Vec3d axis,int width,
            com.vandorlabs.vehicle.EntityGroundVehicle craft,net.minecraft.util.math.BlockPos core){
        super(world,mouth.x,mouth.y,mouth.z);
        this.craft=craft;this.core=core;this.width=width;
        Vec3d across=axis.crossProduct(Math.abs(axis.y)<.9?new Vec3d(0,1,0):new Vec3d(1,0,0)).normalize();
        Vec3d up=axis.crossProduct(across);
        double angle=rand.nextDouble()*2*Math.PI,r=Math.sqrt(rand.nextDouble())*width*.09;
        offset=rand.nextFloat();
        start=mouth.add(across.scale(r*Math.cos(angle))).add(up.scale(r*Math.sin(angle))).add(axis.scale(width*.13*offset));
        locate(start);
        prevPosX=posX;prevPosY=posY;prevPosZ=posZ;
        velocity=axis.scale(width*(.115+.015*offset));

        particleMaxAge=14+rand.nextInt(4);canCollide=false;
        setParticleTexture(Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(SPRITE));
        colour();
    }
    private void locate(Vec3d position){
        Vec3d point=craft==null?position:craft.toWorld(position,core);
        setPosition(point.x,point.y,point.z);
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
        if(++particleAge>=particleMaxAge || craft!=null && (craft.isDead || craft.structure==null || craft.world!=world)){setExpired();return;}
        locate(start.add(velocity.scale(particleAge)));
        colour();
    }
}
