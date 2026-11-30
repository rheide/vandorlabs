package com.vandorlabs.neoforge.compat;

import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;

public final class NativeOptionalTransferSamples {
    public record Sample(BlockState original, BlockState clockwise) {}

    public static List<Sample> states() {
        int states = 0;
        for (var entry : BuiltInRegistries.BLOCK.entrySet()) {
            var id = entry.getKey().location();
            var block = entry.getValue();
            if (!carries(block.defaultBlockState(), id)) continue;
            for (var original : block.getStateDefinition().getPossibleStates()) {
                if (!carries(original, id)) continue;
                var rotated = original;
                for (int turn = 0; turn < 4; turn++) {
                    var previous = rotated;
                    rotated = NativeIndustrialRenewal.rotate(rotated, Rotation.CLOCKWISE_90);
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
        System.out.println("[vandorlabs][optional-movement] installed state matrix PASS " + states);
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

    private static boolean carries(BlockState state, ResourceLocation id) {
        return NativeIndustrialRenewal.carries(state, id) || NativeOptionalBuildingMaterials.canCarry(state, id);
    }

    public static List<Sample> doors() {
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
        if (Boolean.getBoolean("vandorlabs.macawHatch")) return macawTrapdoor();
        if (Boolean.getBoolean("vandorlabs.engineeringHatch"))
            return sample("immersiveengineering:steel_trapdoor", Map.of("facing", "west", "open", "true"),
                    Map.of("facing", "north", "open", "true"));
        return hatch();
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
