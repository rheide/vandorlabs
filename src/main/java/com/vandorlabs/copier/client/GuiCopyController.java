package com.vandorlabs.copier.client;

import com.vandorlabs.copier.*;
import com.vandorlabs.client.GuiOptionCycle;
import com.vandorlabs.client.RedstoneActivationButton;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.CopyControllerDialog;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.inventory.GuiContainer;
import java.io.IOException;

public final class GuiCopyController extends GuiContainer {
    private final CopyControllerTile tile;
    private GuiTextField increment,channels;
    private net.minecraftforge.fml.client.config.GuiSlider heightSlider;
    private int scanHeight;
    private int mode;
    private CopyControllerDialog.Layout layout;
    private String error="";
    public GuiCopyController(CopyControllerContainer container){super(container);tile=container.tile;mode=tile.triggerMode;scanHeight=tile.height;xSize=340;ySize=228;}
    @Override public void initGui(){
        layout = new CopyControllerDialog.Layout(width,height);
        xSize=layout.width;ySize=layout.height;super.initGui();buttonList.clear();
        increment=new GuiTextField(1,fontRenderer,guiLeft+CopyControllerDialog.FIELD_X,guiTop+CopyControllerDialog.INCREMENT_Y,layout.fieldWidth,CopyControllerDialog.FIELD_HEIGHT);
        increment.setMaxStringLength(com.vandorlabs.redstone.ChannelRange.INCREMENT_TEXT_LENGTH);increment.setText(Integer.toString(tile.channelIncrement));
        channels=new GuiTextField(2,fontRenderer,guiLeft+CopyControllerDialog.FIELD_X,guiTop+CopyControllerDialog.CHANNEL_Y,layout.fieldWidth,CopyControllerDialog.FIELD_HEIGHT);
        channels.setMaxStringLength(ChannelList.MAX_TEXT_LENGTH);channels.setText(tile.channels.toString());
        for (CopyControllerDialog.Control control : layout.controls(mode,scanHeight,tile.useChip,hasChipMount(),tile.busy())) {
            GuiButton button;
            if (control.id == CopyControllerDialog.ACTIVATION) {
                button = new RedstoneActivationButton(control.id,control.x,control.y,control.width,mode);
            } else if (control.id == CopyControllerDialog.HEIGHT) {
                heightSlider = new net.minecraftforge.fml.client.config.GuiSlider(control.id,control.x,control.y,
                        control.width,control.height,CopyControllerDialog.HEIGHT_PREFIX,"",CopyControllerDialog.MIN_HEIGHT,
                        CopyControllerDialog.MAX_HEIGHT,scanHeight,false,true,slider->{
                            int next=slider.getValueInt();slider.setValue(next);
                            if(next!=scanHeight){scanHeight=next;submit(0);}
                        });
                button = heightSlider;
            } else button = new GuiButton(control.id,control.x,control.y,control.width,control.height,control.label);
            button.enabled = control.enabled;
            button.visible = control.visible;
            buttonList.add(button);
        }
        labels();org.lwjgl.input.Keyboard.enableRepeatEvents(true);
    }
    private boolean hasChipMount(){return com.vandorlabs.vehicle.VehicleMounts.find(tile.getWorld(),tile.getPos(),true)!=null;}
    private void labels(){((RedstoneActivationButton)buttonList.get(0)).setMode(mode);for(GuiButton button:buttonList){if(button.id!=3)button.enabled=!tile.busy();if(button.id==11){boolean mount=hasChipMount();button.displayString=CopyControllerDialog.sourceLabel(tile.useChip,mount);button.visible=tile.useChip||mount;}}increment.setEnabled(!tile.busy());channels.setEnabled(!tile.busy());}
    private void submit(int operation){try{int h=scanHeight,delta=Integer.parseInt(increment.getText());ChannelList list=ChannelList.parse(channels.getText());if(h<CopyControllerDialog.MIN_HEIGHT||h>CopyControllerDialog.MAX_HEIGHT||!com.vandorlabs.redstone.ChannelRange.validIncrement(delta)||list==null)throw new IllegalArgumentException();error="";PacketHandler.INSTANCE.sendToServer(new CopyMessage(inventorySlots.windowId,operation,h,delta,mode,list));}catch(IllegalArgumentException invalid){error=CopyControllerDialog.INCREMENT_ERROR;}}
    @Override protected void actionPerformed(GuiButton button){if(button.id==10)return;if(button.id==11){submit(3);return;}if(button.id==3){mc.player.closeScreen();return;}if(button.id==0){mode=GuiOptionCycle.next(mode,3);submit(0);labels();}else submit(button.id);}
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xee18212c);}
    @Override protected void drawGuiContainerForegroundLayer(int x,int y){
        fontRenderer.drawString(CopyControllerDialog.TITLE,CopyControllerDialog.TITLE_X,CopyControllerDialog.TITLE_Y,0xffffff);
        if(!tile.useChip&&!hasChipMount())fontRenderer.drawSplitString(CopyControllerDialog.MOUNT_HINT,CopyControllerDialog.FIELD_X,
                CopyControllerDialog.mountHintY(),layout.fieldWidth,0xcdd7e4);
        fontRenderer.drawString(CopyControllerDialog.INCREMENT_LABEL,CopyControllerDialog.FIELD_X,CopyControllerDialog.INCREMENT_LABEL_Y,0xcdd7e4);
        fontRenderer.drawString(CopyControllerDialog.CHANNEL_LABEL,CopyControllerDialog.FIELD_X,CopyControllerDialog.CHANNEL_LABEL_Y,0xcdd7e4);
        drawRect(CopyControllerDialog.STATUS_X,CopyControllerDialog.STATUS_Y,xSize-CopyControllerDialog.STATUS_X,
                CopyControllerDialog.STATUS_Y+CopyControllerDialog.STATUS_HEIGHT,0xff101722);
        String status=!error.isEmpty()?error:tile.error.isEmpty()?tile.status:tile.error;
        java.util.List<String> lines=fontRenderer.listFormattedStringToWidth(CopyControllerDialog.status(status),xSize-CopyControllerDialog.STATUS_TEXT_X*2);
        for(int i=0;i<Math.min(CopyControllerDialog.STATUS_LINES,lines.size());i++)fontRenderer.drawString(lines.get(i),
                CopyControllerDialog.STATUS_TEXT_X,CopyControllerDialog.STATUS_TEXT_Y+i*CopyControllerDialog.STATUS_LINE_HEIGHT,
                error.isEmpty()&&tile.error.isEmpty()?0xcdd7e4:0xff8888);
    }
    @Override public void drawScreen(int x,int y,float partial){drawDefaultBackground();net.minecraft.client.renderer.GlStateManager.disableLighting();net.minecraft.client.renderer.GlStateManager.disableDepth();super.drawScreen(x,y,partial);net.minecraft.client.renderer.GlStateManager.disableLighting();net.minecraft.client.renderer.GlStateManager.disableDepth();increment.drawTextBox();channels.drawTextBox();renderHoveredToolTip(x,y);if(x>=guiLeft+10&&x<guiLeft+xSize-10&&y>=guiTop+172&&y<guiTop+196){String status=!error.isEmpty()?error:tile.error.isEmpty()?tile.status:tile.error;java.util.List<String> lines=fontRenderer.listFormattedStringToWidth(status,Math.min(340,width-30));if(lines.size()>2)drawHoveringText(lines,x,y,fontRenderer);}}
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,0))return;super.mouseClicked(x,y,button);increment.mouseClicked(x,y,button);channels.mouseClicked(x,y,button);}
    @Override protected void keyTyped(char c,int key)throws IOException{if(increment.textboxKeyTyped(c,key)||channels.textboxKeyTyped(c,key))submit(0);else super.keyTyped(c,key);}
    @Override public void updateScreen(){super.updateScreen();increment.updateCursorCounter();channels.updateCursorCounter();labels();}
    @Override public void onGuiClosed(){super.onGuiClosed();org.lwjgl.input.Keyboard.enableRepeatEvents(false);}
    @Override public boolean doesGuiPauseGame(){return false;}
}
