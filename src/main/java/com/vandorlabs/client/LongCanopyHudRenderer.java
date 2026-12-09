package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockPilotSeat;
import com.vandorlabs.canopy.CanopyMesh;
import com.vandorlabs.cockpit.CockpitData;
import com.vandorlabs.entity.EntityChairSeat;
import com.vandorlabs.screen.PilotHudFace;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.tiles.TileEntityCanopy;
import com.vandorlabs.tiles.TileEntityCockpit;
import com.vandorlabs.vehicle.EntityGroundVehicle;
import com.vandorlabs.vehicle.VehiclePose;
import com.vandorlabs.vehicle.VehicleSeats;
import com.vandorlabs.vehicle.VehicleStatus;
import com.vandorlabs.vehicle.VehicleWorld;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

/** The point of view at the Pilot Seat sees an upright virtual image near the nose of the windshield. */
final class LongCanopyHudRenderer {
    private static final double LARGE_SCALE = .0042;
    private static final double NOSE_CLEARANCE = .18;
    private static final double SIGHTLINE_DROP = .065;
    private static final int OUTLINE = 0xff020904;
    private static final int GREEN = 0xff42ff7e;

    static boolean draw(TileEntityCanopy tile, List<CanopyMesh.Face> faces, float partial, double progress) {
        if (!"long_canopy".equals(tile.block().kind) || tile.large.mount>=2 || faces.isEmpty()) return false;
        VehicleInstrument instrument = VehicleInstrument.forChoice(tile.large.material);
        if (instrument == null || !instrument.isHud()) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.gameSettings.thirdPersonView != 0 || mc.getRenderViewEntity() != mc.player) return false;
        Entity mount = mc.player.getRidingEntity();
        EntityGroundVehicle craft = null;
        BlockPos seat;
        if (tile.getWorld() instanceof VehicleWorld) {
            craft = ((VehicleWorld) tile.getWorld()).craft;
            if (craft == null || mount != craft || craft.structure == null || craft.getControllingPassenger() != mc.player
                    || craft.walkingInCabin(mc.player)) return false;
            seat = craft.seatForPassenger(mc.player);
            if (craft.articulation.active() && craft.articulation.bodyAt(seat) != craft.articulation.bodyAt(tile.getPos())) return false;
        } else {
            if (!(mount instanceof EntityChairSeat)) return false;
            seat = ((EntityChairSeat) mount).getChairPos();
            if (seat == null || !(tile.getWorld().getBlockState(seat).getBlock() instanceof BlockPilotSeat)) return false;
        }
        if (seat == null || seat.distanceSq(tile.getPos()) > 100) return false;
        Vec3d eye = pilotEye(tile, seat, mc.player, partial);
        EnumFacing facing = tile.facing();
        EnumFacing inverse = facing.getAxis() == EnumFacing.Axis.X ? facing.getOpposite() : facing;
        eye = CanopyMesh.rotate(eye.subtract(new Vec3d(tile.getPos())), inverse);
        double left = Double.POSITIVE_INFINITY, right = Double.NEGATIVE_INFINITY, front = Double.POSITIVE_INFINITY;
        double rear = Double.NEGATIVE_INFINITY;
        for (CanopyMesh.Face face : progress > .001 ? tile.baseFaces() : faces) {
            if (face.sideGlass || face.display != instrument) continue;
            for (Vec3d vertex : face.vertices) {
                left = Math.min(left, vertex.x);
                right = Math.max(right, vertex.x);
                front = Math.min(front, vertex.z);
                rear = Math.max(rear, vertex.z);
            }
        }
        if (eye.x < left || eye.x > right || eye.z < front + .45 || eye.z > rear + .65
                || eye.y < -.65 || eye.y > 1.2) return false;
        // Keep the pilot presentation out of the shadow map and turn it off as the windscreen opens.
        if (progress > .001 || VehicleRenderPass.shadow()) return true;

