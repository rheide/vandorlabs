package com.vandorlabs.network;

import com.vandorlabs.orbit.OrbitMapping;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.*;

public final class MessageOrbit implements IMessage {
    public OrbitMapping mapping;
    public boolean crossing;
    public MessageOrbit() {}
    public MessageOrbit(OrbitMapping mapping, boolean crossing) { this.mapping = mapping; this.crossing = crossing; }
    public void toBytes(ByteBuf buf) { buf.writeDouble(mapping.scale).writeDouble(mapping.entry).writeBoolean(crossing); }
    public void fromBytes(ByteBuf buf) { mapping = new OrbitMapping(buf.readDouble(), buf.readDouble()); crossing = buf.readBoolean(); }
    public static final class Handler implements IMessageHandler<MessageOrbit,IMessage> {
        public IMessage onMessage(MessageOrbit msg, MessageContext ctx) {
            com.vandorlabs.VandorLabs.proxy.orbitMapping(msg);
            return null;
        }
    }
}
