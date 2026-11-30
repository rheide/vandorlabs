package com.vandorlabs.client;

import com.vandorlabs.container.ContainerModuleRack;
import com.vandorlabs.network.*;
import com.vandorlabs.rack.AutopilotModuleSettings;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.tiles.TileEntityModuleRack;
import com.vandorlabs.ui.ModuleRackDialog;
import static com.vandorlabs.ui.ModuleRackDialog.*;
import net.minecraft.client.gui.*;
import net.minecraft.item.*;
import net.minecraft.block.Block;
import java.io.IOException;

/** Standard housing/transmission controls and the existing navigation controls for each physical module. */
public final class GuiModuleRack extends GuiMaterialPicker {
    private final TileEntityModuleRack tile;
    private HousingTextureList textures;
    private int page, modulePage, housing, knownKinds;
    private boolean emit,powerOut;
    private GuiTextField channels;
    private InventorySamplePicker routePicker;
    private ModuleRackDialog.Layout panel;
    private final AutopilotModuleSettings[] drafts=new AutopilotModuleSettings[4];
    private final long[] sequences=new long[4];
    public GuiModuleRack(TileEntityModuleRack tile) {
        super(new ContainerModuleRack(tile)); this.tile=tile;
        housing=tile.getHousingTexture();emit=tile.emitsRedstone();powerOut=tile.powerOut();xSize=348;ySize=250;
        reloadModules();
    }
    private void reloadModules() {
        knownKinds=tile.getModuleKinds();
        for(int slot=0;slot<4;slot++)if(tile.moduleKind(slot)==2){drafts[slot]=tile.moduleSettings(slot);sequences[slot]=tile.getInsertionSequence(slot);}else drafts[slot]=null;
        if(page>=2&&drafts[page-2]==null)page=0;
    }
    @Override protected HousingTextureList materialPicker(){return page==0?textures:null;}
    @Override public void initGui() {
        HousingTextureList previous=textures;
        panel=new ModuleRackDialog.Layout(width,height);
        xSize=panel.width;ySize=panel.height;
        super.initGui();buttonList.clear();routePicker=null;channels=null;
        AutopilotModuleSettings config=page>=2?drafts[page-2]:null;
        for (ModuleRackDialog.Control control : panel.controls(knownKinds,page,modulePage,
                config==null?0:config.activation,emit,powerOut)) {
            GuiButton button;
            if (control.tab) button=new DialogTabButton(control.id,control.x,control.y,control.width,control.height,control.label);
            else if (control.id==ACTIVATION) button=new RedstoneActivationButton(control.id,control.x,control.y,control.width,config.activation);
            else button=new net.minecraftforge.fml.client.config.GuiButtonExt(control.id,control.x,control.y,control.width,control.height,control.label);
            button.enabled=control.enabled;
            buttonList.add(button);
        }
        if(page==0)textures=HousingTextureList.forHousing(guiLeft+FIELD_X,guiTop+PICKER_Y,panel.fullWidth,housing,
                panel.pickerRows,"vandorlabs:blocks/module_rack/housing")
                .custom(value->{housing=value;send();}).keepView(previous);
        else if(config!=null){
            if(modulePage==1) {
                channels=new GuiTextField(10,fontRenderer,guiLeft+FIELD_X,guiTop+CHANNEL_Y,panel.fullWidth,18);
                ChannelFields.configure(channels);channels.setText(config.channels.toString());
            }else routePicker=InventorySamplePicker.hotbar(panel.sampleX(),guiTop+SAMPLE_Y,GuiModuleRack::routeBlock,stack->{
                Block block=((ItemBlock)stack.getItem()).getBlock();
                drafts[page-2]=new AutopilotModuleSettings(config.channels,config.activation,block.getRegistryName().toString(),stack.getMetadata());sendModule();
            });
        }
        org.lwjgl.input.Keyboard.enableRepeatEvents(true);
    }
    GuiButton control(int id){for(GuiButton button:buttonList)if(button.id==id)return button;return null;}
    private void send(){PacketHandler.INSTANCE.sendToServer(new MessageModuleRack(inventorySlots.windowId,tile.getPos(),housing,emit).withPowerOut(powerOut));}
    private boolean saveChannelDraft(){
        if(page<2||channels==null)return true;
        ChannelList bank=ChannelFields.parse(channels);if(bank==null)return false;
        AutopilotModuleSettings old=drafts[page-2];drafts[page-2]=new AutopilotModuleSettings(bank,old.activation,old.marker,old.markerMetadata);return true;
    }
    private void sendModule(){int slot=page-2;PacketHandler.INSTANCE.sendToServer(new MessageModuleAutopilot(inventorySlots.windowId,tile.getPos(),slot,sequences[slot],drafts[slot]));}
    @Override protected void actionPerformed(GuiButton button){
        if(button.id>=100&&button.id<=105){if(!saveChannelDraft())return;if(page>=2)sendModule();page=button.id-100;initGui();return;}
        if(button.id==200||button.id==201){if(!saveChannelDraft())return;sendModule();modulePage=button.id-200;initGui();return;}
        if(button.id==8){powerOut=!powerOut;send();initGui();}
        if(button.id==0){emit=!emit;send();initGui();}
        else if(button.id==2){if(!saveChannelDraft())return;AutopilotModuleSettings old=drafts[page-2];
            drafts[page-2]=new AutopilotModuleSettings(old.channels,GuiOptionCycle.next(old.activation,3),old.marker,old.markerMetadata);sendModule();initGui();}
        else if(button.id==1){if(!saveChannelDraft())return;if(page>=2)sendModule();mc.player.closeScreen();}
    }
    private static boolean routeBlock(ItemStack stack){return !stack.isEmpty()&&stack.getItem() instanceof ItemBlock
            &&((ItemBlock)stack.getItem()).getBlock()!=net.minecraft.init.Blocks.AIR&&stack.getMetadata()>=0&&stack.getMetadata()<=15;}
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{
        if(page==0&&textures!=null){int before=textures.selected();if(textures.click(x,y,button)){if(before!=textures.selected()){housing=textures.selected();send();}return;}}
        if(routePicker!=null&&routePicker.click(x,y,button))return;
        if(channels!=null)channels.mouseClicked(x,y,button);
        if(!GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,0,2,8))super.mouseClicked(x,y,button);
    }
    @Override protected void keyTyped(char character,int key)throws IOException{
        if(channels!=null&&channels.textboxKeyTyped(character,key))return;
        if(page!=0||textures==null||!textures.searchKey(character,key))super.keyTyped(character,key);
    }
    @Override public void updateScreen(){super.updateScreen();boolean changed=knownKinds!=tile.getModuleKinds();for(int slot=0;slot<4;slot++)if(drafts[slot]!=null&&sequences[slot]!=tile.getInsertionSequence(slot))changed=true;if(changed){reloadModules();initGui();}}
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xEE171B23);DialogHeader.logo(guiLeft,guiTop,xSize);
        if(page==0&&textures!=null)textures.draw(fontRenderer,x,y);
    }
    @Override protected void drawGuiContainerForegroundLayer(int x,int y){
        fontRenderer.drawString(TITLE,12,10,0xFFFFFF);
        if(page==0)fontRenderer.drawString(WALL_TEXTURE,FIELD_X,HOUSING_LABEL_Y,0xDAE8F0);
        else if(page>=2){
            fontRenderer.drawString(modulePage==0?ROUTE_MARKER:RECEIVE_CHANNELS,FIELD_X,MODULE_LABEL_Y,0xDAE8F0);
            if(tile.autopilotCount()>1)fontRenderer.drawString(SINGLE_MODULE,FIELD_X,modulePage==0?ROUTE_HINT_Y:REDSTONE_HINT_Y,0xEAAF66);
            else if(modulePage==0)fontRenderer.drawString(ROUTE_HINT,FIELD_X,ROUTE_HINT_Y,0xAAAAAA);
        }
    }
    @Override public void drawScreen(int x,int y,float partial){
        drawDefaultBackground();super.drawScreen(x,y,partial);DialogOverlay.prepare();
        if(channels!=null)channels.drawTextBox();
        if(routePicker!=null){
            AutopilotModuleSettings config=drafts[page-2];Block block=Block.getBlockFromName(config.marker);
            ItemStack marker=block==null?ItemStack.EMPTY:new ItemStack(block,1,config.markerMetadata);
            net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();itemRender.renderItemAndEffectIntoGUI(marker,guiLeft+FIELD_X,guiTop+MARKER_Y);
            net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();DialogOverlay.prepare();
            fontRenderer.drawString(fontRenderer.trimStringToWidth(marker.isEmpty()?config.marker:marker.getDisplayName(),panel.markerLabelWidth()),guiLeft+MARKER_LABEL_X,guiTop+MARKER_Y,0xFFFFFF);
            fontRenderer.drawString(fontRenderer.trimStringToWidth(markerDetail(config.marker,config.markerMetadata),panel.markerLabelWidth()),guiLeft+MARKER_LABEL_X,guiTop+MARKER_DETAIL_Y,0xAAAAAA);routePicker.draw(x,y);
        }
    }
    @Override public void onGuiClosed(){super.onGuiClosed();org.lwjgl.input.Keyboard.enableRepeatEvents(false);}
}
