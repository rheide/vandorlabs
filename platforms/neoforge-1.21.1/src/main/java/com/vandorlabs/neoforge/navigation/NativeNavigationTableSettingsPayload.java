package com.vandorlabs.neoforge.navigation;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.redstone.ChannelList;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record NativeNavigationTableSettingsPayload(BlockPos pos,int window,int texture,ChannelList channels,
                                                    NativeNavigationTableDisplay playback) implements CustomPacketPayload {
    public static final Type<NativeNavigationTableSettingsPayload> TYPE=
            new Type<>(ResourceLocation.fromNamespaceAndPath("vandorlabs","navigation_table_settings"));
    public static final StreamCodec<RegistryFriendlyByteBuf,NativeNavigationTableSettingsPayload> CODEC=
            new StreamCodec<>() {
                @Override public NativeNavigationTableSettingsPayload decode(RegistryFriendlyByteBuf buffer){
                    if(buffer.readableBytes()<19||buffer.readableBytes()>19+ChannelList.MAX_CHANNELS*4)
                        throw new IllegalArgumentException("Table settings length");
                    var pos=buffer.readBlockPos();
                    int window=buffer.readInt(),texture=buffer.readInt();
                    int flags=buffer.readUnsignedByte(),speed=buffer.readUnsignedByte(),count=buffer.readUnsignedByte();
                    if(flags>3||count>ChannelList.MAX_CHANNELS||buffer.readableBytes()!=count*4)
                        throw new IllegalArgumentException("Table display flags or channel count");
                    int[] values=new int[count];
                    for(int i=0;i<count;i++){
                        values[i]=buffer.readInt();
                        if(values[i]<0)throw new IllegalArgumentException("Negative table channel");
                    }
                    return new NativeNavigationTableSettingsPayload(pos,window,texture,ChannelList.of(values),
                            new NativeNavigationTableDisplay((flags&1)!=0,speed,(flags&2)!=0));
                }
                @Override public void encode(RegistryFriendlyByteBuf buffer,NativeNavigationTableSettingsPayload payload){
                    buffer.writeBlockPos(payload.pos);
                    buffer.writeInt(payload.window);
                    buffer.writeInt(payload.texture);
                    buffer.writeByte((payload.playback.animated()?1:0)|(payload.playback.redstone()?2:0));
                    buffer.writeByte(payload.playback.speed());
                    buffer.writeByte(payload.channels.size());
                    for(int channel:payload.channels.toArray())buffer.writeInt(channel);
                }
            };

    @Override public Type<NativeNavigationTableSettingsPayload> type(){return TYPE;}

    public static void register(RegisterPayloadHandlersEvent event){
        event.registrar("2").playToServer(TYPE,CODEC,(payload,context)->context.enqueueWork(()->{
            if(context.player() instanceof ServerPlayer actor&&actor.getServer().isSameThread()
                    &&actor.containerMenu instanceof NativeNavigationTableMenu menu&&menu.containerId==payload.window
                    &&menu.tile.getBlockPos().equals(payload.pos)&&menu.stillValid(actor)
                    &&(payload.texture==-5||payload.texture==-1||payload.texture==-2||ModernFinishCatalog.validChoice(payload.texture)))
                menu.tile.configure(payload.texture,payload.playback,payload.channels);
        }));
    }
}
