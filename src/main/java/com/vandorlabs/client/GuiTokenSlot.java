package com.vandorlabs.client;
import com.vandorlabs.container.ContainerTokenSlot;
import com.vandorlabs.tiles.TileEntityTokenSlot;
import com.vandorlabs.ui.CredentialReaderDialog;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import java.io.IOException;

public final class GuiTokenSlot extends GuiContainer {
    private final TileEntityTokenSlot tile;
    private int behavior,allowed,height,tilt,direction;
    private GuiTextField channels;private int page=1;
    public GuiTokenSlot(ContainerTokenSlot container){super(container);tile=container.tile;behavior=tile.behavior;allowed=tile.effectiveAllowed();height=tile.getBaseHeight();tilt=tile.getBaseTilt();direction=tile.getTiltDirection();xSize=308;ySize=160;}
    @Override public void initGui(){
        String text=channels==null?ChannelFields.text(tile.getRedstoneChannels()):channels.getText();
        CredentialReaderDialog.Layout layout=new CredentialReaderDialog.Layout(width,super.height);
        xSize=layout.width;ySize=layout.height;super.initGui();org.lwjgl.input.Keyboard.enableRepeatEvents(true);buttonList.clear();
        channels=new GuiTextField(2,fontRenderer,guiLeft+CredentialReaderDialog.FIELD_X,guiTop+CredentialReaderDialog.LEGACY_CHANNEL_Y,
                layout.fieldWidth,CredentialReaderDialog.LEGACY_CHANNEL_HEIGHT);
        ChannelFields.configure(channels);channels.setText(text);channels.setVisible(false);channels.setFocused(false);
        for (CredentialReaderDialog.Control control : layout.controls(page,standalone(),
                com.vandorlabs.vehicle.VehicleMounts.vehicleReader(tile),behavior,this.height,tilt,direction)) {
            GuiButton button=control.tab?new DialogTabButton(control.id,control.x,control.y,control.width,control.height,control.label)
                    :control.id==CredentialReaderDialog.TILT||control.id==CredentialReaderDialog.DIRECTION
                    ?new GuiButton(control.id,control.x,control.y,control.width,control.height,control.label)
                    :new net.minecraftforge.fml.client.config.GuiButtonExt(control.id,control.x,control.y,control.width,control.height,control.label);
            button.enabled=control.enabled;buttonList.add(button);
        }
    }

    int behaviorDraft(){return behavior;}
    int acceptedCompany(){return allowed;}
    String companyLabel(){return CredentialFilterPicker.label(tile.chip(),allowed);}
    private boolean standalone(){return tile.getBlockType() instanceof com.vandorlabs.blocks.BlockTokenSlot;}
    private void labels(){for(GuiButton button:buttonList){if(button.id==1)button.displayString=TileEntityTokenSlot.behaviorName(behavior);if(button.id==4)button.displayString=CredentialReaderDialog.heightLabel(height);if(button.id==5)button.displayString=CredentialReaderDialog.tiltLabel(tilt);if(button.id==6)button.displayString=CredentialReaderDialog.directionLabel(direction);}}
    private void save(){if(com.vandorlabs.redstone.ChannelList.parse(channels.getText())==null){channels.setTextColor(0xff7777);return;}channels.setTextColor(0xffffff);com.vandorlabs.network.PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageTokenSlot(inventorySlots.windowId,behavior,false,allowed,channels.getText()).withMount(standalone(),height,tilt,direction));}
    @Override protected void actionPerformed(GuiButton button){if(button.id==100||button.id==101){page=button.id-100;initGui();return;}if(button.id==90){save();return;}if(button.id==3){mc.player.closeScreen();return;}if(button.id==4)height=GuiOptionCycle.next(height,4);else if(button.id==5)tilt=GuiOptionCycle.next(tilt,4);else if(button.id==6)direction=GuiOptionCycle.next(direction,4);else behavior=GuiOptionCycle.next(behavior,4);save();labels();}
    @Override protected void keyTyped(char ch,int key)throws IOException{super.keyTyped(ch,key);}
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{
        if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,1,4,5,6))return;
        if(page==1&&CredentialFilterPicker.click(this,x,y,button,guiLeft+CredentialReaderDialog.FIELD_X,guiTop+CredentialReaderDialog.CREDENTIAL_Y,tile.chip(),allowed,mask->{allowed=mask;save();}))return;
        super.mouseClicked(x,y,button);
    }
    @Override public void updateScreen(){channels.updateCursorCounter();labels();}
    @Override public void onGuiClosed(){org.lwjgl.input.Keyboard.enableRepeatEvents(false);super.onGuiClosed();}
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int mx,int my){
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff19232c);drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+28,0xff304858);DialogHeader.logo(guiLeft,guiTop,xSize,28);
        if(page==1)CredentialFilterPicker.draw(mc,fontRenderer,guiLeft+CredentialReaderDialog.FIELD_X,guiTop+CredentialReaderDialog.CREDENTIAL_Y,tile.chip(),allowed);
    }
    @Override protected void drawGuiContainerForegroundLayer(int x,int y){fontRenderer.drawString(tile.getDisplayName().getUnformattedText(),12,10,0xffffff);if(page==1)fontRenderer.drawString(CredentialReaderDialog.CREDENTIAL_LABEL,CredentialReaderDialog.FIELD_X,CredentialReaderDialog.CREDENTIAL_LABEL_Y,0xdae8f0);if(page==0&&com.vandorlabs.vehicle.VehicleMounts.vehicleReader(tile))fontRenderer.drawSplitString(CredentialReaderDialog.ACCESS_HINT,CredentialReaderDialog.FIELD_X,CredentialReaderDialog.ACCESS_HINT_Y,xSize-24,0xaabbcc);}
    @Override public void drawScreen(int x,int y,float partial){drawDefaultBackground();super.drawScreen(x,y,partial);GlStateManager.disableLighting();GlStateManager.disableDepth();channels.drawTextBox();renderHoveredToolTip(x,y);}
    @Override public boolean doesGuiPauseGame(){return false;}
}
