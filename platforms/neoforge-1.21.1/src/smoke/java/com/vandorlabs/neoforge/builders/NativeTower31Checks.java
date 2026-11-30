package com.vandorlabs.neoforge.builders;

import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import com.vandorlabs.redstone.ChannelList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;

/** The installed items, native ports and snapshots used by the 3.1 Tower changes. */
final class NativeTower31Checks {
    private static final int BASE_RF = 8000, CORE_RF = 16000;
    private final ServerPlayer actor;
    private final NativeBuilderEntity owner;
    private final NativeBuilderMenu menu;
    private final boolean optional = Boolean.getBoolean("vandorlabs.tower31Optional");
    private final boolean yuushya = Boolean.getBoolean("vandorlabs.optionalYuushya");
    private final ItemStack sample;
    private int rf, phase, checks;

    NativeTower31Checks(ServerPlayer actor, NativeBuilderEntity owner) {
        this.actor = actor;
        this.owner = owner;
        menu = new NativeBuilderMenu(NativeBuilderBindings.MENU, 7, actor.getInventory(), owner);
        sample = optional ? item(yuushya ? "yuushya:old_tv" : "mekanismadditions:lime_reinforced_plastic")
                : NativeBuilderProducts.result(1);
        if (optional) optionalTemplates();
        owner.configureRedstone(0, ChannelList.EMPTY);
        need(menu.selectedRfCost() == CORE_RF, "fixed Core menu price");
        need(owner.setMode(1), "Digitize mode");
        need(menu.selectedRfCost() == BASE_RF, "scan menu price");
        owner.setItem(3, NativeCredentialItems.dataChip(2));
        owner.setItem(0, sample.copy());
    }

    boolean tick() {
        int price = optional || phase == 0 ? BASE_RF : CORE_RF;
        if (rf < price) {
            var energy = actor.serverLevel().getCapability(Capabilities.EnergyStorage.BLOCK,
                    owner.powerPort(), owner.facing().getOpposite());
            need(energy != null && energy.receiveEnergy(400, true) == 20, "simulated external 20 RF feed");
            need(energy.receiveEnergy(400, false) == 20, "real external 20 RF feed");
            rf += 20;
            if (phase == 1 && rf == 4000) verifyPartialJob();
            return false;
        }
        need(!owner.processing() && owner.getItem(0).isEmpty(), "completed after exact RF and consumed one input");
        if (phase == 0) {
            need(owner.getItem(1).isEmpty(), "scan consumes sample and writes the chip");
            need(ItemStack.matches(sample, NativeBlockRecipeData.read(owner.getItem(3))), "exact learned item");
            need(owner.setMode(0), "switch back to Synthesize");
            owner.selectDesign(NativeSynthesisRuntime.DYNAMIC);
            need(menu.selectedRfCost() == (optional ? BASE_RF : CORE_RF), "learned design price");
            owner.setItem(0, new ItemStack(NativeBuilderFormation.matter()));
            rf = 0;
            phase++;
            return false;
        }
        need(ItemStack.matches(sample, owner.getItem(1)), "committed design survives replacing its chip");
        var world = actor.serverLevel();
        var restored = new NativeBuilderEntity(owner.getBlockPos(), owner.getBlockState());
        restored.loadWithComponents(owner.saveWithoutMetadata(world.registryAccess()), world.registryAccess());
        need(!restored.inert() && ItemStack.matches(sample, restored.getItem(1)), "produced item survives storage");
        if (optional) place(owner.removeItem(1, 1));
        System.out.println("[vandorlabs][tower-31] " + (optional ? "optional" : "core")
                + " PASS checks=" + checks + " scanRf=8000 productionRf=" + rf);
        return true;
    }