        double panelZ = front + NOSE_CLEARANCE;
        double distance = eye.z - panelZ;
        double unit = Math.min(distance * LARGE_SCALE, Math.min(eye.x - left, right - eye.x) / 70);
        if (instrument == VehicleInstrument.HUD) unit *= .5;
        if (unit < .0005) return true;
        Vec3d center = new Vec3d(eye.x, eye.y - distance * SIGHTLINE_DROP, panelZ);
        double pitch = 0, bank = 0, heading = facing.getHorizontalAngle() + 180, speed = 0;
        double altitude = tile.getPos().getY();
        if (craft == null) {
            net.minecraft.tileentity.TileEntity controller = VehicleStatus.controller(tile.getWorld(), tile.getPos());
            if (controller != null) altitude = controller.getPos().getY();
        } else {
            VehiclePose pose = craft.visualPose(partial);
            pitch = pose.pitch;
            bank = pose.bank;
            heading = craft.structure.facing.getHorizontalAngle() + 180 + pose.yaw;
            altitude = craft.flightAltitude();
            speed = Math.abs(craft.driveSpeed) * 72;
        }
        render(center, facing, unit, pitch, bank, heading, altitude, speed,VehicleInstrument.gold(tile.large.material)?0xffffd875:GREEN);
        return true;
    }

    private static Vec3d pilotEye(TileEntityCanopy tile, BlockPos seat, Entity pilot, float partial) {
        double height = VehicleSeats.height(tile.getWorld(), seat);
        Vec3d cushion = new Vec3d(.5, 0, .5);
        if (tile.getWorld().getTileEntity(seat) instanceof TileEntityCockpit) {
            TileEntityCockpit cockpit = (TileEntityCockpit) tile.getWorld().getTileEntity(seat);
            Vec3d at = cockpit.seatLocation(partial);
            if (at != null) cushion = CockpitData.rotate(at, cockpit.facing());
        }
        return new Vec3d(seat.getX() + cushion.x,
                seat.getY() + height + .35 - EntityChairSeat.RIDER_PELVIS_OFFSET + pilot.getYOffset() + pilot.getEyeHeight(),
                seat.getZ() + cushion.z);
    }

    private static void render(Vec3d center, EnumFacing facing, double scale,
                               double pitch, double bank, double heading, double altitude, double speed,int ink) {
        Vec3d origin = CanopyMesh.rotate(center, facing);
        int x = facing.getFrontOffsetX(), z = facing.getFrontOffsetZ();
        RedstoneScreenRenderer.bindWhite();
        GlStateManager.disableCull();
        try {
            BufferBuilder buffer = Tessellator.getInstance().getBuffer();
            buffer.begin(GL11.GL_QUADS, BlockSurfaceFormat.get());
            PilotHudFace.draw((x1,y1,x2,y2,width) -> stroke(buffer, origin, x, z, scale, x1, y1, x2, y2, width + 2.4, OUTLINE),
                    pitch, bank, heading, altitude, speed);
            Tessellator.getInstance().draw();

            // Keep one depth silhouette for shader composites, including where the HUD covers sky.
            // The inner colour remains depth-tested and leaves the keyline's depth intact.
            GlStateManager.depthMask(false);
            GlStateManager.enablePolygonOffset();
            GlStateManager.doPolygonOffset(-1, -1);
            buffer.begin(GL11.GL_QUADS, BlockSurfaceFormat.get());
            PilotHudFace.draw((x1,y1,x2,y2,width) -> stroke(buffer, origin, x, z, scale, x1, y1, x2, y2, width, ink),
                    pitch, bank, heading, altitude, speed);
            Tessellator.getInstance().draw();
        } finally {
            GlStateManager.doPolygonOffset(0, 0);
            GlStateManager.disablePolygonOffset();
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
        }
    }

    private static void stroke(BufferBuilder out, Vec3d center, int forwardX, int forwardZ, double size,
                               double x1, double y1, double x2, double y2, double width, int color) {
        double perpendicular = .5 * width / Math.hypot(x2 - x1, y2 - y1);
        double nx = (y2 - y1) * perpendicular, ny = (x1 - x2) * perpendicular;
        vertex(out, center, forwardX, forwardZ, size, x1 + nx, y1 + ny, color);
        vertex(out, center, forwardX, forwardZ, size, x2 + nx, y2 + ny, color);
        vertex(out, center, forwardX, forwardZ, size, x2 - nx, y2 - ny, color);
        vertex(out, center, forwardX, forwardZ, size, x1 - nx, y1 - ny, color);
    }

    private static void vertex(BufferBuilder out, Vec3d center, int forwardX, int forwardZ, double size,
                               double x, double y, int color) {
        out.pos(center.x - forwardZ * size * x, center.y - size * y,
                center.z + forwardX * size * x).color(color >> 16 & 255, color >> 8 & 255, color & 255, 255)
                .tex(.5, .5).lightmap(240, 240).normal(-forwardX, 0, -forwardZ).endVertex();
    }

    private LongCanopyHudRenderer() {}
}
