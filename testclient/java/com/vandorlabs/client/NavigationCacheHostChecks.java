package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockProgrammableDiagonalGlass;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntityNavigationTable;
import com.vandorlabs.tiles.TileEntityProgrammableGlass;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;

/** A carried cache position can acquire a new host after coupling or splitting, without a new entity. */
public final class NavigationCacheHostChecks {
    public static void main(String[] args) throws Exception {
        net.minecraft.init.Bootstrap.register();
        com.vandorlabs.VandorLabs.proxy = new com.vandorlabs.CommonProxy();
        Class<?> type = Class.forName("com.vandorlabs.client.NavigationMapRenderer$Entry");
        Constructor<?> constructor = type.getDeclaredConstructor(TileEntity.class, int.class);
        Method rebind = type.getDeclaredMethod("rebind", TileEntity.class);
        Field current = type.getDeclaredField("tile"), shape = type.getDeclaredField("shape"), glass = type.getDeclaredField("glass");
        constructor.setAccessible(true);rebind.setAccessible(true);
        current.setAccessible(true);shape.setAccessible(true);glass.setAccessible(true);

        TileEntity flat = host(new TileEntityProgrammableGlass(), Blocks.GLASS);
        TileEntity table = host(new TileEntityNavigationTable(), Blocks.STONE);
        Object entry = constructor.newInstance(flat, 0);
        need(glass.getBoolean(entry), "flat glass classification");
        need(!(Boolean)rebind.invoke(entry, table), "a table reused glass state and would be cast to a screen tile");
        need(current.get(entry) == flat, "rejected host changed the entry");

        TileEntity anotherFlat = host(new TileEntityProgrammableGlass(), Blocks.GLASS);
        Object geometry = new Object();shape.set(entry, geometry);
        need((Boolean)rebind.invoke(entry, anotherFlat), "same-host snapshot unnecessarily discarded the raster");
        need(current.get(entry) == anotherFlat && shape.get(entry) == null, "new snapshot did not refresh geometry");
        shape.set(entry, geometry);
        need((Boolean)rebind.invoke(entry, anotherFlat) && shape.get(entry) == geometry, "unchanged tile invalidated geometry");

        Block diagonal = new BlockProgrammableDiagonalGlass();
        TileEntity slope = host(new TileEntityAnimatedScreenSelector(), diagonal);
        TileEntity wall = host(new TileEntityAnimatedScreenSelector(), Blocks.STONE);
        entry = constructor.newInstance(slope, 0);
        need(glass.getBoolean(entry), "diagonal glass classification");
        need(!(Boolean)rebind.invoke(entry, wall), "same tile class hid a changed block/render representation");
        need((Boolean)rebind.invoke(entry, host(new TileEntityAnimatedScreenSelector(), diagonal)), "diagonal snapshot discarded");
        entry = constructor.newInstance(wall, 0);
        need(!glass.getBoolean(entry) && !(Boolean)rebind.invoke(entry, slope), "opaque host reused for transparent glass");
        System.out.println("NavigationCacheHostChecks PASS host replacement, glass/table, shared tile classes and stable snapshots");
    }

    private static TileEntity host(TileEntity tile, Block block) {
        NonRenderingChecks.MemoryWorld world = new NonRenderingChecks.MemoryWorld(true);
        BlockPos pos = new BlockPos(3, 80, 4);
        world.states.put(pos, block.getDefaultState());
        world.tiles.put(pos, tile);
        tile.setWorld(world);tile.setPos(pos);
        return tile;
    }

    private static void need(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
