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
        BlockPos riderSeatUp=riderSeat==null?null:riderSeat.up();
        boolean articulated=craft!=null&&craft.articulation.active();
        int[] order=articulated?null:candidates(structure,start,end);
        int count=order==null?structure.cells.size():order.length;
        for (int k=0;k<count;k++) {
            VehicleStructure.Cell cell=structure.cells.get(order==null?k:order[k]);
            // The occupied seat surrounds the pilot's eyes; its selection box must
            // not swallow clicks aimed at the canopy, doors or controls above it.
            if(riderSeat!=null && (cell.pos.equals(riderSeat) || cell.pos.equals(riderSeatUp))
                    && VehicleSeats.supports(cell.state)
                    && !(cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockCockpit))continue;
            // VehicleWorld returns each cell's own block (only light properties vary), so cells
            // whose ray trace cannot reach the ray are skipped before the view lookup.
            double reach=reach(cell.state.getBlock());
            if(reach<Double.MAX_VALUE){
                Vec3d a=start,b=end;
                if(articulated){a=craft.articulation.inverse(start,cell.pos);b=craft.articulation.inverse(end,cell.pos);}
                if(!near(cell.pos,a,b,reach))continue;
            }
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

    private static final double WALL_REACH=2.01,DEFAULT_REACH=2.01,BOUNDED_REACH=Math.max(WALL_REACH,DEFAULT_REACH);
    /** Cells grouped in 4-block buckets, plus cells whose ray trace reach is unbounded. */
    private static final class CellIndex {
        final java.util.Map<Long,int[]> buckets=new java.util.HashMap<>();final int[] always;
        CellIndex(VehicleStructure structure){
            java.util.Map<Long,it.unimi.dsi.fastutil.ints.IntArrayList> grouped=new java.util.HashMap<>();it.unimi.dsi.fastutil.ints.IntArrayList unbounded=new it.unimi.dsi.fastutil.ints.IntArrayList();
            for(int i=0;i<structure.cells.size();i++){VehicleStructure.Cell cell=structure.cells.get(i);
                if(reach(cell.state.getBlock())==Double.MAX_VALUE)unbounded.add(i);
                else grouped.computeIfAbsent(bucket(cell.pos.getX()>>2,cell.pos.getY()>>2,cell.pos.getZ()>>2),key->new it.unimi.dsi.fastutil.ints.IntArrayList()).add(i);}
            for(java.util.Map.Entry<Long,it.unimi.dsi.fastutil.ints.IntArrayList> e:grouped.entrySet())buckets.put(e.getKey(),e.getValue().toIntArray());
            always=unbounded.toIntArray();
        }
    }
    private static final java.util.Map<VehicleStructure,CellIndex> INDEX=java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static long bucket(int x,int y,int z){return ((long)x&0x1FFFFFL)<<42|((long)y&0x1FFFFFL)<<21|((long)z&0x1FFFFFL);}
    /**
     * Cells whose bounded reach can touch the segment, in structure order so equal-distance hits
     * resolve as a full scan would; null asks for the full scan.
     */
    private static int[] candidates(VehicleStructure structure,Vec3d start,Vec3d end){
        CellIndex index=INDEX.get(structure);if(index==null){index=new CellIndex(structure);INDEX.put(structure,index);}
        int x0=MathHelper.floor(Math.min(start.x,end.x)-BOUNDED_REACH)>>2,x1=MathHelper.floor(Math.max(start.x,end.x)+BOUNDED_REACH)>>2;
        int y0=MathHelper.floor(Math.min(start.y,end.y)-BOUNDED_REACH)>>2,y1=MathHelper.floor(Math.max(start.y,end.y)+BOUNDED_REACH)>>2;
        int z0=MathHelper.floor(Math.min(start.z,end.z)-BOUNDED_REACH)>>2,z1=MathHelper.floor(Math.max(start.z,end.z)+BOUNDED_REACH)>>2;
        if((long)(x1-x0+1)*(y1-y0+1)*(z1-z0+1)>4096)return null;
        it.unimi.dsi.fastutil.ints.IntArrayList found=new it.unimi.dsi.fastutil.ints.IntArrayList(index.always);
        for(int x=x0;x<=x1;x++)for(int y=y0;y<=y1;y++)for(int z=z0;z<=z1;z++){int[] cells=index.buckets.get(bucket(x,y,z));if(cells!=null)found.addElements(found.size(),cells);}
        int[] result=found.toIntArray();java.util.Arrays.sort(result);return result;
    }
    private static final java.util.Map<Class<?>,Double> REACH=new java.util.concurrent.ConcurrentHashMap<>();
    /**
     * How far outside its cell a block's ray trace can hit. Walls test boxes within two blocks;
     * Block's own trace uses the state's bounding box, given the same margin. Other overrides are unbounded.
     */
    static double reach(net.minecraft.block.Block block){
        return REACH.computeIfAbsent(block.getClass(),type->{
            if(com.vandorlabs.blocks.BlockProgrammableWall.class.isAssignableFrom(type))
                return declares(type,com.vandorlabs.blocks.BlockProgrammableWall.class)?Double.MAX_VALUE:WALL_REACH;
            return declares(type,net.minecraft.block.Block.class)?Double.MAX_VALUE:DEFAULT_REACH;
        });
    }
    /** True when a class between type and base (exclusive) overrides collisionRayTrace. */
    private static boolean declares(Class<?> type,Class<?> base){
        for(Class<?> c=type;c!=null&&c!=base;c=c.getSuperclass())
            for(java.lang.reflect.Method method:c.getDeclaredMethods()){
                Class<?>[] p=method.getParameterTypes();
                if(p.length==5&&p[0]==IBlockState.class&&p[1]==World.class&&p[2]==BlockPos.class&&p[3]==Vec3d.class&&p[4]==Vec3d.class
                        &&RayTraceResult.class.isAssignableFrom(method.getReturnType()))return true;
            }
        return false;
    }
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
