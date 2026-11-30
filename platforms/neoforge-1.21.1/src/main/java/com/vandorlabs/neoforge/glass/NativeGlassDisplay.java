package com.vandorlabs.neoforge.glass;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.neoforge.ModernHousingTags;
import com.vandorlabs.neoforge.fluid.NativeFluidSlots;
import com.vandorlabs.neoforge.shape.NativeDiagonalWallBlock;
import com.vandorlabs.neoforge.shape.NativeDiagonalWallGeometry;
import com.vandorlabs.neoforge.shape.NativeDiagonalWallTopology;
import com.vandorlabs.neoforge.shape.NativeWallEntity;
import com.vandorlabs.neoforge.shape.NativeWallGeometry;
import com.vandorlabs.neoforge.vehicle.NativeVehicleReserves;
import com.vandorlabs.neoforge.vehicle.NativeVehicleTransfer;
import com.vandorlabs.persistence.PanelGlassSettings;
import com.vandorlabs.persistence.WallSettings;
import com.vandorlabs.render.PanelDepthPolicy;
import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.screen.SpeedAutopilotPanel;
import com.vandorlabs.screen.VehicleStatusLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** The same two outward-facing pane surfaces drive drawing and authoritative picks. */
public final class NativeGlassDisplay {
    private static final ResourceLocation DIAGONAL = ResourceLocation.parse("vandorlabs:programmable_diagonal_glass");

    public record Panel(BlockPos pos, int choice, int tint, Direction facing, int depth, boolean diagonal,
                        boolean inverted, int span, boolean framed) {
        public double[][] faces() {
            if (!diagonal) return GlassVehicleDisplay.flatFaces(framed);
            return span == 0 ? GlassVehicleDisplay.wideHalfFaces(inverted, framed)
                    : GlassVehicleDisplay.diagonalFaces(inverted, span, framed);
        }

        public double[] frame(Vec3 point) {
            Vec3 local = point.subtract(Vec3.atLowerCornerOf(pos));
            double x = local.x, y = local.y * 16, z = local.z;
            return switch (facing) {
                case NORTH -> new double[]{x * 16, y, z * 16 - depth};
                case EAST -> new double[]{z * 16, y, (1 - x) * 16 - depth};
                case SOUTH -> new double[]{(1 - x) * 16, y, (1 - z) * 16 - depth};
                case WEST -> new double[]{(1 - z) * 16, y, x * 16 - depth};
                default -> throw new IllegalStateException("Glass panel requires horizontal facing");
            };
        }

        public int action(Vec3 start, Vec3 end) {
            if (!VehicleInstrument.interactive(choice)) return -1;
            var hit = hit(start, end);
            if (hit == null) return -1;
            return choice == VehicleInstrument.AUTOPILOT.choice
                    ? SpeedAutopilotPanel.action(GlassVehicleDisplay.HEIGHT, hit[0], hit[1])
                    : VehicleStatusLayout.forHeight(GlassVehicleDisplay.HEIGHT).target(hit[0], hit[1]);
        }

        public int navigationAction(Vec3 start, Vec3 end) {
            if (choice != NativeGlassNavigation.CHOICE) return 0;
            var hit = hit(start, end);
            return hit == null ? 0 : NativeGlassNavigation.canvas(this).action(hit[0] / 128, hit[1] / GlassVehicleDisplay.HEIGHT);
        }

        private double[] hit(Vec3 start, Vec3 end) {
            double[][] faces = faces();
            double[] a = frame(start), b = frame(end);
            var front = GlassVehicleDisplay.hit(faces[0], a, b);
            var back = GlassVehicleDisplay.hit(faces[1], GlassVehicleDisplay.turned(a), GlassVehicleDisplay.turned(b));
            return front == null ? back : back == null || front[2] <= back[2] ? front : back;
        }
    }

    public static int sanitize(int choice) {
        return GlassVehicleDisplay.clamp(choice);
    }

    public static void writeChoice(CompoundTag tag, int choice) {
        if (sanitize(choice) != 0) tag.putInt(GlassVehicleDisplay.TAG, choice);
        else tag.remove(GlassVehicleDisplay.TAG);
    }

    public static boolean isFlat(BlockState state) {
        return state.getBlock() instanceof NativeGlassBlock && !(state.getBlock() instanceof NativeCornerGlassBlock);
    }

    public static boolean isDiagonal(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(DIAGONAL);
    }

    public static boolean block(BlockState state) { return isFlat(state) || isDiagonal(state); }

    public static boolean carries(BlockEntity owner) {
        if (owner instanceof NativeGlassEntity glass && isFlat(glass.getBlockState())) {
            return glass.available() && glass.visual().contact() == null && !glass.containedFluids().occupied(0)
                    && !glass.containedFluids().occupied(1);
        }
        return owner instanceof NativeWallEntity wall && isDiagonal(wall.getBlockState())
                && !wall.isRemoved() && diagonalSupported(wall.wallAppearance().geometry(), 0)
                && !wall.containedFluids().occupied(0) && !wall.containedFluids().occupied(1);
    }

    private static WallSettings wall(CompoundTag tag) { return WallSettings.read(new ModernHousingTags(tag)); }

