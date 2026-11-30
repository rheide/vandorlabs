package com.vandorlabs.client;

import com.vandorlabs.container.ContainerModularGear;
import com.vandorlabs.gear.track.TrackTile;
import com.vandorlabs.network.MessageModularGear;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.ui.TrackDialog;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.nbt.NBTTagCompound;
import java.io.IOException;

/** Track appearance has no independent arm input or motion settings. */
public final class GuiTrack extends GuiContainer {
    private final ContainerModularGear container;
    private final TrackTile track;
    private int style;
    public GuiTrack(ContainerModularGear container){
        super(container);if(container.track==null)throw new IllegalArgumentException("Track dialog needs a Track");
        this.container=container;track=container.track;style=track.style().ordinal();xSize=TrackDialog.WIDTH;ySize=TrackDialog.HEIGHT;
    }
    @Override public void initGui(){
        super.initGui();buttonList.clear();
        for (TrackDialog.Control control:new TrackDialog.Control[]{
                TrackDialog.style(guiLeft,guiTop,style,styleEnabled()),TrackDialog.done(guiLeft,guiTop)}) {
            GuiButton button=new GuiButton(control.id,control.x,control.y,control.width,control.height,control.label);
            button.enabled=control.enabled;buttonList.add(button);
        }
    }
    private boolean styleEnabled(){return !container.tile.isController()||container.tile.fullyDeployed();}
    private void labels(){buttonList.get(0).displayString=TrackDialog.styleLabel(style);buttonList.get(0).enabled=styleEnabled();}
    @Override protected void actionPerformed(GuiButton button){
        if(button.id==4){mc.player.closeScreen();return;}
        if(button.id!=0)return;style=GuiOptionCycle.next(style,TrackDialog.styles());NBTTagCompound settings=new NBTTagCompound();settings.setInteger("TrackStyle",style);PacketHandler.INSTANCE.sendToServer(new MessageModularGear(inventorySlots.windowId,settings));labels();
    }
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff19232c);}
    @Override protected void drawGuiContainerForegroundLayer(int x,int y){DialogHeader.logo(0,0,xSize);
        fontRenderer.drawString(TrackDialog.TITLE,12,12,0xffffff);String failure=track.error();String status=failure.isEmpty()?track.status():TrackDialog.failed(failure);
        java.util.List<String> lines=fontRenderer.listFormattedStringToWidth(status,TrackDialog.STATUS_WIDTH);for(int i=0;i<Math.min(TrackDialog.STATUS_LINES,lines.size());i++)fontRenderer.drawString(lines.get(i),TrackDialog.STATUS_X,TrackDialog.STATUS_Y+i*TrackDialog.STATUS_LINE_HEIGHT,failure.isEmpty()?0xcdd7e4:0xff8888);
    }
    @Override public void drawScreen(int x,int y,float partial){drawDefaultBackground();net.minecraft.client.renderer.GlStateManager.disableLighting();net.minecraft.client.renderer.GlStateManager.disableDepth();super.drawScreen(x,y,partial);renderHoveredToolTip(x,y);}
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,0))return;super.mouseClicked(x,y,button);}
    @Override public void updateScreen(){super.updateScreen();labels();}
    @Override public boolean doesGuiPauseGame(){return false;}
}
