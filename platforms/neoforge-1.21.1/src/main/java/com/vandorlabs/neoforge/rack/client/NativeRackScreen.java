package com.vandorlabs.neoforge.rack.client;

import com.vandorlabs.neoforge.rack.*;
import com.vandorlabs.neoforge.client.*;
import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.rack.*;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.ModuleRackDialog;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.vandorlabs.ui.ModuleRackDialog.*;

/** The shared Rack notebook and native housing/transmission/sample widgets. */
public final class NativeRackScreen extends AbstractContainerScreen<NativeRackMenu> {
    private int page,subpage,housing,knownKinds;private boolean emit,powerOut;
    private final AutopilotModuleSettings[] drafts=new AutopilotModuleSettings[4];
    private final long[] sequences=new long[4];
    private final Map<Integer,Button> buttons=new LinkedHashMap<>();
    private NativeMaterialPicker picker;private NativeInlineTransmissionWidget transmission;
    private ItemStack marker=ItemStack.EMPTY;
    private ModuleRackDialog.Layout panel;
    private NativeInventorySamplePicker samples;private EditBox channels;private String error="";
    public NativeRackScreen(NativeRackMenu menu,Inventory inventory,Component title){super(menu,inventory,title);housing=menu.tile.housing();emit=menu.tile.emits();powerOut=menu.tile.powerOut();reload();}
    private void reload(){knownKinds=menu.tile.kinds();for(int slot=0;slot<4;slot++){drafts[slot]=menu.tile.kind(slot)==2?menu.tile.moduleSettings(slot):null;sequences[slot]=menu.tile.sequence(slot);}if(page>=2&&drafts[page-2]==null)page=0;}
    public Button control(int id){return buttons.get(id);}
    public EditBox channelField(){return channels;}
    public NativeMaterialPicker housingPicker(){return picker;}
    public NativeInlineTransmissionWidget transmission(){return transmission;}
    public NativeInventorySamplePicker samplePicker(){return samples;}
    @Override protected void init(){
        panel=new ModuleRackDialog.Layout(width,height);
        imageWidth=panel.width;imageHeight=panel.height;
        super.init();rebuild();
    }
    private void rebuild(){
        clearWidgets();buttons.clear();samples=null;channels=null;
        if (page==0) {
            if (picker==null) picker=new NativeMaterialPicker(housing,id->ModernFinishCatalog.option(id).general(),
                    choice->{housing=choice;sendHousing();})
                    .specialMaterial(-1,"Original artwork","Housing","vandorlabs:blocks/module_rack/housing");
            picker.layout(leftPos+FIELD_X,topPos+PICKER_Y,panel.fullWidth,panel.pickerRows+1,false);
            addRenderableWidget(picker.searchField());
        }
        var config=page>=2?drafts[page-2]:null;
        for (var control:panel.controls(knownKinds,page,subpage,config==null?0:config.activation,emit,powerOut)) {
            if (control.id==TRANSMITTER) {
                if (transmission==null) {
                    var bank=menu.tile.transmission();
                    transmission=new NativeInlineTransmissionWidget(font,control.x,control.y,control.width,
                            bank.channels(),bank.range(),bank.local(),(bankChannels,range,local)->
                            PacketDistributor.sendToServer(NativeRackSettingsPayload.housing(
                                    menu.containerId,menu.tile.getBlockPos(),housing,emit,
                                    new NativeRackData.Transmission(bankChannels,range,local,true))));
                }
                transmission.layout(control.x,control.y,control.width);
                transmission.controls().forEach(this::addRenderableWidget);
                continue;
            }
            var label=Component.literal(control.label);
            Button button;
            if (control.tab) button=new NativeDialogTabButton(control.x,control.y,control.width,control.height,label,
                    ignored->action(control.id,1));
            else if (control.id==ACTIVATION) button=new NativeActivationButton(control.x,control.y,control.width,control.height,
                    label,ignored->action(control.id,1));
            else button=new NativeDialogButton(control.x,control.y,control.width,control.height,label,ignored->action(control.id,1));
            button.active=control.enabled;
            buttons.put(control.id,addRenderableWidget(button));
        }
        if (config==null) return;
        if (subpage==1) {
            channels=new EditBox(font,leftPos+FIELD_X,topPos+CHANNEL_Y,panel.fullWidth,18,Component.literal(RECEIVE_CHANNELS));
            channels.setMaxLength(ChannelList.MAX_TEXT_LENGTH);channels.setValue(config.channels.toString());addRenderableWidget(channels);
        } else {
            marker=NativeRackData.marker(config,minecraft.level.registryAccess());
            samples=NativeInventorySamplePicker.hotbar(panel.sampleX(),topPos+SAMPLE_Y,NativeRackScreen::routeBlock,stack->{
                var key=BuiltInRegistries.BLOCK.getKey(((BlockItem)stack.getItem()).getBlock());
                var old=drafts[page-2];
                drafts[page-2]=new AutopilotModuleSettings(old.channels,old.activation,key.toString(),0);
                marker=stack.copyWithCount(1);
                sendModule();
            });
        }
    }
    private static boolean routeBlock(ItemStack stack){return !stack.isEmpty()&&stack.getItem() instanceof BlockItem item&&item.getBlock()!=Blocks.AIR;}
    private boolean capture(){if(channels!=null){var parsed=ChannelList.parse(channels.getValue());channels.setTextColor(parsed==null?0xff7777:0xe0e0e0);if(parsed==null){error="Invalid receiving channels";return false;}var old=drafts[page-2];drafts[page-2]=new AutopilotModuleSettings(parsed,old.activation,old.marker,old.markerMetadata);}error="";return true;}
    private void sendModule(){int slot=page-2;if(slot>=0&&slot<4&&drafts[slot]!=null)PacketDistributor.sendToServer(NativeRackSettingsPayload.module(menu.containerId,menu.tile.getBlockPos(),slot,sequences[slot],drafts[slot]));}
    private void sendHousing(){if(transmission!=null){transmission.flush();var bank=ChannelList.parse(transmission.channelField().getValue());if(bank!=null)PacketDistributor.sendToServer(NativeRackSettingsPayload.housing(menu.containerId,menu.tile.getBlockPos(),housing,emit,new NativeRackData.Transmission(bank,com.vandorlabs.redstone.TransmissionSettings.RANGES[transmission.rangeIndex()],transmission.localRedstone(),true)));}else PacketDistributor.sendToServer(NativeRackSettingsPayload.housing(menu.containerId,menu.tile.getBlockPos(),housing,emit,menu.tile.transmission()));}
    public void action(int id,int direction){if(id==8){powerOut=!powerOut;PacketDistributor.sendToServer(NativeRackSettingsPayload.power(menu.containerId,menu.tile.getBlockPos(),powerOut));rebuild();return;}if(!capture())return;if(id>=100&&id<=105){if(page>=2)sendModule();if(page==1&&transmission!=null)transmission.hide();if(page==0&&picker!=null)picker.closeInventory();page=id-100;rebuild();return;}if(id==200||id==201){sendModule();subpage=id-200;rebuild();return;}if(id==0){emit=!emit;sendHousing();rebuild();}else if(id==2){var old=drafts[page-2];drafts[page-2]=new AutopilotModuleSettings(old.channels,Math.floorMod(old.activation+direction,3),old.marker,old.markerMetadata);sendModule();rebuild();}else if(id==1)onClose();}
    @Override public void containerTick(){super.containerTick();boolean changed=knownKinds!=menu.tile.kinds();for(int slot=0;slot<4;slot++)if(drafts[slot]!=null&&sequences[slot]!=menu.tile.sequence(slot))changed=true;if(changed){reload();rebuild();}}
    @Override public boolean mouseClicked(double x,double y,int button){if(transmission!=null&&page==1&&transmission.mouseClicked(x,y,button))return true;if(samples!=null&&samples.click((int)x,(int)y,button))return true;if(page==0&&picker!=null&&picker.click(x,y,button))return true;if(button==1)for(int id:new int[]{EMIT,ACTIVATION,POWER})if(buttons.containsKey(id)&&buttons.get(id).isMouseOver(x,y)){action(id,-1);return true;}return super.mouseClicked(x,y,button);}
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){return NativeIntegerSlider.dragFocused(getFocused(),x,y,button,dx,dy)||page==0&&picker!=null&&picker.drag(x,y)||super.mouseDragged(x,y,button,dx,dy);}
    @Override public boolean mouseReleased(double x,double y,int button){NativeIntegerSlider.releaseFocused(getFocused(),x,y,button);if(page==0&&picker!=null)picker.release();return super.mouseReleased(x,y,button);}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){return page==0&&picker!=null&&picker.wheel(x,y,vertical)||super.mouseScrolled(x,y,horizontal,vertical);}
    @Override public boolean keyPressed(int key,int scan,int modifiers){if(page==1&&transmission!=null&&transmission.specialKey(key))return true;return page==0&&picker!=null&&picker.keyPressed(key,scan,modifiers)||super.keyPressed(key,scan,modifiers);}
    @Override public void onClose(){if(!capture())return;if(page>=2)sendModule();sendHousing();super.onClose();}
    @Override public void renderBackground(GuiGraphics graphics,int x,int y,float partial){graphics.fillGradient(0,0,width,height,0xc0101010,0xd0101010);renderBg(graphics,partial,x,y);}
    @Override protected void renderBg(GuiGraphics graphics,float partial,int x,int y) {
        NativeDialogVisuals.panel(graphics,font,Component.literal(TITLE),leftPos,topPos,imageWidth,imageHeight,com.vandorlabs.ui.DialogStyle.RACK);
        if (page==0) {
            graphics.drawString(font,WALL_TEXTURE,leftPos+FIELD_X,topPos+HOUSING_LABEL_Y,0xdae8f0,false);
            picker.render(graphics,x,y);
        } else if (page==1) transmission.renderLabels(graphics,font);
        else {
            graphics.drawString(font,subpage==0?ROUTE_MARKER:RECEIVE_CHANNELS,leftPos+FIELD_X,topPos+MODULE_LABEL_Y,0xdae8f0,false);
            if (subpage==0) {
                var config=drafts[page-2];
                var display=marker.isEmpty()?config.marker:marker.getHoverName().getString();
                graphics.renderItem(marker,leftPos+FIELD_X,topPos+MARKER_Y);
                graphics.drawString(font,font.plainSubstrByWidth(display,panel.markerLabelWidth()),
                        leftPos+MARKER_LABEL_X,topPos+MARKER_Y,0xffffff,false);
                graphics.drawString(font,font.plainSubstrByWidth(markerDetail(config.marker,config.markerMetadata),panel.markerLabelWidth()),
                        leftPos+MARKER_LABEL_X,topPos+MARKER_DETAIL_Y,0xaaaaaa,false);
            }
            if (ModuleRackPolicy.autopilots(knownKinds)>1) graphics.drawString(font,SINGLE_MODULE,leftPos+FIELD_X,
                    topPos+(subpage==0?ROUTE_HINT_Y:REDSTONE_HINT_Y),0xeaaf66,false);
            else if (subpage==0) graphics.drawString(font,ROUTE_HINT,leftPos+FIELD_X,topPos+ROUTE_HINT_Y,0xaaaaaa,false);
        }
    }
    @Override public void render(GuiGraphics graphics,int x,int y,float partial){super.render(graphics,x,y,partial);if(samples!=null)samples.draw(graphics,x,y);if(!error.isEmpty())graphics.drawString(font,error,leftPos+12,topPos+imageHeight-42,0xff7777,false);}
    @Override protected void renderLabels(GuiGraphics graphics,int x,int y){}
    @Override public boolean isPauseScreen(){return false;}
}