    public static void requireSnapshot(BlockState state, CompoundTag raw) {
        if (raw == null || state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED)
                || raw.getBoolean("Waterlogged") || raw.getCompound(NativeFluidSlots.KEY).contains("Side0")
                || raw.getCompound(NativeFluidSlots.KEY).contains("Side1")) {
            throw new IllegalArgumentException("Moving Glass requires a dry installed pane");
        }
        if (isDiagonal(state)) {
            var settings = wall(raw);
            if (settings.halfHeight || settings.fill != 0 || settings.join > 1)
                throw new IllegalArgumentException("Moving Diagonal Glass needs a straight full-height pane");
        }
    }

    public static NativeDiagonalWallGeometry.Geometry diagonalGeometry(BlockState state, CompoundTag tag) {
        if (!isDiagonal(state)) return null;
        var settings = wall(tag);
        return NativeDiagonalWallGeometry.build(NativeDiagonalWallTopology.initial(state, settings.fullWidth ? 1 : 0));
    }

    public static Panel fromSnapshot(BlockPos pos, BlockState state, CompoundTag tag) {
        int choice = sanitize(tag.getInt(GlassVehicleDisplay.TAG));
        if (choice == 0) return null;
        if (isFlat(state)) {
            var glass = NativeGlassSettings.read(tag).glass();
            return new Panel(pos,choice,glass.tint,NativeGlassService.canonicalFacing(state),
                    PanelDepthPolicy.offset(state.getValue(NativeGlassBlock.DEPTH)),false,false,0,glass.framed);
        }
        if (!isDiagonal(state)) return null;
        var settings = wall(tag);
        if (settings.halfHeight || settings.fill != 0 || settings.join > 1) return null;
        var glass = PanelGlassSettings.read(new ModernHousingTags(tag),
                value -> value == -1 || ModernFinishCatalog.validChoice(value) ? value : -1);
        return new Panel(pos,choice,glass.tint,state.getValue(NativeDiagonalWallBlock.FACING),0,
                true,state.getValue(NativeDiagonalWallBlock.INVERTED),settings.fullWidth?16:8,glass.framed);
    }

    public static BlockState rotate(BlockState state, Rotation rotation) {
        Direction rotated = rotation.rotate(NativeGlassService.canonicalFacing(state));
        boolean x = rotated.getAxis() == Direction.Axis.X;
        Direction canonical = x ? Direction.EAST : Direction.NORTH;
        int depth = state.getValue(NativeGlassBlock.DEPTH);
        if (rotated != canonical && depth != 0) depth = 3 - depth;
        return state.setValue(NativeGlassBlock.ROTATED, x).setValue(NativeGlassBlock.DEPTH, depth);
    }

    public static boolean diagonalSupported(NativeWallGeometry geometry, int choice) {
        if (!(geometry instanceof NativeDiagonalWallGeometry.Geometry diagonal)) return false;
        var pose = diagonal.pose();
        return (pose.mode() != 2 || choice == NativeGlassNavigation.CHOICE) && pose.fill() == 0 && pose.join() == null;
    }

    public static Panel live(BlockEntity tile) {
        if (tile instanceof NativeGlassEntity glass && isFlat(glass.getBlockState()) && glass.available()) {
            var visual = glass.visual();
            var settings = visual.settings();
            if (settings.vehicleDisplay() == 0 || visual.contact() != null) return null;
            return new Panel(glass.getBlockPos(), settings.vehicleDisplay(), settings.glass().tint, visual.facing(),
                    PanelDepthPolicy.offset(visual.pose().depth), false, false, 0, settings.glass().framed);
        }
        if (tile instanceof NativeWallEntity wall && wall.vehicleDisplay() != 0 && isDiagonal(wall.getBlockState())
                && wall.wallAppearance().geometry() instanceof NativeDiagonalWallGeometry.Geometry diagonal && diagonalSupported(diagonal, wall.vehicleDisplay())) {
            var pose = diagonal.pose();
            var glass = wall.panelGlassSettings();
            return new Panel(wall.getBlockPos(), wall.vehicleDisplay(), glass.tint, pose.facing(), 0,
                    true, pose.inverted(), pose.mode() == 2 ? 0 : pose.mode() == 1 ? 16 : 8, glass.framed);
        }
        return null;
    }

    public static boolean use(Level world, BlockPos pos, Player actor) {
        if (actor.isShiftKeyDown()) return false;
        var owner = world.getBlockEntity(pos);
        var panel = live(owner);
        if (panel == null) return false;
        Vec3 start = actor.getEyePosition();
        Vec3 end = start.add(actor.getLookAngle().scale(Math.min(8, actor.blockInteractionRange())));
        if (panel.choice() == NativeGlassNavigation.CHOICE) {
            int action = panel.navigationAction(start, end);
            return action != 0 && NativeGlassNavigation.use(actor, owner, action);
        }
        if (panel.choice() != VehicleInstrument.STATUS.choice) return false;
        int mode = panel.action(start, end);
        if (mode < 0) return false;
        if (mode == VehicleStatusLayout.TAXI && actor instanceof ServerPlayer player && world.mayInteract(actor, pos)) {
            var connected = new NativeVehicleReserves();
            connected.parked(world, pos);
            if (connected.controller() != null) NativeVehicleTransfer.assemble(player, connected.controller());
        }
        return true;
    }

    private NativeGlassDisplay() {}
}
