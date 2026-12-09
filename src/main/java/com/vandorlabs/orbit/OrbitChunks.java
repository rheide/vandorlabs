package com.vandorlabs.orbit;

import java.util.*;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Biomes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.IChunkGenerator;

final class OrbitChunks implements IChunkGenerator {
    private final World world;
    OrbitChunks(World world) { this.world = world; }
    public Chunk generateChunk(int x, int z) {
        Chunk chunk = new OrbitStorage.FreshChunk(world, x, z);
        Arrays.fill(chunk.getBiomeArray(), (byte)Biome.getIdForBiome(Biomes.VOID));
        // New chunks contain no storage sections. Their zero height map and full sky
        // light are already correct. Vanilla initializes the light arrays on the first block edit.
        chunk.setLightPopulated(true);
        chunk.setTerrainPopulated(true);
        return chunk;
    }
    public void populate(int x, int z) {}
    public boolean generateStructures(Chunk chunk, int x, int z) { return false; }
    public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType type, BlockPos pos) { return Collections.emptyList(); }
    public BlockPos getNearestStructurePos(World world, String name, BlockPos pos, boolean unexplored) { return null; }
    public void recreateStructures(Chunk chunk, int x, int z) {}
    public boolean isInsideStructure(World world, String name, BlockPos pos) { return false; }
}
