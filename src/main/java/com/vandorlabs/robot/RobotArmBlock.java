package com.vandorlabs.robot;

import com.vandorlabs.blocks.BlockVandor;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.*;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.GetCollisionBoxesEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import java.util.List;

@Mod.EventBusSubscriber(modid="vandorlabs")
public final class RobotArmBlock extends BlockVandor {
    public static final PropertyDirection FACE=PropertyDirection.create("face");
    public RobotArmBlock(){super("robot_arm");setLightOpacity(0);setDefaultState(blockState.getBaseState().withProperty(FACE,EnumFacing.UP));}
    @Override protected BlockStateContainer createBlockState(){return new BlockStateContainer(this,FACE);}
    @Override public IBlockState getStateForPlacement(World w,BlockPos pos,EnumFacing side,float x,float y,float z,int meta,EntityLivingBase p){return getDefaultState().withProperty(FACE,side);}
    @Override public IBlockState getStateFromMeta(int meta){return getDefaultState().withProperty(FACE,EnumFacing.getFront(meta));}
    @Override public int getMetaFromState(IBlockState s){return s.getValue(FACE).getIndex();}
    @Override public boolean hasTileEntity(IBlockState state){return true;}
    @Override public TileEntity createTileEntity(World world,IBlockState state){return new RobotArmTile();}
    @Override public boolean isFullCube(IBlockState state){return false;}
    @Override public boolean isOpaqueCube(IBlockState state){return false;}
    @Override public BlockFaceShape getBlockFaceShape(IBlockAccess world,IBlockState state,BlockPos pos,EnumFacing side){return BlockFaceShape.UNDEFINED;}
    private static RobotArmTile tile(IBlockAccess w,BlockPos pos){
        TileEntity raw=w.getTileEntity(pos);return raw instanceof RobotArmTile?(RobotArmTile)raw:null;
    }
    @Override public EnumBlockRenderType getRenderType(IBlockState state){return EnumBlockRenderType.ENTITYBLOCK_ANIMATED;}
    @Override public AxisAlignedBB getBoundingBox(IBlockState state,IBlockAccess w,BlockPos pos){
        RobotArmTile arm=tile(w,pos);return arm==null?FULL_BLOCK_AABB:arm.shape().bounds;
    }
    @Override public RayTraceResult collisionRayTrace(IBlockState state,World world,BlockPos pos,Vec3d start,Vec3d end){
        RobotArmTile arm=tile(world,pos);return arm==null?null:arm.shape().trace(pos,start,end);
    }
    @Override public void addCollisionBoxToList(IBlockState s,World world,BlockPos pos,AxisAlignedBB query,List<AxisAlignedBB> hits,Entity entity,boolean actual){
        RobotArmTile arm=tile(world,pos);if(arm!=null)arm.shape().addCollisions(pos,query,hits);
    }
    @SubscribeEvent public static void overlaps(GetCollisionBoxesEvent event){
        for(RobotArmTile arm:RobotArmTile.INDEX.query(event.getWorld(),event.getAabb().grow(5)))
            arm.shape().addCollisions(arm.getPos(),event.getAabb(),event.getCollisionBoxesList());
    }
    public static RayTraceResult trace(World world,Vec3d start,Vec3d end){
        AxisAlignedBB box=new AxisAlignedBB(start.x,start.y,start.z,end.x,end.y,end.z).grow(5);
        RayTraceResult best=null;
        for(RobotArmTile arm:RobotArmTile.INDEX.query(world,box)){
            RayTraceResult hit=arm.shape().trace(arm.getPos(),start,end);
            if(hit!=null&&(best==null||start.squareDistanceTo(hit.hitVec)<start.squareDistanceTo(best.hitVec)))best=hit;
        }
        return best;
    }
    @Override public boolean onBlockActivated(World w,BlockPos pos,IBlockState s,EntityPlayer p,EnumHand hand,EnumFacing side,float x,float y,float z){
        RobotArmTile arm=tile(w,pos);if(arm==null)return false;
        boolean empty=p.getHeldItem(hand).isEmpty();
        Vec fromCenter=new Vec(x*16-8,y*16-8,z*16-8);
        Vec normal=arm.pose().normal;
        double depth=fromCenter.dot(normal);
        boolean pedestal=depth>=-8.01&&depth<=-4&&fromCenter.subtract(normal.scale(depth)).length()<=8;
        if(hand==EnumHand.MAIN_HAND&&(p.getHeldItem(hand).getItem()==com.vandorlabs.items.ModItems.CONFIGURIZER
                ||empty&&(arm.payload().isEmpty()||pedestal||p.isSneaking()))){
            if(!com.vandorlabs.items.ConfigurationAccess.canEditDialog(p,w,pos))return false;
            if(!w.isRemote)p.openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_ROBOT_ARM,w,pos.getX(),pos.getY(),pos.getZ());
            return true;
        }
        return arm.interact(p,hand);
    }
    // Tools with onItemUseFirst (including wireless remotes) must also be attachable.
    @SubscribeEvent public static void attach(PlayerInteractEvent.RightClickBlock event){
        if(event.getItemStack().getItem()==com.vandorlabs.items.ModItems.ALIGNIFIER&&!event.getEntityPlayer().isSneaking())return;
        if(!(event.getWorld().getBlockState(event.getPos()).getBlock() instanceof RobotArmBlock))return;
        event.setUseItem(net.minecraftforge.fml.common.eventhandler.Event.Result.DENY);
        event.setUseBlock(net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW);
    }
    @Override public void breakBlock(World w,BlockPos pos,IBlockState s){
        RobotArmTile arm=tile(w,pos);
        if(!w.isRemote&&arm!=null)spawnAsEntity(w,pos,arm.detach());
        super.breakBlock(w,pos,s);
    }
}
