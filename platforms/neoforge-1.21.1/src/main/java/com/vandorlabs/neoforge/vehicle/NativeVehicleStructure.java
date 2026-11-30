package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.ProgrammableBlockEntity;
import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.builders.*;
import com.vandorlabs.neoforge.compat.NativeIndustrialRenewal;
import com.vandorlabs.neoforge.compat.NativeOptionalBuildingMaterials;
import com.vandorlabs.neoforge.glass.NativeGlassDisplay;
import com.vandorlabs.neoforge.NativeMountedSwitchBlock;
import com.vandorlabs.neoforge.credentials.NativeCredentialReaderBlock;
import com.vandorlabs.neoforge.credentials.NativeCredentialReaderEntity;
import com.vandorlabs.persistence.SaveSchema;
import com.vandorlabs.neoforge.gear.NativeCarriedArmOwnership;
import com.vandorlabs.neoforge.gear.NativeGearEntity;
import com.vandorlabs.neoforge.landing.NativeSideWheel;
import com.vandorlabs.neoforge.navigation.observer.*;
import com.vandorlabs.neoforge.transfer.NativeConstructorFrame;
import com.vandorlabs.neoforge.ports.NativeResourcePortEntity;
import com.vandorlabs.neoforge.reservoir.NativeBufferEntity;
import com.vandorlabs.neoforge.seating.NativeCarriedSeat;
import com.vandorlabs.neoforge.seating.NativeChairEntity;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.coupler.NativeCouplerBlock;
import com.vandorlabs.neoforge.coupler.NativeCouplerEntity;
import com.vandorlabs.neoforge.storage.NativeStorageEntity;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.neoforge.transfer.NativeVanillaGlass;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import com.vandorlabs.neoforge.transfer.NativeVanillaStorage;
import com.vandorlabs.vehicle.VehicleHullLimits;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Canonical controller-relative hull, with explicit adapters for tiles that own contents. */
public final class NativeVehicleStructure {
    static final int RADIUS = VehicleHullLimits.MAX_AXIS - 1;
    public static final NativeTransferSnapshot.Limits LIMITS =
        new NativeTransferSnapshot.Limits(VehicleHullLimits.MAX_BLOCKS, 128 * 1024, 4 * 1024 * 1024, 48 * 1024 * 1024, true);

