package com.vandorlabs.blocks;

import com.vandorlabs.tiles.TileEntityAPU;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** Auxiliary Power Unit: fan front, exhaust back, Fluid Port In on its left, RF out of its bottom. */
public final class BlockAPU extends BlockVandor {
    public static final PropertyDirection FACING=PropertyDirection.create("facing",EnumFacing.Plane.HORIZONTAL);
    /** Display-only: whether a pipe or tank faces the Fluid Port In. */
    public static final PropertyBool INLET=PropertyBool.create("inlet");

    public static final PropertyBool RUNNING=PropertyBool.create("running");

    public BlockAPU(){super("apu");setHardness(3);setResistance(10);setDefaultState(blockState.getBaseState().withProperty(FACING,EnumFacing.NORTH).withProperty(INLET,false).withProperty(RUNNING,false));}
    @Override protected BlockStateContainer createBlockState(){return new BlockStateContainer(this,FACING,INLET,RUNNING);}
    @Override public IBlockState getStateFromMeta(int meta){return getDefaultState().withProperty(FACING,EnumFacing.getHorizontal(meta&3));}
    @Override public int getMetaFromState(IBlockState state){return state.getValue(FACING).getHorizontalIndex();}
    @Override public IBlockState getActualState(IBlockState state,IBlockAccess world,BlockPos pos){
        TileEntity tile=world.getTileEntity(pos);
        return state.withProperty(INLET,tile instanceof TileEntityAPU&&((TileEntityAPU)tile).inletConnected())
                .withProperty(RUNNING,tile instanceof TileEntityAPU&&((TileEntityAPU)tile).running());
    }
    @Override public IBlockState getStateForPlacement(World world,BlockPos pos,EnumFacing face,float x,float y,float z,int meta,EntityLivingBase player){
        return getDefaultState().withProperty(FACING,player.getHorizontalFacing().getOpposite());
    }
    @Override public IBlockState withRotation(IBlockState state,Rotation rotation){return state.withProperty(FACING,rotation.rotate(state.getValue(FACING)));}
    @Override public IBlockState withMirror(IBlockState state,Mirror mirror){return state.withRotation(mirror.toRotation(state.getValue(FACING)));}
    @Override public boolean hasTileEntity(IBlockState state){return true;}
    @Override public TileEntity createTileEntity(World world,IBlockState state){return new TileEntityAPU();}
    @Override public boolean onBlockActivated(World world,BlockPos pos,IBlockState state,EntityPlayer player,EnumHand hand,EnumFacing side,float x,float y,float z){
        if(hand!=EnumHand.MAIN_HAND||player.isSneaking()&&!player.getHeldItem(hand).isEmpty())return false;
        if(!world.isRemote&&com.vandorlabs.items.ConfigurationAccess.canEditDialog(player,world,pos))
            player.openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_APU,world,pos.getX(),pos.getY(),pos.getZ());
        return true;
    }
    @Override public void neighborChanged(IBlockState state,World world,BlockPos pos,net.minecraft.block.Block block,BlockPos from){
        if(world.isRemote)return;
        TileEntity tile=world.getTileEntity(pos);
        if(tile instanceof TileEntityAPU)((TileEntityAPU)tile).checkInlet();
    }
}
