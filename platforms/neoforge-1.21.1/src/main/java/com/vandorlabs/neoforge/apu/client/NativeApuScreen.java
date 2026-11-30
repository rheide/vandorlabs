package com.vandorlabs.neoforge.apu.client;

import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.neoforge.apu.NativeApuBindings;
import com.vandorlabs.neoforge.apu.NativeApuMenu;
import com.vandorlabs.neoforge.apu.NativeApuState;
import com.vandorlabs.neoforge.client.NativeDialogButton;
import com.vandorlabs.neoforge.client.NativeDialogTabButton;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogStyle;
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
    private Button runButton, apply;
    private EditBox activation, power, fuel;

    public NativeApuScreen(NativeApuMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        settings = menu.initial;
    }

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) { event.register(NativeApuBindings.MENU, NativeApuScreen::new); }

    @Override protected void init() {
        imageWidth = 290;
        imageHeight = 202;
        super.init();
        tabs();
    }

    private void tabs() {
        clearWidgets();
        var generator = addRenderableWidget(new NativeDialogTabButton(leftPos + 12, topPos + 23, 131, 18,
                Component.literal("Generator"), button -> page(false)));
        var signals = addRenderableWidget(new NativeDialogTabButton(leftPos + 147, topPos + 23, 131, 18,
                Component.literal("Redstone"), button -> page(true)));
        generator.active = redstone;
        signals.active = !redstone;
        if (redstone) {
            activation = field(58, "Activation channels", settings.activation());
            power = field(94, "Transmit RF level on", settings.power());
            fuel = field(130, "Transmit fuel level on", settings.fuel());
            apply = addRenderableWidget(NativeDialogButton.builder(Component.literal("Apply"), button -> apply())
                    .bounds(leftPos + 12, topPos + 170, 130, 20).build());
            apply.active = false;
        } else {
            runButton = addRenderableWidget(NativeDialogButton.builder(runLabel(), button -> cycle(1))
                    .bounds(leftPos + 12, topPos + 129, imageWidth - 24, 20).build());
        }
        addRenderableWidget(NativeDialogButton.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(leftPos + (redstone ? 148 : 12), topPos + 170, redstone ? 130 : imageWidth - 24, 20).build());
    }

    private void page(boolean signals) {
        redstone = signals;
        tabs();
    }

    private EditBox field(int y, String title, ChannelList value) {
        var field = addRenderableWidget(new EditBox(font, leftPos + 12, topPos + y, imageWidth - 24, 18, Component.literal(title)));
        field.setMaxLength(ChannelList.MAX_TEXT_LENGTH);
        field.setValue(value.toString());
        field.setResponder(ignored -> validate());
        return field;
    }

    private void validate() {
        if (apply != null) apply.active = parse() != null;
    }

    private NativeApuState.Settings parse() {
        var input = ChannelList.parse(activation.getValue());
        var output = ChannelList.parse(power.getValue());
        var tank = ChannelList.parse(fuel.getValue());
        return input == null || output == null || tank == null ? null : new NativeApuState.Settings(settings.mode(), input, output, tank);
    }

    private void apply() {
        var next = parse();
        if (next != null) {
            send(next);
            apply.active = false;
        }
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

    private Component runLabel() { return Component.literal("Run: " + ApuRules.modeLabel(settings.mode())); }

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
        NativeDialogVisuals.panel(graphics, font, title, leftPos, topPos, imageWidth, imageHeight, DialogStyle.BUFFER);
        if (redstone) {
            label(graphics, 47, "Activation channels");
            label(graphics, 83, "Transmit RF level on");
            label(graphics, 119, "Transmit fuel level on");
        } else {
            label(graphics, 52, "Fluid Port In: " + (menu.inlet() ? "Connected" : "Disconnected"));
            label(graphics, 70, "Fuel   " + menu.fuel() + " / " + ApuRules.TANK_MB + " mB");
            label(graphics, 87, "Power   " + menu.energy() + " / " + ApuRules.ENERGY_CAPACITY + " RF");
            label(graphics, 104, menu.running() ? "Running" : "Stopped");
        }
    }

    private void label(GuiGraphics graphics, int y, String text) { graphics.drawString(font, text, leftPos + 12, topPos + y, 0xcdd7e4, false); }
    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {}
}
