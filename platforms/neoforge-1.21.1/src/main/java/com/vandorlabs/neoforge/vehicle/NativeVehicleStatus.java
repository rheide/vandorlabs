package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.ModernHousingTags;
import com.vandorlabs.neoforge.screen.NativeDisplayArmBlock;
import com.vandorlabs.neoforge.screen.NativeDisplayArmData;
import com.vandorlabs.neoforge.screen.NativeScreenBlock;
import com.vandorlabs.neoforge.screen.NativeScreenCatalog;
import com.vandorlabs.neoforge.screen.NativeScreenControls;
import com.vandorlabs.neoforge.screen.NativeScreenSettings;
import com.vandorlabs.neoforge.screen.NativeScreenSplitRows;
import com.vandorlabs.neoforge.screen.NativeYokeScreenBlock;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.persistence.FrameSettings;
import com.vandorlabs.persistence.SaveSchema;
import com.vandorlabs.screen.ScreenControlLayout;
import com.vandorlabs.screen.ScreenFamily;
import com.vandorlabs.screen.SpeedAutopilotPanel;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.screen.VehicleStatusLayout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** One surface geometry and button grid for both native input dispatch and drawing. */
public final class NativeVehicleStatus {
    public static final int SURFACE = -3;

    public record Panel(BlockPos pos, int facing, ScreenControlLayout.Projection projection, int choice) {
        int action(Vec3 from, Vec3 to) {
            Vec3 base = Vec3.atLowerCornerOf(pos).add(-.5, 0, -.5);
            return panelAction(choice, projection, from.subtract(base), to.subtract(base));
        }
    }

    private static int panelAction(int choice, ScreenControlLayout.Projection projection, Vec3 start, Vec3 end) {
        var sample = projection.sample(start.x, start.y, start.z, end.x, end.y, end.z);
        return choice == VehicleInstrument.AUTOPILOT.choice
                ? SpeedAutopilotPanel.action(projection.height, sample.column, sample.line)
                : VehicleStatusLayout.forHeight(projection.height).target(sample.column, sample.line);
    }

    public static int parkedAction(int top, int bottom, ScreenControlLayout.Projection projection, Vec3 start, Vec3 end) {
        if (top == SURFACE) {
            int action = panelAction(SURFACE, projection.half(true), start, end);
            if (action >= 0) return action;
        }
        return bottom == SURFACE ? panelAction(SURFACE, projection.half(false), start, end) : -1;
    }

    public static int parkedAction(ScreenControlLayout.Projection projection, Vec3 start, Vec3 end) {
        return panelAction(SURFACE, projection, start, end);
    }

    public static void assembleParked(ServerPlayer actor, BlockPos screen) {
        var connected = new NativeVehicleReserves();
        connected.parked(actor.serverLevel(), screen);
        if (connected.controller() != null) NativeVehicleTransfer.assemble(actor, connected.controller());
    }

    public static boolean supports(BlockState state) {
        return state.getBlock() instanceof NativeScreenBlock && !(state.getBlock() instanceof NativeYokeScreenBlock);
    }

    public static CompoundTag appearance(BlockState state, CompoundTag raw) {
        var result = new CompoundTag();
        var block = (NativeScreenBlock)state.getBlock();
        var settings = NativeScreenSettings.read(raw, NativeScreenCatalog.INSTANCE);
        settings.write(result);
        for (String key : List.of("DisplayActivation", "RedstoneChannels", "RedstoneInverted", "ChannelLevel",
                SaveSchema.Redstone.CHANNEL, SaveSchema.Redstone.SIGNAL)) result.remove(key);
        var frames=frames(raw);
        frames.write(new ModernHousingTags(result));
        if (block instanceof NativeDisplayArmBlock) NativeDisplayArmData.project(raw, state, result);
        for (int slot = 0; slot < 2; slot++) {
            String tag = slot == 0 ? "PrimarySurfaceTexture" : "SecondarySurfaceTexture";
            int selected = result.getInt(tag);
            String rows=slot==0?"RedstonePrimary":"RedstoneSecondary";
            if(block.family().supportsSlot(slot)&&raw.getCompound(rows).getBoolean("Enabled")){
                NativeVehicleMeters.project(raw,result,rows,block.family().standaloneControlRows(slot));
                result.putInt(tag,-2);
            } else if (selected < -1 && selected != VehicleInstrument.RESERVES.choice && !VehicleInstrument.flightFace(selected) && !selected(block.family(), settings, raw, slot)) result.putInt(tag, -1);
        }
        boolean armHalf = block instanceof NativeDisplayArmBlock && NativeDisplayArmData.read(raw).pose().half;
        if (NativeScreenSplitRows.supports(block.family(), armHalf) && NativeScreenSplitRows.hasRows(frames)) {
            for (int slot = NativeScreenSplitRows.TOP; slot < NativeScreenSplitRows.SLOTS; slot++) {
                if (NativeScreenSplitRows.publishes(frames, true, slot))
                    NativeVehicleMeters.project(raw, result, NativeScreenSplitRows.key(slot), NativeScreenControls.HALF_ROWS);
            }
        }
        return result;
    }

