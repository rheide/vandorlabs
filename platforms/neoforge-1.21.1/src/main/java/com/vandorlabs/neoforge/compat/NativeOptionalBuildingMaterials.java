package com.vandorlabs.neoforge.compat;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Reviewed stock building items. Optional mods require no runtime linkage. */
public final class NativeOptionalBuildingMaterials {
    private static final Set<String> MEKANISM_MATERIALS = Set.of(
            "block_osmium", "block_bronze", "block_refined_obsidian", "block_charcoal", "block_refined_glowstone",
            "block_steel", "steel_casing", "block_tin", "block_salt", "osmium_ore", "tin_ore",
            "deepslate_osmium_ore", "deepslate_tin_ore");
    private static final Pattern ENGINEERING = Pattern.compile(
            "(?:(?:slab_|stairs_|wall_)?(?:concrete(?:_(?:brick|brick_cracked|chiseled|leaded|pillar|reinforced|reinforced_tile|tile))?"
            + "|hempcrete(?:_brick)?|treated_wood_(?:horizontal|vertical|packaged)"
            + "|(?:steel|alu)_scaffolding_(?:standard|grate_top|wooden_top)"
            + "|sheetmetal_(?:aluminum|constantan|copper|electrum|gold|iron|lead|nickel|silver|steel|uranium|colored_[a-z_]+))"
            + "|(?:steel|alu)_fence(?:_gate)?|(?:steel|treated)_trapdoor|treated_trapdoor_framed|coke_brick|insulating_glass)");
    // Chisel Reborn registers its finishes as style/material. Only static material blocks qualify.
    private static final Pattern CHISEL = Pattern.compile(
            "[a-z0-9_]+/(?:andesite|blackstone|bricks|coal_block|cobblestone|deepslate|diamond_block|diorite|dirt"
            + "|emerald_block|end_stone|glass|glowstone|gold_block|granite|ice|iron_block|lapis_block|nether_brick"
            + "|prismarine|purpur|quartz|red_sandstone|redstone_block|sandstone|stone|[a-z_]+_(?:concrete|wool|planks))");
    private static final Set<String> COLORS = Set.of(
            "aqua", "black", "blue", "brown", "cyan", "dark_red", "gray", "green", "light_blue", "light_gray",
            "lime", "magenta", "orange", "pink", "purple", "red", "white", "yellow");
    private static final Set<String> PLASTICS = plasticDesigns();
    private static final Set<String> CRYSTAL_QUARTZ = Set.of(
            "chiseled_crystal_quartz", "crystal_quartz", "crystal_quartz_bricks", "crystal_quartz_pillar",
            "crystal_quartz_slab", "crystal_quartz_stairs", "smooth_crystal_quartz", "smooth_crystal_quartz_slab",
            "smooth_crystal_quartz_stairs");
    private static final Pattern SCP_MATERIAL = Pattern.compile(
            "(?:new_)?(?:black|blue|brown|cyan|gray|green|lightblue|lightgray|lime|magenta|orange|pink|purple|red|white|yellow)"
                    + "_(?:hcz_wall(?:_b)?|tile_floor(?:_b)?|metal_panel|metal_wall_[ab]|reinforced_wall)");
    private static final Set<String> SCP_SIGNS = Set.of(
            "airlock_sign", "bio_hazard_sign", "big_scp_logo", "big_scp_logo_2", "biological_containment_sign",
            "auxiliary_containment_sign", "alpha_warhead_control_sign", "alert_supervisor_poster", "ask_yourself_poster");

    public static boolean canDigitize(BlockState state, BlockItem item, ItemStack stack) {
        var block = item.getBlock();
        if (block.asItem() != item || !stack.getComponentsPatch().isEmpty()) return false;
        var id = BuiltInRegistries.BLOCK.getKey(block);
        // The native glass has a separate item from the Laser Focus Matrix. Only its pristine item is admitted.
        if (id.getNamespace().equals("mekanismgenerators")) return id.getPath().equals("reactor_glass");
        if (id.getNamespace().equals("carpentersblocks"))
            return id.getPath().equals("carpenters_block") || id.getPath().equals("carpenters_hatch");
        return NativeIndustrialRenewal.carries(state, id) || canCarry(state, id);
    }

    public static boolean canCarry(BlockState state, ResourceLocation id) {
        if (state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
        var block = state.getBlock();
        String path = id.getPath();
        return switch (id.getNamespace()) {
            case "immersiveengineering" -> ENGINEERING.matcher(path).matches();
            case "chisel" -> state.getProperties().isEmpty() && CHISEL.matcher(path).matches();
            case "mekanism" -> MEKANISM_MATERIALS.contains(path);
            case "mekanismadditions" -> PLASTICS.contains(path);
            case "securitycraft" -> CRYSTAL_QUARTZ.contains(path);
            case "scpfr" -> SCP_MATERIAL.matcher(path).matches() || SCP_SIGNS.contains(path)
                    || block instanceof SlabBlock && path.endsWith("_slab")
                    || block instanceof StairBlock && path.endsWith("_stairs");
            default -> false;
        };
    }

    private static Set<String> plasticDesigns() {
        var ids = new HashSet<String>();
        for (String color : COLORS) {
            for (String type : Set.of("_plastic", "_slick_plastic", "_plastic_glow", "_reinforced_plastic",
                    "_plastic_road", "_plastic_fence")) {
                ids.add(color + type);
            }
        }
        return Set.copyOf(ids);
    }

    private NativeOptionalBuildingMaterials() {}
}
