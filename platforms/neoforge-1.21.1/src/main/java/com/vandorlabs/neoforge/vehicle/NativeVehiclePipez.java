package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.transfer.NativeRawCell;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.common.ModConfigSpec;

/** A carried, unupgraded Pipez Fluid Pipe connects one extracting face and one delivery face. */
public final class NativeVehiclePipez {
    private static final String PACKAGE = "de.maxhenkel.pipez.";
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("pipez", "fluid_pipe");
    private static final String EXTRACTING = "ExtractingSides";
    private static final String DISCONNECTED = "DisconnectedSides";
    private static final Set<String> FIELDS = Set.of("id", "x", "y", "z", EXTRACTING, DISCONNECTED, "Upgrades");
    private static final Direction[] SIDES = Direction.values();

    record Connection(Direction extracting, Direction delivering) {}

    static boolean supports(BlockState state) {
        return state.getBlock().getClass().getName().equals(PACKAGE + "blocks.FluidPipeBlock")
                && BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(ID)
                && state.getFluidState().isEmpty() && state.getValue(flag(state, "has_data"));
    }

    static boolean supports(BlockEntity tile) {
        return tile.getClass().getName().equals(PACKAGE + "blocks.tileentity.FluidPipeTileEntity")
                && supports(tile.getBlockState());
    }

    static Connection connection(BlockState state, CompoundTag raw) {
        if (raw == null || !raw.getString("id").equals(ID.toString())
                || !raw.getAllKeys().equals(FIELDS)
                || !(raw.get("Upgrades") instanceof ListTag upgrades) || !upgrades.isEmpty())
            throw invalid();
        var extracting = sideBank(raw, EXTRACTING);
        var disconnected = sideBank(raw, DISCONNECTED);
        Direction source = null, target = null;
        for (var side : SIDES) {
            int index = side.get3DDataValue();
            boolean connected = state.getValue(flag(state, side.getSerializedName()));
            boolean extract = enabled(extracting, index);
            if (connected && enabled(disconnected, index) || extract && !connected) throw invalid();
            if (!connected) continue;
            if (extract) {
                if (source != null) throw invalid();
                source = side;
            } else {
                if (target != null) throw invalid();
                target = side;
            }
        }
        if (source == null || target == null) throw invalid();
        return new Connection(source, target);
    }

    private static boolean enabled(ListTag bank, int index) {
        return ((ByteTag) bank.get(index)).getAsByte() == 1;
    }

    public static boolean tickHeld(BlockEntity tile) {
        return terrainHeld(tile.getLevel(), tile.getBlockPos(), tile.getBlockState());
    }

    public static boolean terrainHeld(Level level, BlockPos pos, BlockState state) {
        return supports(state) && level instanceof ServerLevel world
                && (NativeVehicleTransfer.holdsTerrain(world, pos) || NativeVehicleTransfer.preparingTerrain(world, pos));
    }

    static void requireComplete(NativeRawCell cell, Map<BlockPos, NativeRawCell> cells) {
        var connection = connection(cell.state, cell.tile());
        for (var side : new Direction[]{connection.extracting, connection.delivering}) {
            var other = cells.get(cell.pos.relative(side));
            if (other == null || supports(other.state) || !other.hasTile()) throw invalid();
        }
    }

    static BlockState rotate(BlockState state, Rotation rotation) {
        var result = state;
        for (var side : SIDES)
            result = result.setValue(flag(state, rotation.rotate(side).getSerializedName()),
                    state.getValue(flag(state, side.getSerializedName())));
        return result;
    }

    static void rotate(CompoundTag raw, Rotation rotation) {
        for (String name : new String[]{EXTRACTING, DISCONNECTED}) {
            var previous = sideBank(raw, name);
            var rotated = previous.copy();
            for (var side : SIDES) rotated.set(rotation.rotate(side).get3DDataValue(), previous.get(side.get3DDataValue()));
            raw.put(name, rotated);
        }
    }

    private static ListTag sideBank(CompoundTag raw, String key) {
        if (!(raw.get(key) instanceof ListTag sides) || sides.size() != SIDES.length) throw invalid();
        for (var item : sides)
            if (!(item instanceof ByteTag flag) || flag.getAsByte() < 0 || flag.getAsByte() > 1) throw invalid();
        return sides;
    }

    private static BooleanProperty flag(BlockState state, String name) {
        if (state.getBlock().getStateDefinition().getProperty(name) instanceof BooleanProperty result) return result;
        throw invalid();
    }

    static int rate() {
        try {
            if (Rate.CONFIG == null) throw invalid();
            return ((ModConfigSpec.IntValue) Rate.AMOUNT.invoke(Rate.CONFIG.invoke())).get();
        } catch (Error fatal) {
            throw fatal;
        } catch (Throwable unavailable) {
            throw new IllegalArgumentException("Cannot read the installed Pipez Fluid Pipe rate", unavailable);
        }
    }

    private static final class Rate {
        private static final MethodHandle CONFIG;
        private static final MethodHandle AMOUNT;

        static {
            MethodHandle config = null, amount = null;
            try {
                var loader = NativeVehiclePipez.class.getClassLoader();
                var main = Class.forName(PACKAGE + "Main", false, loader);
                var type = Class.forName(PACKAGE + "ServerConfig", false, loader);
                var lookup = MethodHandles.publicLookup();
                amount = lookup.findGetter(type, "fluidPipeAmount", ModConfigSpec.IntValue.class);
                config = lookup.findStaticGetter(main, "SERVER_CONFIG", type);
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                // The optional API is required only when creating a pipe route.
            }
            CONFIG = config;
            AMOUNT = amount;
        }
    }

    static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Use one dry, unupgraded Pipez Fluid Pipe with one extracting face "
                + "and one delivering face between onboard fluid endpoints");
    }

    private NativeVehiclePipez() {}
}