    static FrameSettings frames(CompoundTag raw) {
        var catalog = NativeScreenCatalog.INSTANCE;
        return FrameSettings.read(new ModernHousingTags(raw), catalog::validFrame, catalog::validFrameSurface,
                catalog::validSplitArtwork);
    }

    static boolean splitPanel(ScreenFamily family, FrameSettings frames, boolean armHalf) {
        return NativeScreenSplitRows.supports(family, armHalf) && (NativeScreenSplitRows.hasRows(frames)
                || VehicleInstrument.splitPanel(frames.split, frames.splitTop, frames.splitBottom));
    }

    private static boolean selected(ScreenFamily family, NativeScreenSettings settings, CompoundTag raw, int slot) {
        String key = slot == 0 ? "RedstonePrimary" : "RedstoneSecondary";
        if (!family.supportsSlot(slot) || raw.getCompound(key).getBoolean("Enabled")) return false;
        return VehicleInstrument.interactive(slot == 0 ? settings.primarySurface() : settings.secondarySurface());
    }

    public static List<Panel> panels(BlockPos pos, BlockState state, CompoundTag raw) {
        if (!supports(state)) return List.of();
        var block = (NativeScreenBlock)state.getBlock();
        var settings = NativeScreenSettings.read(raw, NativeScreenCatalog.INSTANCE);
        var data = settings.scalar();
        var shape = block.screenState(state);
        var arm = block instanceof NativeDisplayArmBlock ? NativeDisplayArmData.read(raw).geometry(state) : null;
        var frames = frames(raw);
        boolean split = splitPanel(block.family(), frames, arm != null && arm.settings.half);
        var result = new ArrayList<Panel>(split ? 3 : 2);
        for (int slot = 0; slot < 2; slot++) {
            if (!(slot == 0 && split) && !selected(block.family(), settings, raw, slot)) continue;
            var projection = arm == null ? ScreenControlLayout.of(block.family(), shape, slot, data.smallInput, data.wallPosition,
                    settings.ceilingMounted(), settings.ceilingPosition(), false, settings.shallowDiagonal()) : ScreenControlLayout.forArm(arm, slot);
            if (projection == null) continue;
            if (slot == 0 && split) {
                if (VehicleInstrument.interactive(frames.splitTop))
                    result.add(new Panel(pos, shape.facing, NativeScreenSplitRows.projection(projection, frames, NativeScreenSplitRows.TOP), frames.splitTop));
                if (VehicleInstrument.interactive(frames.splitBottom))
                    result.add(new Panel(pos, shape.facing, NativeScreenSplitRows.projection(projection, frames, NativeScreenSplitRows.BOTTOM), frames.splitBottom));
            } else {
                result.add(new Panel(pos, shape.facing, projection, slot == 0 ? settings.primarySurface() : settings.secondarySurface()));
            }
        }
        return List.copyOf(result);
    }

    static List<Panel> panels(NativeTransferSnapshot snapshot) {
        var result = new ArrayList<Panel>();
        for (var cell : snapshot.cells()) {
            if (supports(cell.state) && cell.hasTile()) result.addAll(panels(cell.pos, cell.state, cell.tile()));
        }
        return List.copyOf(result);
    }

    private NativeVehicleStatus() {}
}