    public static void validate(NativeTransferSnapshot snapshot, BlockPos pilot, Direction facing, HolderLookup.Provider registries) {
        if (snapshot == null || pilot == null || facing == null || !facing.getAxis().isHorizontal()
            || snapshot.cells().size() > LIMITS.cells() || snapshot.decodedBytes > LIMITS.bytes()) {
            throw new IllegalArgumentException("Invalid vehicle hull");
        }
        var cells = new HashMap<BlockPos, NativeRawCell>();
        int controllers = 0;
        int minX = 0, minY = 0, minZ = 0, maxX = 0, maxY = 0, maxZ = 0;
        for (var cell : snapshot.cells()) {
            if (!within(cell.pos) || cells.put(cell.pos, cell) != null) {
                throw new IllegalArgumentException("Vehicle cell outside its controller-relative bounds");
            }
            minX = Math.min(minX, cell.pos.getX());
            minY = Math.min(minY, cell.pos.getY());
            minZ = Math.min(minZ, cell.pos.getZ());
            maxX = Math.max(maxX, cell.pos.getX());
            maxY = Math.max(maxY, cell.pos.getY());
            maxZ = Math.max(maxZ, cell.pos.getZ());
            // Older native saves allowed -32 through +32 (65 cells) around the controller.
            if ((!VehicleHullLimits.fitsAxis(minX, maxX) && (minX < -32 || maxX > 32))
                    || (!VehicleHullLimits.fitsAxis(minY, maxY) && (minY < -32 || maxY > 32))
                    || (!VehicleHullLimits.fitsAxis(minZ, maxZ) && (minZ < -32 || maxZ > 32)))
                throw new IllegalArgumentException("Craft exceeds 64 blocks along an axis");
            requireSupported(cell.state);
            if (cell.state.is(NativeVehicleBindings.CONTROLLER)) controllers++;
            var raw = cell.tile();
            if (NativeGlassDisplay.block(cell.state)) NativeGlassDisplay.requireSnapshot(cell.state, raw);
            if (NativeVehicleMekanismCube.supports(cell.state)) NativeVehicleMekanismCube.contents(raw);
            if (NativeVehicleRftoolsCell.supports(cell.state)) NativeVehicleRftoolsCell.contents(raw);
            if (raw != null) {
                if (raw.sizeInBytes() > LIMITS.tileBytes()) throw new IllegalArgumentException("Vehicle tile data exceeds its byte bound");
                requireCoordinates(cell.pos, raw);
            }
        }
        var referenceSeat = cells.get(pilot);
        if (controllers == 0 || referenceSeat == null || !pilot(referenceSeat.state) || cells.size() < 4
            || !cells.containsKey(BlockPos.ZERO) || !cells.get(BlockPos.ZERO).state.is(NativeVehicleBindings.CONTROLLER)) {
            throw new IllegalArgumentException("Connect a Vehicle Controller and a complete pilot station to the hull");
        }
        if (referenceSeat.state.getValue(NativeSeatBlock.FACING) != facing) {
            throw new IllegalArgumentException("The reference pilot station heading changed");
        }
        for (var cell : cells.values()) {
            if(NativeCarriedSeat.rearReservation(cell.state)){
                var root=cells.get(NativeSeatBlock.lower(cell.state,cell.pos));
                if(root==null||!NativeCarriedSeat.withdrawn(root.tile()))
                    throw new IllegalArgumentException("Finish returning the Cockpit seat before assembly");
            }
            for (var position : requiredParts(cell.pos, cell.state, cell.tile())) {
                var member = cells.get(position);
                if (member == null || !sameAssembly(cell, member)) {
                    throw new IllegalArgumentException("Include every part of each seat, Wheel and supported door");
                }
            }
            if (NativeOptionalBuildingMaterials.isDoor(cell.state)
                    && cell.state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                var floor = cells.get(cell.pos.below());
                if (floor == null || !NativeOptionalBuildingMaterials.sturdyDoorFloor(floor.pos, floor.state))
                    throw new IllegalArgumentException("Include a sturdy hull floor beneath each supported door");
            }
            if (cell.state.getBlock() instanceof NativeCredentialReaderBlock reader
                && !cells.containsKey(cell.pos.relative(reader.supportDirection(cell.state)))) {
                throw new IllegalArgumentException("The Access Card Slot must retain its hull mount");
            }
            if (NativeVehiclePipez.supports(cell.state)) NativeVehiclePipez.requireComplete(cell, cells);
        }
        NativeVanillaStorage.requireCompleteChests(snapshot.cells());
        NativeVehicleCanopies.validate(cells);
        NativeVehicleMechanisms.validate(cells, registries);
        if (NativeVehicleCouplings.connected(cells, BlockPos.ZERO).size() != cells.size())
            throw new IllegalArgumentException("Vehicle hull contains disconnected cells");
        if (controllers > 1) NativeVehicleCouplings.requireControlledSections(cells, pilot);
        NativeBuilderTransfer.validateVehicle(snapshot.cells(), registries);
        NativeVehicleObservers.build(snapshot.cells(), cells);
        NativeVehicleArms.validate(cells, registries);
    }

    static boolean pilot(BlockState state) { return NativeCarriedSeat.pilot(state); }

    static boolean preferredPilot(BlockPos candidate, BlockPos incumbent) {
        if (incumbent == null) return true;
        double distance = candidate.distSqr(BlockPos.ZERO);
        double previous = incumbent.distSqr(BlockPos.ZERO);
        return distance < previous || distance == previous && candidate.compareTo(incumbent) < 0;
    }

    static List<BlockPos> requiredParts(BlockPos at, BlockState state, CompoundTag tile) {
        if (NativeOptionalBuildingMaterials.isDoor(state))
            return List.of(NativeOptionalBuildingMaterials.doorMate(at, state));
        if (NativeCarriedSeat.supports(state))
            return NativeCarriedSeat.cells(at,state,tile).stream().filter(pos -> !pos.equals(at)).toList();
        if (state.getBlock() instanceof NativeSideWheel wheel && wheel.size() == 2) {
            var root = wheel.root(at, state);
            var facing = state.getValue(NativeSideWheel.FACING);
            var result = new ArrayList<BlockPos>(4);
            for (int index = 0; index < 4; index++) result.add(wheel.cell(root, facing, index));
            return result;
        }
        return List.of();
    }

