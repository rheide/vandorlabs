package com.vandorlabs.vehicle;

import com.vandorlabs.navigation.NavigationVehicle;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.RedstoneChannelMember;
import com.vandorlabs.redstone.RedstoneChannels;
import com.vandorlabs.tiles.TileEntityConstructor;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Receive on the physical world's bus while the hull or Arm owns the observer. */
final class VehicleObserverSignals {
    private final Map<TileEntityConstructor, Receiver> receivers=new IdentityHashMap<>();

    void update(World world,List<TileEntityConstructor> hull,List<TileEntityConstructor> payload){
        if(receivers.isEmpty()&&hull.isEmpty()&&payload.isEmpty())return;
        RedstoneChannels.beginTransfer(world);
        try{
            for(TileEntityConstructor observer:hull)if(VehicleResources.live(observer))track(world,observer);
            for(TileEntityConstructor observer:payload)track(world,observer);
            Iterator<Receiver> entries=receivers.values().iterator();
            while(entries.hasNext()){
                Receiver receiver=entries.next();
                if(!receiver.seen){RedstoneChannels.unregister(receiver);entries.remove();}
                else receiver.seen=false;
            }
        }finally{RedstoneChannels.endTransfer(world);}
    }

    private void track(World world,TileEntityConstructor observer){
        BlockPos local=observer.getPos();
        BlockPos position=new BlockPos(NavigationVehicle.point(observer.getWorld(),new Vec3d(local).addVector(.5,.5,.5),local));
        Receiver receiver=receivers.get(observer);
        if(receiver==null){
            receiver=new Receiver(world,observer,position);
            receivers.put(observer,receiver);
            // The saved screen state may have come from a different physical signal.
            observer.setChannelSignal(false);
            observer.refreshInputs();
            RedstoneChannels.register(receiver);
        }else{
            boolean moved=!position.equals(receiver.position);
            receiver.position=position;
            ChannelList channels=observer.getRedstoneChannels();
            if(!channels.equals(receiver.channels)){
                ChannelList previous=receiver.channels;
                receiver.channels=channels;
                RedstoneChannels.channelChanged(receiver,previous);
            }else if(moved&&!channels.isEmpty())RedstoneChannels.positionChanged(receiver);
        }
        receiver.seen=true;
    }

    void close(){
        for(Receiver receiver:receivers.values())RedstoneChannels.unregister(receiver);
        receivers.clear();
    }

    private static final class Receiver implements RedstoneChannelMember {
        private final TileEntity anchor=new TileEntity(){};
        private final TileEntityConstructor observer;
        private BlockPos position;
        private ChannelList channels;
        private boolean seen;

        Receiver(World world,TileEntityConstructor observer,BlockPos position){
            anchor.setWorld(world);
            this.observer=observer;
            this.position=position;
            channels=observer.getRedstoneChannels();
        }

        @Override public TileEntity channelTile(){return anchor;}
        @Override public BlockPos channelPosition(){return position;}
        @Override public boolean isChannelMemberActive(){return VehicleResources.live(observer);}
        @Override public int getRedstoneChannel(){return channels.first();}
        @Override public ChannelList getRedstoneChannels(){return channels;}
        @Override public ChannelList transmittedChannels(){return ChannelList.EMPTY;}
        @Override public int transmissionRange(){return -1;}
        @Override public void setRedstoneChannel(int ignored){throw new UnsupportedOperationException();}
        @Override public boolean hasLocalRedstoneSignal(){return false;}
        @Override public void setChannelSignal(boolean powered){observer.setChannelSignal(powered);}
    }
}
