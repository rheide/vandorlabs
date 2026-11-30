package com.vandorlabs.client;

import com.vandorlabs.blocks.*;
import com.vandorlabs.navigation.NavigationMap;
import com.vandorlabs.network.MessageGlassVehicleDisplay;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.screen.VehicleInstrument;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** Incomplete loaded discovery cannot certify a new chip owner. */
public final class NavigationBoundaryChecks {
    public static void main(String[] args){
        net.minecraft.init.Bootstrap.register();BlockPos start=new BlockPos(15,80,8);
        LoadedPlaneConnections.Scan partial=LoadedPlaneConnections.scan(start,PanelPlane.of(EnumFacing.UP),p->p.getX()<16,p->{
            if(p.getX()>=16)throw new AssertionError("Queried unloaded candidate");return p.equals(start);
        },257);
        if(partial.complete||partial.members.size()!=1)throw new AssertionError("Unloaded boundary certified a complete assembly");
        LoadedPlaneConnections.Scan complete=LoadedPlaneConnections.scan(start,PanelPlane.of(EnumFacing.UP),p->true,p->p.equals(start),257);
        if(!complete.complete||complete.members.size()!=1)throw new AssertionError("Complete singleton rejected");
        LoadedPlaneConnections.Scan capped=LoadedPlaneConnections.scan(start,PanelPlane.of(EnumFacing.UP),p->true,p->true,257);
        if(capped.complete||capped.members.size()!=257)throw new AssertionError("Unbounded traversal accepted");
        glassSettings();
        System.out.println("Navigation boundaries PASS loaded-only discovery and bounded glass settings packets");
    }

    private static void glassSettings(){
        BlockPos pos=new BlockPos(11,72,-14);
        int status=VehicleInstrument.STATUS.choice;
        roundtrip(new MessageGlassVehicleDisplay(pos,status),12);
        roundtrip(new MessageGlassVehicleDisplay(pos,NavigationMap.SURFACE),12);
        roundtrip(new MessageGlassVehicleDisplay(pos,ChannelList.EMPTY),13);
        roundtrip(new MessageGlassVehicleDisplay(pos,ChannelList.of(22,719)),21);
        rejected(Unpooled.buffer().writeLong(pos.toLong()).writeByte(0));
        rejected(Unpooled.buffer().writeLong(pos.toLong()).writeInt(status).writeByte(0));
        rejected(Unpooled.buffer().writeLong(pos.toLong()).writeInt(NavigationMap.SURFACE).writeByte(255));
        rejected(Unpooled.buffer().writeLong(pos.toLong()).writeInt(NavigationMap.SURFACE).writeByte(1));
        rejected(Unpooled.buffer().writeLong(pos.toLong()).writeInt(NavigationMap.SURFACE).writeByte(1).writeInt(-9));
        rejected(Unpooled.buffer().writeLong(pos.toLong()).writeInt(NavigationMap.SURFACE).writeByte(0).writeByte(0));
    }

    private static void roundtrip(MessageGlassVehicleDisplay original,int length){
        ByteBuf sent=Unpooled.buffer(),received=Unpooled.buffer();
        try{
            original.toBytes(sent);
            if(sent.readableBytes()!=length)throw new AssertionError("Unexpected glass settings wire length");
            MessageGlassVehicleDisplay copy=new MessageGlassVehicleDisplay();
            copy.fromBytes(sent.duplicate());
            copy.toBytes(received);
            if(!sent.equals(received))throw new AssertionError("Glass settings changed in transit");
        }finally{
            sent.release();received.release();
        }
    }

    private static void rejected(ByteBuf malformed){
        try{
            new MessageGlassVehicleDisplay().fromBytes(malformed);
            throw new AssertionError("Malformed glass settings packet accepted");
        }catch(IllegalArgumentException expected){
            // A channel edit must be applied in full or rejected before world access.
        }finally{
            malformed.release();
        }
    }
}
