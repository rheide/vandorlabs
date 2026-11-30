package com.vandorlabs.neoforge.compat;

import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class NativeOptionalTransferSamples {
    public record Sample(BlockState original, BlockState clockwise) {}

    public static List<Sample> states() {
        int states = 0;
        for (var entry : BuiltInRegistries.BLOCK.entrySet()) {
            var id = entry.getKey().location();
            var block = entry.getValue();
            if (!NativeIndustrialRenewal.carries(block.defaultBlockState(), id)) continue;
            for (var original : block.getStateDefinition().getPossibleStates()) {
                if (!NativeIndustrialRenewal.carries(original, id)) continue;
                var rotated = original;
                for (int turn = 0; turn < 4; turn++) rotated = NativeIndustrialRenewal.rotate(rotated, Rotation.CLOCKWISE_90);
                if (rotated != original) throw new AssertionError("Four quarter-turns changed " + original);
                states++;
            }
        }
        if (states < 100) throw new AssertionError("Industrial Renewal state coverage is incomplete: " + states);
        System.out.println("[vandorlabs][optional-movement] Industrial Renewal state matrix PASS " + states);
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
                        Map.of("north", "false", "east", "true", "south", "false", "west", "false")));
    }

    public static Sample playerHatch() {
        if (Boolean.getBoolean("vandorlabs.engineeringHatch"))
            return sample("immersiveengineering:steel_trapdoor", Map.of("facing", "west", "open", "true"),
                    Map.of("facing", "north", "open", "true"));
        return hatch();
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
