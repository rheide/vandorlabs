package com.vandorlabs.client;

import com.vandorlabs.plate.*;
import com.vandorlabs.ui.PlateDialog;
import net.minecraft.client.gui.*;
import org.lwjgl.input.Keyboard;

/** The ordinary categorized material picker, with Trapdoors included in the main collection. */
public final class GuiPressurePlate extends GuiMaterialPicker {
    private final PlateContainer container;private HousingTextureList textures;private GuiTextField channels;private int mode,sensitivity,page;
    public GuiPressurePlate(PlateContainer container){super(container);this.container=container;mode=container.tile.mode();sensitivity=container.tile.sensitivity();}
    @Override protected HousingTextureList materialPicker(){return page==0?textures:null;}
    @Override public void initGui(){
        String draft=channels==null?ChannelFields.text(container.tile.getRedstoneChannels()):channels.getText();
        com.vandorlabs.ui.ProgrammableDialogLayout layout = new com.vandorlabs.ui.ProgrammableDialogLayout(width,height);
        xSize=layout.width;ySize=layout.height;super.initGui();buttonList.clear();Keyboard.enableRepeatEvents(true);
        textures=HousingTextureList.forCategory("Trapdoors",layout.listX,guiTop+PlateDialog.PICKER_Y,layout.listWidth,
                textures==null?container.tile.texture():textures.selected()).visibleRows(PlateDialog.pickerRows(layout)).keepView(textures);
        channels=new GuiTextField(0,fontRenderer,layout.controlsX,guiTop+PlateDialog.CHANNEL_Y,
                com.vandorlabs.ui.ProgrammableDialogLayout.CONTROLS_WIDTH,18);
        ChannelFields.configure(channels);channels.setText(draft);channels.setVisible(false);
        for (PlateDialog.Control control : PlateDialog.controls(layout,page,mode,sensitivity)) {
            GuiButton button = control.tab
                    ? new DialogTabButton(control.id,control.x,control.y,control.width,control.height,
                            fontRenderer.trimStringToWidth(control.label,control.width-4))
                    : new GuiButton(control.id,control.x,control.y,control.width,control.height,control.label);
            button.enabled=control.enabled;
            buttonList.add(button);
        }
    }
    private void send(){com.vandorlabs.redstone.ChannelList list=ChannelFields.parse(channels);if(list!=null)com.vandorlabs.network.PacketHandler.INSTANCE.sendToServer(new PlateMessage(inventorySlots.windowId,textures.selected(),mode,sensitivity,list.toString()));}
    @Override protected void actionPerformed(GuiButton button){
        switch (button.id) {
            case PlateDialog.GENERAL: case PlateDialog.REDSTONE:
                page=button.id-PlateDialog.GENERAL;initGui();return;
            case PlateDialog.TRANSMITTER:
                send();return;
            case PlateDialog.DONE:
                send();mc.player.closeScreen();return;
            case PlateDialog.SENSITIVITY:
                sensitivity=GuiOptionCycle.next(sensitivity,PlateDialog.sensitivities());
                button.displayString=PlateDialog.sensitivity(sensitivity);break;
            case PlateDialog.OUTPUT:
                mode=GuiOptionCycle.next(mode,PlateDialog.modes());
                button.displayString=PlateDialog.output(mode);break;
            default: return;
        }
        send();
    }
    @Override protected void mouseClicked(int x,int y,int button)throws java.io.IOException{if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,1,3))return;if(page==0&&textures.click(x,y,button)){if(textures.picked())send();return;}super.mouseClicked(x,y,button);}
    @Override protected void keyTyped(char c,int key)throws java.io.IOException{if(key==Keyboard.KEY_ESCAPE||key==mc.gameSettings.keyBindInventory.getKeyCode())send();super.keyTyped(c,key);}
    @Override public void updateScreen(){super.updateScreen();channels.updateCursorCounter();}
    @Override public void onGuiClosed(){Keyboard.enableRepeatEvents(false);super.onGuiClosed();}
    @Override public boolean doesGuiPauseGame(){return false;}
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff19232c);drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+24,0xff304858);DialogHeader.logo(guiLeft,guiTop,xSize);if(page==0)textures.draw(fontRenderer,x,y);}
    @Override protected void drawGuiContainerForegroundLayer(int x,int y){fontRenderer.drawString(PlateDialog.TITLE,12,8,0xffffff);if(page==1)fontRenderer.drawSplitString(PlateDialog.HINT,PlateDialog.HINT_X,PlateDialog.HINT_Y,xSize-24,0xc0c8d0);}
    @Override public void drawScreen(int x,int y,float partial){net.minecraft.client.renderer.GlStateManager.disableLighting();net.minecraft.client.renderer.GlStateManager.disableDepth();drawDefaultBackground();super.drawScreen(x,y,partial);net.minecraft.client.renderer.GlStateManager.disableLighting();net.minecraft.client.renderer.GlStateManager.disableDepth();channels.drawTextBox();}
}
