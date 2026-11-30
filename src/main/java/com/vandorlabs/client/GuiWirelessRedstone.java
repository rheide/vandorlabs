package com.vandorlabs.client;

import com.vandorlabs.container.ContainerWirelessRedstone;
import com.vandorlabs.tiles.TileEntityWirelessRedstone;
import com.vandorlabs.ui.WirelessDialog;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraftforge.fml.client.config.GuiSlider;
import java.io.IOException;

/** Compact channel editor with the same level sliders and reverse cycles as other dialogs. */
public final class GuiWirelessRedstone extends GuiContainer {
    private final TileEntityWirelessRedstone tile;
    private GuiTextField channels;
    private boolean analog,ready,dirty;private int page;
    private int on,off,face;
    public GuiWirelessRedstone(ContainerWirelessRedstone container){super(container);tile=container.tile;analog=tile.analog();on=tile.onLevel();off=tile.offLevel();face=tile.port().getIndex();xSize=280;ySize=tile.transmitter()?160:224;}
    @Override public void initGui(){
        String text=channels==null?ChannelFields.text(tile.getRedstoneChannels()):channels.getText();
        WirelessDialog.Layout layout=new WirelessDialog.Layout(width,height,tile.transmitter());
        xSize=layout.width;ySize=layout.height;super.initGui();ready=false;buttonList.clear();org.lwjgl.input.Keyboard.enableRepeatEvents(true);
        channels=new GuiTextField(0,fontRenderer,guiLeft+WirelessDialog.FIELD_X,guiTop+WirelessDialog.CHANNEL_Y,
                layout.fieldWidth,WirelessDialog.CHANNEL_HEIGHT);
        ChannelFields.configure(channels);channels.setText(text);channels.setVisible(page==1&&!tile.transmitter());channels.setFocused(false);
        for (WirelessDialog.Control control : layout.controls(page,face,analog,on,off)) {
            GuiButton button;
            if (control.tab) button=new DialogTabButton(control.id,control.x,control.y,control.width,control.height,control.label);
            else if (control.id==WirelessDialog.ON || control.id==WirelessDialog.OFF) {
                boolean onControl=control.id==WirelessDialog.ON;
                button=new GuiSlider(control.id,control.x,control.y,control.width,control.height,
                        onControl?WirelessDialog.ON_PREFIX:WirelessDialog.OFF_PREFIX,"",0,15,onControl?on:off,false,true,s->{
                            if(onControl)on=s.getValueInt();else off=s.getValueInt();
                            if(ready)dirty=true;
                        });
            } else button=new GuiButton(control.id,control.x,control.y,control.width,control.height,control.label);
            button.enabled=control.enabled;
            buttonList.add(button);
        }
        ready=true;
    }

    private void save(){com.vandorlabs.redstone.ChannelList parsed=ChannelFields.parse(channels);channels.setTextColor(parsed==null?0xff7777:0xe0e0e0);if(parsed==null)return;com.vandorlabs.network.PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageWirelessRedstone(inventorySlots.windowId,parsed.toString(),analog,on,off,face));dirty=false;}
    @Override public void updateScreen(){channels.updateCursorCounter();if(dirty)save();}
    @Override protected void actionPerformed(GuiButton button){if(button.id==100||button.id==101){page=button.id-100;initGui();return;}if(button instanceof GuiSlider)return;if(button.id==90){save();return;}if(button.id==5){save();mc.player.closeScreen();return;}if(button.id==1)analog=!analog;else if(button.id==2)face=GuiOptionCycle.next(face,WirelessDialog.faces());save();initGui();}
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,1,2))return;if(page==1&&!tile.transmitter())channels.mouseClicked(x,y,button);super.mouseClicked(x,y,button);}
    @Override protected void keyTyped(char ch,int key)throws IOException{if(page==1&&!tile.transmitter()&&channels.textboxKeyTyped(ch,key))save();else super.keyTyped(ch,key);}
    @Override public void onGuiClosed(){if(ready)save();org.lwjgl.input.Keyboard.enableRepeatEvents(false);super.onGuiClosed();}
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff19232c);drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+28,0xff304858);DialogHeader.logo(guiLeft,guiTop,xSize,28);}
    @Override protected void drawGuiContainerForegroundLayer(int x,int y){fontRenderer.drawString(WirelessDialog.title(tile.transmitter()),12,10,0xffffff);if(page==1&&!tile.transmitter())fontRenderer.drawString(WirelessDialog.RECEIVE_LABEL,WirelessDialog.FIELD_X,WirelessDialog.RECEIVE_LABEL_Y,0xffffff);if(page==1&&!tile.transmitter()&&analog)fontRenderer.drawString(WirelessDialog.ANALOG_HINT,WirelessDialog.FIELD_X,WirelessDialog.ANALOG_HINT_Y,0xc9d9e2);}
    @Override public void drawScreen(int x,int y,float partial){drawDefaultBackground();super.drawScreen(x,y,partial);net.minecraft.client.renderer.GlStateManager.disableLighting();net.minecraft.client.renderer.GlStateManager.disableDepth();channels.drawTextBox();}
    @Override public boolean doesGuiPauseGame(){return false;}
}
