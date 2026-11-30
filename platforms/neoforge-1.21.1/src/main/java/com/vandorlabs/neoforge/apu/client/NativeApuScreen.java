package com.vandorlabs.neoforge.apu.client;

import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.neoforge.apu.NativeApuBindings;
import com.vandorlabs.neoforge.apu.NativeApuMenu;
import com.vandorlabs.neoforge.apu.NativeApuState;
import com.vandorlabs.neoforge.client.NativeDialogButton;
import com.vandorlabs.neoforge.client.NativeDialogTabButton;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.ApuDialog;
import com.vandorlabs.ui.DialogPage;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.ProgrammableDialogLayout;
import com.vandorlabs.neoforge.client.NativeDialogWidgets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = "vandorlabs", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NativeApuScreen extends AbstractContainerScreen<NativeApuMenu> {
    private NativeApuState.Settings settings;
    private boolean redstone;
    private Button runButton;
    private DialogPage layout;
    private ProgrammableDialogLayout panel;
    private EditBox activation, power, fuel;

    public NativeApuScreen(NativeApuMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        settings = menu.initial;
    }

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) { event.register(NativeApuBindings.MENU, NativeApuScreen::new); }

    @Override protected void init() {
        panel = new ProgrammableDialogLayout(width,height);
        imageWidth = panel.width;
        imageHeight = panel.height;
        super.init();
        tabs();
    }

    private void tabs() {
        clearWidgets();
        layout=ApuDialog.page(panel,redstone,settings.mode(),settings.activation().toString(),settings.power().toString(),settings.fuel().toString());
        for(var c:layout.controls()){
            if(c.kind==DialogControl.Kind.LABEL)continue;
            if(c.kind==DialogControl.Kind.FIELD){
                var field=addRenderableWidget(NativeDialogWidgets.field(c,font,ChannelList.MAX_TEXT_LENGTH));
                if(c.id==ApuDialog.RECEIVE)activation=field;
                else if(c.id==ApuDialog.POWER)power=field;
                else fuel=field;
            } else {
                var button=addRenderableWidget(NativeDialogWidgets.button(c,ignored -> {
                    switch(c.id){
                        case ApuDialog.GENERATOR,ApuDialog.REDSTONE -> {redstone=c.id==ApuDialog.REDSTONE;tabs();}
                        case ApuDialog.RUN -> cycle(1);
                        case ApuDialog.DONE -> onClose();
                    }
                }));
                if(c.id==ApuDialog.RUN)runButton=button;
            }
        }
        if(redstone) for(var field:java.util.List.of(activation,power,fuel))
            field.setResponder(value -> {
                field.setTextColor(ChannelList.parse(value)==null?0xff7777:0xffffff);
                var next=parse();
                if(next!=null)send(next);
            });
    }

    private NativeApuState.Settings parse() {
        var input = ChannelList.parse(activation.getValue());
        var output = ChannelList.parse(power.getValue());
        var tank = ChannelList.parse(fuel.getValue());
        return input == null || output == null || tank == null ? null : new NativeApuState.Settings(settings.mode(), input, output, tank);
    }

    private void cycle(int direction) {
        int mode = Math.floorMod(settings.mode() + direction, ApuRules.MODES);
        send(new NativeApuState.Settings(mode, settings.activation(), settings.power(), settings.fuel()));
        runButton.setMessage(runLabel());
    }

    private void send(NativeApuState.Settings next) {
        settings = next;
        PacketDistributor.sendToServer(new NativeApuBindings.Edit(menu.containerId, menu.position(), next));
    }

    private Component runLabel() { return Component.literal(ApuDialog.run(settings.mode())); }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!redstone && button == 1 && runButton.isMouseOver(x, y)) {
            cycle(-1);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public void renderBackground(GuiGraphics graphics, int x, int y, float partial) {
        graphics.fillGradient(0, 0, width, height, 0xc0101010, 0xd0101010);
        renderBg(graphics, partial, x, y);
    }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int x, int y) {
        NativeDialogVisuals.panel(graphics,font,Component.literal("APU"),leftPos,topPos,imageWidth,imageHeight,ApuDialog.SHELL);
        for(var c:layout.controls())if(c.kind==DialogControl.Kind.LABEL){
            String text=ApuDialog.text(c,menu.inlet(),menu.running(),menu.fuel(),menu.energy(),"");
            int color=ApuDialog.color(c,menu.inlet(),menu.running());
            if(c.height>9)graphics.drawWordWrap(font,Component.literal(text),c.x,c.y,c.width,color);
            else graphics.drawString(font,text,c.x,c.y,color,false);
        }
    }
    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {}
}
