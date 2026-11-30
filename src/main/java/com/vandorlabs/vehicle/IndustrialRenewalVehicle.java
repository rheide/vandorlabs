package com.vandorlabs.vehicle;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;

/** Single-cell structural parts from Industrial Renewal 0.21.8. */
public final class IndustrialRenewalVehicle {
    private static final Set<String> PARTS = new HashSet<>(Arrays.asList(
            "block_steel", "block_chimney", "concrete", "wall_concrete", "industrial_floor", "window",
            "block_hazard", "aisle_hazard", "caution_hazard", "defective_hazard", "fire_hazard",
            "radiation_hazard", "safety_hazard", "sign_c", "sign_hv", "sign_ra",
            "catwalk", "catwalk_steel", "catwalk_gate", "catwalk_hatch", "catwalk_ladder", "catwalk_ladder_steel",
            "catwalk_stair", "catwalk_stair_steel", "catwalk_pillar", "catwalk_steel_pillar",
            "catwalk_column", "catwalk_column_steel", "handrail", "handrail_steel",
            "scaffold", "platform", "brace", "brace_steel", "frame", "roof",
            "light", "fluorescent", "fire_extinguisher"));
    private static final String TILE_PACKAGE = "cassiokf.industrialrenewal.tileentity.";
    private static final String FACES = "EnabledFacings";

    private IndustrialRenewalVehicle() {}

    public static boolean structure(IBlockState state) {
        ResourceLocation id = state.getBlock().getRegistryName();
        return id != null && "industrialrenewal".equals(id.getResourceDomain()) && PARTS.contains(id.getResourcePath());
    }

    public static boolean supported(VehicleStructure.Cell cell, TileEntity tile) {
        if (!structure(cell.state)) return false;
        String tileType = railTile(cell.state);
        if (tileType == null) return tile == null && !cell.hasTileData() && !cell.state.getBlock().hasTileEntity(cell.state);
        if (tile == null || !tileType.equals(tile.getClass().getName())) return false;
        NBTTagCompound data = cell.tileData();
        if (data == null || !data.hasKey(FACES,11)) return false;
        // The native tiles serialize an EnumSet in stable EnumFacing index order.
        int previous = -1;
        for (int index : data.getIntArray(FACES)) {
            if (index <= previous || index >= EnumFacing.VALUES.length) return false;
            previous = index;
        }
        return true;
    }

    private static String railTile(IBlockState state) {
        switch (state.getBlock().getRegistryName().getResourcePath()) {
            case "catwalk":
            case "catwalk_steel":
                return TILE_PACKAGE + "TileEntityCatWalk";
            case "catwalk_stair":
            case "catwalk_stair_steel":
                return TILE_PACKAGE + "TileEntityCatWalkStair";
            default: return null;
        }
    }

    public static void rotateTile(IBlockState state, NBTTagCompound data, Rotation rotation) {
        if (!structure(state) || railTile(state) == null) return;
        int[] faces = data.getIntArray(FACES);
        for (int i = 0; i < faces.length; i++) faces[i] = rotation.rotate(EnumFacing.getFront(faces[i])).getIndex();
        Arrays.sort(faces);
        data.setIntArray(FACES,faces);
    }

    static IBlockState rotate(IBlockState source, Rotation rotation) {
        IBlockState result = source.withRotation(rotation);
        for (IProperty<?> property : source.getPropertyKeys())
            result = rotateProperty(source,result,property,rotation);
        return result;
    }

    private static <T extends Comparable<T>> IBlockState rotateProperty(IBlockState source, IBlockState result,
            IProperty<T> property, Rotation rotation) {
        T value = source.getValue(property);
        if (value instanceof EnumFacing)
            return setNamed(result,property,rotation.rotate((EnumFacing)value).getName());

        // The eight brace options pair a horizontal facing with an optional downward slope.
        if ("facing".equals(property.getName())) {
            String name = property.getName(value);
            boolean slopesDown = name.startsWith("down_");
            EnumFacing face = EnumFacing.byName(slopesDown ? name.substring(5) : name);
            if (face != null) return setNamed(result,property,(slopesDown ? "down_" : "") + rotation.rotate(face).getName());
        }
        // Connection flags are usually recomputed from neighbours, but captured states can already contain them.
        EnumFacing side = EnumFacing.byName(property.getName());
        if (value instanceof Boolean && side != null && side.getAxis().isHorizontal()) {
            IProperty<?> target = source.getBlock().getBlockState().getProperty(rotation.rotate(side).getName());
            if (target != null && target.getValueClass() == Boolean.class)
                return setNamed(result,target,property.getName(value));
        }
        return result;
    }

    private static <T extends Comparable<T>> IBlockState setNamed(IBlockState state,IProperty<T> property,String name) {
        T value = property.parseValue(name).orNull();
        if (value == null) throw new IllegalArgumentException("Invalid Industrial Renewal " + property.getName() + " " + name);
        return state.withProperty(property,value);
    }
}
