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
public final class ItemAlignifier extends Item {
    private static final String[] MODES={"Position","Aim","Depth / Roll"};

    public static int mode(ItemStack stack){
        return stack.hasTagCompound()?MathHelper.clamp(stack.getTagCompound().getInteger("AlignmentMode"),0,MODES.length-1):0;
    }
    @Override public String getItemStackDisplayName(ItemStack stack){
        return super.getItemStackDisplayName(stack)+" ("+MODES[mode(stack)]+")";
    }
    private final Map<EntityPlayer,Drag> drags=new WeakHashMap<>();
    private static final class Drag {
        final TileEntityDisplayArm arm;
        final Vec3d point;
        final double distance;
        final DisplayArmSettings start;
        final float yaw,pitch;
        final int mode;
        Drag(EntityPlayer player,TileEntityDisplayArm arm, Vec3d point, double distance){
            yaw=player.rotationYaw;pitch=player.rotationPitch;mode=mode(player.getHeldItemMainhand());
            this.arm=arm;this.point=point;this.distance=distance;start=arm.getArmSettings();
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
                tool.setTagInfo("AlignmentMode",new net.minecraft.nbt.NBTTagInt((mode(tool)+1)%MODES.length));
                p.inventory.markDirty();
                p.sendStatusMessage(new net.minecraft.util.text.TextComponentString(tool.getDisplayName()),true);
            }
            return EnumActionResult.SUCCESS;
        }
        Vec3d eye=p.getPositionEyes(1),end=eye.add(p.getLookVec().scale(p.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue()));
        RayTraceResult hit=DisplayArmInteractions.trace(p.world,eye,end);
        if(hit==null)return EnumActionResult.PASS;
        RayTraceResult wall=p.world.rayTraceBlocks(eye,end,false,true,false);
        if(wall!=null&&!wall.getBlockPos().equals(hit.getBlockPos())&&eye.squareDistanceTo(wall.hitVec)<eye.squareDistanceTo(hit.hitVec))return EnumActionResult.PASS;
        if(!ConfigurationAccess.canEditDialog(p,p.world,hit.getBlockPos()))return EnumActionResult.FAIL;
        if(!p.world.isRemote)drags.put(p,new Drag(p,(TileEntityDisplayArm)p.world.getTileEntity(hit.getBlockPos()),hit.hitVec,eye.distanceTo(hit.hitVec)));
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
        int x=pose.right,y=pose.height,z=pose.forward,yaw=pose.yaw,pitch=pose.pitch,roll=pose.roll;
        int horizontal=Math.round(MathHelper.wrapDegrees(player.rotationYaw-drag.yaw)*2);
        float up=drag.pitch-player.rotationPitch;
        switch(drag.mode){
            case 0:
                x=offset(drag.start.right,delta.dotProduct(new Vec3d(right.getDirectionVec())));
                y=offset(drag.start.height,delta.y);
                z=offset(drag.start.forward,delta.dotProduct(new Vec3d(front.getDirectionVec())));
                break;
            case 1:
                yaw=MathHelper.clamp(drag.start.yaw+horizontal,-180,180);
                pitch=MathHelper.clamp(drag.start.pitch+Math.round(up*2),-90,90);
                break;
            case 2:
                z=offset(drag.start.forward,up/2);
                roll=MathHelper.clamp(drag.start.roll+horizontal,-180,180);
                break;
            default: throw new IllegalStateException("Invalid alignment mode");
        }
        drag.arm.setArmSettings(new DisplayArmSettings(pose.half,pose.input,x,y,z,yaw,pitch,roll));
    }
    private static int offset(int original,double delta){return MathHelper.clamp(original+(int)Math.round(delta),-8,8);}
    @Override public void onPlayerStoppedUsing(ItemStack stack,World world,EntityLivingBase player,int time){if(!world.isRemote)drags.remove(player);}
}
