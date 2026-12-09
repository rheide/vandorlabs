package com.vandorlabs.circuit;

import com.vandorlabs.blocks.BlockWirelessRedstone;
import com.vandorlabs.redstone.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** One logical endpoint per component, indexed at the containing physical plate. */
final class CircuitWireless implements RedstoneChannelMember {
    private final CircuitWorld world;
    private final BlockPos pos;
    private final ChannelList channels;
    private final boolean transmitter;
    private final int range;
    private final EnumFacing facing;
    private boolean active;
    private int level;
    CircuitWireless(CircuitTile owner,CircuitWorld world,BlockPos pos,NBTTagCompound config){
        this.world=world;this.pos=pos;
        channels=ChannelData.read(config,0);range=config.getInteger("Range");
        transmitter=((BlockWirelessRedstone)world.getBlockState(pos).getBlock()).transmitter;
        facing=world.getBlockState(pos).getValue(BlockWirelessRedstone.FACING);
    }
    void open(){active=true;sample();RedstoneChannels.register(this);}
    void close(){active=false;RedstoneChannels.unregister(this);}
    void sample(){
        if(!transmitter || !active)return;
        int value=world.getRedstonePower(pos.offset(facing),facing);
        if(value!=level){level=value;RedstoneChannels.inputChanged(this);}
    }
    int power(EnumFacing side){return !transmitter&&side==facing.getOpposite()?level:0;}
    public TileEntity channelTile(){return world.physical();}
    public boolean isChannelMemberActive(){return active&&RedstoneChannelMember.super.isChannelMemberActive();}
    public int getRedstoneChannel(){return channels.first();}
    public ChannelList getRedstoneChannels(){return transmitter?ChannelList.EMPTY:channels;}
    public ChannelList transmittedChannels(){return transmitter?channels:ChannelList.EMPTY;}
    public int transmissionRange(){return transmitter?range:-1;}
    public void setRedstoneChannel(int value){}
    public boolean hasLocalRedstoneSignal(){return transmitter&&level>0;}
    public int localSignalLevel(int channel){return transmitter?level:0;}
    public void setChannelSignal(boolean value){setChannelLevel(value?15:0);}
    public void setChannelLevel(int value){
        if(!active||transmitter||value==level)return;
        level=value;world.changed();world.notifyNeighborsOfStateChange(pos,world.getBlockState(pos).getBlock(),true);
    }
}
