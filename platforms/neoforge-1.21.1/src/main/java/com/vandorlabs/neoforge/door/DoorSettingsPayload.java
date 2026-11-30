package com.vandorlabs.neoforge.door;

import com.vandorlabs.redstone.ChannelList;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Authenticated Door edits use 30+4N bytes, with two optional bytes for Iris and frame settings. */
public record DoorSettingsPayload(BlockPos pos,int window,NativeDoorEdit edit,ChannelList channels) implements CustomPacketPayload {
    public static final Type<DoorSettingsPayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("vandorlabs","door_settings"));
    private static final int HEADER_BYTES=30, IRIS_BYTES=2;
    private static boolean flag(int value){if(value>1)throw new IllegalArgumentException("Invalid door boolean");return value!=0;}
    public static final StreamCodec<RegistryFriendlyByteBuf,DoorSettingsPayload> CODEC=new StreamCodec<>(){
        public DoorSettingsPayload decode(RegistryFriendlyByteBuf b){
            if(b.readableBytes()<HEADER_BYTES||b.readableBytes()>HEADER_BYTES+IRIS_BYTES+4*ChannelList.MAX_CHANNELS)throw new IllegalArgumentException("Invalid bounded door payload length");
            BlockPos pos=b.readBlockPos();
            int window=b.readInt(),design=b.readUnsignedByte(),detail=b.readUnsignedByte();
            boolean framed=flag(b.readUnsignedByte());
            int direction=b.readUnsignedByte(),depth=b.readUnsignedByte();
            boolean sliding=flag(b.readUnsignedByte()),hinges=flag(b.readUnsignedByte());
            int trigger=b.readUnsignedByte();
            boolean panel=flag(b.readUnsignedByte());
            int mode=b.readUnsignedByte(),security=b.readUnsignedByte(),allowed=b.readUnsignedByte();
            int layout=b.readUnsignedByte(),face=b.readInt(),count=b.readUnsignedByte();
            int extra=b.readableBytes()-count*4;
            if(window<0||count>ChannelList.MAX_CHANNELS||(extra!=0&&extra!=IRIS_BYTES))throw new IllegalArgumentException("Invalid door settings/channel count");
            for(int i=0;i<count;i++)if(b.getInt(b.readerIndex()+i*4)<0)throw new IllegalArgumentException("Negative door channel");
            int blades=0;
            boolean diagonal=false;
            if(extra==IRIS_BYTES){
                int offset=b.readerIndex()+count*4;
                blades=b.getUnsignedByte(offset);
                diagonal=flag(b.getUnsignedByte(offset+1));
                if(!NativeDoorSettings.validIrisBlades(blades))throw new IllegalArgumentException("Invalid Iris blade count");
            }
            var edit=new NativeDoorEdit(design,detail,framed,direction,depth,sliding,hinges,trigger,panel,mode,security,allowed,face,layout,blades,diagonal);
            if(!edit.valid())throw new IllegalArgumentException("Invalid door settings");
            int[] values=new int[count];
            for(int i=0;i<count;i++)values[i]=b.readInt();
            b.skipBytes(extra);
            return new DoorSettingsPayload(pos,window,edit,ChannelList.of(values));
        }
        public void encode(RegistryFriendlyByteBuf b,DoorSettingsPayload p){
            if(p.pos==null||p.window<0||p.edit==null||!p.edit.valid()||p.channels==null)throw new IllegalArgumentException("Invalid door settings");
            var e=p.edit;
            b.writeBlockPos(p.pos);
            b.writeInt(p.window);
            b.writeByte(e.design());
            b.writeByte(e.detail());
            b.writeBoolean(e.framed());
            b.writeByte(e.direction());
            b.writeByte(e.depth());
            b.writeBoolean(e.sliding());
            b.writeBoolean(e.hinges());
            b.writeByte(e.trigger());
            b.writeBoolean(e.panel());
            b.writeByte(e.panelMode());
            b.writeByte(e.securityMode());
            b.writeByte(e.allowed());
            b.writeByte(e.layout());
            b.writeInt(e.faceTexture());
            b.writeByte(p.channels.size());
            for(int i=0;i<p.channels.size();i++)b.writeInt(p.channels.get(i));
            if(e.includesIrisSettings()){
                b.writeByte(e.irisBlades());
                b.writeBoolean(e.diagonalFrameCorners());
            }
        }
    };
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
