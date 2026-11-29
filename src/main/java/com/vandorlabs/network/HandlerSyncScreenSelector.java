package com.vandorlabs.network;

import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Client -> server: apply selector GUI edits to the tile entity. */
public class HandlerSyncScreenSelector implements IMessageHandler<MessageSyncScreenSelector, IMessage> {

    @Override
    public IMessage onMessage(MessageSyncScreenSelector message, MessageContext ctx) {
        EntityPlayerMP player = ctx.getServerHandler().player;
        if (player == null || player.world == null || message.getPos() == null
                || message.getSelectedScreen() == null) {
            return null;
        }

        player.getServerWorld().addScheduledTask(() -> {
            if (!player.world.isBlockLoaded(message.getPos())) {
                return;
            }
            TileEntity raw = player.world.getTileEntity(message.getPos());
            if (!(raw instanceof TileEntityAnimatedScreenSelector)) {
                return;
            }
            TileEntityAnimatedScreenSelector te = (TileEntityAnimatedScreenSelector) raw;
            // The opener must still be in range, and the screen id must be a
            // real display block (never trust client strings for rendering).
            if (!com.vandorlabs.items.ConfigurationAccess.canConfigure(player) || !te.isUsableByPlayer(player)) {
                return;
            }
            if (!ModBlocks.DISPLAY_SCREEN_IDS.contains(message.getSelectedScreen())) {
                return;
            }
            if (message.getRedstoneChannel() < 0 || message.getRedstoneChannels()==null) return;
            java.util.List<TileEntityAnimatedScreenSelector> chipGroup=te.getBlockType().getClass()==com.vandorlabs.blocks.BlockAnimatedScreenSelector.class&&te.hasChipSurface(0)?com.vandorlabs.tiles.DisplayEditGroups.members(te):java.util.Collections.singletonList(te);
            for(TileEntityAnimatedScreenSelector member:chipGroup)if(!com.vandorlabs.blocks.ScreenChipGroups.canEdit(player,member))return;
            long before=te.getSettingsRevision();
            te.setSelectedScreen(message.getSelectedScreen());
            te.setRedstoneEnabled(message.isRedstoneEnabled());
            te.setRedstoneInverted(message.isRedstoneInverted());
            te.setDisplayMode(message.getDisplayMode());
            te.setFramed(message.isFramed());
            te.setAnimationSpeedIndex(message.getAnimationSpeedIndex());
            for(TileEntityAnimatedScreenSelector member:chipGroup)if(member!=te&&member.baseAnimationSpeed()!=message.getAnimationSpeedIndex()){member.setAnimationSpeedIndex(message.getAnimationSpeedIndex());player.world.notifyBlockUpdate(member.getPos(),player.world.getBlockState(member.getPos()),player.world.getBlockState(member.getPos()),2);}
            te.setInputPanel(message.getInputPanel());
            te.setSecondaryInputPanel(message.getSecondaryInputPanel());
            te.setRedstoneChannels(message.getRedstoneChannels());
            te.setHousingTexture(message.getHousingTexture());
            if(te.getBlockType()==ModBlocks.PROGRAMMABLE_DIAGONAL_SCREEN
                &&player.openContainer instanceof com.vandorlabs.container.ContainerAnimatedScreenSelector){
                com.vandorlabs.container.ContainerAnimatedScreenSelector menu=(com.vandorlabs.container.ContainerAnimatedScreenSelector)player.openContainer;
                if(menu.getTileEntity()==te&&menu.canInteractWith(player))te.setShallowDiagonalScreen(message.isSmallInput());
            }
            else if (player.world.getBlockState(message.getPos()).getBlock()
                    == ModBlocks.PROGRAMMABLE_INPUT || te instanceof com.vandorlabs.tiles.TileEntityDisplayArm || player.world.getBlockState(message.getPos()).getBlock()==ModBlocks.PROGRAMMABLE_FULL_INPUT) {
                te.setSmallInput(message.isSmallInput());
            }
            if(te.getSettingsRevision()==before)return;
            player.world.notifyBlockUpdate(message.getPos(),
                    te.getWorld().getBlockState(message.getPos()),
                    te.getWorld().getBlockState(message.getPos()), 3);
        });

        return null;
    }
}
