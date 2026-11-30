package com.vandorlabs.client;

import com.vandorlabs.container.ContainerProgrammableArmor;
import com.vandorlabs.items.ItemProgrammableArmor;
import com.vandorlabs.network.*;
import com.vandorlabs.ui.ArmorDialog;
import net.minecraft.client.gui.GuiButton;

/** The same categorized material list used by Programmable Blocks. */
public final class GuiProgrammableArmor extends GuiMaterialPicker {
    private final ContainerProgrammableArmor armor;
    private HousingTextureList textures;
    private ArmorDialog layout;
    public GuiProgrammableArmor(ContainerProgrammableArmor armor) {
        super(armor); this.armor = armor;
    }
    @Override protected HousingTextureList materialPicker(){return textures;}
    @Override public void initGui() {
        layout=new ArmorDialog(width,height);
        xSize=layout.width; ySize=layout.height;
        super.initGui();
        textures = HousingTextureList.forArmor(armor.stack(mc.player),layout.picker.x, layout.picker.y, layout.picker.width,
                ItemProgrammableArmor.texture(armor.stack(mc.player))).visibleRows(layout.rows).custom(this::select);
        buttonList.add(ForgeDialogWidgets.button(layout.done));
    }
    void select(int choice) {
        if (!ItemProgrammableArmor.validTexture(armor.stack(mc.player),choice)) return;
        ItemProgrammableArmor.setTexture(armor.stack(mc.player),choice);
        textures.setSelected(choice);
        PacketHandler.INSTANCE.sendToServer(new MessageProgrammableArmor(inventorySlots.windowId, choice));
    }
    @Override protected void actionPerformed(GuiButton button) { mc.player.closeScreen(); }
    @Override protected void mouseClicked(int x, int y, int button) throws java.io.IOException {
        if (textures.click(x,y,button)) { if (textures.picked()) select(textures.selected()); return; }
        super.mouseClicked(x,y,button);
    }

    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y) {
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,ArmorDialog.SHELL.body);
        DialogHeader.logo(guiLeft,guiTop,xSize);
        fontRenderer.drawString(armor.stack(mc.player).getDisplayName(),guiLeft+ArmorDialog.SHELL.titleX,guiTop+ArmorDialog.SHELL.titleY,0xFFFFFF);
        fontRenderer.drawString(layout.caption.label,layout.caption.x,layout.caption.y,0xCCDDEE);
        textures.draw(fontRenderer,x,y);
        net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();
        net.minecraft.client.renderer.GlStateManager.enableDepth();
        itemRender.renderItemAndEffectIntoGUI(armor.stack(mc.player),layout.preview.x,layout.preview.y);
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
    }
    @Override public void drawScreen(int x,int y,float partial) { drawDefaultBackground(); super.drawScreen(x,y,partial); }
}
