package com.vandorlabs.circuit;

import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** Coordinates in the authored NORTH-facing machine, in world blocks. */
public final class CircuitWorkbench {
    public static final double X=.75, Z=1, WIDTH=1.5, CELL=WIDTH/16;

    public static int pixel(TileEntityConstructor tile, BlockPos part, EnumFacing side, double hitX, double hitZ) {
        if(!tile.circuitBuilder() || side!=EnumFacing.UP)return -1;
        BlockPos center=tile.cell(1,0,1);
        if(part.getY()!=center.getY())return -1;
        double x=part.getX()-center.getX()+hitX-.5, z=part.getZ()-center.getZ()+hitZ-.5;
        for(int turn=0;turn<tile.layout().turns;turn++){
            double old=x;
            x=z;
            z=-old;
        }
        int col=(int)Math.floor((1.5+x-X)/CELL), row=(int)Math.floor((1.5+z-Z)/CELL);
        return col>=0&&col<16&&row>=0&&row<16?row*16+col:-1;
    }

    private CircuitWorkbench(){}
}
