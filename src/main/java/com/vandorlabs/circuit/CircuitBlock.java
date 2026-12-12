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
    @Override public boolean canConnectRedstone(IBlockState state,IBlockAccess world,BlockPos pos,EnumFacing side){
        if(side==null||side.getAxis()==state.getValue(NORMAL).getAxis())return false;
        TileEntity tile=world.getTileEntity(pos);
        if(tile instanceof CircuitTile && ((CircuitTile)tile).design.hasBus()){
            CircuitTile circuit=(CircuitTile)tile;
            for(int i=0;i<4;i++)if(circuit.edge(i)==side.getOpposite())return !circuit.design.mux(i);
        }
        return true;
    }
    @Override public boolean shouldCheckWeakPower(IBlockState state,IBlockAccess world,BlockPos pos,EnumFacing side){return false;}
    @Override public ItemStack getPickBlock(IBlockState state,RayTraceResult hit,World world,BlockPos pos,net.minecraft.entity.player.EntityPlayer player){
        ItemStack stack=new ItemStack(this);TileEntity tile=world.getTileEntity(pos);
        if(tile instanceof CircuitTile)((CircuitTile)tile).design.store(stack);
        return stack;
    }
    @Override public boolean onBlockActivated(World world,BlockPos pos,IBlockState state,net.minecraft.entity.player.EntityPlayer player,EnumHand hand,EnumFacing face,float x,float y,float z){
        if(hand!=EnumHand.MAIN_HAND||face!=state.getValue(NORMAL)||!player.getHeldItem(hand).isEmpty()||player.isSneaking())return false;
        if(world.isRemote)return true;
        TileEntity tile=world.getTileEntity(pos);
        return tile instanceof CircuitTile&&com.vandorlabs.items.ConfigurationAccess.canEditDialog(player,world,pos)&&((CircuitTile)tile).activate(x,y,z,player);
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
