package com.vandorlabs.exhibits;

import com.vandorlabs.items.ConfigurationAccess;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;

/** A loose credential resting on a supporting surface. Its original stack owns all design data. */
public final class PlacedTokenBlock extends Block {
    public static final String ID = "placed_design_token";
    private static final AxisAlignedBB FOOTPRINT = new AxisAlignedBB(.18, 0, .18, .82, .045, .82);
    public PlacedTokenBlock() {
        super(Material.CIRCUITS);
        setRegistryName("vandorlabs", ID);
        setUnlocalizedName("vandorlabs." + ID);
        setHardness(0);
        setSoundType(SoundType.METAL);
    }
    public static EnumActionResult place(EntityPlayer player, World world, BlockPos support, EnumHand hand, EnumFacing face) {
        if (face != EnumFacing.UP || !world.isSideSolid(support, face)) return EnumActionResult.PASS;
        BlockPos at = support.up();
        ItemStack held = player.getHeldItem(hand);
        Block block = Block.getBlockFromName("vandorlabs:" + ID);
        if (!world.isBlockLoaded(at) || !world.isValid(at) || !world.isBlockModifiable(player, at)
                || !player.canPlayerEdit(at, face, held) || !world.mayPlace(block, at, true, face, player))
            return EnumActionResult.FAIL;
        if (!world.isRemote) {
            if (!world.setBlockState(at, block.getDefaultState(), 3)) return EnumActionResult.FAIL;
            PlacedTokenTile tile = (PlacedTokenTile) world.getTileEntity(at);
            tile.setToken(held, player.getHorizontalFacing().getHorizontalAngle() + 12);
            if (!player.capabilities.isCreativeMode) held.shrink(1);
        }
        return EnumActionResult.SUCCESS;
    }
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos at) { return FOOTPRINT; }
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos at) { return NULL_AABB; }
    public boolean isOpaqueCube(IBlockState state) { return false; }
    public boolean isFullCube(IBlockState state) { return false; }
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos at, EnumFacing side) { return BlockFaceShape.UNDEFINED; }
    public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }
    public boolean hasTileEntity(IBlockState state) { return true; }
    public TileEntity createTileEntity(World world, IBlockState state) { return new PlacedTokenTile(); }
    public boolean onBlockActivated(World world, BlockPos at, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing side, float x, float y, float z) {
        if (hand != EnumHand.MAIN_HAND || !ConfigurationAccess.canEditDialog(player, world, at)) return false;
        TileEntity tile = world.getTileEntity(at);
        if (!(tile instanceof PlacedTokenTile) || !((PlacedTokenTile) tile).canProject()) return false;
        if (!world.isRemote) ((PlacedTokenTile) tile).toggle();
        return true;
    }
    public void neighborChanged(IBlockState state, World world, BlockPos at, Block neighbor, BlockPos from) {
        if (!world.isRemote && !com.vandorlabs.vehicle.VehicleTransfer.isMutating(world) && at.down().equals(from) && !world.isSideSolid(from, EnumFacing.UP)) world.setBlockToAir(at);
    }
    public int quantityDropped(java.util.Random random) { return 0; }
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity tile = world.getTileEntity(pos);
        if (!world.isRemote && !com.vandorlabs.vehicle.VehicleTransfer.isMutating(world) && tile instanceof PlacedTokenTile) spawnAsEntity(world, pos, ((PlacedTokenTile) tile).take());
        super.breakBlock(world, pos, state);
    }
    public boolean removedByPlayer(IBlockState state, World world, BlockPos at, EntityPlayer player, boolean harvest) {
        if (!world.isRemote && player.capabilities.isCreativeMode && world.getTileEntity(at) instanceof PlacedTokenTile)
            ((PlacedTokenTile) world.getTileEntity(at)).take();
        return super.removedByPlayer(state, world, at, player, harvest);
    }
}
