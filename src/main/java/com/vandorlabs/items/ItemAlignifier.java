package com.vandorlabs.items;

import com.vandorlabs.VandorLabs;
import com.vandorlabs.blocks.DisplayArmInteractions;
import com.vandorlabs.display.AlignifierMotion;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import com.vandorlabs.tiles.TileEntityDisplayArm;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.World;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/** Keep the grabbed point at its starting distance while the player holds Use. */
public final class ItemAlignifier extends Item {
    public static int mode(ItemStack stack){
        return stack.hasTagCompound()?AlignifierMotion.mode(stack.getTagCompound().getInteger("AlignmentMode")):0;
    }
    @Override public String getItemStackDisplayName(ItemStack stack){
        return super.getItemStackDisplayName(stack)+" ("+AlignifierMotion.label(mode(stack))+")";
    }
    private final Map<EntityPlayer,Drag> drags=new WeakHashMap<>();
    private static final class Drag {
        final TileEntity tile;
        final Block block;
        final Consumer<EntityPlayer> motion;
        Drag(TileEntity tile,Consumer<EntityPlayer> motion){
            this.tile=tile;
            this.block=tile.getWorld().getBlockState(tile.getPos()).getBlock();
            this.motion=motion;
        }
        boolean valid(EntityPlayer player){
            BlockPos pos=tile.getPos();
            return !tile.isInvalid()&&ConfigurationAccess.canEditDialog(player,tile.getWorld(),pos)
                    &&player.world.getTileEntity(pos)==tile&&player.world.getBlockState(pos).getBlock()==block;
        }
    }
    public ItemAlignifier(){
        setRegistryName("vandorlabs","alignifier");setUnlocalizedName("vandorlabs.alignifier");
        setCreativeTab(VandorLabs.VANDOR_LABS_TAB);setMaxStackSize(1);
    }
    @Override public int getMaxItemUseDuration(ItemStack stack){return 72000;}
    @Override public EnumActionResult onItemUseFirst(EntityPlayer p,World w,BlockPos pos,EnumFacing side,float x,float y,float z,EnumHand hand){
        return grab(p,hand);
    }
    @Override public ActionResult<ItemStack> onItemRightClick(World w,EntityPlayer p,EnumHand hand){
        return new ActionResult<>(grab(p,hand),p.getHeldItem(hand));
    }
    private EnumActionResult grab(EntityPlayer p,EnumHand hand){
        if(hand!=EnumHand.MAIN_HAND)return EnumActionResult.PASS;
        if(p.isSneaking()){
            if(!p.world.isRemote){
                ItemStack tool=p.getHeldItem(hand);
                tool.setTagInfo("AlignmentMode",new net.minecraft.nbt.NBTTagInt((mode(tool)+1)%AlignifierMotion.MODES));
                p.inventory.markDirty();
                p.sendStatusMessage(new net.minecraft.util.text.TextComponentString(tool.getDisplayName()),true);
            }
            return EnumActionResult.SUCCESS;
        }
        Vec3d eye=p.getPositionEyes(1),end=eye.add(p.getLookVec().scale(p.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue()));
        RayTraceResult hit=p.world.rayTraceBlocks(eye,end,false,false,false);
        AlignifierFixture fixture=hit==null?null:AlignifierFixture.find(p.world,hit.getBlockPos());
        RayTraceResult armHit=DisplayArmInteractions.trace(p.world,eye,end);
        if(armHit!=null&&(fixture==null||eye.squareDistanceTo(armHit.hitVec)<eye.squareDistanceTo(hit.hitVec))){
            RayTraceResult wall=p.world.rayTraceBlocks(eye,end,false,true,false);
            if(wall==null||wall.getBlockPos().equals(armHit.getBlockPos())||eye.squareDistanceTo(wall.hitVec)>=eye.squareDistanceTo(armHit.hitVec)){
                TileEntity raw=p.world.getTileEntity(armHit.getBlockPos());
                if(raw instanceof com.vandorlabs.robot.RobotArmTile)
                    return grabRobot(p,hand,(com.vandorlabs.robot.RobotArmTile)raw,armHit.hitVec,eye);
                if(raw instanceof TileEntityDisplayArm)return grabArm(p,hand,(TileEntityDisplayArm)raw,eye,eye.distanceTo(armHit.hitVec));
            }
        }
        if(fixture==null)return EnumActionResult.PASS;
        if(!ConfigurationAccess.canEditDialog(p,p.world,hit.getBlockPos())
                ||!ConfigurationAccess.canEditDialog(p,p.world,fixture.tile.getPos()))return EnumActionResult.FAIL;
        int mode=mode(p.getHeldItem(hand));
        if(!fixture.kind.supports(mode)){
            if(!p.world.isRemote)p.sendStatusMessage(new net.minecraft.util.text.TextComponentString(
                    fixture.kind.supports(AlignifierMotion.AIM)?"Use Position or Aim for this fixture":"Use Position to move this seat"),true);
            return EnumActionResult.SUCCESS;
        }
        if(!p.world.isRemote){
            AlignifierMotion.FixtureDrag motion=new AlignifierMotion.FixtureDrag(vector(eye),eye.distanceTo(hit.hitVec),p.rotationYaw,p.rotationPitch);
            drags.put(p,new Drag(fixture.tile,fixture.motion(motion,mode)));
        }
        p.setActiveHand(hand);
        return EnumActionResult.SUCCESS;
    }
    private EnumActionResult grabRobot(EntityPlayer player,EnumHand hand,com.vandorlabs.robot.RobotArmTile arm,Vec3d hit,Vec3d eye){
        if(!ConfigurationAccess.canEditDialog(player,player.world,arm.getPos()))return EnumActionResult.FAIL;
        if(!player.world.isRemote){
            double distance=eye.distanceTo(hit);
            Vec start=arm.pose().tip;
            drags.put(player,new Drag(arm,p->{
                Vec3d observed=p.getPositionEyes(1).add(p.getLookVec().scale(distance));
                arm.move(start.add(vector(observed.subtract(hit)).scale(16)));
            }));
        }
        player.setActiveHand(hand);
        return EnumActionResult.SUCCESS;
    }
    private EnumActionResult grabArm(EntityPlayer player,EnumHand hand,TileEntityDisplayArm arm,Vec3d eye,double distance){
        if(!ConfigurationAccess.canEditDialog(player,player.world,arm.getPos()))return EnumActionResult.FAIL;
        if(!player.world.isRemote){
            AlignifierMotion.Drag motion=new AlignifierMotion.Drag(vector(eye),distance,arm.getArmSettings(),
                    player.rotationYaw,player.rotationPitch,mode(player.getHeldItem(hand)));
            drags.put(player,new Drag(arm,p->{
                EnumFacing front=arm.getScreenFacing();
                arm.setArmSettings(motion.adjust(arm.getArmSettings(),vector(p.getPositionEyes(1)),
                        new Vec(front.getFrontOffsetX(),front.getFrontOffsetY(),front.getFrontOffsetZ()),p.rotationYaw,p.rotationPitch));
            }));
        }
        player.setActiveHand(hand);
        return EnumActionResult.SUCCESS;
    }
    @Override public void onUsingTick(ItemStack stack,EntityLivingBase living,int count){
        if(!(living instanceof EntityPlayer)||living.world.isRemote)return;
        EntityPlayer player=(EntityPlayer)living;
        Drag drag=drags.get(player);
        if(drag==null||!drag.valid(player)){
            player.stopActiveHand();return;
        }
        drag.motion.accept(player);
    }
    static Vec vector(Vec3d vec){return new Vec(vec.x,vec.y,vec.z);}
    @Override public void onPlayerStoppedUsing(ItemStack stack,World world,EntityLivingBase player,int time){if(!world.isRemote)drags.remove(player);}
}
