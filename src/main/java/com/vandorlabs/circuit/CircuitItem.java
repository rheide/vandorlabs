package com.vandorlabs.circuit;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.*;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.World;

public final class CircuitItem extends ItemBlock {
    public CircuitItem(Block block){super(block);}
    @Override public boolean placeBlockAt(ItemStack stack,EntityPlayer player,World world,BlockPos pos,EnumFacing side,
                                        float x,float y,float z,IBlockState state){
        if(!super.placeBlockAt(stack,player,world,pos,side,x,y,z,state))return false;
        if(world.getTileEntity(pos) instanceof CircuitTile){
            EnumFacing normal=state.getValue(CircuitBlock.NORMAL);
            Vec3d aim=new Vec3d(x-.5,y-.5,z-.5);
            EnumFacing top=direction(normal,aim);
            if(aim.dotProduct(new Vec3d(top.getDirectionVec()))<.125)top=direction(normal,player.getLookVec());
            ((CircuitTile)world.getTileEntity(pos)).place(top,stack);
        }
        return true;
    }
    static EnumFacing direction(EnumFacing normal,Vec3d aim){
        EnumFacing selected=null;double best=-Double.MAX_VALUE;
        for(EnumFacing face:EnumFacing.values())if(face.getAxis()!=normal.getAxis()){
            double dot=aim.dotProduct(new Vec3d(face.getDirectionVec()));
            if(dot>best){best=dot;selected=face;}
        }
        return selected;
    }
}
