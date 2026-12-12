package com.vandorlabs.network;

import com.vandorlabs.container.ContainerSynthesisTower;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.*;

/** Design selection or a bounded Circuit Builder name; no client-supplied inventory or processing values. */
public final class MessageSynthesisTower implements IMessage {
    private int window,design;
    private BlockPos pos;
    private String name;
    public MessageSynthesisTower(int window,BlockPos pos,String name){this(window,pos,0);this.name=name;}
    public MessageSynthesisTower(){}
    public MessageSynthesisTower(int window,BlockPos pos,int design){this.window=window;this.pos=pos;this.design=design;}
    @Override public void toBytes(ByteBuf b){
        b.writeInt(window);b.writeLong(pos.toLong());
        if(name==null)b.writeByte(design);
        else {b.writeByte(255);new net.minecraft.network.PacketBuffer(b).writeString(name);}
    }
    @Override public void fromBytes(ByteBuf b){
        if(b.readableBytes()<13)throw new IllegalArgumentException("Malformed Synthesis selection");
        window=b.readInt();pos=BlockPos.fromLong(b.readLong());design=b.readUnsignedByte();
        name=null;
        if(design==255){
            name=new net.minecraft.network.PacketBuffer(b).readString(com.vandorlabs.circuit.CircuitDesign.NAME_LIMIT);
            design=0;
        }
        if(b.isReadable())throw new IllegalArgumentException("Trailing Synthesis data");
    }
    public static boolean apply(EntityPlayerMP player,MessageSynthesisTower message){
        if(!player.getServerWorld().isCallingFromMinecraftThread()||message.pos==null||message.design<0||message.design>127||!(player.openContainer instanceof ContainerSynthesisTower))return false;
        ContainerSynthesisTower container=(ContainerSynthesisTower)player.openContainer;
        if(container.windowId!=message.window||!container.tile.getPos().equals(message.pos)||!container.canInteractWith(player))return false;
        if(message.name!=null){
            if(!container.tile.circuitBuilder()||container.tile.processing())return false;
            container.tile.circuitBoard.rename(message.name);
            container.tile.synthesisChanged();
            return true;
        }
        if(!container.tile.builderRecipes().contains(container.tile.builderRecipe(message.design))||message.design!=container.tile.builderRecipeIndex(container.tile.builderRecipe(message.design)))return false;container.tile.selectDesign(message.design);return true;
    }
    public static final class Handler implements IMessageHandler<MessageSynthesisTower,IMessage>{
        @Override public IMessage onMessage(MessageSynthesisTower message,MessageContext context){EntityPlayerMP player=context.getServerHandler().player;player.getServerWorld().addScheduledTask(()->apply(player,message));return null;}
    }
}
