package com.vandorlabs.orbit;

import net.minecraft.init.Biomes;
import net.minecraft.world.*;
import net.minecraft.world.biome.BiomeProviderSingle;
import net.minecraft.world.gen.*;
import net.minecraft.util.math.Vec3d;
import net.minecraft.entity.Entity;

public final class OrbitProvider extends WorldProvider {
    public OrbitMapping mapping = new OrbitMapping(1, -128);
    protected void init() {
        biomeProvider = new BiomeProviderSingle(Biomes.VOID);
        hasSkyLight = true;
    }
    public DimensionType getDimensionType() { return OrbitPlanet.type; }
    public IChunkGenerator createChunkGenerator() { return new OrbitChunks(world); }
    public boolean canRespawnHere() { return false; }
    public boolean canCoordinateBeSpawn(int x, int z) { return false; }
    public boolean canDoRainSnowIce(net.minecraft.world.chunk.Chunk chunk) { return false; }
    public float getCloudHeight() { return -1e8f; }
    public float getStarBrightness(float partial) { return .28f+.65f*super.getStarBrightness(partial); }
    public double getHorizon() { return -1e9; }
    public Vec3d entrySky=new Vec3d(.45,.65,.9), entryFog=new Vec3d(.65,.76,.95);
    public double skyBlend=1;
    private Vec3d sky(Vec3d entry,double r,double g,double b) {
        return new Vec3d(entry.x+(r-entry.x)*skyBlend,entry.y+(g-entry.y)*skyBlend,entry.z+(b-entry.z)*skyBlend);
    }
    public Vec3d getSkyColor(Entity eye, float partial) { return sky(entrySky,.008,.013,.04); }
    public Vec3d getFogColor(float time, float partial) { return sky(entryFog,.005,.01,.025); }
    public long getWorldTime() {
        if (world.isRemote) return super.getWorldTime();
        return world.getMinecraftServer().getWorld(0).getWorldTime();
    }
    public static int fallingTimeoutHeight(int y,Entity entity){
        return entity.world.provider instanceof OrbitProvider ? 64 : y;
    }
    public static double voidFloor(Entity entity) {
        return entity.world.provider instanceof OrbitProvider ? Double.NEGATIVE_INFINITY : -64;
    }
}
