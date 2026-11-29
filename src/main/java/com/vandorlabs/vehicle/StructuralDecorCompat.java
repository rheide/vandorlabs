package com.vandorlabs.vehicle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;

/** Structure and facing data for the reviewed Forge decorative block families. */
public final class StructuralDecorCompat {
    private static final String CARPENTER = "com.thekryzzz.carpentersblockport.block.BlockCarpenters";
    private static final String SHAPE = "com.elytradev.architecture.common.block.BlockShape";
    private static final String PROP = "tauri.dev.jsg.block.props.JSGDecorPropBlock";
    private static final Set<String> DOMAINS = new HashSet<>(Arrays.asList("avp", "architect", "architecturecraft",
            "carpentersblockport", "chisel", "immersiveengineering", "rebornmod", "jsg"));
    private static final Set<String> MATERIALS = new HashSet<>(Arrays.asList(
            "org.avp.common.block.BlockCustomStairs", "org.avp.common.block.BlockCustomSlab$Half",
            "org.avp.common.block.BlockCustomSlab$Double",
            "org.avp.common.block.BlockCustomFence", "org.avp.common.block.BlockCustomFenceGate",
            "team.chisel.common.block.BlockCarvable", "team.chisel.common.block.BlockCarvablePane",
            "team.chisel.common.block.BlockCarvableFalling", "team.chisel.common.block.BlockCarvableIce",
            "team.chisel.common.block.BlockCarvableCarpet",
            "blusunrize.immersiveengineering.common.blocks.BlockIEStairs",
            "mod.reborn.server.block.ClearGlassBlock", "mod.reborn.server.block.GypsumStoneBlock",
            "mod.reborn.server.block.ReinforcedDoorBlock", "mod.reborn.server.block.SecurityDoorBlock",
            "mod.reborn.server.block.tree.AncientDoorBlock", "mod.reborn.server.block.tree.AncientFenceBlock",
            "mod.reborn.server.block.tree.AncientFenceGateBlock", "mod.reborn.server.block.tree.AncientPlanksBlock",
            "mod.reborn.server.block.tree.AncientStairsBlock", "mod.reborn.server.block.tree.AncientDoubleSlabBlock",
            "mod.reborn.server.block.tree.AncientSlabHalfBlock",
            "tauri.dev.jsg.block.ore.NaquadahOreBlock", "tauri.dev.jsg.block.ore.TitaniumOreBlock",
            "tauri.dev.jsg.block.ore.TriniumOreBlock"));
    private static final Set<String> MATERIAL_IDS = new HashSet<>(Arrays.asList(
            "avp:industrialwall", "avp:industrialwall2", "avp:industrialbricks", "avp:industrialglass",
            "avp:ceilingpanel", "avp:ceilinggrill", "avp:floorgrill",
            "rebornmod:gypsum_bricks", "rebornmod:gypsum_cobblestone", "rebornmod:gypsum_tiles",
            "rebornmod:gypsum_stone_panel", "rebornmod:refined_gypsum_panel", "rebornmod:reinforced_bricks",
            "rebornmod:reinforced_stone", "rebornmod:reinforced_stone_panel", "rebornmod:reinforced_stone_tiles",
            "jsg:naquadah_block", "jsg:naquadah_block_raw", "jsg:titanium_block", "jsg:trinium_block",
            "immersiveengineering:treated_wood", "immersiveengineering:sheetmetal",
            "immersiveengineering:storage", "immersiveengineering:stone_decoration"));
    // Carpenter's Slab stores 0 (cube), then west, east, down, up, north, south.
    private static final int[] CARPENTER_SLAB_CLOCKWISE = {0, 5, 6, 3, 4, 2, 1};

    private StructuralDecorCompat() {}

    public static boolean domain(String namespace) {
        return DOMAINS.contains(namespace);
    }

    private static boolean material(IBlockState state) {
        return !state.getBlock().hasTileEntity(state)
                && (MATERIALS.contains(state.getBlock().getClass().getName())
                || MATERIAL_IDS.contains(state.getBlock().getRegistryName().toString()));
    }

    public static boolean chipSafe(IBlockState state) {
        // A fresh Carpenter item receives its empty cover tile and placement orientation from ItemBlock.
        if (carpenter(state.getBlock().getClass().getName()))
            return state.getBlock().getMetaFromState(state) == 0;
        return material(state) && !(state.getBlock() instanceof BlockDoor);
    }

    /** Skinned blocks and configured shapes need native material accounting before they can be copied. */
    public static boolean vehicleOnly(IBlockState state) {
        String type = state.getBlock().getClass().getName();
        return type.equals(SHAPE) || carpenter(type) || type.equals(PROP);
    }

    private static boolean carpenter(String type) {
        return type.equals(CARPENTER + "Block") || type.equals(CARPENTER + "Hatch");
    }

