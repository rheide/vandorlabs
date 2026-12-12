package com.vandorlabs.circuit;

import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;

/** Coordinates in the authored NORTH-facing machine, in world blocks. */
public final class CircuitWorkbench {
    public static final double X=.625, Z=1, WIDTH=1.75, CELL=WIDTH/16;

    public static int pixel(TileEntityConstructor tile, BlockPos part, EnumFacing side, double hitX, double hitZ) {
        if(!tile.circuitBuilder() || side!=EnumFacing.UP)return -1;
        BlockPos center=tile.cell(1,0,1);
        if(part.getY()!=center.getY())return -1;
        return CircuitWorld.index(new BlockPos(boardPoint(tile,new Vec3d(part).addVector(hitX,1,hitZ))));
    }

    public static double buttonX(int side){return X+WIDTH/2+(side==1?1:side==3?-1:0)*(WIDTH/2+.147);}
    public static double buttonZ(int side){return Z+WIDTH/2+(side==2?1:side==0?-1:0)*(WIDTH/2+.147);}
    public static double buttonX(CircuitDesign design,int side,int pin){
        return design.mux(side)&&side%2==0?X+CELL*(CircuitBus.cell(side,pin)+.5):buttonX(side);
    }
    public static double buttonZ(CircuitDesign design,int side,int pin){
        return design.mux(side)&&side%2==1?Z+CELL*(CircuitBus.cell(side,pin)+.5):buttonZ(side);
    }
    public static int button(TileEntityConstructor tile,BlockPos part,double hitX,double hitZ){
        Vec3d point=boardPoint(tile,new Vec3d(part).addVector(hitX,1,hitZ));
        CircuitDesign design=tile.circuitBoard;
        for(int i=0;i<4;i++)for(int pin=0;pin<design.pins(i);pin++){
            if(Math.abs(X+point.x*CELL-buttonX(design,i,pin))<=.105
                &&Math.abs(Z+point.z*CELL-buttonZ(design,i,pin))<=.105)return i+4*pin;
        }
        return -1;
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
