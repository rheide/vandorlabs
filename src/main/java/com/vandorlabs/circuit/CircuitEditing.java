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
    public static boolean protectedInCreative(EntityPlayer player,BlockPos pos){
        return player!=null&&player.capabilities.isCreativeMode&&!player.isSneaking()&&machine(player.world,pos)!=null;
    }
    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public static void protectBuilder(net.minecraftforge.event.world.BlockEvent.BreakEvent event){
        if(protectedInCreative(event.getPlayer(),event.getPos()))event.setCanceled(true);
    }
    private CircuitEditing(){}
    public static boolean click(TileEntityConstructor tile,EntityPlayer player,EnumHand hand,BlockPos part,EnumFacing face,float hitX,float hitZ){
        if(face!=EnumFacing.UP || part.getY()!=tile.getPos().getY())return false;
        int button=CircuitWorkbench.button(tile,part,hitX,hitZ);
        if(button>=0){
            if(!tile.getWorld().isRemote&&!tile.processing()&&tile.isUsableByPlayer(player)
                    &&ConfigurationAccess.canEditDialog(player,tile.getWorld(),tile.getPos()))
                tile.circuitTest.toggle(tile,button);
            return true;
        }
        int index=CircuitWorkbench.pixel(tile,part,face,hitX,hitZ);
        boolean torch=Block.getBlockFromItem(player.getHeldItem(hand).getItem()) instanceof net.minecraft.block.BlockRedstoneTorch;
        RayTraceResult hit=torch?CircuitWorkbench.componentHit(tile,player,new Vec3d(part).addVector(hitX,1,hitZ)):null;
        if(index<0&&hit==null)return false;
        if(tile.getWorld().isRemote)return true;
        if(!tile.isUsableByPlayer(player)||!ConfigurationAccess.canEditDialog(player,tile.getWorld(),tile.getPos())||tile.processing())return true;
        int turns=tile.layout().turns;
        ItemStack stack=player.getHeldItem(hand);
        boolean edited=false;
        if(torch)edited=placeTorch(tile.circuitBoard,player,index,hit,turns);
        else if(stack.isEmpty())edited=tile.circuitBoard.erase(index);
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

    private static boolean placeTorch(CircuitDesign design,EntityPlayer player,int index,RayTraceResult hit,int turns){
        EnumFacing facing=EnumFacing.UP;
        CircuitBoardAccess access=new CircuitBoardAccess(design);
        if(hit!=null){
            BlockPos support=hit.getBlockPos();
            if(access.getBlockState(support).getBlock() instanceof net.minecraft.block.BlockRedstoneTorch)
                return !player.isSneaking() && design.erase(CircuitWorld.index(support));
            facing=hit.sideHit;
            if(!facing.getAxis().isHorizontal() || !access.isSideSolid(support,facing,false))return false;
            index=CircuitWorld.index(support.offset(facing));
        }else if(player.isSneaking()&&index>=0){
            facing=player.getHorizontalFacing().getOpposite();
            for(int i=0;i<turns;i++)facing=facing.rotateYCCW();
            BlockPos cell=CircuitWorld.position(index);
            for(int i=0;i<4;i++,facing=facing.rotateY()){
                BlockPos support=cell.offset(facing.getOpposite());
                if(CircuitWorld.index(support)>=0 && access.isSideSolid(support,facing,false))break;
                if(i==3)return false;
            }
        }
        return index>=0 && design.put(index,Blocks.REDSTONE_TORCH.getDefaultState().withProperty(net.minecraft.block.BlockTorch.FACING,facing),ItemStack.EMPTY);
    }
}
