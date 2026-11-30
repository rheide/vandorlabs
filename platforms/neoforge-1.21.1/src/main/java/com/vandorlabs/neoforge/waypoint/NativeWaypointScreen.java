package com.vandorlabs.neoforge.waypoint;

import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeDialogWidgets;
import com.vandorlabs.neoforge.client.NativeIntegerSlider;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogPage;
import com.vandorlabs.ui.WaypointDialog;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NativeWaypointScreen extends AbstractContainerScreen<NativeWaypointMenu> {
    private static final int TEXT=0xdddddd, INVALID=0xff7777;
    private NativeWaypointSettings lastSaved;
    private boolean redstone, automatic, direct;
    private int stopMode, departureMode, hoverHeight;
    private String delayDraft, channelDraft;
    private DialogPage page;
    private Button redstoneTab, automaticButton, directButton, stopButton, departureButton;
    private NativeIntegerSlider heightSlider;
    private EditBox delay, channels;

    public NativeWaypointScreen(NativeWaypointMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);
        lastSaved=menu.initial;
        automatic=lastSaved.automatic();
        direct=lastSaved.direct();
        stopMode=lastSaved.stop();
        departureMode=lastSaved.depart();
        hoverHeight=lastSaved.height();
        delayDraft=Integer.toString(lastSaved.delay());
        channelDraft=lastSaved.channels().toString();
        imageWidth=WaypointDialog.WIDTH;
    }

    @Override protected void init(){
        imageHeight=Math.min(WaypointDialog.HEIGHT,height-12);
        super.init();
        bind();
    }

    private void bind(){
        clearWidgets();
        setFocused(null);
        delay=channels=null;
        automaticButton=directButton=stopButton=departureButton=null;
        heightSlider=null;
        page=WaypointDialog.page(leftPos,topPos,imageHeight,redstone,false,automatic,direct,stopMode,departureMode,
                hoverHeight,canChooseHeight(),delayDraft,channelDraft);
        for(var control:page.controls()){
            if(control.kind==com.vandorlabs.ui.DialogControl.Kind.LABEL)continue;
            switch(control.id){
                case WaypointDialog.DELAY -> {
                    delay=NativeDialogWidgets.field(control,font,5);
                    delay.setFilter(text->text.chars().allMatch(c->c>='0'&&c<='9'));
                    delay.setResponder(value->{delayDraft=value;save();});
                    addRenderableWidget(delay);
                }
                case WaypointDialog.OUTPUT -> {
                    channels=NativeDialogWidgets.field(control,font,ChannelList.MAX_TEXT_LENGTH);
                    channels.setResponder(value->{channelDraft=value;save();});
                    addRenderableWidget(channels);
                }
                case WaypointDialog.HOVER -> {
                    heightSlider=new NativeIntegerSlider(control.x,control.y,control.width,control.height,0,
                            NativeWaypointSettings.MAX_HEIGHT,hoverHeight,
                            value->Component.literal(WaypointDialog.hoverLabel(value)),value->{hoverHeight=value;save();}).sourceForge();
                    heightSlider.active=control.enabled;
                    addRenderableWidget(heightSlider);
                }
                default -> {
                    var button=addRenderableWidget(NativeDialogWidgets.button(control,ignored->action(control.id,1)));
                    switch(control.id){
                        case WaypointDialog.REDSTONE -> redstoneTab=button;
                        case WaypointDialog.AUTO -> automaticButton=button;
                        case WaypointDialog.DIRECT -> directButton=button;
                        case WaypointDialog.STOP -> stopButton=button;
                        case WaypointDialog.DEPART -> departureButton=button;
                        default -> { }
                    }
                }
            }
        }
        colorDrafts();
    }

    private void action(int id,int direction){
        switch(id){
            case WaypointDialog.GENERAL,WaypointDialog.REDSTONE -> {
                redstone=id==WaypointDialog.REDSTONE;
                bind();
                return;
            }
            case WaypointDialog.DONE -> {onClose();return;}
            case WaypointDialog.AUTO -> {
                automatic=!automatic;
                automaticButton.setMessage(Component.literal(WaypointDialog.automaticLabel(automatic)));
            }
            case WaypointDialog.DIRECT -> {
                direct=!direct;
                directButton.setMessage(Component.literal(WaypointDialog.directLabel(direct)));
            }
            case WaypointDialog.STOP -> {
                stopMode=Math.floorMod(stopMode+direction,3);
                stopButton.setMessage(Component.literal(WaypointDialog.stopLabel(stopMode)));
                heightSlider.active=canChooseHeight();
            }
            case WaypointDialog.DEPART -> {
                departureMode=1+Math.floorMod(departureMode-1+direction,2);
                departureButton.setMessage(Component.literal(WaypointDialog.departLabel(departureMode)));
                heightSlider.active=canChooseHeight();
            }
            default -> {return;}
        }
        save();
    }

    private boolean canChooseHeight(){
        return stopMode==NativeWaypointSettings.HOVER||departureMode==NativeWaypointSettings.HOVER;
    }

    private int duration(){return delayDraft.isEmpty()?-1:Integer.parseInt(delayDraft);}
    private boolean validDelay(int duration){return duration>=0&&duration<=NativeWaypointSettings.MAX_DELAY;}

    private void colorDrafts(){
        if(delay!=null)delay.setTextColor(validDelay(duration())?TEXT:INVALID);
        if(channels!=null)channels.setTextColor(ChannelList.parse(channelDraft)==null?INVALID:TEXT);
    }

    private void save(){
        int duration=duration();
        var output=ChannelList.parse(channelDraft);
        if(delay!=null)delay.setTextColor(validDelay(duration)?TEXT:INVALID);
        if(channels!=null)channels.setTextColor(output==null?INVALID:TEXT);
        if(!validDelay(duration)||output==null)return;
        var edited=new NativeWaypointSettings(automatic,direct,duration,output,stopMode,departureMode,hoverHeight);
        if(!edited.equals(lastSaved)){
            PacketDistributor.sendToServer(new NativeWaypointBindings.Edit(menu.containerId,edited));
            lastSaved=edited;
        }
    }

    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==1){
            if(reversed(automaticButton,WaypointDialog.AUTO,x,y))return true;
            if(reversed(directButton,WaypointDialog.DIRECT,x,y))return true;
            if(reversed(stopButton,WaypointDialog.STOP,x,y))return true;
            if(reversed(departureButton,WaypointDialog.DEPART,x,y))return true;
        }
        return super.mouseClicked(x,y,button);
    }

    private boolean reversed(Button button,int control,double x,double y){
        if(button==null||!button.isMouseOver(x,y))return false;
        action(control,-1);
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers){
        if(getFocused() instanceof EditBox field&&field.canConsumeInput()&&key!=org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE){
            field.keyPressed(key,scan,modifiers);
            return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
        return NativeIntegerSlider.dragFocused(getFocused(),x,y,button,dx,dy)||super.mouseDragged(x,y,button,dx,dy);
    }

    @Override public boolean mouseReleased(double x,double y,int button){
        NativeIntegerSlider.releaseFocused(getFocused(),x,y,button);
        return super.mouseReleased(x,y,button);
    }

    @Override protected void renderBg(GuiGraphics graphics,float partial,int x,int y){
        NativeDialogVisuals.panel(graphics,font,title,leftPos,topPos,imageWidth,imageHeight,WaypointDialog.STYLE);
        for(var control:page.controls())if(control.kind==com.vandorlabs.ui.DialogControl.Kind.LABEL)
            graphics.drawString(font,control.label,control.x,control.y,TEXT,false);
    }

    @Override protected void renderLabels(GuiGraphics graphics,int x,int y){}
    @Override public boolean isPauseScreen(){return false;}

    public Button redstoneTabControl(){return redstoneTab;}
    public Button stopModeControl(){return stopButton;}
    public Button departureModeControl(){return departureButton;}
    public NativeIntegerSlider heightControl(){return heightSlider;}
    public Button automaticControl(){return automaticButton;}
    public Button departureControl(){return directButton;}
    public EditBox delayField(){return delay;}
    public EditBox channelsField(){return channels;}
}
