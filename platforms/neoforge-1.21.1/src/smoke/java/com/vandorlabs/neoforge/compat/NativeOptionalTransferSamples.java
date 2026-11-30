package com.vandorlabs.neoforge.compat;

import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;

public final class NativeOptionalTransferSamples {
    public record Sample(BlockState original, BlockState clockwise) {}

    public static boolean yuushya(){return Boolean.getBoolean("vandorlabs.optionalYuushya");}

    public static List<String> refusedBlocks(){
        return yuushya()?List.of("yuushya:wire","yuushya:roof_0","yuushya:classroom_chair")
                :List.of("securitycraft:reinforced_crystal_quartz_block","industrialrenewal:energy_cable_lv",
                        "carpentersblocks:carpenters_door");
    }

    public static List<Sample> states() {
        boolean yuushyaRun = yuushya();
        int states = 0, buildings = 0;
        for (var entry : BuiltInRegistries.BLOCK.entrySet()) {
            var id = entry.getKey().location();
            var block = entry.getValue();
            if (!carries(block.defaultBlockState(), id)) continue;
            buildings++;
            for (var original : block.getStateDefinition().getPossibleStates()) {
                if (!carries(original, id)) continue;
                var rotated = original;
                for (int turn = 0; turn < 4; turn++) {
                    var previous = rotated;
                    rotated = NativeIndustrialRenewal.rotate(rotated, Rotation.CLOCKWISE_90);
                    if (yuushyaRun && rotated != yuushyaQuarterTurn(previous))
                        throw new AssertionError("Quarter turn failed to preserve Yuushya state: " + previous + " -> " + rotated);
                    if (NativeOptionalBuildingMaterials.isDoor(previous)) {
                        if (rotated != previous.setValue(DoorBlock.FACING, previous.getValue(DoorBlock.FACING).getClockWise()))
                            throw new AssertionError("Quarter turn changed more than the door heading: " + previous);
                    }
                }
                if (rotated != original) throw new AssertionError("Four quarter-turns changed " + original);
                states++;
            }
        }
        if (states < 100) throw new AssertionError("Optional building state coverage is incomplete: " + states);
        System.out.println("[vandorlabs][optional-movement] installed state matrix PASS " + states + " states in " + buildings + " blocks");
        if (yuushyaRun) return yuushyaSamples();
        return List.of(
                sample("industrialrenewal:catwalk", Map.of("north", "true", "east", "false", "south", "false", "west", "false"),
                        Map.of("north", "false", "east", "true", "south", "false", "west", "false")),
                sample("industrialrenewal:catwalk_gate", Map.of("facing", "west", "active", "true"),
                        Map.of("facing", "north", "active", "true")),
                sample("immersiveengineering:steel_trapdoor", Map.of("facing", "west", "open", "true"),
                        Map.of("facing", "north", "open", "true")),
                sample("chisel:array/andesite", Map.of(), Map.of()),
                hatch(),
                sample("industrialrenewal:brace", Map.of("facing", "down_west"), Map.of("facing", "down_north")),
                sample("scpfr:airlock_sign", Map.of("facing", "west"), Map.of("facing", "north")),
                sample("securitycraft:crystal_quartz_pillar", Map.of("axis", "x"), Map.of("axis", "z")),
                sample("mekanismadditions:red_plastic_fence", Map.of("north", "true", "east", "false", "south", "false", "west", "false"),
                        Map.of("north", "false", "east", "true", "south", "false", "west", "false")),
                sample("material_decorations:amethyst_stairs", Map.of("facing", "east", "half", "top", "shape", "inner_left"),
                        Map.of("facing", "south", "half", "top", "shape", "inner_left")),
                macawTrapdoor());
    }

    private static List<Sample> yuushyaSamples(){
        var curtain = state("yuushya:white_curtain").setValue(BlockStateProperties.WATERLOGGED, true);
        if(carries(curtain,ResourceLocation.parse("yuushya:white_curtain")))
            throw new AssertionError("Wet Yuushya decorations must remain in the stationary world");
        return List.of(
                sample("yuushya:asphalt", Map.of(), Map.of()),
                yuushyaDisplay(),
                sample("yuushya:stone_table", Map.of("facing","east"), Map.of("facing","south")),
                sample("yuushya:white_curtain", Map.of("facing","south"), Map.of("facing","west")),
                sample("yuushya:iron_hollow_stairs_0", Map.of("facing","north","half","top","shape","inner_left"),
                        Map.of("facing","east","half","top","shape","inner_left")));
    }

