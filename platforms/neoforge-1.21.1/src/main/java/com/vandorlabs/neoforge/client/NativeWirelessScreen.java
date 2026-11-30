package com.vandorlabs.neoforge.client;

import com.vandorlabs.neoforge.*;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogInput;
import com.vandorlabs.ui.WirelessDialog;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.vandorlabs.ui.WirelessDialog.*;

/** Immediate endpoint settings; transmitter drafts and receiver channels retain their different editors. */
@EventBusSubscriber(modid="vandorlabs",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class NativeWirelessScreen extends AbstractContainerScreen<WirelessMenu> {
    private final boolean transmitter;
    private int page,on,off,face;
    private boolean analog,ready,dirty,closing;
    private EditBox channels;
    private WirelessDialog.Layout panel;
    private NativeInlineTransmissionWidget transmission;
    private NativeIntegerSlider onSlider,offSlider;
    private final Map<Integer,Button> options=new HashMap<>();
    @SubscribeEvent public static void register(RegisterMenuScreensEvent event){event.register(VandorLabsBootstrap.WIRELESS_MENU.get(),NativeWirelessScreen::new);}
    public NativeWirelessScreen(WirelessMenu menu,Inventory inventory,Component title){super(menu,inventory,Component.literal(WirelessDialog.title(menu.tile.transmitter())));transmitter=menu.tile.transmitter();analog=menu.tile.analog();on=menu.tile.onLevel();off=menu.tile.offLevel();face=menu.tile.port().get3DDataValue();}
    public int page(){return page;}public int panelLeft(){return leftPos;}public int panelTop(){return topPos;}public int panelWidth(){return imageWidth;}public int panelHeight(){return imageHeight;}
    public EditBox receiveField(){return channels;}public NativeInlineTransmissionWidget inlineWidget(){return transmission;}public NativeIntegerSlider onControl(){return onSlider;}public NativeIntegerSlider offControl(){return offSlider;}public Button option(int id){return options.get(id);}
    @Override protected void init() {
        panel=new WirelessDialog.Layout(width,height,transmitter);
        imageWidth=panel.width;imageHeight=panel.height;
        super.init();ready=false;
        if (!transmitter) {
            if (channels==null) {
                channels=new EditBox(font,leftPos+FIELD_X,topPos+CHANNEL_Y,panel.fieldWidth,CHANNEL_HEIGHT,Component.literal(RECEIVE_LABEL));
                channels.setMaxLength(ChannelList.MAX_TEXT_LENGTH);
                channels.setFilter(value->value.matches("[0-9, ]*"));
                var bank=menu.tile.getRedstoneChannels();
                channels.setValue(bank.isEmpty()?"":bank.toString());
                channels.setResponder(value->{if(ready)save();});
            } else {
                channels.setPosition(leftPos+FIELD_X,topPos+CHANNEL_Y);
                channels.setWidth(panel.fieldWidth);
            }
        }
        rebuild();ready=true;
    }

    private void rebuild() {
        boolean previous=ready;ready=false;setFocused(null);clearWidgets();options.clear();onSlider=null;offSlider=null;
        if (page==1 && !transmitter) addRenderableWidget(channels);
        for (var control:panel.controls(page,face,analog,on,off)) {
            switch (control.id) {
                case TRANSMITTER -> {
                    if (transmission==null) {
                        transmission=new NativeInlineTransmissionWidget(font,control.x,control.y,control.width,
                                menu.tile.transmissionChannels(),menu.tile.transmissionRange(),menu.tile.localRedstone(),
                                (selected,range,local)->PacketDistributor.sendToServer(new WirelessTransmissionPayload(
                                        menu.tile.getBlockPos(),menu.containerId,selected,range,local)));
                    }
                    transmission.layout(control.x,control.y,control.width);
                    transmission.controls().forEach(this::addRenderableWidget);
                }
                case ON -> onSlider=addRenderableWidget(NativeDialogWidgets.slider(control,0,15,on,ON_PREFIX,value->{
                    on=value;if(ready)dirty=true;
                }));
                case OFF -> offSlider=addRenderableWidget(NativeDialogWidgets.slider(control,0,15,off,OFF_PREFIX,value->{
                    off=value;if(ready)dirty=true;
                }));
                default -> options.put(control.id,addRenderableWidget(NativeDialogWidgets.button(control,ignored->act(control.id,1))));
            }
        }
        ready=previous;
    }

    private void act(int id,int direction) {
        if (id==GENERAL || id==REDSTONE) {
            if (transmission!=null) transmission.hide();
            page=id-GENERAL;
            rebuild();
            return;
        }
        if (id==DONE) {
            onClose();
            return;
        }
        if (id==SIGNAL) analog=!analog;
        else if (id==PORT) face=DialogInput.cycle(face,WirelessDialog.faces(),direction);
        save();rebuild();
    }
    private boolean save(){if(!ready)return false;ChannelList receive=transmitter?ChannelList.EMPTY:ChannelList.parse(channels.getValue());if(!transmitter)channels.setTextColor(receive==null?0xFF7777:0xE0E0E0);if(receive==null)return false;PacketDistributor.sendToServer(new WirelessPayload(menu.tile.getBlockPos(),menu.containerId,receive,analog,on,off,Direction.from3DDataValue(face)));dirty=false;return true;}
    @Override protected void containerTick(){super.containerTick();if(dirty)save();}
    @Override public void onClose(){if(!closing){closing=true;if(transmission!=null)transmission.flush();save();}super.onClose();}
    @Override public void removed(){if(!closing){closing=true;if(transmission!=null)transmission.flush();save();}super.removed();}
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (button==1) {
            var option=options.get(page==0?PORT:SIGNAL);
            if (option!=null && option.isMouseOver(x,y)) {
                option.playDownSound(minecraft.getSoundManager());
                act(page==0?PORT:SIGNAL,-1);
                return true;
            }
        }
        if (page==1 && transmission!=null && transmission.mouseClicked(x,y,button)) return true;
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){return NativeIntegerSlider.dragFocused(getFocused(),x,y,button,dx,dy)||super.mouseDragged(x,y,button,dx,dy);}
    @Override public boolean mouseReleased(double x,double y,int button){NativeIntegerSlider.releaseFocused(getFocused(),x,y,button);return super.mouseReleased(x,y,button);}
    @Override public boolean keyPressed(int key,int scan,int modifiers){if(page==1&&transmission!=null&&transmission.specialKey(key))return true;if(key==257||key==335)return true;return super.keyPressed(key,scan,modifiers);}
    @Override public void renderBackground(GuiGraphics graphics,int x,int y,float partial){graphics.fillGradient(0,0,width,height,0xC0101010,0xD0101010);renderBg(graphics,partial,x,y);}
    @Override protected void renderBg(GuiGraphics graphics,float partial,int x,int y) {
        NativeDialogVisuals.panel(graphics,font,title,leftPos,topPos,imageWidth,imageHeight,com.vandorlabs.ui.DialogStyle.PORT);
        if (page!=1) return;
        if (transmission!=null) transmission.renderLabels(graphics,font);
        else {
            graphics.drawString(font,RECEIVE_LABEL,leftPos+FIELD_X,topPos+RECEIVE_LABEL_Y,0xffffffff,false);
            if(analog)graphics.drawString(font,ANALOG_HINT,leftPos+FIELD_X,topPos+ANALOG_HINT_Y,0xffc9d9e2,false);
        }
    }
    @Override protected void renderLabels(GuiGraphics graphics,int x,int y){}
    @Override public boolean isPauseScreen(){return false;}
}
