package com.vandorlabs.neoforge.navigation.observer.client;

import com.vandorlabs.neoforge.client.NativeActivationButton;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeDialogWidgets;
import com.vandorlabs.neoforge.client.NativeInlineTransmissionWidget;
import com.vandorlabs.neoforge.client.NativeIntegerSlider;
import com.vandorlabs.neoforge.navigation.observer.NativeObserverMenu;
import com.vandorlabs.neoforge.navigation.observer.NativeObserverPayload;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.DialogPage;
import com.vandorlabs.ui.NavigationTableDialog;
import com.vandorlabs.ui.ObserverDialog;
import com.vandorlabs.ui.ProgrammableDialogLayout;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NativeObserverScreen extends AbstractContainerScreen<NativeObserverMenu> {
    private NativeInlineTransmissionWidget transmission;
    private DialogPage page;
    private Button radarButton,activationButton;
    private EditBox receiving;
    private boolean redstone,radar,activation,receivingEdited;
    private String receiveDraft;

    public NativeObserverScreen(NativeObserverMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);
        radar=menu.tile.radar();
        activation=menu.tile.redstoneActivation();
        receiveDraft=menu.tile.getRedstoneChannels().toString();
    }

    @Override protected void init(){
        var layout=new ProgrammableDialogLayout(width,height);
        imageWidth=layout.width;
        imageHeight=layout.height;
        super.init();
        bind(layout);
    }

    private void bind(ProgrammableDialogLayout layout){
        clearWidgets();
        setFocused(null);
        radarButton=activationButton=null;
        receiving=null;
        page=ObserverDialog.page(layout,redstone,radar,activation,receiveDraft);
        for(var control:page.controls()){
            switch(control.id){
                case ObserverDialog.OBSERVER,ObserverDialog.REDSTONE -> addRenderableWidget(NativeDialogWidgets.button(control,b->{
                    if(redstone)transmission.hide();
                    redstone=control.id==ObserverDialog.REDSTONE;
                    bind(layout);
                }));
                case ObserverDialog.SCAN -> radarButton=addRenderableWidget(NativeDialogWidgets.button(control,b->toggleRadar()));
                case ObserverDialog.ACTIVATION -> activationButton=addRenderableWidget(new NativeActivationButton(
                        control.x,control.y,control.width,control.height,Component.literal(control.label),b->toggleActivation()));
                case ObserverDialog.RECEIVE -> {
                    receiving=NativeDialogWidgets.field(control,font,ChannelList.MAX_TEXT_LENGTH);
                    receiving.setResponder(this::editReceiving);
                    receiving.setTextColor(ChannelList.parse(receiveDraft)==null?0xff7777:0xffffff);
                    addRenderableWidget(receiving);
                }
                case ObserverDialog.TRANSMITTER -> bindTransmitter(control);
                case ObserverDialog.DONE -> addRenderableWidget(NativeDialogWidgets.button(control,b->onClose()));
                default -> { }
            }
        }
    }

    private void bindTransmitter(DialogControl anchor){
        if(transmission==null){
            transmission=new NativeInlineTransmissionWidget(font,anchor.x,anchor.y,anchor.width,menu.tile.channels(),
                    menu.tile.range(),false,this::editTransmission);
            transmission.hideLocal();
        }else transmission.layout(anchor.x,anchor.y,anchor.width);
        for(var widget:transmission.controls())if(widget!=transmission.localControl())addRenderableWidget(widget);
    }

    private void editReceiving(String value){
        receivingEdited=true;
        receiveDraft=value;
        var parsed=ChannelList.parse(value);
        receiving.setTextColor(parsed==null?0xff7777:0xffffff);
        if(parsed!=null)PacketDistributor.sendToServer(NativeObserverPayload.receiving(menu.containerId,parsed));
    }

    private void editTransmission(ChannelList channels,int distance,boolean unused){
        if(!receivingEdited&&menu.tile.usesLegacyReceiving()){
            receiveDraft=channels.toString();
            if(receiving!=null){
                receiving.setResponder(null);
                receiving.setValue(receiveDraft);
                receiving.setResponder(this::editReceiving);
            }
        }
        PacketDistributor.sendToServer(new NativeObserverPayload(menu.containerId,channels,distance));
    }

    private void toggleRadar(){
        radar=!radar;
        radarButton.setMessage(Component.literal(ObserverDialog.scanLabel(radar)));
        sendMode(radar?1:0);
    }

    private void toggleActivation(){
        activation=!activation;
        activationButton.setMessage(Component.literal(ObserverDialog.activationLabel(activation)));
        sendMode(activation?3:2);
    }

    private void sendMode(int mode){
        PacketDistributor.sendToServer(new NativeObserverPayload(menu.containerId,ChannelList.EMPTY,menu.tile.range(),mode));
    }

    @Override public boolean mouseClicked(double x,double y,int button){
        if(redstone&&transmission.mouseClicked(x,y,button))return true;
        if(button==1&&radarButton!=null&&radarButton.isMouseOver(x,y)){
            toggleRadar();
            return true;
        }
        if(button==1&&activationButton!=null&&activationButton.isMouseOver(x,y)){
            toggleActivation();
            return true;
        }
        return super.mouseClicked(x,y,button);
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers){
        if(redstone&&transmission.specialKey(key))return true;
        if(getFocused() instanceof EditBox field&&field.canConsumeInput()&&key!=org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE){
            field.keyPressed(key,scan,modifiers);
            return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }

    @Override public void onClose(){if(transmission!=null)transmission.flush();super.onClose();}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){
        return NativeIntegerSlider.dragFocused(getFocused(),x,y,b,dx,dy)||super.mouseDragged(x,y,b,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int b){
        NativeIntegerSlider.releaseFocused(getFocused(),x,y,b);
        return super.mouseReleased(x,y,b);
    }

    @Override protected void renderBg(GuiGraphics graphics,float partial,int x,int y){
        NativeDialogVisuals.panel(graphics,font,title,leftPos,topPos,imageWidth,imageHeight,NavigationTableDialog.STYLE);
        if(redstone){
            var label=page.control(ObserverDialog.RECEIVE_LABEL);
            graphics.drawString(font,label.label,label.x,label.y,0xffffff,false);
            transmission.renderLabels(graphics,font);
            return;
        }
        var status=page.control(ObserverDialog.STATUS);
        if(menu.tile.powered())graphics.drawString(font,ObserverDialog.powerLabel(menu.tile.scanning()),status.x,status.y,0xabcfe8,false);
        else for(int line=0;line<ObserverDialog.UNPOWERED.length;line++)
            graphics.drawString(font,ObserverDialog.UNPOWERED[line],status.x,status.y+line*12,0xffbf83,false);
        var radius=page.control(ObserverDialog.RADIUS);
        graphics.drawString(font,ObserverDialog.radiusLabel(menu.tile.radius()),radius.x,radius.y,0xabcfe8,false);
    }

    @Override protected void renderLabels(GuiGraphics graphics,int x,int y){}
    @Override public boolean isPauseScreen(){return false;}
}
