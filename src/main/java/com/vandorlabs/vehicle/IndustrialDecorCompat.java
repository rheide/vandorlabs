package com.vandorlabs.vehicle;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;

/** Vehicle adapters for standalone building materials and furnishings in optional Forge mods. */
public final class IndustrialDecorCompat {
    private static final Set<String> DOMAINS = names("matteroverdrive minejurassic hbm mwc powersuits nefdecomod ntmdoors techguns");
    private static final Set<String> MATTER = names("BlockDecorative BlockDecorativeColored BlockDecorativeRotated BlockIndustrialGlass");
    private static final Set<String> HBM = names("BlockConcreteColored BlockConcreteColoredExt BlockGenericSlab BlockGenericStairs "
            + "BlockRotatablePillar BlockRailing BlockNTMGlass BlockNTMGlassPane BlockNTMTrapdoor BlockModDoor BlockSandbags");
    private static final Set<String> NTM = names("BlockConcretePillar BlockConcreteSlab BlockConcreteSlab$Double "
            + "BlockConcreteStairs BlockConcreteVariant BlockUberConcrete BlockUltraHighPerformanceConcrete");
    private static final Set<String> TECH = names("BlockTGSlab BlockTGDoubleSlab BlockTGStairs BlockTGDoor2x1 BlockTGFence "
            + "BlockTGLadder BlockSandbags BlockTGWindowFrame TGWindowPanes BlockTGOre BlockTGLamp BlockTGCamoNet BlockTGCamoNetTop");
    private static final Set<String> TECH_MATERIALS = names("concrete metalpanel nethermetal neonlights");
    private static final Set<String> MINE = names("amber_ore amber_block concrete concrete_stairs door dooropened "
            + "bench_left bench_center bench_right acu_logo biosyn_logo biosyn_big_logo camp_cretaceous_logo "
            + "dfw_logo dpg_logo dpw_logo ingen_logo jp_logo jw_logo east_dock_sign aviary_sign helipad_sign");
    private static final Set<String> NEF = names("oak_table spruce_table acacia_table birch_table dark_oak_table jungle_table "
            + "desk desk_full_a desk_full_b desk_full_c shelf_empty shelf_full books books_2 books_3 book_1 book_2 book_3 book_4 book_5 "
            + "plate plate_2 plate_3 plate_4 mug mugs mugs_2 mug_fallen boat_in_bottle bottles bottlesx_9 map letter bucket "
            + "fruit_box fruit_box_apples fruit_box_bread fruit_box_cantaloupe fruit_box_carrots fruit_box_fish fruit_box_melon "
            + "fruit_box_potatoes fruit_box_pumpkin big_rock_block salt_block");
    private static final Set<String> MWC_ORES = names("copper_ore graphite_ore lead_ore sulfur_ore tin_ore");
    private static final String TABLE = "net.machinemuse.powersuits.common.block.BlockTinkerTable";
    private static final String TABLE_TILE = "net.machinemuse.powersuits.common.block.TileEntityTinkerTable";

    private IndustrialDecorCompat() {}

    private static Set<String> names(String words) {
        return new HashSet<>(Arrays.asList(words.split(" ")));
    }

    public static boolean domain(String domain) {
        return DOMAINS.contains(domain);
    }

    private static boolean reviewed(IBlockState state) {
        Block block = state.getBlock();
        ResourceLocation id = block.getRegistryName();
        if (id == null || !domain(id.getResourceDomain()) || block.hasTileEntity(state)) return false;
        String path = id.getResourcePath(), type = block.getClass().getName();
        switch (id.getResourceDomain()) {
            case "matteroverdrive":
                return family(type, "matteroverdrive.blocks.", MATTER)
                        || path.equals("tritanium_block") || path.equals("tritanium_ore") || path.equals("dilithium_ore");
            case "minejurassic":
                return type.startsWith("net.mcreator.minejurassic.block.") && (MINE.contains(path)
                        || path.endsWith("_paddock_sign") || path.endsWith("_fossil_block") || path.endsWith("fossilblock"));
            case "hbm":
                return family(type, "com.hbm.blocks.generic.", HBM) || path.equals("concrete") || path.equals("concrete_smooth");
            case "mwc":
                return MWC_ORES.contains(path) && block instanceof net.minecraft.block.BlockOre;
            case "nefdecomod":
                return type.startsWith("nefdecomod.block.") && NEF.contains(path);
            case "ntmdoors":
                return family(type, "com.ntmdoors.concrete.", NTM);
            case "techguns":
                return family(type, "techguns.blocks.", TECH)
                        || type.startsWith("techguns.blocks.GenericBlockMetaEnum") && TECH_MATERIALS.contains(path);
            default:
                return false;
        }
    }

    private static boolean family(String type, String prefix, Set<String> classes) {
        return type.startsWith(prefix) && classes.contains(type.substring(prefix.length()));
    }

    /** Upper door halves have no persisted facing. Keep the native BlockDoor rotation. */
    public static boolean decor(IBlockState state) {
        return !(state.getBlock() instanceof BlockDoor) && reviewed(state);
    }

    public static boolean supported(VehicleStructure.Cell cell, TileEntity tile) {
        if (tile == null) return !cell.hasTileData() && reviewed(cell.state);
        if (!tinkerTable(cell.state) || !tile.getClass().getName().equals(TABLE_TILE)) return false;
        NBTTagCompound data = cell.tileData();
        return data != null && data.hasKey("f", 3) && data.getInteger("f") >= 0 && data.getInteger("f") < 6;
    }

    private static boolean tinkerTable(IBlockState state) {
        return state.getBlock().getClass().getName().equals(TABLE);
    }

    public static void rotateTile(IBlockState state, NBTTagCompound data, Rotation rotation) {
        if (tinkerTable(state)) data.setInteger("f", rotation.rotate(EnumFacing.getFront(data.getInteger("f"))).getIndex());
    }

    public static boolean chipSafe(IBlockState state) {
        return reviewed(state) && !(state.getBlock() instanceof BlockDoor) && state.isFullCube()
                && state.getRenderType() == EnumBlockRenderType.MODEL;
    }
}
