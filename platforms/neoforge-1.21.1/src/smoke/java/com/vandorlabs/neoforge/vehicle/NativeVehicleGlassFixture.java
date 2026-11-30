package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.glass.NativeGlassBlock;
import com.vandorlabs.neoforge.glass.NativeGlassDisplay;
import com.vandorlabs.neoforge.glass.NativeGlassEntity;
import com.vandorlabs.neoforge.glass.NativeGlassRegistrations;
import com.vandorlabs.neoforge.shape.NativeDiagonalWallBlock;
import com.vandorlabs.neoforge.shape.NativeWallEntity;
import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.screen.VehicleStatusLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

final class NativeVehicleGlassFixture {
    private final ServerLevel world;
    private final BlockPos root, flat, diagonal;

    NativeVehicleGlassFixture(ServerLevel world, BlockPos root) {
        this.world = world;
        this.root = root;
        flat = root.west();
        diagonal = flat.west();
        world.setBlock(flat, NativeGlassRegistrations.BLOCK.get().defaultBlockState()
                .setValue(NativeGlassBlock.DEPTH, 1), Block.UPDATE_ALL);
        var pane = (NativeGlassEntity) world.getBlockEntity(flat);
        need(pane.configure(pane.settings().withVehicleDisplay(VehicleInstrument.STATUS.choice),
                pane.getBlockState().getValue(NativeGlassBlock.SIZE)), "set flat panel");

        world.setBlock(diagonal, VandorLabsBootstrap.PROGRAMMABLE_DIAGONAL_GLASS.get().defaultBlockState()
                .setValue(NativeDiagonalWallBlock.INVERTED, true), Block.UPDATE_ALL);
        var slope = (NativeWallEntity) world.getBlockEntity(diagonal);
        need(slope.configureVehicleDisplay(VehicleInstrument.STATUS.choice), "set diagonal panel");
    }

    void assemble(ServerPlayer player) {
        var panel = NativeGlassDisplay.live(world.getBlockEntity(flat));
        need(panel != null, "installed flat panel");
        aim(player, panel, 0, VehicleStatusLayout.TAXI, null);
        clickPlaced(player, flat, "parked front Taxi click");
    }

    void carried(NativeGroundVehicle craft, ServerPlayer player) {
        for (BlockPos source : new BlockPos[]{flat, diagonal}) {
            BlockPos local = source.subtract(root);
            var cell = cell(craft, local);
            need(cell != null && world.getBlockState(source).isAir(), "single carried glazing owner");
            var panel = NativeGlassDisplay.fromSnapshot(local, cell.state, cell.tile());
            need(panel != null, "preserved carried display at " + local);
            for (int side = 0; side < 2; side++) {
                aim(player, panel, side, VehicleStatusLayout.PARK, craft);
                need(local.equals(craft.hit(player)), "carried hull hits " + local + " side " + side
                        + " instead of " + craft.hit(player));
                need(craft.pointsAtMountedControl(player), "carried status ray resolves side " + side + " of " + local);
            }
        }
    }

    void park(NativeGroundVehicle craft, ServerPlayer actor) {
        var cell = cell(craft, diagonal.subtract(root));
        var panel = NativeGlassDisplay.fromSnapshot(cell.pos, cell.state, cell.tile());
        aim(actor, panel, 1, VehicleStatusLayout.PARK, craft);
        need(craft.interact(actor, InteractionHand.MAIN_HAND).consumesAction(), "back diagonal Park click");
    }

    void parked(BlockPos destination, ServerPlayer player) {
        for (BlockPos source : new BlockPos[]{flat, diagonal}) {
            var pos = destination.offset(source.subtract(root).rotate(Rotation.CLOCKWISE_90));
            var panel = NativeGlassDisplay.live(world.getBlockEntity(pos));
            need(panel != null && panel.choice() == VehicleInstrument.STATUS.choice && panel.facing() == Direction.EAST,
                    "quarter-turn restores panel facing and choice " + pos);
            for (int side = 0; side < 2; side++) {
                aim(player, panel, side, VehicleStatusLayout.PARK, null);
                clickPlaced(player, pos, "restored parked button hit side " + side + " at " + pos);
            }
        }
    }

    private void clickPlaced(ServerPlayer player, BlockPos pos, String check) {
        var eye = player.getEyePosition();
        var end = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
        var hit = world.clip(new net.minecraft.world.level.ClipContext(eye, end,
                net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        need(hit.getBlockPos().equals(pos), check + " physical hit " + hit.getBlockPos());
        need(world.getBlockState(pos).useWithoutItem(world, player, hit).consumesAction(), check);
    }

    private static com.vandorlabs.neoforge.transfer.NativeRawCell cell(NativeGroundVehicle craft, BlockPos pos) {
        return craft.snapshot().cells().stream().filter(cell -> cell.pos.equals(pos)).findFirst().orElseThrow();
    }

    private static void aim(ServerPlayer player, NativeGlassDisplay.Panel panel, int side, int button, NativeGroundVehicle craft) {
        var layout = VehicleStatusLayout.forHeight(GlassVehicleDisplay.HEIGHT);
        double u = layout.centerX(button) / 128D, v = layout.centerY(button) / 128D;
        double[] face = panel.faces()[side];
        double x = face[1] + (face[0] - face[1]) * u;
        double y = face[4] + (face[2] - face[4]) * v;
        double z = face[5] + (face[3] - face[5]) * v;
        var hit = point(panel, side, x, y, z, craft);
        var eye = point(panel, side, x, y, z - 22, craft);
        var direction = hit.subtract(eye).normalize();
        player.setPos(eye.x, eye.y - player.getEyeHeight(), eye.z);
        player.setYRot((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));
        player.setXRot((float) Math.toDegrees(Math.asin(-direction.y)));
    }

    private static Vec3 point(NativeGlassDisplay.Panel panel, int side, double x, double y, double z, NativeGroundVehicle craft) {
        if (side == 1) {
            x = 16 - x;
            z = 16 - z;
        }
        z += panel.depth();
        var local = switch (panel.facing()) {
            case NORTH -> new Vec3(x, y, z);
            case EAST -> new Vec3(16 - z, y, x);
            case SOUTH -> new Vec3(16 - x, y, 16 - z);
            case WEST -> new Vec3(z, y, 16 - x);
            default -> throw new IllegalArgumentException("Expected horizontal pane");
        };
        var cell = local.scale(1 / 16D).add(Vec3.atLowerCornerOf(panel.pos()));
        return craft == null ? cell : craft.position().add(craft.rotateLocalDirection(
                cell.add(-.5, 0, -.5), craft.getYRot(), craft.hullPitch()));
    }

    private static void need(boolean ok, String message) {
        if (!ok) throw new AssertionError("Vehicle glass " + message);
    }
}
