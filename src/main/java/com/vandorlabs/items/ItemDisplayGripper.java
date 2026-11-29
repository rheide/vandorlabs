package com.vandorlabs.items;

import com.vandorlabs.VandorLabs;
import com.vandorlabs.blocks.DisplayArmInteractions;
import com.vandorlabs.display.DisplayArmSettings;
import com.vandorlabs.tiles.TileEntityDisplayArm;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.World;

import java.util.Map;
import java.util.WeakHashMap;

/** Keep the grabbed point at its starting distance while the player holds Use. */
public final class ItemDisplayGripper extends Item {
    private final Map<EntityPlayer,Drag> drags=new WeakHashMap<>();
    private static final class Drag {
        final TileEntityDisplayArm arm;
        final Vec3d point;
        final double distance;
        final DisplayArmSettings start;
        Drag(TileEntityDisplayArm arm, Vec3d point, double distance){
            this.arm=arm;this.point=point;this.distance=distance;start=arm.getArmSettings();
        }
    }
    public ItemDisplayGripper(){
        setRegistryName("vandorlabs","display_gripper");setUnlocalizedName("vandorlabs.display_gripper");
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
        Vec3d eye=p.getPositionEyes(1),end=eye.add(p.getLookVec().scale(p.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue()));
        RayTraceResult hit=DisplayArmInteractions.trace(p.world,eye,end);
        if(hit==null||hand!=EnumHand.MAIN_HAND)return EnumActionResult.PASS;
        RayTraceResult wall=p.world.rayTraceBlocks(eye,end,false,true,false);
        if(wall!=null&&!wall.getBlockPos().equals(hit.getBlockPos())&&eye.squareDistanceTo(wall.hitVec)<eye.squareDistanceTo(hit.hitVec))return EnumActionResult.PASS;
        if(!ConfigurationAccess.canEditDialog(p,p.world,hit.getBlockPos()))return EnumActionResult.FAIL;
        if(!p.world.isRemote)drags.put(p,new Drag((TileEntityDisplayArm)p.world.getTileEntity(hit.getBlockPos()),hit.hitVec,eye.distanceTo(hit.hitVec)));
        p.setActiveHand(hand);
        return EnumActionResult.SUCCESS;
    }
    @Override public void onUsingTick(ItemStack stack,EntityLivingBase living,int count){
        if(!(living instanceof EntityPlayer)||living.world.isRemote)return;
        EntityPlayer player=(EntityPlayer)living;
        Drag drag=drags.get(player);
        if(drag==null||drag.arm.isInvalid()||!ConfigurationAccess.canEditDialog(player,drag.arm.getWorld(),drag.arm.getPos())){
            player.stopActiveHand();return;
        }
        Vec3d delta=player.getPositionEyes(1).add(player.getLookVec().scale(drag.distance)).subtract(drag.point).scale(16);
        EnumFacing front=drag.arm.getScreenFacing(),right=front.rotateYCCW();
        DisplayArmSettings pose=drag.arm.getArmSettings();
        drag.arm.setArmSettings(new DisplayArmSettings(pose.half,pose.input,
                offset(drag.start.right,delta.dotProduct(new Vec3d(right.getDirectionVec()))),offset(drag.start.height,delta.y),
                offset(drag.start.forward,delta.dotProduct(new Vec3d(front.getDirectionVec()))),pose.yaw,pose.pitch,pose.roll));
    }
    private static int offset(int original,double delta){return MathHelper.clamp(original+(int)Math.round(delta),-8,8);}
    @Override public void onPlayerStoppedUsing(ItemStack stack,World world,EntityLivingBase player,int time){if(!world.isRemote)drags.remove(player);}
}
