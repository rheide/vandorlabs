package com.vandorlabs.neoforge.gear.track.client;

import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeDialogWidgets;
import com.vandorlabs.neoforge.gear.track.NativeTrackMenu;
import com.vandorlabs.neoforge.gear.track.NativeTrackStylePayload;
import com.vandorlabs.ui.DialogInput;
import com.vandorlabs.ui.DialogStyle;
import com.vandorlabs.ui.TrackDialog;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NativeTrackScreen extends AbstractContainerScreen<NativeTrackMenu> {
    private Button style;

    public NativeTrackScreen(NativeTrackMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, Component.literal(TrackDialog.TITLE));
        imageWidth=TrackDialog.WIDTH;
        imageHeight=TrackDialog.HEIGHT;
    }

    @Override protected void init() {
        super.init();
        var control=TrackDialog.style(leftPos,topPos,menu.tile.style().ordinal(),styleEnabled());
        style=addRenderableWidget(NativeDialogWidgets.button(control,ignored->cycle(1)));
        addRenderableWidget(NativeDialogWidgets.button(TrackDialog.done(leftPos,topPos),ignored->onClose()));
    }

    private boolean styleEnabled() { return !menu.tile.controller() || menu.tile.progress()==1; }

    private void cycle(int direction) {
        if (!styleEnabled()) return;
        int next=DialogInput.cycle(menu.tile.style().ordinal(),TrackDialog.styles(),direction);
        PacketDistributor.sendToServer(new NativeTrackStylePayload(menu.containerId,menu.selected,menu.identity,next));
    }

    @Override protected void containerTick() {
        super.containerTick();
        style.setMessage(Component.literal(TrackDialog.styleLabel(menu.tile.style().ordinal())));
        style.active=styleEnabled();
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if(button==1&&style.isMouseOver(x,y)){cycle(-1);return true;}
        return super.mouseClicked(x,y,button);
    }

    @Override protected void renderBg(GuiGraphics graphics,float partial,int x,int y) {
        NativeDialogVisuals.panel(graphics,font,title,leftPos,topPos,imageWidth,imageHeight,DialogStyle.GEAR);
        var failure=menu.tile.error();
        var status=failure.isEmpty() ? TrackDialog.status(menu.tile.controllerEntity()!=null,menu.tile.appearance())
                : TrackDialog.failed(failure);
        var lines=font.split(Component.literal(status),TrackDialog.STATUS_WIDTH);
        int color=failure.isEmpty()?0xcdd7e4:0xff8888;
        for (int i=0;i<Math.min(TrackDialog.STATUS_LINES,lines.size());i++) {
            graphics.drawString(font,lines.get(i),leftPos+TrackDialog.STATUS_X,
                    topPos+TrackDialog.STATUS_Y+i*TrackDialog.STATUS_LINE_HEIGHT,color,false);
        }
    }

    @Override public void renderBackground(GuiGraphics graphics,int x,int y,float partial) {
        graphics.fillGradient(0,0,width,height,0xc0101010,0xd0101010);
        renderBg(graphics,partial,x,y);
    }

    @Override protected void renderLabels(GuiGraphics graphics,int x,int y) {}
    @Override public boolean isPauseScreen(){return false;}
}
