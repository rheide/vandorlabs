package com.vandorlabs.client;

import com.vandorlabs.coupler.ContainerCoupler;
import com.vandorlabs.coupler.CouplerControl;
import com.vandorlabs.coupler.MessageCoupler;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.CouplerDialog;
import java.io.IOException;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;

/** Channel editor for a placed or carried Coupler. */
public final class GuiCoupler extends GuiContainer {
    private final CouplerControl tile;
    private GuiTextField channels;
    private boolean inverted, articulation;

    public GuiCoupler(ContainerCoupler container) {
        super(container);
        tile=container.control;
        inverted=tile.inverted();
        articulation=tile.articulation();
        xSize=CouplerDialog.WIDTH;
        ySize=CouplerDialog.HEIGHT;
    }

    @Override public void initGui() {
        String value=channels==null?ChannelFields.text(tile.getRedstoneChannels()):channels.getText();
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        channels=ForgeDialogWidgets.field(CouplerDialog.channels(guiLeft,guiTop,value),fontRenderer,ChannelList.MAX_TEXT_LENGTH);
        buttonList.clear();
        buttonList.add(ForgeDialogWidgets.button(CouplerDialog.tab(guiLeft,guiTop)));
        buttonList.add(RedstoneActivationButton.from(ForgeDialogWidgets.button(CouplerDialog.polarity(guiLeft,guiTop,inverted)),inverted?2:1));
        buttonList.add(ForgeDialogWidgets.button(CouplerDialog.joint(guiLeft,guiTop,articulation,false)));
        buttonList.add(ForgeDialogWidgets.button(CouplerDialog.done(guiLeft,guiTop)));
    }

    private void save() {
        ChannelList list=ChannelList.parse(channels.getText());
        channels.setTextColor(list==null?0xff7777:0xe0e0e0);
        if(list!=null) PacketHandler.INSTANCE.sendToServer(new MessageCoupler(inventorySlots.windowId,list.toString(),inverted,articulation));
    }

    @Override protected void actionPerformed(GuiButton button) {
        if(button.id==CouplerDialog.POLARITY) {
            inverted=!inverted;
            save();
            initGui();
        } else if(button.id==CouplerDialog.JOINT) {
            articulation=!articulation;
            save();
            initGui();
        } else if(button.id==CouplerDialog.DONE) {
            save();
            mc.player.closeScreen();
        }
    }

    @Override protected void mouseClicked(int x,int y,int button)throws IOException {
        if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,CouplerDialog.POLARITY,CouplerDialog.JOINT))return;
        channels.mouseClicked(x,y,button);
        super.mouseClicked(x,y,button);
    }

    @Override protected void keyTyped(char character,int key)throws IOException {
        if(channels.textboxKeyTyped(character,key))save();
        else super.keyTyped(character,key);
    }

    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y) {
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,CouplerDialog.SHELL.body);
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+CouplerDialog.SHELL.headerHeight,CouplerDialog.SHELL.header);
        DialogHeader.logo(guiLeft,guiTop,xSize,CouplerDialog.SHELL.logoHeaderHeight);
    }

    @Override protected void drawGuiContainerForegroundLayer(int x,int y) {
        fontRenderer.drawString(CouplerDialog.TITLE,CouplerDialog.SHELL.titleX,CouplerDialog.SHELL.titleY,0xffffff);
        fontRenderer.drawString(CouplerDialog.CHANNEL_LABEL,CouplerDialog.LABEL_X,CouplerDialog.LABEL_Y,0xffffff);
        java.util.List<String> status=fontRenderer.listFormattedStringToWidth(tile.status(),CouplerDialog.STATUS_WIDTH);
        for(int i=0;i<Math.min(2,status.size());i++)fontRenderer.drawString(status.get(i),CouplerDialog.STATUS_X,
                CouplerDialog.STATUS_Y+i*CouplerDialog.STATUS_HEIGHT,0xcdd7e4);
    }

    @Override public void drawScreen(int x,int y,float partial) {
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        drawDefaultBackground();
        super.drawScreen(x,y,partial);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        channels.drawTextBox();
    }

    @Override public void onGuiClosed() {
        if(channels!=null)save();
        Keyboard.enableRepeatEvents(false);
        super.onGuiClosed();
    }

    @Override public boolean doesGuiPauseGame(){return false;}
}