    private void verifyPartialJob() {
        var registries = actor.registryAccess();
        if (!optional) {
            var replacement = NativeCredentialItems.dataChip(2);
            NativeBlockRecipeData.write(replacement, new ItemStack(Items.STONE), registries);
            owner.setItem(3, replacement);
            need(menu.selectedRfCost() == BASE_RF, "new selected price while learned Core is building");
        }
        float fraction = optional ? .5F : .25F;
        var pos = owner.getBlockPos();
        var state = owner.getBlockState();
        var saved = owner.saveWithoutMetadata(registries);
        var loaded = new NativeBuilderEntity(pos, state);
        loaded.loadWithComponents(saved, registries);
        need(!loaded.inert() && loaded.processing() && loaded.buildProgress() == fraction
                && NativeBuilderData.sameSnapshots(saved, loaded.saveWithoutMetadata(registries)), "partial work reload");
        var viewer = new NativeBuilderEntity(pos, state);
        viewer.handleUpdateTag(owner.getUpdateTag(registries), registries);
        need(!viewer.inert() && viewer.buildProgress() == fraction && ItemStack.matches(sample, viewer.visual().template()),
                "public progress and committed template");
        if (optional) return;
        var work = saved.copy().getCompound("Synthesis");
        work.put("ProductionTemplate", new ItemStack(Items.STONE).save(registries));
        var tampered = saved.copy();
        tampered.put("Synthesis", work);
        loaded.loadWithComponents(tampered, registries);
        need(loaded.inert() && NativeBuilderData.sameSnapshots(tampered, loaded.saveWithoutMetadata(registries)),
                "wrong product price keeps original saved work inert");
        saved.getCompound("Synthesis").remove("WorkCost");
        loaded.loadWithComponents(saved, registries);
        need(!loaded.inert() && loaded.buildProgress() == .5F, "previously committed base-price work keeps its cost");
    }

