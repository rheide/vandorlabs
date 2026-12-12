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

public final class MultiplexerBlock extends BlockVandor {
    public static final PropertyDirection NORMAL=PropertyDirection.create("normal");
    public MultiplexerBlock(){super("multiplexer");setDefaultState(blockState.getBaseState().withProperty(NORMAL,EnumFacing.UP));setLightOpacity(0);}
    protected BlockStateContainer createBlockState(){return new BlockStateContainer(this,NORMAL);}
    public IBlockState getStateFromMeta(int meta){return getDefaultState().withProperty(NORMAL,EnumFacing.getFront(meta));}
    public int getMetaFromState(IBlockState state){return state.getValue(NORMAL).getIndex();}
    public IBlockState getStateForPlacement(World world,BlockPos pos,EnumFacing face,float x,float y,float z,int meta,EntityLivingBase player){return getDefaultState().withProperty(NORMAL,face);}
    @Override public void onBlockPlacedBy(World world,BlockPos pos,IBlockState state,EntityLivingBase player,ItemStack stack){
        TileEntity tile=world.getTileEntity(pos);
        if(!world.isRemote && tile instanceof MultiplexerTile)
            ((MultiplexerTile)tile).attach(CircuitItem.direction(state.getValue(NORMAL),player.getLookVec()));
    }
    @Override public boolean onBlockActivated(World world,BlockPos pos,IBlockState state,net.minecraft.entity.player.EntityPlayer player,EnumHand hand,EnumFacing face,float x,float y,float z){
        if(hand!=EnumHand.MAIN_HAND||player.isSneaking())return false;
        if(!world.isRemote&&com.vandorlabs.items.ConfigurationAccess.canEditDialog(player,world,pos))
            player.openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_MULTIPLEXER,world,pos.getX(),pos.getY(),pos.getZ());
        return true;
    }
    @Override public boolean canConnectRedstone(IBlockState state,IBlockAccess world,BlockPos pos,EnumFacing side){
        if(side==null||side.getAxis()==state.getValue(NORMAL).getAxis())return false;
        TileEntity t=world.getTileEntity(pos);
        return t instanceof MultiplexerTile && ((MultiplexerTile)t).settings.top!=side.getOpposite();
    }
    public AxisAlignedBB getBoundingBox(IBlockState s,IBlockAccess w,BlockPos p){
        EnumFacing n=s.getValue(NORMAL);double h=.125;
        return new AxisAlignedBB(n==EnumFacing.WEST?1-h:0,n==EnumFacing.DOWN?1-h:0,n==EnumFacing.NORTH?1-h:0,
            n==EnumFacing.EAST?h:1,n==EnumFacing.UP?h:1,n==EnumFacing.SOUTH?h:1);
    }
    public boolean isOpaqueCube(IBlockState s){return false;}
    public boolean isFullCube(IBlockState s){return false;}
    public boolean hasTileEntity(IBlockState s){return true;}
    public TileEntity createTileEntity(World w,IBlockState s){return new MultiplexerTile();}
}