    private static BlockState yuushyaQuarterTurn(BlockState state){
        for(var facing:List.of(BlockStateProperties.HORIZONTAL_FACING,BlockStateProperties.FACING)){
            if(!state.hasProperty(facing))continue;
            var direction=state.getValue(facing);
            if(direction.getAxis().isHorizontal())state=state.setValue(facing,direction.getClockWise());
        }
        if(state.hasProperty(BlockStateProperties.AXIS)){
            var axis=state.getValue(BlockStateProperties.AXIS);
            if(axis.isHorizontal())state=state.setValue(BlockStateProperties.AXIS,
                    axis==Direction.Axis.X?Direction.Axis.Z:Direction.Axis.X);
        }
        return state;
    }

    private static boolean carries(BlockState state, ResourceLocation id) {
        return NativeIndustrialRenewal.carries(state, id) || NativeOptionalBuildingMaterials.canCarry(state, id);
    }

    public static List<Sample> doors() {
        if (yuushya()) return List.of(sample("yuushya:white_windows_door",
                Map.of("facing","west","open","true","hinge","right"),
                Map.of("facing","north","open","true","hinge","right")));
        return List.of(
                sample("mcwdoors:oak_barn_door", Map.of("facing", "west", "open", "true", "hinge", "right"),
                        Map.of("facing", "north", "open", "true", "hinge", "right")),
                sample("material_decorations:amethyst_door", Map.of("facing", "east", "hinge", "left"),
                        Map.of("facing", "south", "hinge", "left")));
    }

    public static Sample upper(Sample lower) {
        return new Sample(lower.original().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER),
                lower.clockwise().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    public static Sample playerHatch() {
        if (yuushya()) return yuushyaDisplay();
        if (Boolean.getBoolean("vandorlabs.macawHatch")) return macawTrapdoor();
        if (Boolean.getBoolean("vandorlabs.engineeringHatch"))
            return sample("immersiveengineering:steel_trapdoor", Map.of("facing", "west", "open", "true"),
                    Map.of("facing", "north", "open", "true"));
        return hatch();
    }

    private static Sample yuushyaDisplay(){
        return sample("yuushya:old_tv",Map.of("facing","west","form","2"),Map.of("facing","north","form","2"));
    }

    private static Sample macawTrapdoor() {
        return sample("mcwtrpdoors:oak_glass_trapdoor", Map.of("facing", "west", "open", "true", "half", "top"),
                Map.of("facing", "north", "open", "true", "half", "top"));
    }

    static Sample hatch() {
        return sample("industrialrenewal:catwalk_hatch", Map.of("facing", "east", "active", "true"),
                Map.of("facing", "south", "active", "true"));
    }

    public static BlockState state(String name) {
        var id = ResourceLocation.parse(name);
        if (!BuiltInRegistries.BLOCK.containsKey(id)) throw new AssertionError("Missing optional block " + id);
        return BuiltInRegistries.BLOCK.get(id).defaultBlockState();
    }

    private static Sample sample(String name, Map<String, String> from, Map<String, String> to) {
        var source = state(name);
        var original = apply(source, from);
        var clockwise = apply(source, to);
        var rotated = original;
        for (int turn = 0; turn < 4; turn++) {
            rotated = NativeIndustrialRenewal.rotate(rotated, Rotation.CLOCKWISE_90);
            if (turn == 0 && rotated != clockwise) throw new AssertionError("Wrong quarter-turn for " + original + ": " + rotated);
        }
        if (rotated != original) throw new AssertionError("Four quarter-turns changed " + original);
        return new Sample(original, clockwise);
    }

    private static BlockState apply(BlockState state, Map<String, String> properties) {
        for (var property : properties.entrySet()) {
            state = with(state, state.getBlock().getStateDefinition().getProperty(property.getKey()), property.getValue());
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        if (property == null) throw new AssertionError("Missing property in fixture state " + state);
        return state.setValue(property, property.getValue(value).orElseThrow());
    }

    private NativeOptionalTransferSamples() {}
}
