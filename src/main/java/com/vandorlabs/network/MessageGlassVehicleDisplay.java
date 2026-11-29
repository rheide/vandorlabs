package com.vandorlabs.network;

import com.vandorlabs.container.ContainerAnimatedScreenSelector;
import com.vandorlabs.container.ContainerProgrammableGlass;
import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntityProgrammableGlass;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Choose the Vehicle Status panel (or none) shown on Programmable Glass or Programmable Diagonal Glass. */
public final class MessageGlassVehicleDisplay implements IMessage {
    private BlockPos pos;private int choice;
    public MessageGlassVehicleDisplay(){}
    public MessageGlassVehicleDisplay(BlockPos pos,int choice){this.pos=pos;this.choice=choice;}
    @Override public void fromBytes(ByteBuf b){pos=BlockPos.fromLong(b.readLong());choice=b.readInt();}
    @Override public void toBytes(ByteBuf b){b.writeLong(pos.toLong());b.writeInt(choice);}

    public static final class Handler implements IMessageHandler<MessageGlassVehicleDisplay,IMessage> {
        @Override public IMessage onMessage(MessageGlassVehicleDisplay m,MessageContext context){
            EntityPlayerMP player=context.getServerHandler().player;
            player.getServerWorld().addScheduledTask(()->{
                if(m.pos==null||GlassVehicleDisplay.clamp(m.choice)!=m.choice||!player.world.isBlockLoaded(m.pos)
                        ||!com.vandorlabs.items.ConfigurationAccess.canConfigure(player))return;
                TileEntity tile=player.world.getTileEntity(m.pos);
                if(tile instanceof TileEntityProgrammableGlass&&player.openContainer instanceof ContainerProgrammableGlass){
                    ContainerProgrammableGlass container=(ContainerProgrammableGlass)player.openContainer;
                    if(container.tile!=tile||!container.canInteractWith(player)
                            ||player.world.getBlockState(m.pos).getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableCornerGlass)return;
                    ((TileEntityProgrammableGlass)tile).setVehicleDisplay(m.choice);
                }else if(tile instanceof TileEntityAnimatedScreenSelector&&player.openContainer instanceof ContainerAnimatedScreenSelector
                        &&tile.getBlockType() instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass){
                    ContainerAnimatedScreenSelector container=(ContainerAnimatedScreenSelector)player.openContainer;
                    if(container.getTileEntity()!=tile||!container.canInteractWith(player))return;
                    ((TileEntityAnimatedScreenSelector)tile).setGlassVehicleDisplay(m.choice);
                }
            });
            return null;
        }
    }
}
