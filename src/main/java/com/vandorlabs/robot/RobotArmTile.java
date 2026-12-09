package com.vandorlabs.robot;

import com.vandorlabs.blocks.DisplayArmShape;
import com.vandorlabs.display.DisplayArmGeometry.Box;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import com.vandorlabs.display.RobotArmPose;
import com.vandorlabs.items.ConfigurationAccess;
import com.vandorlabs.world.LoadedTileIndex;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;

public final class RobotArmTile extends TileEntity {
    public static final LoadedTileIndex<RobotArmTile> INDEX=new LoadedTileIndex<>(RobotArmTile.class);
    private Vec target;
    private int joints=RobotArmPose.MIN_JOINTS,length=RobotArmPose.DEFAULT_LENGTH,style=RobotArmPose.FOUNDRY;
    public int joints(){return joints;}
    public int length(){return length;}
    public int style(){return style;}

    void configure(int nextJoints,int nextLength,int nextStyle){
        if(joints==nextJoints&&length==nextLength&&style==nextStyle)return;
        Vec previous=pose().tip;
        joints=nextJoints;length=nextLength;style=nextStyle;
        pose=new RobotArmPose(poseFace,previous,joints,length,style);
        target=pose.tip;shape=null;changed();
    }
    private RobotArmPose pose;
    private DisplayArmShape shape;
    private int poseFace=-1;
    private ItemStack payload=ItemStack.EMPTY;

    public RobotArmPose pose(){
        IBlockState state=world.getBlockState(pos);
        int face=state.getBlock() instanceof RobotArmBlock?state.getValue(RobotArmBlock.FACE).getIndex():1;
        if(pose==null||poseFace!=face){
            poseFace=face;
            pose=new RobotArmPose(face,target==null?RobotArmPose.home(face):target,joints,length,style);
            shape=null;
        }
        return pose;
    }

    public DisplayArmShape shape(){
        RobotArmPose arm=pose();
        if(shape==null){
            if(payload.isEmpty())shape=new DisplayArmShape(arm.boxes,arm.bounds);
            else{
                List<Box> parts=new ArrayList<>(arm.boxes);
                Box held=new Box(RobotArmPose.STEEL,arm.attachment,RobotArmPose.X,RobotArmPose.Y,RobotArmPose.Z,4,4,4);
                parts.add(held);
                shape=new DisplayArmShape(parts,arm.bounds.union(held.bounds()));
            }
        }
        return shape;
    }

    public void move(Vec goal){
        if(!Double.isFinite(goal.x)||!Double.isFinite(goal.y)||!Double.isFinite(goal.z))return;
        // Quantizing only the input avoids useless saves and packets from idle hand movement.
        Vec next=new Vec(Math.rint(goal.x*4)/4,Math.rint(goal.y*4)/4,Math.rint(goal.z*4)/4);
        if(target!=null&&next.subtract(target).length()<1e-8)return;
        RobotArmPose before=pose(),after=new RobotArmPose(poseFace,next,joints,length,style);
        if(before.tip.subtract(after.tip).length()<.01)return;
        pose=after;target=after.tip;shape=null;changed();
    }

    public ItemStack payload(){return payload;}

    public boolean interact(EntityPlayer player,EnumHand hand){
        if(!ConfigurationAccess.canEditDialog(player,world,pos))return false;
        ItemStack held=player.getHeldItem(hand);
        if(payload.isEmpty()&&held.isEmpty())return false;
        if(world.isRemote)return true;
        if(payload.isEmpty()){
            payload=held.copy();
            payload.setCount(1);
            if(!player.capabilities.isCreativeMode)held.shrink(1);
        }else if(held.isEmpty()){
            player.setHeldItem(hand,detach());
        }else return true;
        shape=null;changed();return true;
    }

    ItemStack detach(){ItemStack previous=payload;payload=ItemStack.EMPTY;shape=null;return previous;}
    private void changed(){
        markDirty();IBlockState state=world.getBlockState(pos);world.notifyBlockUpdate(pos,state,state,2);
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag){
        super.writeToNBT(tag);
        tag.setByte("Elbows",(byte)joints);tag.setByte("QuarterBlocks",(byte)length);tag.setByte("Style",(byte)style);
        if(target!=null){tag.setDouble("TipX",target.x);tag.setDouble("TipY",target.y);tag.setDouble("TipZ",target.z);}
        if(!payload.isEmpty())tag.setTag("Payload",payload.writeToNBT(new NBTTagCompound()));
        return tag;
    }
    @Override public void readFromNBT(NBTTagCompound tag){
        super.readFromNBT(tag);
        joints=net.minecraft.util.math.MathHelper.clamp(tag.getInteger("Elbows"),RobotArmPose.MIN_JOINTS,RobotArmPose.MAX_JOINTS);
        length=tag.hasKey("QuarterBlocks",99)?net.minecraft.util.math.MathHelper.clamp(tag.getInteger("QuarterBlocks"),RobotArmPose.MIN_LENGTH,RobotArmPose.MAX_LENGTH):RobotArmPose.DEFAULT_LENGTH;
        style=tag.getByte("Style")==RobotArmPose.PRISM?RobotArmPose.PRISM:RobotArmPose.FOUNDRY;
        double x=tag.getDouble("TipX"),y=tag.getDouble("TipY"),z=tag.getDouble("TipZ");
        target=tag.hasKey("TipX",99)&&tag.hasKey("TipY",99)&&tag.hasKey("TipZ",99)
                &&Math.abs(x)<96&&Math.abs(y)<96&&Math.abs(z)<96?new Vec(x,y,z):null;
        payload=tag.hasKey("Payload",10)?new ItemStack(tag.getCompoundTag("Payload")):ItemStack.EMPTY;
        pose=null;shape=null;
    }
    @Override public NBTTagCompound getUpdateTag(){return writeToNBT(new NBTTagCompound());}
    @Override public SPacketUpdateTileEntity getUpdatePacket(){return new SPacketUpdateTileEntity(pos,0,getUpdateTag());}
    @Override public void onDataPacket(NetworkManager network,SPacketUpdateTileEntity packet){readFromNBT(packet.getNbtCompound());}
    @Override public AxisAlignedBB getRenderBoundingBox(){return shape().bounds.offset(pos).grow(.2);}
    @Override public void onLoad(){super.onLoad();INDEX.add(this);}
    @Override public void onChunkUnload(){INDEX.remove(this);super.onChunkUnload();}
    @Override public void invalidate(){INDEX.remove(this);super.invalidate();}
}
