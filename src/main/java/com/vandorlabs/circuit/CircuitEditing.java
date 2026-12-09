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

@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid=com.vandorlabs.VandorLabs.MODID)
public final class CircuitEditing {
    private static TileEntityConstructor machine(net.minecraft.world.World world,BlockPos pos){
        if(!world.isBlockLoaded(pos))return null;
        net.minecraft.tileentity.TileEntity part=world.getTileEntity(pos);
        if(part instanceof com.vandorlabs.tiles.TileEntityConstructorPart){
            BlockPos core=((com.vandorlabs.tiles.TileEntityConstructorPart)part).owner();
            if(!world.isBlockLoaded(core))return null;
            part=world.getTileEntity(core);
        }
        if(!(part instanceof TileEntityConstructor))return null;
        TileEntityConstructor tile=(TileEntityConstructor)part;
        return tile.formed()&&tile.circuitBuilder()?tile:null;
    }
    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent(priority=net.minecraftforge.fml.common.eventhandler.EventPriority.LOW)
    public static void editOnSneak(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event){
        if(!event.getEntityPlayer().isSneaking()||event.getHitVec()==null||event.getUseBlock()==net.minecraftforge.fml.common.eventhandler.Event.Result.DENY)return;
        BlockPos p=event.getPos();
        TileEntityConstructor tile=machine(event.getWorld(),p);
        if(tile!=null&&CircuitWorkbench.pixel(tile,p,event.getFace(),event.getHitVec().x-p.getX(),event.getHitVec().z-p.getZ())>=0)
            event.setUseBlock(net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW);
    }
    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public static void keepWorkAreaOpen(net.minecraftforge.event.world.BlockEvent.PlaceEvent event){
        BlockPos below=event.getPos().down();
        TileEntityConstructor tile=machine(event.getWorld(),below);
        if(tile!=null&&below.equals(tile.cell(1,0,1)))event.setCanceled(true);
    }
    private CircuitEditing(){}
    public static boolean click(TileEntityConstructor tile,EntityPlayer player,EnumHand hand,int index,float hitX,float hitZ){
        if(tile.getWorld().isRemote)return true;
        if(!tile.isUsableByPlayer(player)||!ConfigurationAccess.canEditDialog(player,tile.getWorld(),tile.getPos())||tile.processing())return true;
        int turns=tile.layout().turns;
        ItemStack stack=player.getHeldItem(hand);
        boolean edited=false;
        if(stack.isEmpty())edited=tile.circuitBoard.erase(index);
        else{
            Item item=stack.getItem();
            Block b=item==Items.REDSTONE?Blocks.REDSTONE_WIRE:item==Items.REPEATER?Blocks.UNPOWERED_REPEATER:
                item==Items.COMPARATOR?Blocks.UNPOWERED_COMPARATOR:item==Items.STRING?Blocks.TRIPWIRE:
                item==Items.IRON_DOOR?Blocks.IRON_DOOR:item==Items.OAK_DOOR?Blocks.OAK_DOOR:item==Items.BIRCH_DOOR?Blocks.BIRCH_DOOR:
                item==Items.SPRUCE_DOOR?Blocks.SPRUCE_DOOR:item==Items.JUNGLE_DOOR?Blocks.JUNGLE_DOOR:
                item==Items.ACACIA_DOOR?Blocks.ACACIA_DOOR:item==Items.DARK_OAK_DOOR?Blocks.DARK_OAK_DOOR:Block.getBlockFromItem(item);
            if(b!=Blocks.AIR&&!player.isSneaking()&&tile.circuitBoard.state(index).getBlock()!=Blocks.AIR){
                edited=tile.circuitBoard.erase(index);
            }else if(b!=Blocks.AIR){
                IBlockState state=b.getStateForPlacement(tile.getWorld(),tile.cell(1,1,1),EnumFacing.UP,hitX,0,hitZ,item.getMetadata(stack.getMetadata()),player,hand);
                if(b instanceof net.minecraft.block.BlockRedstoneTorch && player.isSneaking())state=state.withProperty(net.minecraft.block.BlockTorch.FACING,player.getHorizontalFacing());
                if(b instanceof com.vandorlabs.blocks.BlockWirelessRedstone)state=state.withProperty(com.vandorlabs.blocks.BlockWirelessRedstone.FACING,player.getHorizontalFacing());
                for(int i=0;i<turns;i++)state=state.withRotation(Rotation.COUNTERCLOCKWISE_90);
                edited=tile.circuitBoard.put(index,state,stack);
                if(edited && b instanceof com.vandorlabs.blocks.BlockWirelessRedstone)tile.circuitBoard.tune(index,player.getHeldItemOffhand());
                if(edited&&(b instanceof net.minecraft.block.BlockHopper||b instanceof net.minecraft.block.BlockDispenser||b instanceof net.minecraft.block.BlockChest)&&!player.getHeldItemOffhand().isEmpty()){
                    tile.circuitBoard.stock(index,player.getHeldItemOffhand());
                }
                if(edited && b instanceof CircuitBlock){
                    EnumFacing top=player.getHorizontalFacing();
                    for(int i=0;i<turns;i++)top=top.rotateYCCW();
                    tile.circuitBoard.orient(index,top);
                }
                if(!edited&&tile.circuitBoard.state(index).getBlock()==b){
                    IBlockState previous=tile.circuitBoard.state(index);
                    IBlockState next=previous;
                    if(b instanceof net.minecraft.block.BlockRedstoneRepeater)next=previous.cycleProperty(net.minecraft.block.BlockRedstoneRepeater.DELAY);
                    else if(b instanceof net.minecraft.block.BlockRedstoneComparator)next=previous.cycleProperty(net.minecraft.block.BlockRedstoneComparator.MODE);
                    else if(b instanceof net.minecraft.block.BlockHopper)next=previous.cycleProperty(net.minecraft.block.BlockHopper.FACING);
                    else if(previous.getPropertyKeys().contains(net.minecraft.block.BlockDirectional.FACING))next=previous.cycleProperty(net.minecraft.block.BlockDirectional.FACING);
                    else if(b instanceof net.minecraft.block.BlockPistonBase)next=previous.cycleProperty(net.minecraft.block.BlockPistonBase.FACING);
                    edited=tile.circuitBoard.changeState(index,next);
                }
            }
        }
        if(edited){tile.synthesisChanged();tile.getWorld().notifyBlockUpdate(tile.getPos(),tile.getWorld().getBlockState(tile.getPos()),tile.getWorld().getBlockState(tile.getPos()),2);}
        return true;
    }
}
