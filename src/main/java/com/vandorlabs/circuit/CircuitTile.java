package com.vandorlabs.circuit;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3i;

public final class CircuitTile extends TileEntity {
    public final CircuitDesign design=new CircuitDesign();
    public EnumFacing top=EnumFacing.NORTH;
    private int[] outputs=new int[4];
    public EnumFacing normal(){return world.getBlockState(pos).getValue(CircuitBlock.NORMAL);}
    public EnumFacing edge(int i){
        if(i==0)return top;if(i==2)return top.getOpposite();
        Vec3i right=normal().getDirectionVec().crossProduct(top.getDirectionVec());
        EnumFacing side=EnumFacing.getFacingFromVector(right.getX(),right.getY(),right.getZ());
        return i==1?side.getOpposite():side;
    }
    public int power(EnumFacing side){for(int i=0;i<4;i++)if(edge(i)==side)return outputs[i];return 0;}
    public void changed(){if(world!=null&&!world.isRemote)world.scheduleUpdate(pos,getBlockType(),1);}
    void place(EnumFacing facing,ItemStack stack){
        top=facing;
        if(stack.hasTagCompound())design.read(stack.getTagCompound().getCompoundTag(CircuitDesign.KEY));
        markDirty();world.notifyBlockUpdate(pos,world.getBlockState(pos),world.getBlockState(pos),3);changed();
    }
    public void readFromNBT(NBTTagCompound tag){
        super.readFromNBT(tag);top=EnumFacing.getFront(tag.getByte("Top"));design.read(tag.getCompoundTag(CircuitDesign.KEY));
        int[] saved=tag.getIntArray("Outputs");outputs=saved.length==4?saved:new int[4];
    }
    public NBTTagCompound writeToNBT(NBTTagCompound tag){
        super.writeToNBT(tag);tag.setByte("Top",(byte)top.getIndex());tag.setTag(CircuitDesign.KEY,design.write());tag.setIntArray("Outputs",outputs);return tag;
    }
    public NBTTagCompound getUpdateTag(){return writeToNBT(new NBTTagCompound());}
    public SPacketUpdateTileEntity getUpdatePacket(){return new SPacketUpdateTileEntity(pos,0,getUpdateTag());}
    public void onDataPacket(NetworkManager manager,SPacketUpdateTileEntity packet){readFromNBT(packet.getNbtCompound());}
}
