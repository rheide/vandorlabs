package com.vandorlabs.circuit;

import net.minecraft.block.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.relauncher.*;

final class CircuitBoardAccess implements IBlockAccess {
    private final CircuitDesign design;
    CircuitBoardAccess(CircuitDesign design){this.design=design;}
    @SideOnly(Side.CLIENT) IBlockState appearance(int cell){
        IBlockState state=design.state(cell);Block b=state.getBlock();
        if(b instanceof BlockRedstoneWire||b instanceof BlockRedstoneDiode||b instanceof BlockPane||b instanceof BlockFence||b instanceof BlockStairs)
            return state.getActualState(this,CircuitWorld.position(cell));
        return state;
    }
    public IBlockState getBlockState(BlockPos pos){
        int i=CircuitWorld.index(pos);
        if(i>=0)return design.state(i);
        if(pos.getY()==63)return Blocks.OBSIDIAN.getDefaultState();
        if(CircuitWorld.terminal(pos,design)>=0)return Blocks.LEVER.getDefaultState();
        return Blocks.AIR.getDefaultState();
    }
    public TileEntity getTileEntity(BlockPos p){return null;}
    public boolean isAirBlock(BlockPos p){return getBlockState(p).getBlock()==Blocks.AIR;}
    public boolean isSideSolid(BlockPos p,EnumFacing face,boolean fallback){return getBlockState(p).isSideSolid(this,p,face);}
    public int getCombinedLight(BlockPos p,int light){return 15728880;}
    public int getStrongPower(BlockPos p,EnumFacing face){return 0;}
    public Biome getBiome(BlockPos p){return Biomes.PLAINS;}
    public WorldType getWorldType(){return WorldType.DEFAULT;}
}
