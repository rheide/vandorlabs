package com.vandorlabs.neoforge.client;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.redstone.*;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.WirelessDialog;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Same held-item channel-only editor and synchronized-preview boundary as Forge. */
@EventBusSubscriber(modid="vandorlabs",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class TransmitterScreen extends AbstractContainerScreen<TransmitterMenu> {
    private EditBox channels;private Button done;private boolean loaded;
    @SubscribeEvent public static void register(RegisterMenuScreensEvent event){event.register(VandorLabsBootstrap.TRANSMITTER_MENU.get(),TransmitterScreen::new);}
    public TransmitterScreen(TransmitterMenu menu,net.minecraft.world.entity.player.Inventory inventory,Component title){
        super(menu,inventory,Component.literal(WirelessDialog.Item.TITLE));
        imageWidth=WirelessDialog.Item.WIDTH;imageHeight=WirelessDialog.Item.HEIGHT;
    }
    @Override protected void init(){
        super.init();
        channels=new EditBox(font,leftPos+WirelessDialog.Item.FIELD_X,topPos+WirelessDialog.Item.FIELD_Y,
                WirelessDialog.Item.FIELD_WIDTH,WirelessDialog.Item.FIELD_HEIGHT,Component.literal("Channels"));
        channels.setMaxLength(ChannelList.MAX_TEXT_LENGTH);channels.setFilter(text->text.matches("[0-9, ]*"));
        channels.setValue(NativeTransmitterItem.channels(menu.editorStack()).toString());
        channels.setEditable(false);addRenderableWidget(channels);setInitialFocus(channels);loaded=false;
        done=addRenderableWidget(NativeDialogWidgets.button(WirelessDialog.Item.done(leftPos,topPos,loaded),button->save()));
    }
    private void save(){if(!loaded||ChannelList.parse(channels.getValue())==null)return;PacketDistributor.sendToServer(new TransmitterPayload(menu.containerId,channels.getValue()));minecraft.player.closeContainer();}
    @Override protected void containerTick(){super.containerTick();if(!loaded&&menu.synchronizedStack){channels.setValue(NativeTransmitterItem.channels(menu.editorStack()).toString());channels.setEditable(true);loaded=true;done.active=true;}}
    @Override public boolean keyPressed(int key,int scan,int modifiers){if(key==257||key==335){save();return true;}return super.keyPressed(key,scan,modifiers);}
    @Override protected void renderBg(GuiGraphics graphics,float partial,int x,int y){NativeDialogVisuals.frame(graphics,leftPos,topPos,imageWidth,imageHeight,com.vandorlabs.ui.DialogStyle.SIGNAL);}
    @Override public void render(GuiGraphics graphics,int x,int y,float partial){super.render(graphics,x,y,partial);renderTooltip(graphics,x,y);}
}
