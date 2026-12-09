package com.vandorlabs.circuit;

import com.vandorlabs.blocks.BlockVandor;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.*;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;

public final class CircuitBlock extends BlockVandor {
    public static final PropertyDirection NORMAL=PropertyDirection.create("normal");
    public CircuitBlock(){super("circuit");setDefaultState(blockState.getBaseState().withProperty(NORMAL,EnumFacing.UP));setLightOpacity(0);}
    protected BlockStateContainer createBlockState(){return new BlockStateContainer(this,NORMAL);}
    public IBlockState getStateFromMeta(int meta){return getDefaultState().withProperty(NORMAL,EnumFacing.getFront(meta));}
    public int getMetaFromState(IBlockState state){return state.getValue(NORMAL).getIndex();}
    public IBlockState getStateForPlacement(World world,BlockPos pos,EnumFacing face,float x,float y,float z,int meta,EntityLivingBase player){return getDefaultState().withProperty(NORMAL,face);}
    public void onBlockPlacedBy(World world,BlockPos pos,IBlockState state,EntityLivingBase player,ItemStack stack){
        CircuitTile tile=(CircuitTile)world.getTileEntity(pos);
        if(tile==null)return;
        EnumFacing normal=state.getValue(NORMAL);
        Vec3d look=player.getLookVec();
        EnumFacing top=null;double best=-Double.MAX_VALUE;
        for(EnumFacing face:EnumFacing.values())if(face.getAxis()!=normal.getAxis()){
            double dot=look.dotProduct(new Vec3d(face.getDirectionVec()));
            if(dot>best){best=dot;top=face;}
        }
        tile.place(top,stack);
    }
    public AxisAlignedBB getBoundingBox(IBlockState s,IBlockAccess w,BlockPos p){
        EnumFacing n=s.getValue(NORMAL);double h=.125;
        return new AxisAlignedBB(n==EnumFacing.WEST?1-h:0,n==EnumFacing.DOWN?1-h:0,n==EnumFacing.NORTH?1-h:0,
            n==EnumFacing.EAST?h:1,n==EnumFacing.UP?h:1,n==EnumFacing.SOUTH?h:1);
    }
    public boolean isOpaqueCube(IBlockState s){return false;}
    public boolean isFullCube(IBlockState s){return false;}
    public boolean hasTileEntity(IBlockState s){return true;}
    public TileEntity createTileEntity(World w,IBlockState s){return new CircuitTile();}
    public boolean canProvidePower(IBlockState s){return true;}
    public int getWeakPower(IBlockState s,IBlockAccess w,BlockPos p,EnumFacing side){
        TileEntity t=w.getTileEntity(p);
        return t instanceof CircuitTile?((CircuitTile)t).power(side.getOpposite()):0;
    }
    public int getStrongPower(IBlockState s,IBlockAccess w,BlockPos p,EnumFacing side){return getWeakPower(s,w,p,side);}
    public void neighborChanged(IBlockState s,World w,BlockPos p,net.minecraft.block.Block block,BlockPos from){
        TileEntity tile=w.getTileEntity(p);if(tile instanceof CircuitTile)((CircuitTile)tile).changed();
    }
    public void getDrops(NonNullList<ItemStack> drops,IBlockAccess w,BlockPos p,IBlockState s,int fortune){
        TileEntity tile=w.getTileEntity(p);
        if(tile instanceof CircuitTile){ItemStack item=new ItemStack(this);((CircuitTile)tile).design.store(item);drops.add(item);}
    }
    public boolean removedByPlayer(IBlockState state,World world,BlockPos pos,net.minecraft.entity.player.EntityPlayer player,boolean harvest){
        return harvest||super.removedByPlayer(state,world,pos,player,false);
    }
    public void harvestBlock(World world,net.minecraft.entity.player.EntityPlayer player,BlockPos pos,IBlockState state,TileEntity tile,ItemStack tool){
        super.harvestBlock(world,player,pos,state,tile,tool);world.setBlockToAir(pos);
    }
}
