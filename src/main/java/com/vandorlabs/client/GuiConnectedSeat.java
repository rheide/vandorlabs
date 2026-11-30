package com.vandorlabs.client;

import com.vandorlabs.tiles.TileEntityConnectedSeat;
import com.vandorlabs.container.ContainerProgrammableChair;
import com.vandorlabs.network.*;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.SeatDialogLayout;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;

public final class GuiConnectedSeat extends GuiContainer {
    private final TileEntityConnectedSeat tile;
    private DialogControl legs;
    public GuiConnectedSeat(TileEntityConnectedSeat tile){super(new ContainerProgrammableChair(tile));this.tile=tile;xSize=SeatDialogLayout.CONNECTED_WIDTH;ySize=SeatDialogLayout.CONNECTED_HEIGHT;}
    public void initGui(){super.initGui();buttonList.clear();
        for(DialogControl option:SeatDialogLayout.connected(guiLeft,guiTop,tile.isJoin(),tile.getHeight(),"Done").controls()) {
            if(option.kind==DialogControl.Kind.BUTTON)buttonList.add(new GuiButton(option.id,option.x,option.y,option.width,option.height,option.label));
            else legs=option;
        }
    }
    protected void actionPerformed(GuiButton button){
        if(button.id==SeatDialogLayout.DONE){mc.displayGuiScreen(null);return;}
        if(button.id==SeatDialogLayout.JOIN)tile.setJoin(!tile.isJoin());else tile.setHeight(GuiOptionCycle.next(tile.getHeight(),3));
        PacketHandler.INSTANCE.sendToServer(new MessageConnectedSeat(tile.getPos(),tile.isJoin(),tile.getHeight()));initGui();
    }
    protected void drawGuiContainerBackgroundLayer(float ticks,int x,int y){drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xEE171B23);DialogHeader.logo(guiLeft,guiTop,xSize);}
    protected void drawGuiContainerForegroundLayer(int x,int y){
        fontRenderer.drawString(new net.minecraft.item.ItemStack(tile.getBlockType()).getDisplayName(),14,12,0xFFFFFF);
        fontRenderer.drawString(legs.label,legs.x-guiLeft,legs.y-guiTop,0xBBBBBB);
    }
    @Override protected void mouseClicked(int x,int y,int button)throws java.io.IOException {
        if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,SeatDialogLayout.JOIN,SeatDialogLayout.HEIGHT))return;
        super.mouseClicked(x,y,button);
    }
}
