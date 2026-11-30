package com.vandorlabs.neoforge.plate.client;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.neoforge.client.NativeDialogButton;
import com.vandorlabs.neoforge.client.NativeDialogTabButton;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeInlineTransmissionWidget;
import com.vandorlabs.neoforge.client.NativeIntegerSlider;
import com.vandorlabs.neoforge.client.NativeMaterialPicker;
import com.vandorlabs.neoforge.plate.NativePlateBindings;
import com.vandorlabs.neoforge.plate.NativePlateMenu;
import com.vandorlabs.neoforge.plate.NativePlatePayload;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogInput;
import com.vandorlabs.ui.DialogStyle;
import com.vandorlabs.ui.PlateDialog;
import com.vandorlabs.ui.ProgrammableDialogLayout;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = "vandorlabs", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NativePlateScreen extends AbstractContainerScreen<NativePlateMenu> {
    private int texture, mode, sensitivity, page;
    private final NativeMaterialPicker picker;
    private final Map<Integer, Button> buttons = new HashMap<>();
    private NativeInlineTransmissionWidget transmission;
    private ProgrammableDialogLayout panel;

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        if (NativePlateBindings.enabled()) event.register(NativePlateBindings.MENU, NativePlateScreen::new);
    }

    public NativePlateScreen(NativePlateMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        texture = menu.tile.texture();
        mode = menu.tile.mode();
        sensitivity = menu.tile.sensitivity();
        picker = new NativeMaterialPicker(texture, id -> {
            var entry = ModernFinishCatalog.option(id);
            return entry.general() || entry.category().startsWith("Trapdoors");
        }, value -> {
            texture = value;
            send();
        });
    }

    @Override protected void init() {
        panel = new ProgrammableDialogLayout(width, height);
        imageWidth = panel.width;
        imageHeight = panel.height;
        super.init();
        rebuild();
    }

    private void rebuild() {
        clearWidgets();
        buttons.clear();
        if (page == 0) {
            picker.layout(panel.listX, topPos + PlateDialog.PICKER_Y, panel.listWidth,
                    PlateDialog.pickerRows(panel) + 1, false);
            addRenderableWidget(picker.searchField());
        }
        for (var control : PlateDialog.controls(panel, page, mode, sensitivity)) {
            if (control.id == PlateDialog.TRANSMITTER) {
                if (transmission == null) {
                    transmission = new NativeInlineTransmissionWidget(font, control.x, control.y, control.width,
                            menu.tile.getRedstoneChannels(), menu.tile.transmissionRange(), menu.tile.localRedstone(),
                            (channels, range, local) -> PacketDistributor.sendToServer(
                                new NativePlatePayload(menu.containerId, texture, mode, sensitivity, channels, range, local, true)));
                }
                transmission.layout(control.x, control.y, control.width);
                transmission.controls().forEach(this::addRenderableWidget);
                continue;
            }
            var label = Component.literal(control.tab ? font.plainSubstrByWidth(control.label, control.width - 4) : control.label);
            var button = control.tab
                    ? new NativeDialogTabButton(control.x, control.y, control.width, control.height, label,
                            ignored -> act(control.id, 1))
                    : NativeDialogButton.builder(label, ignored -> act(control.id, 1))
                            .bounds(control.x, control.y, control.width, control.height).build();
            button.active = control.enabled;
            buttons.put(control.id, button);
            addRenderableWidget(button);
        }
    }

    private void act(int id, int direction) {
        switch (id) {
            case PlateDialog.GENERAL, PlateDialog.REDSTONE -> {
                if (page == 1) transmission.hide();
                else picker.closeInventory();
                page = id - PlateDialog.GENERAL;
                rebuild();
            }
            case PlateDialog.OUTPUT -> {
                mode = DialogInput.cycle(mode, PlateDialog.modes(), direction);
                buttons.get(id).setMessage(Component.literal(PlateDialog.output(mode)));
                send();
            }
            case PlateDialog.SENSITIVITY -> {
                sensitivity = DialogInput.cycle(sensitivity, PlateDialog.sensitivities(), direction);
                buttons.get(id).setMessage(Component.literal(PlateDialog.sensitivity(sensitivity)));
                send();
            }
            case PlateDialog.DONE -> onClose();
            default -> throw new IllegalArgumentException("Unknown Pressure Plate control");
        }
    }

    private void send() {
        PacketDistributor.sendToServer(new NativePlatePayload(menu.containerId, texture, mode, sensitivity,
                ChannelList.EMPTY, 16, true, false));
    }

    public int panelLeft() { return leftPos; }
    public NativeInlineTransmissionWidget transmissionWidget() { return transmission; }
    public Button option(int id) { return buttons.get(id); }
    public NativeMaterialPicker picker() { return picker; }
    public int page() { return page; }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 1 && page == 0) {
            for (int id : new int[]{PlateDialog.OUTPUT, PlateDialog.SENSITIVITY}) {
                if (!buttons.get(id).isMouseOver(x, y)) continue;
                act(id, -1);
                return true;
            }
        }
        if (page == 0 && picker.click(x, y, button) || page == 1 && transmission.mouseClicked(x, y, button)) return true;
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return page == 0 && picker.drag(x, y) || NativeIntegerSlider.dragFocused(getFocused(), x, y, button, dx, dy)
                || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        picker.release();
        NativeIntegerSlider.releaseFocused(getFocused(), x, y, button);
        return super.mouseReleased(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return page == 0 && picker.wheel(x, y, vertical) || super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        return page == 0 && picker.keyPressed(key, scan, modifiers) || page == 1 && transmission.specialKey(key)
                || super.keyPressed(key, scan, modifiers);
    }

    @Override public void onClose() {
        if (transmission != null) transmission.flush();
        super.onClose();
    }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int x, int y) {
        NativeDialogVisuals.panel(graphics, font, Component.literal(PlateDialog.TITLE),
                leftPos, topPos, imageWidth, imageHeight, DialogStyle.PROGRAMMABLE);
        if (page == 0) picker.render(graphics, x, y);
        else {
            transmission.renderLabels(graphics, font);
            graphics.drawWordWrap(font, Component.literal(PlateDialog.HINT), leftPos + PlateDialog.HINT_X,
                    topPos + PlateDialog.HINT_Y, imageWidth - 24, 0xffc0c8d0);
        }
    }

    @Override public void renderBackground(GuiGraphics graphics, int x, int y, float partial) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        renderBg(graphics, partial, x, y);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {}
    @Override public boolean isPauseScreen() { return false; }
}
