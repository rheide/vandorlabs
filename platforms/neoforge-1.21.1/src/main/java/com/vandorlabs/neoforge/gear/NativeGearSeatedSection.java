package com.vandorlabs.neoforge.gear;

import com.vandorlabs.gear.core.GearTopology;
import com.vandorlabs.neoforge.ramp.NativeRampHeldOwners;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** A native Extender strut temporarily owned by the Large Door part occupying the same cell. */
public final class NativeGearSeatedSection {
    private static final ThreadLocal<SeatWrite> SEATING = new ThreadLocal<>();

    private static final class SeatWrite {
        final ServerLevel world;
        final BlockPos pos;
        final BlockState destination;
        boolean used;

        SeatWrite(ServerLevel world, BlockPos pos, BlockState destination) {
            this.world = world;
            this.pos = pos;
            this.destination = destination;
        }
    }

    private final NativeGearSnapshot.Cell source;
    private final BlockPos root;
    private final UUID identity;

    private NativeGearSeatedSection(NativeGearSnapshot.Cell source, BlockPos root, UUID identity) {
        this.source = source;
        this.root = root;
        this.identity = identity;
    }

    private static NativeGearEntity candidate(Level level, BlockPos pos, Direction.Axis normal) {
        var section = NativeGearFormation.at(level, pos);
        if (section == null || section.inert() || section.definition().kind != NativeGearDefinition.Kind.EXTENDER
                || section.mount().getAxis() != normal) return null;
        var arm = section.controllerEntity();
        if (arm == null || arm.inert() || !arm.controller() || arm.progress() != 0 || arm.target()
                || !arm.interiorSection(pos) || !arm.members().contains(pos)) return null;
        if (level instanceof ServerLevel && (!arm.authority() || !arm.completeMembers() || NativeGearJournal.busy(arm)
                || NativeRampHeldOwners.blocked(level, arm.getBlockPos()))) return null;
        var volume = new AABB(pos).deflate(1e-7);
        return arm.collisionBoxes().stream().noneMatch(volume::intersects) ? arm : null;
    }

    public static boolean canSeat(Level level, BlockPos pos, Direction.Axis normal) {
        return candidate(level, pos, normal) != null;
    }

    public static NativeGearSeatedSection capture(ServerLevel level, BlockPos pos, Direction.Axis normal) {
        var arm = candidate(level, pos, normal);
        if (arm == null) throw new IllegalArgumentException("Retract the Extender before placing the Large Door");
        var source = NativeGearSnapshot.capture(level, pos, true);
        return new NativeGearSeatedSection(new NativeGearSnapshot.Cell(pos, source.state, source.tile(), true),
                arm.getBlockPos(), arm.identity());
    }

    static boolean seating(Level world, BlockPos pos, BlockState destination) {
        var write = SEATING.get();
        return write != null && write.world == world && write.pos.equals(pos) && write.destination == destination;
    }

    static boolean allowReplacement(Level world, BlockPos pos, BlockState destination) {
        if (!seating(world, pos, destination)) return false;
        var write = SEATING.get();
        if (write.used) return false;
        write.used = true;
        return true;
    }

    public boolean placeDoor(ServerLevel level, BlockState destination, BooleanSupplier placement) {
        if (!level.getServer().isSameThread() || SEATING.get() != null
                || !(destination.getBlock() instanceof com.vandorlabs.neoforge.door.NativeLargeDoorBlock)
                || !NativeGearSnapshot.matches(level, source) || NativeRampHeldOwners.blocked(level, source.pos)) return false;
        SEATING.set(new SeatWrite(level, source.pos, destination));
        try {
            return placement.getAsBoolean();
        } finally {
            SEATING.remove();
        }
    }

    public BlockState state() { return source.state; }

    public boolean belongsTo(NativeGearEntity arm) {
        return root.equals(arm.getBlockPos()) && identity.equals(arm.identity());
    }

    public void updateController(ServerLevel level, boolean seated) {
        var arm = NativeGearFormation.at(level, root);
        if (arm != null && belongsTo(arm)) arm.noteDoorSection(source.pos, seated);
    }

    public void restoreTile(ServerLevel level) {
        if (level.getBlockState(source.pos) != source.state) throw new IllegalStateException("Missing restored Extender state");
        var tile = NativeGearSnapshot.stage(level, source, true);
        level.removeBlockEntity(source.pos);
        level.setBlockEntity(tile);
        tile.setChanged();
        if (!NativeGearSnapshot.matches(level, source)) throw new IllegalStateException("Restored Extender section lost its saved data");
        updateController(level, false);
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.putLong("Root", root.asLong());
        tag.putUUID("Arm", identity);
        tag.put("Section", source.write());
        return tag;
    }

    public static NativeGearSeatedSection read(HolderLookup.Provider registries, BlockPos door, CompoundTag tag) {
        if (!tag.getAllKeys().equals(Set.of("Root", "Arm", "Section")) || !tag.contains("Root", Tag.TAG_LONG)
                || !tag.hasUUID("Arm") || !tag.contains("Section", Tag.TAG_COMPOUND))
            throw new IllegalArgumentException("Malformed seated Extender section");
        var root = BlockPos.of(tag.getLong("Root"));
        var cell = NativeGearSnapshot.read(registries, tag.getCompound("Section"), root);
        if (!cell.section || !cell.pos.equals(door) || root.equals(door)
                || !(NativeGearSnapshot.stage(registries, cell, true) instanceof NativeGearEntity tile)
                || tile.definition().kind != NativeGearDefinition.Kind.EXTENDER || tile.inert()
                || !root.equals(tile.owner()) || tile.controller() || tile.payload() != null || tile.hasStoredSections()) {
            throw new IllegalArgumentException("Invalid seated Extender section owner");
        }
        var direction = tile.mount();
        int step = (door.getX() - root.getX()) * direction.getStepX() + (door.getY() - root.getY()) * direction.getStepY()
                + (door.getZ() - root.getZ()) * direction.getStepZ();
        if (step < 1 || step >= GearTopology.MAX_COLUMN_HEIGHT - 1)
            throw new IllegalArgumentException("Seated Extender outside its column");
        return new NativeGearSeatedSection(cell, root, tag.getUUID("Arm"));
    }
}
