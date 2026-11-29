package com.vandorlabs.network;

import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.container.ContainerAPU;
import com.vandorlabs.redstone.ChannelList;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** APU dialog settings: run mode, activation channels, and RF-level and fuel-level transmit channels. */
public final class MessageAPU implements IMessage {
    private int window,mode;private int[] receive,rf,fuel;
    public MessageAPU(){}
    public MessageAPU(int window,int mode,ChannelList receive,ChannelList rf,ChannelList fuel){this.window=window;this.mode=mode;this.receive=receive.toArray();this.rf=rf.toArray();this.fuel=fuel.toArray();}
    @Override public void fromBytes(ByteBuf b){window=b.readInt();mode=b.readUnsignedByte();receive=list(b);rf=list(b);fuel=list(b);}
    @Override public void toBytes(ByteBuf b){b.writeInt(window);b.writeByte(mode);write(b,receive);write(b,rf);write(b,fuel);}
    private static int[] list(ByteBuf b){int n=b.readUnsignedByte();if(n>ChannelList.MAX_CHANNELS||b.readableBytes()<n*4)throw new IllegalArgumentException("Invalid APU channels");int[] out=new int[n];for(int i=0;i<n;i++)out[i]=b.readInt();return out;}
    private static void write(ByteBuf b,int[] values){b.writeByte(values.length);for(int v:values)b.writeInt(v);}
    public static final class Handler implements IMessageHandler<MessageAPU,IMessage> {
        @Override public IMessage onMessage(MessageAPU m,MessageContext context){
            EntityPlayerMP player=context.getServerHandler().player;
            player.getServerWorld().addScheduledTask(()->{
                if(!(player.openContainer instanceof ContainerAPU)||player.openContainer.windowId!=m.window||m.mode<0||m.mode>=ApuRules.MODES)return;
                ContainerAPU container=(ContainerAPU)player.openContainer;
                if(!container.canInteractWith(player)||!com.vandorlabs.items.ConfigurationAccess.canConfigure(player))return;
                try{container.tile.configure(m.mode,ChannelList.of(m.receive),ChannelList.of(m.rf),ChannelList.of(m.fuel));}
                catch(IllegalArgumentException invalid){/* Ignore malformed channel lists. */}
            });
            return null;
        }
    }
}
