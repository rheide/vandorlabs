package com.vandorlabs.circuit;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3i;

public final class CircuitTile extends TileEntity implements net.minecraft.util.ITickable {
    public final CircuitDesign design=new CircuitDesign();
    public EnumFacing top=EnumFacing.NORTH;
    private int[] outputs=new int[4];
    private CircuitWorld simulation;
    private PassiveCircuit passive;
    private final int[] inputs=new int[4];
    private boolean sampling;
    private NBTTagCompound pending=new NBTTagCompound();
    private boolean dirty=true,ready;
    public void onLoad(){com.vandorlabs.tiles.DeferredTileLoad.schedule(this,()->{ready=true;dirty=true;});}
    public void invalidate(){close();super.invalidate();}
    public void onChunkUnload(){if(simulation!=null)pending=simulation.save();close();super.onChunkUnload();}
    private void close(){passive=null;if(simulation!=null){CircuitWorld previous=simulation;simulation=null;previous.close();}}
    public void update(){
        if(world==null||world.isRemote||(!ready&&!(world instanceof CircuitWorld)))return;
        if(passive==null && simulation==null){
            if(design.empty())return;
            passive=PassiveCircuit.compile(design);
            if(passive==null){simulation=new CircuitWorld(this);simulation.initialize(design,pending);}
            pending=new NBTTagCompound();dirty=true;
        }
        if(dirty)sample();
        if(passive!=null)return;
        simulation.advance();
        if(simulation.takeChanges())publishOutputs();
    }
    private void sample(){
        if(sampling)return;
        sampling=true;dirty=false;
        try{for(int i=0;i<4;i++){
            EnumFacing side=edge(i);
            inputs[i]=(world instanceof CircuitWorld || world.isBlockLoaded(pos.offset(side)))?world.getRedstonePower(pos.offset(side),side):0;
            if(simulation!=null)simulation.input(i,inputs[i]);
        }if(passive!=null)publishOutputs();}finally{sampling=false;}
    }
    private void publishOutputs(){
        boolean changed=false;
        for(int i=0;i<4;i++){int next=passive==null?simulation.output(i):passive.output(i,inputs);if(next!=outputs[i]){outputs[i]=next;changed=true;}}
        if(changed){markDirty();world.notifyNeighborsOfStateChange(pos,getBlockType(),true);}
    }
    public EnumFacing normal(){return world.getBlockState(pos).getValue(CircuitBlock.NORMAL);}
    public EnumFacing edge(int i){
        if(i==0)return top;if(i==2)return top.getOpposite();
        Vec3i right=normal().getDirectionVec().crossProduct(top.getDirectionVec());
        EnumFacing side=EnumFacing.getFacingFromVector(right.getX(),right.getY(),right.getZ());
        return i==1?side.getOpposite():side;
    }
    public int power(EnumFacing side){for(int i=0;i<4;i++)if(edge(i)==side)return outputs[i];return 0;}
    public void changed(){dirty=true;if((passive!=null||simulation!=null)&&!world.isRemote&&!sampling){sample();if(simulation!=null&&simulation.takeChanges())publishOutputs();}}
    void place(EnumFacing facing,ItemStack stack){
        top=facing;
        if(stack.hasTagCompound())design.read(stack.getTagCompound().getCompoundTag(CircuitDesign.KEY));
        markDirty();world.notifyBlockUpdate(pos,world.getBlockState(pos),world.getBlockState(pos),3);changed();
    }
    public void readFromNBT(NBTTagCompound tag){
        super.readFromNBT(tag);close();pending=tag.getCompoundTag("Runtime");dirty=true;top=EnumFacing.getFront(tag.getByte("Top"));design.read(tag.getCompoundTag(CircuitDesign.KEY));
        int[] saved=tag.getIntArray("Outputs");outputs=saved.length==4?saved:new int[4];
    }
    public NBTTagCompound writeToNBT(NBTTagCompound tag){
        super.writeToNBT(tag);tag.setByte("Top",(byte)top.getIndex());tag.setTag(CircuitDesign.KEY,design.write());tag.setIntArray("Outputs",outputs);if(simulation!=null||!pending.hasNoTags())tag.setTag("Runtime",simulation!=null?simulation.save():pending.copy());return tag;
    }
    public NBTTagCompound getUpdateTag(){NBTTagCompound tag=super.writeToNBT(new NBTTagCompound());tag.setByte("Top",(byte)top.getIndex());tag.setTag(CircuitDesign.KEY,design.write());return tag;}
    public SPacketUpdateTileEntity getUpdatePacket(){return new SPacketUpdateTileEntity(pos,0,getUpdateTag());}
    public void onDataPacket(NetworkManager manager,SPacketUpdateTileEntity packet){readFromNBT(packet.getNbtCompound());}
}
