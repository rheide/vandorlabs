package com.vandorlabs.network;

import com.vandorlabs.container.ContainerAnimatedScreenSelector;
import com.vandorlabs.container.ContainerProgrammableGlass;
import com.vandorlabs.items.ConfigurationAccess;
import com.vandorlabs.navigation.NavigationMap;
import com.vandorlabs.redstone.ChannelData;
import com.vandorlabs.redstone.ChannelList;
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

/** Configure a display on Programmable Glass or Programmable Diagonal Glass. */
public final class MessageGlassVehicleDisplay implements IMessage {
    private BlockPos pos;
    private int choice;
    private ChannelList channels;
    public MessageGlassVehicleDisplay(){}
    public MessageGlassVehicleDisplay(BlockPos pos,int choice){this.pos=pos;this.choice=choice;}
    public MessageGlassVehicleDisplay(BlockPos pos,ChannelList channels){
        this(pos,NavigationMap.SURFACE);
        this.channels=channels;
    }
    @Override public void fromBytes(ByteBuf b){
        if(b.readableBytes()<12)throw new IllegalArgumentException("Incomplete glass display settings");
        pos=BlockPos.fromLong(b.readLong());choice=b.readInt();
        if(b.isReadable()){
            channels=ChannelData.read(b,-1);
            if(choice!=NavigationMap.SURFACE||channels==null)
                throw new IllegalArgumentException("Invalid glass Navigation channels");
        }
    }
    @Override public void toBytes(ByteBuf b){
        b.writeLong(pos.toLong());b.writeInt(choice);
        if(channels!=null)ChannelData.write(b,channels);
    }

    public static final class Handler implements IMessageHandler<MessageGlassVehicleDisplay,IMessage> {
        @Override public IMessage onMessage(MessageGlassVehicleDisplay m,MessageContext context){
            EntityPlayerMP player=context.getServerHandler().player;
            player.getServerWorld().addScheduledTask(()->{
                if(m.pos==null||GlassVehicleDisplay.clamp(m.choice)!=m.choice
                        ||!ConfigurationAccess.canConfigure(player)||!ConfigurationAccess.canEditDialog(player,player.world,m.pos))return;
                TileEntity tile=player.world.getTileEntity(m.pos);
                if(tile instanceof TileEntityProgrammableGlass&&player.openContainer instanceof ContainerProgrammableGlass){
                    ContainerProgrammableGlass container=(ContainerProgrammableGlass)player.openContainer;
                    if(container.tile!=tile||!container.canInteractWith(player)
                            ||player.world.getBlockState(m.pos).getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableCornerGlass)return;
                    TileEntityProgrammableGlass glass=(TileEntityProgrammableGlass)tile;
                    if(m.channels==null)glass.setVehicleDisplay(m.choice);
                    else if(glass.getVehicleDisplay()==NavigationMap.SURFACE)glass.setNavigationChannels(m.channels);
                }else if(tile instanceof TileEntityAnimatedScreenSelector&&player.openContainer instanceof ContainerAnimatedScreenSelector
                        &&tile.getBlockType() instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass){
                    ContainerAnimatedScreenSelector container=(ContainerAnimatedScreenSelector)player.openContainer;
                    if(container.getTileEntity()!=tile||!container.canInteractWith(player))return;
                    TileEntityAnimatedScreenSelector glass=(TileEntityAnimatedScreenSelector)tile;
                    if(m.channels==null)glass.setGlassVehicleDisplay(m.choice);
                    else if(glass.getGlassVehicleDisplay()==NavigationMap.SURFACE)glass.setRedstoneChannels(m.channels);
                }
            });
            return null;
        }
    }
}
