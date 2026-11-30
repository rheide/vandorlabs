package com.vandorlabs.neoforge.seating;

import com.vandorlabs.neoforge.screen.NativeScreenMenu;
import com.vandorlabs.redstone.ChannelList;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Sends the four banks as one bounded, authenticated pilot edit. */
public record NativeCockpitPilotPayload(BlockPos pos, int window, NativeCockpitPilot pilot) implements CustomPacketPayload {
    private static final Type<NativeCockpitPilotPayload> TYPE = new Type<>(ResourceLocation.parse("vandorlabs:cockpit_pilot"));
    private static final StreamCodec<RegistryFriendlyByteBuf, NativeCockpitPilotPayload> CODEC = new StreamCodec<>() {
        @Override public NativeCockpitPilotPayload decode(RegistryFriendlyByteBuf buffer) {
            var pos=buffer.readBlockPos();
            int window=buffer.readVarInt();
            boolean taxi=buffer.readBoolean();
            int activation=buffer.readUnsignedByte();
            var banks=new ArrayList<ChannelList>(4);
            for (int i=0;i<4;i++) {
                int count=buffer.readUnsignedByte();
                if (count>ChannelList.MAX_CHANNELS || buffer.readableBytes()<count*4)
                    throw new IllegalArgumentException("Cockpit pilot bank size");
                var values=new int[count];
                for (int j=0;j<count;j++) values[j]=buffer.readInt();
                banks.add(ChannelList.of(values));
            }
            if (buffer.isReadable()) throw new IllegalArgumentException("Trailing cockpit pilot options");
            return new NativeCockpitPilotPayload(pos,window,new NativeCockpitPilot(taxi,activation,banks));
        }

        @Override public void encode(RegistryFriendlyByteBuf buffer,NativeCockpitPilotPayload value) {
            buffer.writeBlockPos(value.pos);
            buffer.writeVarInt(value.window);
            buffer.writeBoolean(value.pilot.taxi());
            buffer.writeByte(value.pilot.activation());
            for (var bank : value.pilot.banks()) {
                buffer.writeByte(bank.size());
                for (int channel : bank.toArray()) buffer.writeInt(channel);
            }
        }
    };

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE,CODEC,(message,context)->context.enqueueWork(()->{
            if (!(context.player() instanceof ServerPlayer actor)) return;
            var menu=NativeScreenMenu.editing(actor,message.pos,message.window);
            if (menu!=null && menu.programmableCockpit()) menu.cockpitOwner().configureCockpitPilot(message.pilot);
        }));
    }
}
