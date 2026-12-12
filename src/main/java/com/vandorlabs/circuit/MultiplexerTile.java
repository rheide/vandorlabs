package com.vandorlabs.circuit;

import com.vandorlabs.redstone.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;

/** One physical connector. All directions are relative to the connector viewed from above the plate. */
public final class MultiplexerTile extends TileEntity implements ITickable,RedstoneChannelMember {
    public static final int OFF=0,IN=1,OUT=2,LEFT=3,BACK=4,RIGHT=5;
    public static final class Settings {
        public EnumFacing top=EnumFacing.NORTH;
        public int range=16;
        public final int[] mode=new int[8],channel=new int[8];
        public final String[] label=new String[8];
        public Settings(){java.util.Arrays.fill(label,"");}
        public void read(NBTTagCompound tag){
            top=EnumFacing.getFront(tag.getByte("Top"));
            range=Math.max(4,Math.min(256,tag.getInteger("Range")));
            for(int i=0;i<8;i++){
                int m=tag.getByte("Mode"+i);
                mode[i]=m>=0&&m<=RIGHT?m:OFF;
                channel[i]=Math.max(0,tag.getInteger("Channel"+i));
                String name=net.minecraft.util.ChatAllowedCharacters.filterAllowedCharacters(tag.getString("Label"+i));
                label[i]=name.substring(0,Math.min(16,name.length()));
            }
        }
        public NBTTagCompound write(NBTTagCompound tag){
            tag.setByte("Top",(byte)top.getIndex());
            tag.setInteger("Range",range);
            for(int i=0;i<8;i++){
                tag.setByte("Mode"+i,(byte)mode[i]);
                tag.setInteger("Channel"+i,channel[i]);
                tag.setString("Label"+i,label[i]);
            }
            return tag;
        }
    }
    public final Settings settings=new Settings();
    private ChannelList channels=ChannelList.EMPTY;
    private int inputs,outputs;
    private boolean ready;
    public boolean linked;
    private final int[] pulses=new int[8];
    public EnumFacing normal(){return world.getBlockState(pos).getValue(MultiplexerBlock.NORMAL);}
    public static EnumFacing right(EnumFacing normal,EnumFacing top){return CircuitTile.rightEdge(normal,top);}
    public int level(int pin){return CircuitBus.level(inputs|outputs,pin);}
    int input(EnumFacing face,EnumFacing direction){
        return face==normal()&&direction==settings.top?inputs:0;
    }
    private CircuitTile peer(EnumFacing direction){
        BlockPos target=pos.offset(direction);
        if(!world.isBlockLoaded(target))return null;
        TileEntity t=world.getTileEntity(target);
        if(!(t instanceof CircuitTile))return null;
        CircuitTile c=(CircuitTile)t;
        return c.normal()==normal()&&c.accepts(direction.getOpposite())?c:null;
    }
    void attach(EnumFacing direction){
        for(int i=0;i<4&&peer(direction)==null;i++)direction=right(normal(),direction);
        settings.top=direction;
        markDirty();sync();
    }
    public void configure(Settings next){
        if(next.top.getAxis()==normal().getAxis())return;
        boolean reroute=settings.top!=next.top||settings.range!=next.range||
                !java.util.Arrays.equals(settings.mode,next.mode)||!java.util.Arrays.equals(settings.channel,next.channel);
        if(ready&&reroute)RedstoneChannels.unregister(this);
        settings.read(next.write(new NBTTagCompound()));
        if(reroute){
            java.util.Arrays.fill(pulses,0);
            inputs=outputs=0;
            if(ready){register();update();}
        }
        markDirty();sync();
    }
    private void register(){
        int[] values=new int[8];
        for(int i=0;i<8;i++)if(settings.mode[i]==OUT)values[i]=settings.channel[i];
        channels=ChannelList.of(values);
        RedstoneChannels.register(this);
    }
    @Override public void onLoad(){
        if(world.isRemote||world instanceof CircuitWorld)return;
        com.vandorlabs.tiles.DeferredTileLoad.schedule(this,()->{ready=true;register();});
    }
    private void detach(){if(ready)RedstoneChannels.unregister(this);ready=false;}
    @Override public void invalidate(){detach();super.invalidate();}
    @Override public void onChunkUnload(){detach();super.onChunkUnload();}
    void test(int pin){if(settings.mode[pin]!=OFF)pulses[pin]=20;}
    private int wire(EnumFacing face){
        BlockPos p=pos.offset(face);
        return world.isBlockLoaded(p)?world.getRedstonePower(p,face):0;
    }
    @Override public void update(){
        if(!ready||world.isRemote)return;
        EnumFacing top=settings.top,right=right(normal(),top);
        CircuitTile other=peer(top);
        int bus=other==null?0:other.bus(top.getOpposite());
        int in=0,out=0;
        for(int i=0;i<8;i++){
            int value;
            switch(settings.mode[i]){
                case IN:value=settings.channel[i]==0?0:RedstoneChannels.level(world,pos,settings.channel[i]);break;
                case OUT:value=CircuitBus.level(bus,i);break;
                case LEFT:value=wire(right.getOpposite());break;
                case BACK:value=wire(top.getOpposite());break;
                case RIGHT:value=wire(right);break;
                default:continue;
            }
            if(pulses[i]>0){pulses[i]--;value=15;}
            if(settings.mode[i]==OUT)out|=CircuitBus.signal(i,value);
            else in|=CircuitBus.signal(i,value);
        }
        if(inputs==in&&outputs==out&&linked==(other!=null))return;
        boolean transmit=outputs!=out;
        inputs=in;outputs=out;linked=other!=null;
        if(transmit)RedstoneChannels.inputChanged(this);
        sync();
    }
    public TileEntity channelTile(){return this;}
    public int getRedstoneChannel(){return 0;}
    public void setRedstoneChannel(int ignored){}
    public void setChannelSignal(boolean ignored){}
    public boolean hasLocalRedstoneSignal(){return outputs!=0;}
    public ChannelList transmittedChannels(){return channels;}
    public int transmissionRange(){return settings.range;}
    public int localSignalLevel(int channel){
        int value=0;
        for(int i=0;i<8;i++)if(settings.mode[i]==OUT&&settings.channel[i]==channel)value=Math.max(value,level(i));
        return value;
    }
    private void sync(){
        net.minecraft.block.state.IBlockState state=world.getBlockState(pos);
        world.notifyBlockUpdate(pos,state,state,2);
    }
    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag){return settings.write(super.writeToNBT(tag));}
    @Override public void readFromNBT(NBTTagCompound tag){
        super.readFromNBT(tag);settings.read(tag);
        inputs=tag.getInteger("Live");outputs=0;linked=tag.getBoolean("Linked");
    }
    @Override public NBTTagCompound getUpdateTag(){
        NBTTagCompound tag=writeToNBT(new NBTTagCompound());
        tag.setInteger("Live",inputs|outputs);tag.setBoolean("Linked",linked);return tag;
    }
    @Override public SPacketUpdateTileEntity getUpdatePacket(){return new SPacketUpdateTileEntity(pos,0,getUpdateTag());}
    @Override public void onDataPacket(NetworkManager network,SPacketUpdateTileEntity packet){readFromNBT(packet.getNbtCompound());}
}