    private static boolean sameAssembly(NativeRawCell a, NativeRawCell b) {
        if (b.pos.equals(a.pos.above()) && NativeVehicleCanopies.sharesPilotUpper(a.state,b.state)) return true;
        if (!b.state.is(a.state.getBlock())) return false;
        if (NativeOptionalBuildingMaterials.isDoor(a.state))
            return NativeOptionalBuildingMaterials.matchingDoorHalf(a.state, b.state);
        if (NativeCarriedSeat.supports(a.state))
            return NativeCarriedSeat.sameAssembly(a.pos,a.state,b.pos,b.state);
        var wheel = (NativeSideWheel) a.state.getBlock();
        return a.state.getValue(NativeSideWheel.FACING) == b.state.getValue(NativeSideWheel.FACING)
            && wheel.root(a.pos, a.state).equals(wheel.root(b.pos, b.state));
    }

    /**
     * Standalone side wheels connect only to their mounting slab and their own members.
     * A wheel may be collected from the deck under its tire without scanning
     * from that tire into the roadway.
     */
    static boolean touches(BlockState a, BlockState b, Direction fromA) {
        if (a.getBlock() instanceof NativeCouplerBlock && b.getBlock() instanceof NativeCouplerBlock)
            return NativeCouplerBlock.pair(a, b, fromA);
        return landingContact(a, b, fromA) || mountingFace(a, fromA) && mountingFace(b, fromA.getOpposite());
    }

