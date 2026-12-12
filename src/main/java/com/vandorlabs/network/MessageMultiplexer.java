package com.vandorlabs.network;

import com.vandorlabs.circuit.*;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.common.network.simpleimpl.*;

public final class MessageMultiplexer implements IMessage {
    private int window;
    private MultiplexerTile.Settings settings=new MultiplexerTile.Settings();
    public MessageMultiplexer(){}
    public MessageMultiplexer(int window,MultiplexerTile.Settings settings){this.window=window;this.settings=settings;}
    public void toBytes(ByteBuf buffer){
        PacketBuffer data=new PacketBuffer(buffer);
        data.writeByte(window).writeByte(settings.top.getIndex()).writeShort(settings.range);
        for(int i=0;i<8;i++){
            data.writeByte(settings.mode[i]).writeInt(settings.channel[i]);
            data.writeString(settings.label[i]);
        }
    }
    public void fromBytes(ByteBuf buffer){
        PacketBuffer data=new PacketBuffer(buffer);
        window=data.readUnsignedByte();
        settings.top=EnumFacing.getFront(data.readUnsignedByte());
        settings.range=data.readUnsignedShort();
        for(int i=0;i<8;i++){
            settings.mode[i]=data.readUnsignedByte();
            settings.channel[i]=data.readInt();
            settings.label[i]=data.readString(16);
        }
    }
    public static final class Handler implements IMessageHandler<MessageMultiplexer,IMessage>{
        public IMessage onMessage(MessageMultiplexer message,MessageContext context){
            EntityPlayerMP player=context.getServerHandler().player;
            player.getServerWorld().addScheduledTask(()->{
                if(!(player.openContainer instanceof MultiplexerContainer))return;
                MultiplexerContainer container=(MultiplexerContainer)player.openContainer;
                if(container.windowId==message.window&&container.canInteractWith(player))container.tile.configure(message.settings);
            });
            return null;
        }
    }
}
