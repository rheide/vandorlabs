package com.vandorlabs.client;

import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.LandingGearDialog;

import com.vandorlabs.tiles.TileEntityLandingGear;
import com.vandorlabs.container.ContainerRedstoneChannel;
import com.vandorlabs.network.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraftforge.fml.client.config.GuiSlider;
import org.lwjgl.input.Keyboard;
import java.io.IOException;

public final class GuiLandingGear extends GuiContainer {
    private final TileEntityLandingGear tile;
    private int mode,size,page;
    private GuiTextField channel;
    GuiSlider length;
    private int lastSentPixels,seenRevision;
    public GuiLandingGear(TileEntityLandingGear tile){super(new ContainerRedstoneChannel(tile));this.tile=tile;mode=tile.getMode();size=tile.getSize();lastSentPixels=tile.getExtensionPixels();seenRevision=tile.getConfigurationRevision();xSize=LandingGearDialog.WIDTH;ySize=LandingGearDialog.MAX_HEIGHT;}
    public void initGui(){
        String draft=channel==null?ChannelFields.text(tile.getRedstoneChannels()):channel.getText();
        ySize=LandingGearDialog.height(height);super.initGui();buttonList.clear();Keyboard.enableRepeatEvents(true);
        channel=new GuiTextField(1,fontRenderer,guiLeft+LandingGearDialog.X,guiTop+LandingGearDialog.CHANNEL_Y,
                LandingGearDialog.FIELD_WIDTH,LandingGearDialog.CHANNEL_HEIGHT);
        ChannelFields.configure(channel);channel.setText(draft);channel.setVisible(page==1);channel.setFocused(false);
        for (LandingGearDialog.Control control:LandingGearDialog.controls(guiLeft,guiTop,ySize,page,mode,size,lastSentPixels,nonWheeled())) {
            GuiButton button;
            if (control.tab) button=new DialogTabButton(control.id,control.x,control.y,control.width,control.height,control.label);
            else if (control.id==LandingGearDialog.ACTIVATION) button=new RedstoneActivationButton(control.id,control.x,control.y,control.width,mode);
            else if (control.id==LandingGearDialog.LENGTH) {
                length=new GuiSlider(control.id,control.x,control.y,control.width,control.height,"","",0,LandingGearDialog.MAX_STEPS,
                        lastSentPixels/(double)LandingGearDialog.STEP_PIXELS,false,true,slider->{
                            int pixels=slider.getValueInt()*LandingGearDialog.STEP_PIXELS;
                            slider.setValue(pixels/(double)LandingGearDialog.STEP_PIXELS);
                            slider.displayString=LandingGearDialog.lengthLabel(pixels);
                            if(pixels!=lastSentPixels){lastSentPixels=pixels;PacketHandler.INSTANCE.sendToServer(new MessageLandingGear(tile.getPos(),pixels));}
                        });
                length.displayString=control.label;
                button=length;
            } else button=new GuiButton(control.id,control.x,control.y,control.width,control.height,control.label);
            button.enabled=control.enabled;button.visible=control.visible;buttonList.add(button);
        }
    }
    private boolean nonWheeled(){return tile.getBlockType() instanceof com.vandorlabs.blocks.BlockNonWheeledLandingGear;}
    private String sizeLabel(){return LandingGearDialog.sizeLabel(size,nonWheeled());}
    private void submit(){
        ChannelList value=ChannelFields.parse(channel);if(value==null)return;
        PacketHandler.INSTANCE.sendToServer(new MessageLandingGear(tile.getPos(),mode,value.first(),length.getValueInt()*LandingGearDialog.STEP_PIXELS,size).withChannels(value));mc.player.closeScreen();
    }
    protected void actionPerformed(GuiButton b){if(b.id==100||b.id==101){page=b.id-100;initGui();return;}if(b.id==90){ChannelList channels=ChannelFields.parse(channel);if(channels!=null)PacketHandler.INSTANCE.sendToServer(new MessageLandingGear(tile.getPos(),mode,channels.first(),length.getValueInt()*LandingGearDialog.STEP_PIXELS,size).withChannels(channels));return;}if(b.id==0){mode=GuiOptionCycle.next(mode,3);for(GuiButton button:buttonList)if(button.id==0)((RedstoneActivationButton)button).setMode(mode);}else if(b.id==4){size=nonWheeled()?(size==0?4:0):GuiOptionCycle.next(size,LandingGearDialog.wheelSizes());for(GuiButton button:buttonList)if(button.id==4)button.displayString=sizeLabel();
            PacketHandler.INSTANCE.sendToServer(new MessageLandingGear(tile.getPos(),-1,0,length.getValueInt()*LandingGearDialog.STEP_PIXELS,size));
        }else if(b.id==3)submit();}
    protected void keyTyped(char c,int key)throws IOException{if(key==Keyboard.KEY_RETURN){submit();return;}if(page!=1||!channel.textboxKeyTyped(c,key))super.keyTyped(c,key);}
    protected void mouseClicked(int x,int y,int b)throws IOException{
        if(GuiOptionCycle.rightClick(mc,buttonList,x,y,b,this::actionPerformed,0,4))return;super.mouseClicked(x,y,b);if(page==1)channel.mouseClicked(x,y,b);}
    public void updateScreen(){
        super.updateScreen();channel.updateCursorCounter();
        if(!length.dragging&&seenRevision!=tile.getConfigurationRevision()){
            seenRevision=tile.getConfigurationRevision();lastSentPixels=tile.getExtensionPixels();size=tile.getSize();
            for(GuiButton button:buttonList)if(button.id==4)button.displayString=sizeLabel();
            length.setValue(lastSentPixels/(double)LandingGearDialog.STEP_PIXELS);length.displayString=LandingGearDialog.lengthLabel(lastSentPixels);
        }
    }
    public void onGuiClosed(){super.onGuiClosed();Keyboard.enableRepeatEvents(false);}
    protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xEE171B23);DialogHeader.logo(guiLeft,guiTop,xSize);}
    protected void drawGuiContainerForegroundLayer(int x,int y){
        fontRenderer.drawString(fontRenderer.trimStringToWidth(new net.minecraft.item.ItemStack(tile.getBlockType()).getDisplayName(),xSize-50),14,12,0xFFFFFF);
        if(page==1)fontRenderer.drawString(LandingGearDialog.CHANNEL_LABEL,LandingGearDialog.X,LandingGearDialog.CHANNEL_LABEL_Y,0xDDDDDD);
        if(page==1)fontRenderer.drawString(LandingGearDialog.ACTIVATION_HINT,LandingGearDialog.X,LandingGearDialog.ACTIVATION_HINT_Y,0xBBBBBB);
        if(page==1)fontRenderer.drawString(LandingGearDialog.MANUAL_HINT,LandingGearDialog.X,LandingGearDialog.MANUAL_HINT_Y,0xBBBBBB);
    }
    public void drawScreen(int x,int y,float partial){drawDefaultBackground();super.drawScreen(x,y,partial);net.minecraft.client.renderer.GlStateManager.disableLighting();channel.drawTextBox();}
}
