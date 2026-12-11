package com.vandorlabs.orbit;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.*;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.config.Configuration;
import java.io.File;

public final class OrbitPlanet extends WorldSavedData {
    private static final String KEY = "vandorlabs_overworld_orbit";
    public static DimensionType type;
    public static int dimension;
    private static OrbitMapping defaults;
    private OrbitMapping mapping;
    private int savedDimension = dimension;

    public OrbitPlanet(String key) { super(key); mapping = defaults; }
    // Orbit is temporarily disabled for 3.2.0. Keep registration and transfers in sync.
    public static boolean enabled() { return false; }

    public static void register(File directory) {
        if (!enabled()) return;
        Configuration config = new Configuration(new File(directory, "vandorlabs/orbit.cfg"));
        dimension = config.getInt("dimensionId", "overworld", 132, 2, Integer.MAX_VALUE, "Orbit dimension ID");
        double scale = config.get("overworld", "horizontalScale", 1.0).getDouble();
        double entry = config.get("overworld", "entryY", -128.0).getDouble();
        defaults = new OrbitMapping(scale, entry);
        if (config.hasChanged()) config.save();
        type = DimensionType.register("Overworld Orbit", "_vandor_orbit", dimension, OrbitProvider.class, false);
        DimensionManager.registerDimension(dimension, type);
    }
    public static OrbitMapping mapping(World world) {
        if (world.isRemote) return ((OrbitProvider)world.provider).mapping;
        World surface = world.getMinecraftServer().getWorld(0);
        OrbitPlanet planet = (OrbitPlanet)surface.getMapStorage().getOrLoadData(OrbitPlanet.class, KEY);
        if (planet == null) {
            planet = new OrbitPlanet(KEY);
            surface.getMapStorage().setData(KEY, planet);
            planet.markDirty();
        }
        if (planet.savedDimension != dimension)
            throw new IllegalStateException("Orbit dimension ID for this save is " + planet.savedDimension + ". Restore dimensionId in orbit.cfg.");
        return planet.mapping;
    }
    public void readFromNBT(NBTTagCompound tag) {
        savedDimension = tag.getInteger("Dimension");
        mapping = new OrbitMapping(tag.getDouble("Scale"), tag.getDouble("Entry"));
    }
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        tag.setInteger("Dimension", savedDimension);
        tag.setDouble("Scale", mapping.scale);
        tag.setDouble("Entry", mapping.entry);
        return tag;
    }
}