    private void optionalTemplates() {
        if (yuushya) {
            yuushyaTemplates();
            return;
        }
        for (String path : List.of("block_osmium", "block_bronze", "block_refined_obsidian", "block_charcoal",
                "block_refined_glowstone", "block_steel", "steel_casing", "block_tin", "block_salt", "osmium_ore",
                "tin_ore", "deepslate_osmium_ore", "deepslate_tin_ore")) check("mekanism:" + path, true);
        for (String color : List.of("aqua", "black", "blue", "brown", "cyan", "dark_red", "gray", "green",
                "light_blue", "light_gray", "lime", "magenta", "orange", "pink", "purple", "red", "white", "yellow")) {
            for (String family : List.of("plastic", "slick_plastic", "plastic_glow", "reinforced_plastic", "plastic_road",
                    "plastic_fence")) check("mekanismadditions:" + color + "_" + family, true);
        }
        check("mekanismgenerators:reactor_glass", true);
        for (String excluded : List.of("mekanism:basic_energy_cube", "mekanism:basic_universal_cable",
                "mekanism:enrichment_chamber", "mekanismadditions:red_plastic_fence_gate",
                "mekanismgenerators:laser_focus_matrix")) check(excluded, false);
        var glass = item("mekanismgenerators:reactor_glass");
        glass.set(DataComponents.CUSTOM_NAME, Component.literal("Configured"));
        need(!NativeBlockRecipeData.eligible(glass), "glass custom name refused");
        var fence = item("mekanismadditions:red_plastic_fence");
        fence.set(DataComponents.BLOCK_STATE, new BlockItemStateProperties(Map.of("north", "true")));
        need(!NativeBlockRecipeData.eligible(fence), "foreign state override refused");
        var steel = item("mekanism:block_steel");
        var privateData = new CompoundTag();
        privateData.putString("Configured", "foreign");
        for (var component : List.of(DataComponents.CUSTOM_DATA, DataComponents.BLOCK_ENTITY_DATA)) {
            steel.set(component, CustomData.of(privateData));
            need(!NativeBlockRecipeData.eligible(steel), "foreign custom/tile data refused");
            steel.remove(component);
        }
        for (String path : List.of("chiseled_crystal_quartz", "crystal_quartz", "crystal_quartz_bricks",
                "crystal_quartz_pillar", "crystal_quartz_slab", "crystal_quartz_stairs", "smooth_crystal_quartz",
                "smooth_crystal_quartz_slab", "smooth_crystal_quartz_stairs")) check("securitycraft:" + path, true);
        check("securitycraft:reinforced_crystal_quartz_block", false);
        for (String path : List.of("red_hcz_wall", "white_tile_floor", "black_metal_wall_a", "white_tile_floor_slab",
                "black_metal_panel_stairs", "bio_hazard_sign", "airlock_sign", "big_scp_logo", "big_scp_logo_2",
                "biological_containment_sign", "auxiliary_containment_sign", "alpha_warhead_control_sign",
                "alert_supervisor_poster", "ask_yourself_poster")) check("scpfr:" + path, true);
        check("immersiveengineering:treated_wood_horizontal", true);
        check("immersiveengineering:steel_trapdoor", true);
        check("chisel:array/andesite", true);
        check("industrialrenewal:catwalk_hatch", true);
        check("immersiveengineering:fluid_pipe", false);
        check("carpentersblocks:carpenters_block", true);
        check("carpentersblocks:carpenters_hatch", true);
        check("carpentersblocks:carpenters_safe", false);
        check("scpfr:closing_hcz_button", false);
        check("mcwdoors:oak_barn_door", false);
        check("mcwtrpdoors:oak_glass_trapdoor", true);
        check("material_decorations:amethyst_door", false);
        check("material_decorations:amethyst_trapdoor", true);
        check("material_decorations:amethyst_stairs", true);
        check("material_decorations:amethyst_fence", true);
        check("framedblocks:framed_cube", true);
        check("framedblocks:framed_trapdoor", true);
        check("framedblocks:framed_door", false);
        check("framedblocks:framed_chest", false);
        var frame = item("framedblocks:framed_cube");
        frame.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(privateData));
        need(!NativeBlockRecipeData.eligible(frame), "configured FramedBlocks item refused");
    }

    private void yuushyaTemplates() {
        for (String item : List.of("asphalt","old_tv","stone_table","white_curtain","iron_hollow_stairs_0"))
            check("yuushya:"+item,true);
        for (String item : List.of("wire","roof_0","classroom_chair","white_windows_door"))
            check("yuushya:"+item,false);
        var configured=item("yuushya:old_tv");
        configured.set(DataComponents.BLOCK_STATE,new BlockItemStateProperties(Map.of("form","2")));
        need(!NativeBlockRecipeData.eligible(configured),"configured Yuushya state component refused");
        var foreignData=new CompoundTag();
        foreignData.putBoolean("Private",true);
        configured.remove(DataComponents.BLOCK_STATE);
        configured.set(DataComponents.CUSTOM_DATA,CustomData.of(foreignData));
        need(!NativeBlockRecipeData.eligible(configured),"configured Yuushya custom data refused");
        System.out.println("[vandorlabs][tower-31] installed Yuushya templates PASS pristine chips and configured exclusions");
    }

    private void check(String id, boolean eligible) {
        var input = item(id);
        need(NativeBlockRecipeData.eligible(input) == eligible, "installed eligibility " + id);
        if (!eligible) return;
        var registries = actor.registryAccess();
        var chip = NativeCredentialItems.dataChip(2);
        NativeBlockRecipeData.write(chip, input, registries);
        var saved = ItemStack.parse(registries, chip.save(registries)).orElseThrow();
        need(ItemStack.matches(input, NativeBlockRecipeData.read(saved)), "saved optional chip " + id);
        need(ItemStack.matches(input, NativeBlockRecipeData.readPublic(NativeBlockRecipeData.publicData(saved))),
                "public optional recipe " + id);
    }

    private ItemStack item(String id) {
        var key = ResourceLocation.parse(id);
        need(BuiltInRegistries.ITEM.containsKey(key), "installed fixture " + id);
        return new ItemStack(BuiltInRegistries.ITEM.get(key));
    }

    private void place(ItemStack stack) {
        var world = actor.serverLevel();
        var at = owner.getBlockPos().east(6);
        world.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false);
        var item = (BlockItem) stack.getItem();
        actor.setItemInHand(InteractionHand.MAIN_HAND, stack);
        need(item.place(new BlockPlaceContext(actor, InteractionHand.MAIN_HAND, stack, hit)).consumesAction()
                && world.getBlockState(at).is(item.getBlock()) && stack.isEmpty(),
                "synthesized optional item places native block in Survival");
    }

    private void need(boolean condition, String description) {
        checks++;
        if (!condition) throw new AssertionError("Tower 3.1 phase=" + phase + " RF=" + rf + ": " + description);
    }
}
