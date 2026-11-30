package com.vandorlabs.client;

import com.vandorlabs.container.ContainerStorageStatus;
import com.vandorlabs.tiles.*;
import com.vandorlabs.ui.BufferDialog;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.fluids.*;

public final class GuiStorageStatus extends GuiMaterialPicker {
    private final ContainerStorageStatus status;
    private final boolean battery;
    private HousingTextureList textures;
    private BufferDialog.Layout layout;
    private int previousGuiScale=-1;
    private boolean redstone;
    public GuiStorageStatus(ContainerStorageStatus status){super(status);this.status=status;battery=status.tile instanceof TileEntityBattery;xSize=270;ySize=190;}
    @Override protected HousingTextureList materialPicker(){return redstone?null:textures;}
    @Override public void initGui(){
        if(width<BufferDialog.MIN_VIEW_WIDTH||height<BufferDialog.MIN_VIEW_HEIGHT){
            if(previousGuiScale<0)previousGuiScale=mc.gameSettings.guiScale;
            int scale=new ScaledResolution(mc).getScaleFactor();
            while((width<BufferDialog.MIN_VIEW_WIDTH||height<BufferDialog.MIN_VIEW_HEIGHT)&&scale>1){
                mc.gameSettings.guiScale=--scale;
                ScaledResolution resolution=new ScaledResolution(mc);
                width=resolution.getScaledWidth();height=resolution.getScaledHeight();
            }
        }
        layout = new BufferDialog.Layout(width, height);
        xSize=layout.width;ySize=layout.height;super.initGui();buttonList.clear();
        if (!redstone) {
            int casing = battery ? ((TileEntityBattery)status.tile).getHousingTexture() : ((TileEntityHexTank)status.tile).getHousingTexture();
            textures = new HousingTextureList(guiLeft + BufferDialog.CASING_X, guiTop + BufferDialog.PICKER_Y, layout.pickerWidth, casing)
                    .visibleRows(layout.pickerRows).keepView(textures).custom(this::choose);
        }
        for (BufferDialog.Control control : layout.controls(redstone, battery, blockShape(), textureLayout())) {
            GuiButton button = control.tab ? new DialogTabButton(control.id, control.x, control.y, control.width, control.height, control.label)
                    : new GuiButton(control.id, control.x, control.y, control.width, control.height, control.label);
            button.enabled = control.enabled;
            buttonList.add(button);
        }
    }
    private void choose(int casing){if(battery){TileEntityBattery cell=(TileEntityBattery)status.tile;cell.setHousingTexture(casing);com.vandorlabs.network.PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageTankShape(status.windowId,cell.isBlockShape()).withCasing(casing));return;}TileEntityHexTank tank=(TileEntityHexTank)status.tile;tank.setHousingTexture(casing);com.vandorlabs.network.PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageTankShape(status.windowId,tank.isBlockShape()).withCasing(casing));}
    @Override protected void mouseClicked(int x,int y,int button)throws java.io.IOException{if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,1,2))return;if(!redstone&&textures!=null){int before=textures.selected();if(textures.click(x,y,button)){if(before!=textures.selected())choose(textures.selected());return;}}super.mouseClicked(x,y,button);}
    private int textureLayout(){return battery ? 1 : ((TileEntityHexTank)status.tile).getMainTextureLayout();}
    private boolean blockShape(){return battery ? ((TileEntityBattery)status.tile).isBlockShape() : ((TileEntityHexTank)status.tile).isBlockShape();}
    private String layoutLabel(){return BufferDialog.textureLabel(textureLayout());}
    private String shapeLabel(){return BufferDialog.shapeLabel(blockShape());}
    @Override public void updateScreen(){super.updateScreen();for(GuiButton b:buttonList)if(b.id==1)b.displayString=shapeLabel();else if(b.id==2)b.displayString=layoutLabel();}
    @Override protected void actionPerformed(GuiButton button){if(button.id==100||button.id==101){redstone=button.id==101;initGui();return;}if(button.id==102)return;if(button.id==1&&battery){TileEntityBattery tile=(TileEntityBattery)status.tile;tile.setBlockShape(!tile.isBlockShape());com.vandorlabs.network.PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageTankShape(status.windowId,tile.isBlockShape()));button.displayString=shapeLabel();}else if(button.id==1){TileEntityHexTank tank=(TileEntityHexTank)status.tile;boolean block=!tank.isBlockShape();tank.setBlockShape(block);com.vandorlabs.network.PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageTankShape(status.windowId,block));button.displayString=shapeLabel();}else if(button.id==2){TileEntityHexTank tank=(TileEntityHexTank)status.tile;int layout=tank.getMainTextureLayout()==1?2:1;tank.setMainTextureLayout(layout);com.vandorlabs.network.PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageTankShape(status.windowId,tank.isBlockShape()).withLayout(layout));button.displayString=layoutLabel();}else mc.player.closeScreen();}
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int mouseX,int mouseY){
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff18212c);
        if(redstone)return;
        int x=guiLeft+layout.settingsX,y=guiTop+BufferDialog.GAUGE_Y,w=BufferDialog.GAUGE_WIDTH,h=layout.gaugeHeight;
        drawRect(x-2,y-2,x+w+2,y+h+2,0xff98a8b8);
        drawRect(x,y,x+w,y+h,0xff0c1219);
        int filled=BufferDialog.filled(h,status.values[0],status.values[1]);
        drawRect(x,y+h-filled,x+w,y+h,battery?0xff62d884:0xff000000|status.values[2]);
        if(textures!=null)textures.draw(fontRenderer,mouseX,mouseY);
    }
    @Override protected void drawGuiContainerForegroundLayer(int mouseX,int mouseY){
        DialogHeader.logo(0,0,xSize);
        fontRenderer.drawString(BufferDialog.title(battery),16,14,0xffffff);
        if(redstone)return;
        fontRenderer.drawString(BufferDialog.CASING,BufferDialog.CASING_X,BufferDialog.CASING_Y,0x96a8ba);
        int amount=status.values[0],capacity=status.values[1];
        fontRenderer.drawSplitString(BufferDialog.amount(amount,capacity,battery),layout.statusX,BufferDialog.AMOUNT_Y,layout.statusWidth,0xffffff);
        fontRenderer.drawString(BufferDialog.percent(amount,capacity),layout.statusX,BufferDialog.PERCENT_Y,0xcdd7e4);
        FluidStack contents=battery?null:((TileEntityHexTank)status.tile).getTankProperties()[0].getContents();
        Fluid fluid=contents==null?null:contents.getFluid();
        String name=battery?BufferDialog.BATTERY_CONTENTS:amount==0?BufferDialog.EMPTY:fluid==null?BufferDialog.MIXED:fluid.getLocalizedName(new FluidStack(fluid,1));
        fontRenderer.drawSplitString(name,layout.statusX,BufferDialog.CONTENTS_Y,layout.statusWidth,0xcdd7e4);
    }
    @Override public void drawScreen(int x,int y,float partial){drawDefaultBackground();super.drawScreen(x,y,partial);}
    @Override public void onGuiClosed(){super.onGuiClosed();if(previousGuiScale>=0){mc.gameSettings.guiScale=previousGuiScale;previousGuiScale=-1;}}
    @Override public boolean doesGuiPauseGame(){return false;}
}
