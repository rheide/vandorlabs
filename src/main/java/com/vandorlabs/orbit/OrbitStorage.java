package com.vandorlabs.orbit;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.init.Biomes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;

/** Elide only the first publication of reproducible empty space. Loaded records always go through Anvil. */
public final class OrbitStorage {
    static final class FreshChunk extends Chunk {
        boolean published;
        FreshChunk(World world,int x,int z){super(world,x,z);}
    }
    private static final Set<String> ROOT=new HashSet<>(Arrays.asList("DataVersion","ForgeDataVersion","Level","VandorActionProofs","ImmersiveEngineering"));
    private static final Set<String> LEVEL=new HashSet<>(Arrays.asList("xPos","zPos","LastUpdate","HeightMap","TerrainPopulated","LightPopulated","InhabitedTime","Sections","Entities","TileEntities","Biomes"));

    public static boolean omit(Chunk chunk,NBTTagCompound record){
        if(!(chunk instanceof FreshChunk))return false;
        FreshChunk fresh=(FreshChunk)chunk;
        if(fresh.published)return false;
        NBTTagCompound level=record.getCompoundTag("Level");
        NBTTagCompound ie=record.getCompoundTag("ImmersiveEngineering");
        boolean empty=ROOT.containsAll(record.getKeySet()) && LEVEL.containsAll(level.getKeySet())
                && (!record.hasKey("VandorActionProofs") || record.hasKey("VandorActionProofs",9) && ((net.minecraft.nbt.NBTTagList)record.getTag("VandorActionProofs")).tagCount()==0)
                && (!record.hasKey("ImmersiveEngineering") || record.hasKey("ImmersiveEngineering",10) && ie.getSize()==1 && ie.hasKey("DEFAULT",1) && ie.getByte("DEFAULT")==1)
                && level.getBoolean("TerrainPopulated") && level.getBoolean("LightPopulated");
        for(String key:new String[]{"Sections","Entities","TileEntities"})
            empty &= level.hasKey(key,9) && ((net.minecraft.nbt.NBTTagList)level.getTag(key)).tagCount()==0;
        if(empty){
            byte biome=(byte)Biome.getIdForBiome(Biomes.VOID);
            for(byte b:level.getByteArray("Biomes"))if(b!=biome){empty=false;break;}
            for(int h:level.getIntArray("HeightMap"))if(h!=0){empty=false;break;}
        }
        if(!empty)fresh.published=true;
        return empty;
    }
    private OrbitStorage(){}
}
