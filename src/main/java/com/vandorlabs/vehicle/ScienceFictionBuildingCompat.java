package com.vandorlabs.vehicle;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;

/** Forge 1.12 building families with known state and tile formats. */
public final class ScienceFictionBuildingCompat {
    private static final Set<String> DOMAINS = names("scpnewblocksandstairs", "securitycraft", "starwars",
            "cyberware", "madscience", "fp");
    private static final Set<String> FUTUREPACK = names("BlockColorGate", "BlockColorFence", "BlockColorPane",
            "BlockCompositeDoor", "BlockDekoMeta", "BlockDekoMetaGlass", "BlockErzeBlocke", "BlockErzeBlocke2",
            "BlockGitterTreppe", "BlockMetalFence", "BlockMetalGitter", "BlockMetalPane", "BlockMetalSlapHalf",
            "BlockMetalSlapDouble", "BlockNeonBricks", "BlockSlabMultiTextureBottom", "BlockSlabMultiTextureTop",
            "BlockTreppe");
    private static final String COLOR = "(?:black|blue|brown|cyan|gray|green|lightblue|lightgray|lime|magenta|orange|pink|purple|red|white|yellow)";
    private static final Pattern SCP_MATERIAL = Pattern.compile("(?:new_)?" + COLOR
            + "_(?:hcz_wall(?:_b)?|tile_floor(?:_b)?|metal_panel|metal_wall_[ab]|reinforced_wall)");
    private static final Set<String> SCP_SIGNS = names("airlock_sign", "bio_hazard_sign", "big_scp_logo",
            "big_scp_logo_2", "biological_containment_sign", "auxiliary_containment_sign",
            "alpha_warhead_control_sign", "alert_supervisor_poster", "ask_yourself_poster");
    private static final Set<String> MAD_SCIENCE = names("reinforced_wall", "light_strip_wall", "ventilation_wall",
            "observation_glass", "laboratory_floor", "grated_floor", "ceiling_light", "cable_conduit",
            "hazard_floor", "beaker_set", "conical_flask", "test_tube_rack", "measuring_cylinder",
            "pipette_stand", "petri_culture", "microscope", "research_clipboard", "laboratory_tablet",
            "reagent_bottles", "safety_goggles");

    private ScienceFictionBuildingCompat() {}

    private static Set<String> names(String... names) {
        return new HashSet<>(Arrays.asList(names));
    }

    public static boolean domain(String name) {
        return DOMAINS.contains(name);
    }

    private static boolean tileFree(IBlockState state) {
        Block block = state.getBlock();
        ResourceLocation id = block.getRegistryName();
        if (id == null || block.hasTileEntity(state)) return false;
        String path = id.getResourcePath(), type = block.getClass().getName();
        switch (id.getResourceDomain()) {
            case "scpnewblocksandstairs":
                return type.startsWith("net.mcreator.scpfr.block.") && (block instanceof BlockStairs
                        || block instanceof BlockSlab || SCP_MATERIAL.matcher(path).matches() || SCP_SIGNS.contains(path));
            case "securitycraft":
                return type.equals("net.geforcemods.securitycraft.blocks.CrystalQuartzBlock")
                        || type.equals("net.geforcemods.securitycraft.blocks.CrystalQuartzSlabBlock");
            case "starwars":
                return type.equals("danirus.starwars.blocks.BlockBase") || type.equals("danirus.starwars.blocks.BlockBaseGlass")
                        || type.equals("danirus.starwars.blocks.BlockLigh") || type.equals("danirus.starwars.blocks.BlockOre");
            case "fp":
                return type.startsWith("futurepack.common.block.deco.") && FUTUREPACK.contains(block.getClass().getSimpleName());
            default:
                return false;
        }
    }

    public static boolean chip(IBlockState state) {
        return tileFree(state) && !(state.getBlock() instanceof BlockDoor);
    }

    public static boolean supported(VehicleStructure.Cell cell, TileEntity tile) {
        IBlockState state = cell.state;
        if (tile == null) return !cell.hasTileData() && tileFree(state);
        NBTTagCompound data = cell.tileData();
        if (data == null) return false;
        ResourceLocation id = state.getBlock().getRegistryName();
        if (id.getResourceDomain().equals("cyberware")) {
            // Filled component boxes use a special carrier item when broken. Only accept empty boxes.
            NBTTagCompound inv = data.getCompoundTag("inv");
            return id.getResourcePath().equals("component_box")
                    && tile.getClass().getName().equals("flaxbeard.cyberware.common.block.tile.TileEntityComponentBox")
                    && inv.getInteger("Size") == 18 && inv.getTagList("Items", 10).tagCount() == 0
                    && !data.hasKey("CustomName");
        }
        // Multi-cell lab furniture stores a local Cell number. Surfaces can embed props with private transforms.
        return id.getResourceDomain().equals("madscience") && MAD_SCIENCE.contains(id.getResourcePath())
                && tile.getClass().getName().equals("com.gamefantom.madscience.LabEntity")
                && data.hasKey("Cell", 3) && data.getInteger("Cell") == 0 && !data.getBoolean("Occupied")
                && !data.hasKey("LootTable") && data.getTagList("Items", 10).tagCount() == 0
                && data.getTagList("SurfaceProps", 10).tagCount() == 0;
    }
}
