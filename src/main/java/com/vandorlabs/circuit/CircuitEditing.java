package com.vandorlabs.circuit;

import com.vandorlabs.tiles.TileEntityConstructor;
import com.vandorlabs.items.ConfigurationAccess;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.*;
import net.minecraft.util.*;
import net.minecraft.util.math.*;

public final class CircuitEditing {
    private CircuitEditing(){}
    public static boolean click(TileEntityConstructor tile,EntityPlayer player,EnumHand hand,float hitX,float hitZ){
        if(tile.getWorld().isRemote)return true;
        if(!tile.isUsableByPlayer(player)||!ConfigurationAccess.canEditDialog(player,tile.getWorld(),tile.getPos())||tile.processing())return true;
        int x=MathHelper.clamp((int)(hitX*16),0,15), z=MathHelper.clamp((int)(hitZ*16),0,15);
        int turns=tile.layout().turns;
        for(int i=0;i<turns;i++){int old=x;x=z;z=15-old;}
        int index=z*16+x;
        ItemStack stack=player.getHeldItem(hand);
        boolean edited=false;
        if(stack.isEmpty())edited=tile.circuitBoard.erase(index);
        else{
            Item item=stack.getItem();
            Block b=item==Items.REDSTONE?Blocks.REDSTONE_WIRE:item==Items.REPEATER?Blocks.UNPOWERED_REPEATER:
                item==Items.COMPARATOR?Blocks.UNPOWERED_COMPARATOR:Block.getBlockFromItem(item);
            if(b!=Blocks.AIR){
                IBlockState state=b.getStateForPlacement(tile.getWorld(),tile.cell(1,1,1),EnumFacing.UP,hitX,0,hitZ,item.getMetadata(stack.getMetadata()),player,hand);
                if(b instanceof net.minecraft.block.BlockRedstoneTorch && player.isSneaking())state=state.withProperty(net.minecraft.block.BlockTorch.FACING,player.getHorizontalFacing());
                if(b instanceof com.vandorlabs.blocks.BlockWirelessRedstone)state=state.withProperty(com.vandorlabs.blocks.BlockWirelessRedstone.FACING,player.getHorizontalFacing());
                for(int i=0;i<turns;i++)state=state.withRotation(Rotation.COUNTERCLOCKWISE_90);
                edited=tile.circuitBoard.put(index,state,stack);
                if(edited && b instanceof com.vandorlabs.blocks.BlockWirelessRedstone)tile.circuitBoard.tune(index,player.getHeldItemOffhand());
                if(edited && b instanceof CircuitBlock){
                    EnumFacing top=player.getHorizontalFacing();
                    for(int i=0;i<turns;i++)top=top.rotateYCCW();
                    tile.circuitBoard.orient(index,top);
                }
                if(!edited && (b instanceof net.minecraft.block.BlockRedstoneRepeater || b instanceof net.minecraft.block.BlockRedstoneComparator)){
                    IBlockState prev=tile.circuitBoard.state(index);
                    if(prev.getBlock()==b){tile.circuitBoard.erase(index);tile.circuitBoard.put(index,b instanceof net.minecraft.block.BlockRedstoneRepeater?prev.cycleProperty(net.minecraft.block.BlockRedstoneRepeater.DELAY):prev.cycleProperty(net.minecraft.block.BlockRedstoneComparator.MODE),stack);edited=true;}
                }
            }
        }
        if(edited){tile.synthesisChanged();tile.getWorld().notifyBlockUpdate(tile.getPos(),tile.getWorld().getBlockState(tile.getPos()),tile.getWorld().getBlockState(tile.getPos()),2);}
        return true;
    }
}
