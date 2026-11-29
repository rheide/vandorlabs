package com.vandorlabs.blocks;

import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.world.World;

/** Transparent panels share the wall's placement, joining and collision geometry. */
public final class BlockProgrammableDiagonalGlass extends BlockProgrammableWall {
    public BlockProgrammableDiagonalGlass(){super("programmable_diagonal_glass",Shape.DIAGONAL,net.minecraft.block.material.Material.GLASS);setLightOpacity(0);setHardness(.5F);setResistance(2);setSoundType(net.minecraft.block.SoundType.GLASS);}
    @Override public BlockRenderLayer getBlockLayer(){return BlockRenderLayer.TRANSLUCENT;}
    @Override public boolean onBlockActivated(World world,net.minecraft.util.math.BlockPos pos,net.minecraft.block.state.IBlockState state,net.minecraft.entity.player.EntityPlayer player,net.minecraft.util.EnumHand hand,net.minecraft.util.EnumFacing side,float x,float y,float z){
        return GlassVehicleDisplayHit.use(world,pos,state,player,hand)||super.onBlockActivated(world,pos,state,player,hand,side,x,y,z);
    }
    /** Prepared rails and opaque panes are solid terrain; translucent panes use the translucent layer. */
    @Override public boolean canRenderInLayer(net.minecraft.block.state.IBlockState state,BlockRenderLayer layer){return layer==BlockRenderLayer.SOLID||layer==BlockRenderLayer.TRANSLUCENT;}
    @Override public net.minecraft.tileentity.TileEntity createNewTileEntity(World world,int meta){
        TileEntityAnimatedScreenSelector tile=new TileEntityAnimatedScreenSelector();tile.setGlassShade(0);return tile;
    }
}
