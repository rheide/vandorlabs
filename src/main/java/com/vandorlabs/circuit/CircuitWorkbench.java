package com.vandorlabs.circuit;

import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;

/** Coordinates in the authored NORTH-facing machine, in world blocks. */
public final class CircuitWorkbench {
    public static final double X=.75, Z=1, WIDTH=1.5, CELL=WIDTH/16;

    public static int pixel(TileEntityConstructor tile, BlockPos part, EnumFacing side, double hitX, double hitZ) {
        if(!tile.circuitBuilder() || side!=EnumFacing.UP)return -1;
        BlockPos center=tile.cell(1,0,1);
        if(part.getY()!=center.getY())return -1;
        return CircuitWorld.index(new BlockPos(boardPoint(tile,new Vec3d(part).addVector(hitX,1,hitZ))));
    }

    private static Vec3d boardPoint(TileEntityConstructor tile,Vec3d at){
        BlockPos center=tile.cell(1,0,1);
        double x=at.x-center.getX()-.5,z=at.z-center.getZ()-.5;
        for(int turn=0;turn<tile.layout().turns;turn++){
            double old=x;x=z;z=-old;
        }
        return new Vec3d((1.5+x-X)/CELL,64+(at.y-center.getY()-1)/CELL,(1.5+z-Z)/CELL);
    }

    static RayTraceResult componentHit(TileEntityConstructor tile,EntityPlayer player,Vec3d deck){
        Vec3d start=boardPoint(tile,player.getPositionEyes(1)),end=boardPoint(tile,deck);
        CircuitBoardAccess access=new CircuitBoardAccess(tile.circuitBoard);
        RayTraceResult nearest=null;
        for(int cell:tile.circuitBoard.etchPath()){
            BlockPos p=CircuitWorld.position(cell);
            if(new AxisAlignedBB(p).calculateIntercept(start,end)==null)continue;
            IBlockState state=tile.circuitBoard.state(cell);
            RayTraceResult hit=state.getBoundingBox(access,p).offset(p).calculateIntercept(start,end);
            if(hit!=null&&(nearest==null||start.squareDistanceTo(hit.hitVec)<start.squareDistanceTo(nearest.hitVec)))
                nearest=new RayTraceResult(hit.hitVec,hit.sideHit,p);
        }
        return nearest;
    }

    private CircuitWorkbench(){}
}
