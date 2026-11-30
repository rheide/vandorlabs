package com.vandorlabs.neoforge.compat;

import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;

/** Single-cell structural blocks in Industrial Renewal Neoforged. */
public final class NativeIndustrialRenewal {
    private static final Set<String> PARTS = Set.of(
            "block_steel", "block_chimney", "concrete", "industrial_floor", "window", "block_hazard",
            "aisle_hazard", "caution_hazard", "defective_hazard", "fire_hazard", "radiation_hazard",
            "safety_hazard", "sign_c", "sign_hv", "sign_ra", "catwalk", "catwalk_steel", "catwalk_gate",
            "catwalk_hatch", "catwalk_ladder", "catwalk_ladder_steel", "catwalk_stair", "catwalk_stair_steel",
            "catwalk_pillar", "catwalk_steel_pillar", "catwalk_column", "catwalk_column_steel", "handrail",
            "handrail_steel", "scaffold", "platform", "brace", "brace_steel", "frame", "roof", "light",
            "fluorescent", "fire_extinguisher");

    public static boolean carries(BlockState state, ResourceLocation id) {
        return id.getNamespace().equals("industrialrenewal") && PARTS.contains(id.getPath())
                && !state.hasBlockEntity() && state.getFluidState().isEmpty();
    }

    public static BlockState rotate(BlockState state, Rotation rotation) {
        if (rotation == Rotation.NONE) return state;
        var rotated = state.rotate(rotation);
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!carries(state, id)) return rotated;
        // The native port stores rail sides in block state. Rebuild the bank from the source state.
        for (var property : state.getProperties()) rotated = rotateProperty(state, rotated, property, rotation);
        return rotated;
    }

    private static <T extends Comparable<T>> BlockState rotateProperty(
            BlockState source, BlockState rotated, Property<T> property, Rotation rotation) {
        T value = source.getValue(property);
        if (value instanceof Direction face) {
            return setNamed(rotated, property, rotation.rotate(face).getSerializedName());
        }
        if (property.getName().equals("facing")) {
            String name = property.getName(value);
            boolean slopesDown = name.startsWith("down_");
            var face = Direction.byName(slopesDown ? name.substring(5) : name);
            if (face != null) return setNamed(rotated, property, (slopesDown ? "down_" : "")
                    + rotation.rotate(face).getSerializedName());
        }
        var side = Direction.byName(property.getName());
        if (value instanceof Boolean enabled && side != null && side.getAxis().isHorizontal()) {
            var target = source.getBlock().getStateDefinition().getProperty(rotation.rotate(side).getSerializedName());
            if (!(target instanceof BooleanProperty flag)) throw new IllegalArgumentException("Missing Industrial Renewal side");
            return rotated.setValue(flag, enabled);
        }
        return rotated;
    }

    private static <T extends Comparable<T>> BlockState setNamed(BlockState state, Property<T> property, String name) {
        return state.setValue(property, property.getValue(name)
                .orElseThrow(() -> new IllegalArgumentException("Unknown Industrial Renewal " + property.getName())));
    }

    private NativeIndustrialRenewal() {}
}
