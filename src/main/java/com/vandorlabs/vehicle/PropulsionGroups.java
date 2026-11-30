package com.vandorlabs.vehicle;

import com.vandorlabs.blocks.BlockConnectedPropulsionLight;
import com.vandorlabs.blocks.BlockPropulsionLight;
import com.vandorlabs.blocks.PanelPlane;
import com.vandorlabs.physics.FlightEnvelope;
import com.vandorlabs.render.ConnectedSquare;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Joined N x N propulsion groups on a craft, partitioned exactly like their joined artwork: same block, same
 * facing, joining enabled. Each member counts as {@link FlightEnvelope#joinedEfficiency} single blocks.
 */
public final class PropulsionGroups {
    private static final Map<VehicleStructure,Map<BlockPos,Integer>> SIZES=Collections.synchronizedMap(new WeakHashMap<>());

    private PropulsionGroups(){}

    /** How many single blocks this propulsion cell is worth. */
    public static double efficiency(VehicleStructure structure,BlockPos pos){
        Integer size=sizes(structure).get(pos);
        return size==null?1:FlightEnvelope.joinedEfficiency(size);
    }

    /** Active Rocket Thrusters, Ion Drives, Plasma Vents and Impulse Engines, weighted by their joined groups. */
    public static double effectiveThrusters(VehicleStructure structure){
        double total=0;
        for(VehicleStructure.Cell cell:structure.exhaustCells)
            if((!structure.needsComponentView()||structure.isActive(cell.pos))&&!VehicleFlight.lift(cell.state.getBlock()))total+=efficiency(structure,cell.pos);
        return total;
    }

    private static Map<BlockPos,Integer> sizes(VehicleStructure structure){
        Map<BlockPos,Integer> cached=SIZES.get(structure);
        if(cached!=null)return cached;
        Map<BlockPos,Integer> sizes=new HashMap<>();
        for(java.util.List<VehicleStructure.Cell> cells:java.util.Arrays.asList(structure.exhaustCells,structure.liftCells))
            for(VehicleStructure.Cell cell:cells){
                if(sizes.containsKey(cell.pos)||!(cell.state.getBlock() instanceof BlockConnectedPropulsionLight)||!joins(cell))continue;
                BlockConnectedPropulsionLight block=(BlockConnectedPropulsionLight)cell.state.getBlock();
                EnumFacing facing=cell.state.getValue(BlockPropulsionLight.FACING);
                PanelPlane plane=PanelPlane.of(facing);
                ConnectedSquare.Part part=ConnectedSquare.findPartitioned(block.maxConnectedSize(),(x,y)->{
                    BlockPos at=move(move(cell.pos,plane.right,x),plane.up,y);
                    VehicleStructure.Cell other=structure.at(at);
                    return other!=null&&other.state.getBlock()==block&&other.state.getValue(BlockPropulsionLight.FACING)==facing&&joins(other);
                });
                // The partition is invariant under the queried member. Reuse the
                // complete square instead of repeating its search for every block.
                // Singletons already use the default efficiency and need no map entry.
                if(part.size>1)for(int x=0;x<part.size;x++)for(int y=0;y<part.size;y++)
                    sizes.put(move(move(cell.pos,plane.right,x-part.x),plane.up,y-part.y),part.size);
            }
        SIZES.put(structure,sizes);
        return sizes;
    }
    private static boolean joins(VehicleStructure.Cell cell){
        // Read immutable scalar fields without copying the tile's opaque NBT.
        return !cell.hasTileKey("PropulsionJoin")||cell.tileBoolean("PropulsionJoin");
    }
    private static BlockPos move(BlockPos pos,EnumFacing direction,int distance){
        return pos.add(direction.getFrontOffsetX()*distance,direction.getFrontOffsetY()*distance,direction.getFrontOffsetZ()*distance);
    }
}
