package com.vandorlabs.network;

import com.vandorlabs.robot.RobotArmContainer;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.*;

/** A single slider edit applies to the Robot Arm in the player's current authorized window. */
public final class MessageRobotArmAngle implements IMessage {
    private int window,axis,degrees;
    private com.vandorlabs.redstone.ChannelList channels;
    public MessageRobotArmAngle(){}
    public MessageRobotArmAngle(int window,com.vandorlabs.redstone.ChannelList channels){
        this.window=window;this.channels=channels;
    }
    public MessageRobotArmAngle(int window,int axis,int degrees){
        this.window=window;this.axis=axis;this.degrees=degrees;
    }
    @Override public void toBytes(ByteBuf buffer){
        if(channels!=null){
            buffer.writeByte(window).writeByte(255);
            for(int channel:channels.toArray())buffer.writeInt(channel);
            return;
        }
        buffer.writeByte(window).writeByte(axis).writeShort(degrees);
    }
    @Override public void fromBytes(ByteBuf buffer){
        if(buffer.readableBytes()>=2&&buffer.getUnsignedByte(buffer.readerIndex()+1)==255){
            window=buffer.readUnsignedByte();buffer.skipBytes(1);
            if(buffer.readableBytes()%4!=0||buffer.readableBytes()>4*com.vandorlabs.redstone.ChannelList.MAX_CHANNELS)
                throw new IllegalArgumentException("Invalid Robot Arm channel list");
            int[] values=new int[buffer.readableBytes()/4];
            for(int i=0;i<values.length;i++)values[i]=buffer.readInt();
            channels=com.vandorlabs.redstone.ChannelList.of(values);
            return;
        }
        if(buffer.readableBytes()!=4)throw new IllegalArgumentException("Invalid Robot Arm slider packet length");
        window=buffer.readUnsignedByte();axis=buffer.readUnsignedByte();degrees=buffer.readShort();
    }
    public static final class Handler implements IMessageHandler<MessageRobotArmAngle,IMessage>{
        @Override public IMessage onMessage(MessageRobotArmAngle message,MessageContext context){
            EntityPlayerMP player=context.getServerHandler().player;
            player.getServerWorld().addScheduledTask(()->{
                if(!(player.openContainer instanceof RobotArmContainer)||player.openContainer.windowId!=message.window)return;
                RobotArmContainer controls=(RobotArmContainer)player.openContainer;
                if(!controls.canInteractWith(player))return;
                if(message.channels!=null)controls.tile.channels(message.channels);
                else controls.tile.setAngle(message.axis,message.degrees);
            });
            return null;
        }
    }
}
