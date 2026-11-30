package com.vandorlabs.client;

import com.vandorlabs.surface.TextureJoinOwner;
import com.vandorlabs.surface.TextureJoinSettings;
import com.vandorlabs.ui.WallVariantDialog;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.tileentity.TileEntity;

/** Apply the texture join action from Forge's programmable editors. */
final class TextureJoinPane {
    static boolean action(GuiButton button,TileEntity tile){
        if(button.id!=WallVariantDialog.TEXTURE_JOIN||!(tile instanceof TextureJoinOwner))return false;
        TextureJoinOwner owner=(TextureJoinOwner)tile;TextureJoinSettings next=owner.textureJoin().cycleDirection(GuiOptionCycle.direction());
        owner.setTextureJoin(next);
        com.vandorlabs.network.PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageTextureJoin(tile.getPos(),next));return true;
    }
    private TextureJoinPane(){}
}
