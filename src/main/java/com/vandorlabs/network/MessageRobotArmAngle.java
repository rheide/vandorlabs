package com.vandorlabs.network;

import com.vandorlabs.robot.RobotArmContainer;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.*;

/** A single slider edit applies to the Robot Arm in the player's current authorized window. */
public final class MessageRobotArmAngle implements IMessage {
    private int window,axis,degrees;
    public MessageRobotArmAngle(){}
    public MessageRobotArmAngle(int window,int axis,int degrees){
        this.window=window;this.axis=axis;this.degrees=degrees;
    }
    @Override public void toBytes(ByteBuf buffer){
        buffer.writeByte(window).writeByte(axis).writeShort(degrees);
    }
    @Override public void fromBytes(ByteBuf buffer){
        if(buffer.readableBytes()!=4)throw new IllegalArgumentException("Invalid Robot Arm slider packet length");
        window=buffer.readUnsignedByte();axis=buffer.readUnsignedByte();degrees=buffer.readShort();
    }
    public static final class Handler implements IMessageHandler<MessageRobotArmAngle,IMessage>{
        @Override public IMessage onMessage(MessageRobotArmAngle message,MessageContext context){
            EntityPlayerMP player=context.getServerHandler().player;
            player.getServerWorld().addScheduledTask(()->{
                if(!(player.openContainer instanceof RobotArmContainer)||player.openContainer.windowId!=message.window)return;
                RobotArmContainer controls=(RobotArmContainer)player.openContainer;
                if(controls.canInteractWith(player))controls.tile.setAngle(message.axis,message.degrees);
            });
            return null;
        }
    }
}