    public static boolean supported(VehicleStructure.Cell cell, TileEntity tile) {
        if (tile == null) return !cell.hasTileData() && material(cell.state);
        String type = cell.state.getBlock().getClass().getName();
        String tileType = tile.getClass().getName();
        if (type.equals(PROP)) {
            int meta = cell.state.getBlock().getMetaFromState(cell.state);
            return tileType.equals("tauri.dev.jsg.tileentity.props.DecorPropTile") && meta >= 0 && meta <= 2;
        }
        if (!type.equals(SHAPE) && !carpenter(type)) return false;
        NBTTagCompound tag = cell.tileData();
        if (tag == null) return false;
        if (type.equals(SHAPE)) {
            int side = tag.getByte("side"), turn = tag.getByte("turn");
            return tileType.equals("com.elytradev.architecture.common.tile.TileShape")
                    && side >= 0 && side < 6 && turn >= 0 && turn < 4;
        }
        int slab = tag.getInteger("cbMetadata");
        return tileType.equals("com.thekryzzz.carpentersblockport.tileentity.TEBase")
                && (type.equals(CARPENTER + "Hatch") || (slab >= 0 && slab < CARPENTER_SLAB_CLOCKWISE.length));
    }

    public static void rotateTile(IBlockState state, NBTTagCompound data, Rotation rotation) {
        String type = state.getBlock().getClass().getName();
        if (type.equals(SHAPE)) {
            EnumFacing side = EnumFacing.getFront(data.getByte("side"));
            int turns = rotation.ordinal();
            int turn = data.getByte("turn");
            // Side/turn compose two local rotations. Wall mounts change side, floor/ceiling change turn.
            if (side == EnumFacing.DOWN) turn -= turns;
            if (side == EnumFacing.UP) turn += turns;
            putNonzeroByte(data, "side", rotation.rotate(side).getIndex());
            putNonzeroByte(data, "turn", turn & 3);
            if (data.hasKey("Disconnected", 3)) {
                int mask = data.getInteger("Disconnected"), result = mask & ~63;
                for (EnumFacing face : EnumFacing.VALUES) {
                    if ((mask & (1 << face.getIndex())) != 0) result |= 1 << rotation.rotate(face).getIndex();
                }
                data.setInteger("Disconnected", result);
            }
        } else if (carpenter(type)) {
            int meta = data.getInteger("cbMetadata");
            if (type.equals(CARPENTER + "Hatch")) {
                // The native hatch stores north/south/west/east in bits 5 and 6.
                EnumFacing face = EnumFacing.getFront(2 + ((meta >>> 5) & 3));
                meta = (meta & ~96) | ((rotation.rotate(face).getIndex() - 2) << 5);
            } else {
                for (int i = 0; i < rotation.ordinal(); i++) meta = CARPENTER_SLAB_CLOCKWISE[meta];
            }
            data.setInteger("cbMetadata", meta);
            String[] designs = new String[6];
            for (EnumFacing face : EnumFacing.VALUES) designs[face.getIndex()] = data.getString("cbChiselDesign_" + face.getIndex());
            for (EnumFacing face : EnumFacing.VALUES) data.setString("cbChiselDesign_" + rotation.rotate(face).getIndex(), designs[face.getIndex()]);
            NBTTagList attributes = data.getTagList("cbAttrList", 10);
            for (int i = 0; i < attributes.tagCount(); i++) {
                NBTTagCompound attribute = attributes.getCompoundTagAt(i);
                int id = attribute.getByte("cbAttribute");
                // Three seven-slot groups for cover, dye and overlay. Slot 6 applies to the whole block.
                if (id >= 0 && id < 21 && id % 7 < 6) {
                    int face = rotation.rotate(EnumFacing.getFront(id % 7)).getIndex();
                    attribute.setByte("cbAttribute", (byte)(id - (id % 7) + face));
                }
            }
        }
    }

    private static void putNonzeroByte(NBTTagCompound tag, String key, int value) {
        if (value == 0) tag.removeTag(key);
        else tag.setByte(key, (byte)value);
    }

    /** TEBase serializes a HashMap of attribute id to item. Slot order can change on a native reload. */
    public static void canonicalize(IBlockState state, NBTTagCompound tag) {
        if (!carpenter(state.getBlock().getClass().getName()) || !tag.hasKey("cbAttrList", 9)) return;
        NBTTagList attributes = tag.getTagList("cbAttrList", 10);
        if (attributes.tagCount() < 2) return;
        List<NBTTagCompound> sorted = new ArrayList<>();
        for (int i = 0; i < attributes.tagCount(); i++) sorted.add(attributes.getCompoundTagAt(i));
        sorted.sort(Comparator.comparingInt(attribute -> attribute.getByte("cbAttribute")));
        NBTTagList canonical = new NBTTagList();
        for (NBTTagCompound attribute : sorted) canonical.appendTag(attribute);
        tag.setTag("cbAttrList", canonical);
    }
}
