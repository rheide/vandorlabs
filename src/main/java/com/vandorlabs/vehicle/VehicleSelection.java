package com.vandorlabs.vehicle;

import com.vandorlabs.blocks.BlockPilotSeat;
import com.vandorlabs.blocks.BlockVandorDoor;
import com.vandorlabs.blocks.BlockProgrammableGlass;
import com.vandorlabs.blocks.BlockProgrammableDiagonalGlass;
import com.vandorlabs.blocks.GlassVehicleDisplayHit;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.*;
import net.minecraft.world.World;

/** Shared simulation-pose selection for validated craft interaction packets. */
public final class VehicleSelection {
    private VehicleSelection() {}
    public enum Action { SURFACE, BOARD, DOOR, CANOPY, SCREEN, CONTROLLER, COCKPIT, CHEST, COUPLER }

    public static final class Hit {
        public final VehicleStructure.Cell cell;
        public final RayTraceResult local;
        public final Action action;public final VehicleArmCouplers.Address capturedCoupler;
        public final double distanceSq;
        private Hit(VehicleStructure.Cell cell, RayTraceResult local, double distanceSq, World view) {
            this.cell = cell;
            this.local = local;
            this.distanceSq = distanceSq;
            VehicleArmCouplers.Address captured=null;
            if(VehicleArmCouplers.runtime()&&local.hitInfo instanceof com.vandorlabs.gear.ArmPayloadHarvest.Target){com.vandorlabs.gear.ArmPayloadHarvest.Target target=(com.vandorlabs.gear.ArmPayloadHarvest.Target)local.hitInfo;captured=VehicleArmCouplers.Address.payloadCell(target.root,target.cell);}
            capturedCoupler=captured;
            boolean glass=(cell.state.getBlock() instanceof BlockProgrammableGlass||cell.state.getBlock() instanceof BlockProgrammableDiagonalGlass)
                    &&GlassVehicleDisplayHit.navigation(view.getTileEntity(cell.pos));
            action = captured!=null?Action.COUPLER:cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockCockpit || cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockCockpitPeripheral ? Action.COCKPIT
                    : cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockVehicleController ? Action.CONTROLLER
                    : VehicleChests.supports(cell) ? Action.CHEST
                    : cell.state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler ? Action.COUPLER
                    : VehicleSeats.supports(cell.state) ? Action.BOARD
                    : cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockCanopy
                        &&com.vandorlabs.canopy.LargeCanopySettings.supportsDisplays(((com.vandorlabs.blocks.BlockCanopy)cell.state.getBlock()).kind) ? Action.CANOPY
                    : VehicleDoors.supports(cell.state.getBlock())
                    ? Action.DOOR : (glass || cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockNavigationTable || cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockVandorSwitch || cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockIndustrialLever || com.vandorlabs.blocks.RedstoneScreenInteractions.supports(cell.state.getBlock())) ? Action.SCREEN : Action.SURFACE;
        }
    }