    static boolean landingContact(BlockState a, BlockState b, Direction fromA) {
        if (fromA == Direction.DOWN) return landingContact(b, a, Direction.UP);
        return fromA == Direction.UP && !(a.getBlock() instanceof NativeSideWheel)
            && b.getBlock() instanceof NativeSideWheel
            && a.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP)
            && wheelBottom(b) < 1e-6;
    }

    static double wheelBottom(BlockState state) {
        return state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).min(Direction.Axis.Y);
    }

    private static boolean mountingFace(BlockState state, Direction face) {
        return state.getBlock() instanceof NativeCouplerBlock
            ? face == NativeCouplerBlock.facing(state).getOpposite() : connectingFace(state, face);
    }

    static boolean connectingFace(BlockState state, Direction face) {
        if (NativeCarriedSeat.rearReservation(state)) return false;
        if (state.getBlock() instanceof NativeCouplerBlock) {
            var head = NativeCouplerBlock.facing(state);
            return face == head.getOpposite() || face == head && state.getValue(NativeCouplerBlock.LOCKED);
        }
        if (state.getBlock() instanceof NativeSideWheel) {
            return state.getValue(NativeSideWheel.PART) == 0
                && face == state.getValue(NativeSideWheel.FACING).getOpposite();
        }
        if (state.getBlock() instanceof NativeCredentialReaderBlock reader) return face == reader.supportDirection(state);
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
            var type = state.getValue(BlockStateProperties.SLAB_TYPE);
            if (type == SlabType.BOTTOM && face == Direction.UP || type == SlabType.TOP && face == Direction.DOWN) return false;
        }
        return true;
    }

    static boolean within(BlockPos local) {
        return Math.abs((long) local.getX()) <= RADIUS && Math.abs((long) local.getY()) <= RADIUS
            && Math.abs((long) local.getZ()) <= RADIUS;
    }

    static void requireSupported(BlockState state) {
        var block = state.getBlock();
        var identity = BuiltInRegistries.BLOCK.getKey(block);
        boolean plainVanilla = identity.getNamespace().equals("minecraft") && (
            block.getClass() == Block.class || state.is(Blocks.REDSTONE_BLOCK) || block instanceof RotatedPillarBlock || block instanceof SlabBlock
            || block instanceof StairBlock || NativeVanillaGlass.supports(state) || block instanceof HalfTransparentBlock
            || block instanceof SignBlock || block instanceof CeilingHangingSignBlock || block instanceof WallHangingSignBlock
            || block instanceof ChestBlock || block instanceof BarrelBlock);
        boolean nativeBlock = state.is(NativeVehicleBindings.CONTROLLER) || block instanceof NativeSideWheel
            || block instanceof NativeBuilderCoreBlock core && core.design.drive() == NativeDriveDesign.LONGBURN
            || block instanceof NativeBuilderPartBlock || NativeVehicleObservers.block(state)
            || block instanceof NativeCouplerBlock
            || block instanceof NativeCredentialReaderBlock reader && !reader.chip()
            || NativeCarriedSeat.supports(state)
            || block instanceof com.vandorlabs.neoforge.ports.NativePortBlock
            || block instanceof com.vandorlabs.neoforge.propulsion.NativePropulsionBlock
            || block instanceof com.vandorlabs.neoforge.apu.NativeApuBlock
            || NativeVehicleRftoolsCell.supports(state) || NativeVehicleArms.block(state) || NativeVehicleStatus.supports(state)
            || NativeVehicleCanopies.block(state) || NativeVehicleMechanisms.block(state)
            || block instanceof com.vandorlabs.neoforge.ramp.NativeRampBlock
            || identity.getNamespace().equals("vandorlabs") && Set.of("battery_block", "hexagonal_fuel_tank", "module_rack", "programmable_storage").contains(identity.getPath())
            || programmable(state) || NativeGlassDisplay.block(state);
        boolean optionalBuilding = NativeOptionalBuildingMaterials.canCarry(state, identity)
            || NativeIndustrialRenewal.carries(state, identity) || NativeVehiclePipez.supports(state);
        if ((!plainVanilla && !nativeBlock && !optionalBuilding && !NativeVehicleMekanismTank.supports(state) && !NativeVehicleMekanismCube.supports(state)) || state.isAir() || !state.getFluidState().isEmpty()) {
            throw new IllegalArgumentException("Vehicle cannot move " + identity);
        }
        var heading = state;
        for (int turn = 0; turn < 4; turn++) heading = rotateState(heading, Rotation.CLOCKWISE_90);
        if (heading != state) throw new IllegalArgumentException("Vehicle rotation cannot preserve " + identity);
    }

    static BlockEntity stage(NativeRawCell cell, ServerLevel world) {
        var staged = cell.stage(world, NativeVehicleStructure::supportsFactory, NativeVehicleTransfer::sameTile);
        if (staged != null && !supportsTile(staged)) throw new IllegalArgumentException("Unsupported loaded Vehicle tile");
        return staged;
    }

    private static boolean supportsFactory(BlockEntity tile) {
        if (NativeVehicleMechanisms.factory(tile)) return true;
        // Formed parts and configured readers become valid only after their exact saved fields load.
        return tile instanceof NativeBuilderPartEntity || tile instanceof NativeObserverPartEntity
            || tile instanceof NativeCredentialReaderEntity || tile instanceof NativeGearEntity
            || tile instanceof com.vandorlabs.neoforge.canopy.NativeCanopyEntity || supportsTile(tile);
    }

    static boolean supportsTile(BlockEntity tile) {
        if (NativeVehicleMechanisms.factory(tile)) return NativeVehicleMechanisms.supports(tile);
        if (tile instanceof com.vandorlabs.neoforge.apu.NativeApuEntity apu) return !apu.inert();
        if (NativeGlassDisplay.block(tile.getBlockState())) return NativeGlassDisplay.carries(tile);
        if (tile instanceof NativeVehicleControllerEntity || NativeVehicleMekanismTank.supports(tile)
                || NativeVehicleMekanismCube.supports(tile) || NativeVehiclePipez.supports(tile)) return true;
        if (NativeVehicleRftoolsCell.supports(tile)) return true;
        if (tile instanceof NativeGearEntity gear) {
            return NativeVehicleArms.block(gear.getBlockState()) && !gear.inert() && gear.owner() != null
                && (gear.controller() || gear.payload() == null && !gear.hasStoredSections());
        }
        if (tile instanceof com.vandorlabs.neoforge.propulsion.NativePropulsionEntity propulsion) return !propulsion.inert();
        if (tile instanceof com.vandorlabs.neoforge.canopy.NativeCanopyEntity canopy) return canopy.available();
        if (tile instanceof com.vandorlabs.neoforge.screen.NativeScreenEntity screen) {
            return NativeVehicleStatus.supports(screen.getBlockState()) && !screen.inert();
        }
        if (tile instanceof NativeBuilderEntity builder) {
            return builder.maxwell() && builder.formed() && !builder.inert() && !builder.pendingFormation();
        }
        if (tile instanceof NativeBuilderPartEntity part) return !part.inert();
        if (tile instanceof NativeObserverEntity observer) {
            return observer.formed() && !observer.inert() && !observer.pendingFormation();
        }
        if (tile instanceof NativeObserverPartEntity part) return !part.inert();
        if (tile instanceof NativeCredentialReaderEntity reader) {
            return !reader.chip() && !reader.inert() && reader.behavior() == 0 && !reader.visual().motion().returning()
                && reader.mountRotation() == reader.getBlockState().getValue(NativeMountedSwitchBlock.ROTATION);
        }
        if (tile instanceof NativeChairEntity seat) return NativeCarriedSeat.carries(seat);
        if (tile instanceof NativeCouplerEntity coupler) return !coupler.inert();
        if (tile instanceof NativeResourcePortEntity port) return !port.inert();
        if (tile instanceof com.vandorlabs.neoforge.rack.NativeRackEntity rack) return !rack.inert();
        if (tile instanceof NativeBufferEntity buffer) return !buffer.inert();
        if (tile instanceof NativeStorageEntity storage) return !storage.inert();
        if (tile.getClass() == ProgrammableBlockEntity.class) {
            return programmable(tile.getBlockState()) && supportedBuilding(tile);
        }
        return com.vandorlabs.neoforge.transfer.NativeVanillaStorage.supported(tile) || tile.getClass() == SignBlockEntity.class
            || tile.getClass() == HangingSignBlockEntity.class;
    }

    private static boolean programmable(BlockState state) {
        return state.is(VandorLabsBootstrap.PROGRAMMABLE_BLOCK.get()) || state.is(VandorLabsBootstrap.PROGRAMMABLE_SLAB.get())
            || state.is(VandorLabsBootstrap.PROGRAMMABLE_STAIRS.get());
    }

    private static boolean supportedBuilding(BlockEntity tile) {
        var raw = tile.saveWithFullMetadata(tile.getLevel().registryAccess());
        var transmission = com.vandorlabs.neoforge.redstone.NativeTransmissionMigration.read(raw);
        return com.vandorlabs.neoforge.screen.NativeScreenOwnership.installable(raw)
            && transmission.installable() && transmission.install().equals(raw);
    }

    static NativeTransferSnapshot translate(NativeTransferSnapshot source, BlockPos anchor, Rotation rotation) {
        return translate(source, anchor, rotation, null);
    }

    static NativeTransferSnapshot translate(NativeTransferSnapshot source, BlockPos anchor, Rotation rotation,
                                            HolderLookup.Provider registries) {
        return new NativeTransferSnapshot(source.cells().stream()
            .map(cell -> translateCell(cell, anchor, rotation, registries)).toList(), LIMITS);
    }

    private static NativeRawCell translateCell(NativeRawCell cell, BlockPos anchor, Rotation rotation,
                                               HolderLookup.Provider registries) {
        var target = anchor.offset(cell.pos.rotate(rotation));
        var state = rotateState(cell.state, rotation);
        var tile = cell.tile();
        if (tile != null) {
            tile.putInt("x", target.getX());
            tile.putInt("y", target.getY());
            tile.putInt("z", target.getZ());
            if (rotation != Rotation.NONE && (cell.state.getBlock() instanceof NativeBuilderPartBlock
                || cell.state.getBlock() instanceof NativeObserverPartBlock)) {
                if (!tile.contains("ConstructorOwner", Tag.TAG_LONG) || tile.contains("ConstructorMatter")) {
                    throw new IllegalArgumentException("Vehicle machine frame needs native part ownership");
                }
                tile.putLong("ConstructorOwner", BlockPos.of(tile.getLong("ConstructorOwner")).rotate(rotation).asLong());
                NativeConstructorFrame.rotate(tile, rotation::rotate);
            }
            if (rotation != Rotation.NONE && cell.state.getBlock() instanceof NativeCredentialReaderBlock
                && cell.state.getValue(NativeMountedSwitchBlock.ROTATION) != state.getValue(NativeMountedSwitchBlock.ROTATION)) {
                tile.putInt(SaveSchema.Redstone.MOUNT_ROTATION, state.getValue(NativeMountedSwitchBlock.ROTATION));
            }
            if (NativeVehicleArms.block(cell.state)) {
                if (rotation != Rotation.NONE) NativeVehicleArms.rotate(tile, rotation);
                if (tile.contains(NativeCarriedArmOwnership.PAYLOAD) || tile.contains(NativeCarriedArmOwnership.SECTIONS)) {
                    if (registries == null) throw new IllegalArgumentException("Arm ownership rebase requires loaded registries");
                    var next = new NativeRawCell(target, state, tile, LIMITS.tileBytes());
                    NativeCarriedArmOwnership.rebase(NativeCarriedArmOwnership.detached(cell, registries), tile, next,
                        rotation, registries, LIMITS.tileBytes(), row -> translateCell(row, anchor, rotation, registries));
                }
            }
            if (rotation != Rotation.NONE && NativeGlassDisplay.isFlat(cell.state) && tile.contains("GlassPanelFacing", Tag.TAG_INT)) {
                var facing=Direction.from2DDataValue(tile.getInt("GlassPanelFacing"));
                tile.putInt("GlassPanelFacing",rotation.rotate(facing).get2DDataValue());
            }
            if (NativeVehicleCanopies.block(cell.state)) NativeVehicleCanopies.translate(cell, tile, target, rotation);
            if (NativeVehiclePipez.supports(cell.state) && rotation != Rotation.NONE) NativeVehiclePipez.rotate(tile, rotation);
            if (NativeVehicleMechanisms.block(cell.state)) NativeVehicleMechanisms.translate(cell, tile, target, rotation);
            if (rotation != Rotation.NONE && tile.contains("PortFaces", Tag.TAG_INT_ARRAY)) {
                var old = tile.getIntArray("PortFaces");
                if (old.length != 6) throw new IllegalArgumentException("Invalid vehicle port face bank");
                var faces = new int[6];
                for (var side : Direction.values()) faces[rotation.rotate(side).get3DDataValue()] = old[side.get3DDataValue()];
                tile.putIntArray("PortFaces", faces);
            }
        }
        return new NativeRawCell(target, state, tile, LIMITS.tileBytes());
    }

    private static BlockState rotateState(BlockState state, Rotation rotation) {
        if (NativeVehiclePipez.supports(state)) return NativeVehiclePipez.rotate(state, rotation);
        if (NativeGlassDisplay.isFlat(state)) return NativeGlassDisplay.rotate(state, rotation);
        if (NativeVehicleMechanisms.block(state)) return NativeVehicleMechanisms.rotate(state, rotation);
        if (NativeVehicleCanopies.block(state)) {
            var facing = com.vandorlabs.neoforge.canopy.NativeCanopyBlock.FACING;
            return state.setValue(facing, rotation.rotate(state.getValue(facing)));
        }
        if (NativeVehicleRftoolsCell.supports(state)) return NativeVehicleRftoolsCell.rotate(state, rotation);
        if (state.getBlock() instanceof NativeBuilderCoreBlock) {
            return state.setValue(NativeBuilderCoreBlock.FACING, rotation.rotate(state.getValue(NativeBuilderCoreBlock.FACING)));
        }
        if (state.getBlock() instanceof NativeObserverCoreBlock) {
            return state.setValue(NativeObserverCoreBlock.FACING, rotation.rotate(state.getValue(NativeObserverCoreBlock.FACING)));
        }
        var rotated = NativeIndustrialRenewal.rotate(state, rotation);
        if (state.getBlock() instanceof NativeCredentialReaderBlock reader
            && reader.supportDirection(state).getAxis().isVertical()) {
            var old = Direction.from2DDataValue(state.getValue(NativeMountedSwitchBlock.ROTATION));
            return rotated.setValue(NativeMountedSwitchBlock.ROTATION, rotation.rotate(old).get2DDataValue());
        }
        return rotated;
    }

    private static void requireCoordinates(BlockPos p, CompoundTag raw) {
        if (!raw.contains("x", Tag.TAG_INT) || !raw.contains("y", Tag.TAG_INT) || !raw.contains("z", Tag.TAG_INT)
            || raw.getInt("x") != p.getX() || raw.getInt("y") != p.getY() || raw.getInt("z") != p.getZ()) {
            throw new IllegalArgumentException("Vehicle tile coordinates differ from its cell");
        }
    }

    private NativeVehicleStructure() {}
}
