package com.vandorlabs.neoforge.client;

import com.vandorlabs.neoforge.credentials.*;
import com.vandorlabs.persistence.ControlMountSettings;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogInput;
import com.vandorlabs.ui.CredentialReaderDialog;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.vandorlabs.ui.CredentialReaderDialog.*;

/** Dedicated reader dialog: immediate Source option edits and a separate main transmission draft. */
public final class NativeCredentialReaderScreen extends AbstractContainerScreen<NativeCredentialReaderMenu> {
    private final NativeCredentialFilter credentials;
    private final Consumer<ReaderSettingsPayload> sendSettings;
    private final Consumer<ReaderTransmissionPayload> sendTransmission;
    private final Map<Integer,Button> buttons=new HashMap<>();
    private NativeInlineTransmissionWidget transmission;
    private EditBox legacyChannels;
    private CredentialReaderDialog.Layout panel;
    private int page=1,behavior,allowed,mountHeight,tilt,direction;
    public NativeCredentialReaderScreen(NativeCredentialReaderMenu menu,Inventory inventory,Component title){this(menu,inventory,title,new NativeCredentialFilterPicker(company->menu.tile.chip()?NativeCredentialItems.dataChip(company):NativeCredentialItems.accessCard(company),menu.tile.chip()),PacketDistributor::sendToServer,PacketDistributor::sendToServer);}
    public NativeCredentialReaderScreen(NativeCredentialReaderMenu menu,Inventory inventory,Component title,NativeCredentialFilter credentials,Consumer<ReaderSettingsPayload> settings,Consumer<ReaderTransmissionPayload> transmission){
        super(menu,inventory,title);this.credentials=Objects.requireNonNull(credentials);sendSettings=Objects.requireNonNull(settings);sendTransmission=Objects.requireNonNull(transmission);var visual=menu.tile.visual();behavior=visual.behavior();allowed=visual.allowed();mountHeight=visual.mount().height;tilt=visual.mount().tilt;direction=visual.mount().direction;imageWidth=308;imageHeight=224;
    }
    public int page(){return page;}
    public int behaviorDraft(){return behavior;}
    public int acceptedCompany(){return allowed;}
    public ControlMountSettings mountDraft(){return ControlMountSettings.of(mountHeight,tilt,direction);}
    public Button button(int id){return buttons.get(id);}
    public EditBox channelField(){return legacyChannels;}
    public NativeInlineTransmissionWidget inlineWidget(){return transmission;}
    public int panelLeft(){return leftPos;}public int panelTop(){return topPos;}
    @Override protected void init() {
        panel=new CredentialReaderDialog.Layout(width,height);
        imageWidth=panel.width;imageHeight=panel.height;super.init();
        String text=legacyChannels==null?menu.tile.getRedstoneChannels().toString():legacyChannels.getValue();
        legacyChannels=new EditBox(font,leftPos+FIELD_X,topPos+LEGACY_CHANNEL_Y,panel.fieldWidth,LEGACY_CHANNEL_HEIGHT,
                Component.literal("Reader channel compatibility field"));
        legacyChannels.setMaxLength(ChannelList.MAX_TEXT_LENGTH);legacyChannels.setValue(text);legacyChannels.visible=false;
        rebuild();
    }

    private void rebuild() {
        setFocused(null);clearWidgets();buttons.clear();
        for (var control:panel.controls(page,true,menu.tile.vehicleAccessMount(),behavior,mountHeight,tilt,direction)) {
            if (control.id==TRANSMITTER) {
                if (transmission==null) transmission=new NativeInlineTransmissionWidget(font,control.x,control.y,control.width,
                        menu.tile.transmittedChannels(),menu.tile.transmissionRange(),menu.tile.localRedstone(),
                        (channels,range,local)->sendTransmission.accept(new ReaderTransmissionPayload(menu.containerId,channels,range,local)));
                transmission.layout(control.x,control.y,control.width);
                transmission.controls().forEach(this::addRenderableWidget);
                continue;
            }
            buttons.put(control.id,addRenderableWidget(NativeDialogWidgets.button(control,ignored->action(control.id,1))));
        }
    }
    private boolean save(){String text=legacyChannels.getValue();if(text.length()>256||ChannelList.parse(text)==null){legacyChannels.setTextColor(0xFF7777);return false;}legacyChannels.setTextColor(0xFFFFFF);sendSettings.accept(new ReaderSettingsPayload(menu.containerId,behavior,false,allowed,text,mountDraft()));return true;}
    private void action(int id,int step){
        if(id==REDSTONE||id==SECURITY){if(page==0)transmission.hide();page=id-REDSTONE;rebuild();return;}
        if(id==DONE){onClose();return;}
        if(id==1)behavior=DialogInput.cycle(behavior,4,step);if(id==4)mountHeight=DialogInput.cycle(mountHeight,4,step);if(id==5)tilt=DialogInput.cycle(tilt,4,step);if(id==6)direction=DialogInput.cycle(direction,4,step);save();rebuild();
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==1)for(int id:new int[]{BEHAVIOR,HEIGHT,TILT,DIRECTION}){var control=buttons.get(id);if(control!=null&&control.active&&control.isMouseOver(x,y)){control.playDownSound(minecraft.getSoundManager());action(id,-1);return true;}}
        if(page==1&&credentials.click(x,y,button,leftPos+FIELD_X,topPos+CREDENTIAL_Y,allowed,next->{allowed=next;save();}))return true;
        if(page==0&&transmission.mouseClicked(x,y,button))return true;return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){return NativeIntegerSlider.dragFocused(getFocused(),x,y,button,dx,dy)||super.mouseDragged(x,y,button,dx,dy);}
    @Override public boolean mouseReleased(double x,double y,int button){NativeIntegerSlider.releaseFocused(getFocused(),x,y,button);return super.mouseReleased(x,y,button);}
    @Override public boolean keyPressed(int key,int scan,int modifiers){if(page==0&&transmission.specialKey(key))return true;return super.keyPressed(key,scan,modifiers);}
    @Override public void onClose(){if(transmission!=null)transmission.flush();super.onClose();}
    @Override public void removed(){if(transmission!=null)transmission.flush();super.removed();}
    @Override public void renderBackground(GuiGraphics graphics,int x,int y,float partial){graphics.fillGradient(0,0,width,height,0xC0101010,0xD0101010);renderBg(graphics,partial,x,y);}
    @Override protected void renderBg(GuiGraphics graphics,float partial,int x,int y) {
        NativeDialogVisuals.panel(graphics,font,title,leftPos,topPos,imageWidth,imageHeight,com.vandorlabs.ui.DialogStyle.PORT);
        if (page==1) {
            graphics.drawString(font,CREDENTIAL_LABEL,leftPos+FIELD_X,topPos+CREDENTIAL_LABEL_Y,0xffdae8f0,false);
            credentials.render(graphics,font,leftPos+FIELD_X,topPos+CREDENTIAL_Y,allowed);
        } else {
            transmission.renderLabels(graphics,font);
            if (menu.tile.vehicleAccessMount()) graphics.drawWordWrap(font,Component.literal(ACCESS_HINT),
                    leftPos+FIELD_X,topPos+ACCESS_HINT_Y,panel.fieldWidth,0xffaabbcc);
        }
    }
    @Override protected void renderLabels(GuiGraphics graphics,int x,int y){}
    @Override public boolean isPauseScreen(){return false;}
}