    /** All captured cells participate, so a nearer wall occludes a seat or door. */
    public static Hit local(VehicleStructure structure, World view, Vec3d start, Vec3d end, double limitSq) {
        return local(structure,view,start,end,limitSq,null);
    }
    public static Hit local(VehicleStructure structure, World view, Vec3d start, Vec3d end, double limitSq,BlockPos riderSeat) {
        return local(structure,view,start,end,limitSq,riderSeat,null);
    }
    private static Hit local(VehicleStructure structure, World view, Vec3d start, Vec3d end, double limitSq,BlockPos riderSeat,EntityGroundVehicle craft) {
        if (structure == null || view == null || !finite(start) || !finite(end)
                || !Double.isFinite(limitSq) || limitSq < 0) return null;
        Hit nearest = null;
        java.util.Set<BlockPos> canopies=new java.util.HashSet<>();
        for (VehicleStructure.Cell cell : structure.cells) {
            // The occupied seat surrounds the pilot's eyes; its selection box must
            // not swallow clicks aimed at the canopy, doors or controls above it.
            if(riderSeat!=null && (cell.pos.equals(riderSeat) || cell.pos.equals(riderSeat.up()))
                    && VehicleSeats.supports(cell.state)
                    && !(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockCockpit))continue;
            VehicleStructure.Cell selected=cell;
            IBlockState state = view.getBlockState(cell.pos);
            if(state.getBlock() instanceof com.vandorlabs.blocks.BlockCanopy){
                com.vandorlabs.tiles.TileEntityCanopy tile=com.vandorlabs.tiles.TileEntityCanopy.at(view,cell.pos);
                if(tile==null)continue;tile=tile.owner();
                if(!tile.draws() || !canopies.add(tile.getPos()))continue;
                selected=structure.at(tile.getPos());if(selected==null)continue;state=view.getBlockState(selected.pos);
            }
            Vec3d rayStart=start,rayEnd=end;
            if(craft!=null&&craft.articulation.active()){rayStart=craft.articulation.inverse(start,selected.pos);rayEnd=craft.articulation.inverse(end,selected.pos);}
            // Wall traces only test boxes inside the cell grown by two blocks.
            if(state.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableWall && !near(selected.pos,rayStart,rayEnd,WALL_REACH))continue;
            RayTraceResult hit;
            try {
                hit = state.collisionRayTrace(view, selected.pos, rayStart, rayEnd);
            } catch (RuntimeException | LinkageError error) {
                VehicleCompatibility.warn(state.getBlock(), "selection", error);
                // Unknown blocks with unavailable selection callbacks retain bounded cell targeting.
                hit = new AxisAlignedBB(selected.pos).calculateIntercept(rayStart, rayEnd);
                if (hit != null) hit = new RayTraceResult(hit.hitVec, hit.sideHit, selected.pos);
            }
            if (hit == null || !finite(hit.hitVec)) continue;
            if(hit.hitInfo instanceof com.vandorlabs.gear.ArmPayloadHarvest.Target){com.vandorlabs.gear.ArmPayloadHarvest.Target captured=(com.vandorlabs.gear.ArmPayloadHarvest.Target)hit.hitInfo;net.minecraft.tileentity.TileEntity raw=view.getTileEntity(captured.root);if(raw instanceof com.vandorlabs.gear.GearTileEntity){com.vandorlabs.gear.ArmPayload payload=((com.vandorlabs.gear.GearTileEntity)raw).payload();VehicleStructure.Cell original=payload==null?null:payload.blocks.at(captured.cell);if(original==null||!(original.state.getBlock() instanceof com.vandorlabs.coupler.BlockCoupler))hit.hitInfo=null;}}

            if(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockCockpitPart){com.vandorlabs.tiles.TileEntityCockpit root=com.vandorlabs.cockpit.CockpitAssembly.root(view,cell.pos);if(root==null)continue;selected=structure.at(root.getPos());if(selected==null)continue;}
            Vec3d posed=craft!=null&&craft.articulation.active()?craft.articulation.point(hit.hitVec,selected.pos,1):hit.hitVec;
            double distance = start.squareDistanceTo(posed);
            // Terrain at the same distance wins, preventing clicks through a touching wall.
            if (distance < limitSq && (nearest == null || distance < nearest.distanceSq))
                nearest = new Hit(selected,hit,distance,view);
        }
        return nearest;
    }

    /** Caller supplies terrain/nearer-craft distance; no enclosing-box target is used. */
    public static Hit trace(EntityGroundVehicle craft, Vec3d start, Vec3d end, double limitSq) {
        return trace(craft,start,end,limitSq,false);
    }
    public static Hit trace(EntityGroundVehicle craft, Vec3d start, Vec3d end, double limitSq,boolean rider) {
        if (craft == null || craft.isDead || craft.structure == null || !finite(start) || !finite(end)) return null;
        return local(craft.structure, craft.view, craft.toLocal(start), craft.toLocal(end), limitSq,rider?craft.structure.seat:null,craft);
    }

    public static Hit trace(EntityGroundVehicle craft,Vec3d start,Vec3d end,double limitSq,BlockPos seat){
        if(craft==null||craft.structure==null||craft.isDead)return null;
        return local(craft.structure,craft.view,craft.toLocal(start),craft.toLocal(end),limitSq,seat,craft);
    }

    private static final double WALL_REACH=2.01;
    /** Conservative segment test against the cell grown by margin, without allocating boxes. */
    static boolean near(BlockPos pos,Vec3d start,Vec3d end,double margin){
        double t0=0,t1=1;
        double[] s={start.x,start.y,start.z},d={end.x-start.x,end.y-start.y,end.z-start.z},lo={pos.getX()-margin,pos.getY()-margin,pos.getZ()-margin};
        for(int axis=0;axis<3;axis++){
            double min=lo[axis],max=lo[axis]+1+2*margin;
            if(Math.abs(d[axis])<1e-12){if(s[axis]<min||s[axis]>max)return false;continue;}
            double a=(min-s[axis])/d[axis],b=(max-s[axis])/d[axis];
            if(a>b){double swap=a;a=b;b=swap;}
            if(a>t0)t0=a;if(b<t1)t1=b;if(t0>t1)return false;
        }
        return true;
    }

    private static boolean finite(Vec3d point) {
        return point != null && Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }
}
