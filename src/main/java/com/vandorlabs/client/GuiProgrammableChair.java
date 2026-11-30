package com.vandorlabs.client;

import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.container.ContainerProgrammableChair;
import com.vandorlabs.network.MessageProgrammableChair;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.tiles.TileEntityProgrammableChair;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.SeatDialogLayout;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.client.resources.I18n;

import java.io.IOException;

/** Five chair choices with an inventory-model preview. */
public final class GuiProgrammableChair extends GuiContainer {
    private final TileEntityProgrammableChair tile;
    private int selected;
    private int height;
    private int angle;

    public GuiProgrammableChair(TileEntityProgrammableChair tile) {
        super(new ContainerProgrammableChair(tile));
        this.tile = tile;
        this.selected = tile.getStyle();
        this.height = tile.getHeight();
        this.angle=tile.getAngle();
        xSize = SeatDialogLayout.CHAIR_WIDTH;
        ySize = SeatDialogLayout.CHAIR_HEIGHT;
    }

    @Override public void initGui() {
        super.initGui();
        buttonList.clear();
        String[] styles=new String[5];
        for (int i = 0; i < styles.length; i++) {
            String id = com.vandorlabs.blocks.BlockBridgeChair.Style.byIndex(i).id;
            styles[i]=I18n.format("gui.vandorlabs.chair." + id);
        }
        for(DialogControl control:SeatDialogLayout.chair(guiLeft,guiTop,height,angle,styles,I18n.format("gui.done"),
                I18n.format("gui.vandorlabs.chair.preview")).controls()) {
            if(control.kind==DialogControl.Kind.BUTTON)
                buttonList.add(new GuiButton(control.id,control.x,control.y,control.width,control.height,control.label));
            else if(control.kind==DialogControl.Kind.SLIDER) {
                net.minecraftforge.fml.client.config.GuiSlider slider=new net.minecraftforge.fml.client.config.GuiSlider(control.id,
                    control.x,control.y,control.width,control.height,"","",0,7,angle,false,true,value->{
                        int next=value.getValueInt();value.setValue(next);value.displayString=SeatDialogLayout.angleText(next);
                        if(next!=angle){angle=next;tile.setAngle(angle);sendSettings();}
                    });
                slider.displayString=control.label;
                buttonList.add(slider);
            }
        }
    }

    private void sendSettings() {
        PacketHandler.INSTANCE.sendToServer(new MessageProgrammableChair(
                tile.getPos(), selected, height,angle));
    }

    @Override protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id >= 0 && button.id < 5) {
            selected = button.id;
            tile.setStyle(selected);
            sendSettings();
        } else if (button.id == 11) {
            height = GuiOptionCycle.next(height,3);
            tile.setHeight(height);
            button.displayString = SeatDialogLayout.chairHeight(height);
            sendSettings();
        } else if (button.id == 10) mc.displayGuiScreen(null);
    }

    @Override protected void drawGuiContainerBackgroundLayer(float partialTicks,
            int mouseX, int mouseY) {
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, 0xDD171B23);
        drawRect(guiLeft + 6, guiTop + 6, guiLeft + xSize - 6,
                guiTop + ySize - 6, 0xFF343C49);
        drawRect(guiLeft + SeatDialogLayout.PREVIEW_X,guiTop + SeatDialogLayout.PREVIEW_Y,
                guiLeft + SeatDialogLayout.PREVIEW_X + SeatDialogLayout.PREVIEW_WIDTH,
                guiTop + SeatDialogLayout.PREVIEW_Y + SeatDialogLayout.PREVIEW_HEIGHT,
                0xFF111820);
        DialogHeader.logo(guiLeft,guiTop,xSize);
        ItemStack preview = new ItemStack(ModBlocks.PROGRAMMABLE_CHAIR);
        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("ChairStyle", selected);
        data.setInteger("ChairHeight", height);
        data.setInteger("ChairAngle",angle);
        preview.setTagInfo("BlockEntityTag", data);
        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        net.minecraft.client.renderer.GlStateManager.translate(guiLeft + SeatDialogLayout.MODEL_X,guiTop + SeatDialogLayout.MODEL_Y,0);
        net.minecraft.client.renderer.GlStateManager.scale(SeatDialogLayout.MODEL_SCALE,SeatDialogLayout.MODEL_SCALE,1);
        net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(preview, 0, 0);
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        net.minecraft.client.renderer.GlStateManager.popMatrix();
    }

    @Override protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRenderer.drawString(I18n.format("tile.vandorlabs.programmable_chair.name"),
                14, 11, 0xFFFFFF);
        fontRenderer.drawString(I18n.format("gui.vandorlabs.chair.preview"),
                159, 33, 0xDDDDDD);
        fontRenderer.drawString("\u2713",SeatDialogLayout.SELECTED_X,SeatDialogLayout.SELECTED_Y + selected * SeatDialogLayout.CHOICE_STEP,0x66FFAA);
    }
    @Override protected void mouseClicked(int x,int y,int button)throws java.io.IOException {
        if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,11))return;
        super.mouseClicked(x,y,button);
    }
}
