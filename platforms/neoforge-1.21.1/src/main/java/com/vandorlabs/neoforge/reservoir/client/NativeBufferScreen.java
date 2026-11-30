package com.vandorlabs.neoforge.reservoir.client;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.neoforge.client.NativeDialogButton;
import com.vandorlabs.neoforge.client.NativeDialogTabButton;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeInlineTransmissionWidget;
import com.vandorlabs.neoforge.client.NativeMaterialPicker;
import com.vandorlabs.neoforge.reservoir.NativeBatteryEntity;
import com.vandorlabs.neoforge.reservoir.NativeBufferMenu;
import com.vandorlabs.neoforge.reservoir.NativeBufferSettingsPayload;
import com.vandorlabs.neoforge.reservoir.NativeHexTankEntity;
import com.vandorlabs.ui.BufferDialog;
import com.vandorlabs.ui.DialogStyle;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class NativeBufferScreen extends AbstractContainerScreen<NativeBufferMenu> {
    private final boolean battery;
    private final NativeMaterialPicker picker;
    private BufferDialog.Layout panel;
    private boolean signalPage, closing, block;
    private NativeInlineTransmissionWidget transmitter;
    private Button shapeButton, layoutButton;
    private int casing, layout, previousGuiScale = -1;
    private int fluidColor = 0xff3388dd;
    private String fluidLabel = BufferDialog.EMPTY;

    public NativeBufferScreen(NativeBufferMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        battery = menu.tile instanceof NativeBatteryEntity;
        casing = menu.tile.casing();
        layout = battery ? 1 : menu.tile.settings().layout;
        block = menu.tile.blockShape();
        picker = new NativeMaterialPicker(casing, id -> ModernFinishCatalog.option(id).general(), choice -> {
            casing = choice;
            send();
        });
        if (battery) picker.originalArtwork("vandorlabs:blocks/matter/casing");
    }

    public NativeMaterialPicker picker() { return picker; }

    @Override protected void init() {
        if (!closing && (width < BufferDialog.MIN_VIEW_WIDTH || height < BufferDialog.MIN_VIEW_HEIGHT)
                && minecraft.getWindow().getGuiScale() > 1) {
            if (previousGuiScale < 0) previousGuiScale = minecraft.options.guiScale().get();
            minecraft.options.guiScale().set((int)minecraft.getWindow().getGuiScale() - 1);
            minecraft.resizeDisplay();
            return;
        }
        panel = new BufferDialog.Layout(width, height);
        imageWidth = panel.width;
        imageHeight = panel.height;
        super.init();
        clearWidgets();
        if (!signalPage) {
            picker.layout(panel.left + BufferDialog.CASING_X, panel.top + BufferDialog.PICKER_Y,
                    panel.pickerWidth, panel.pickerRows + 1, false);
            addRenderableWidget(picker.searchField());
        }
        shapeButton = null;
        layoutButton = null;
        for (var control : panel.controls(signalPage, battery, block, layout)) {
            if (control.id == BufferDialog.TRANSMITTER) {
                if (transmitter == null) transmitter = NativeBufferTransmitWidget.create(menu.tile, menu.containerId, font,
                        control.x, control.y, control.width);
                transmitter.layout(control.x, control.y, control.width);
                transmitter.controls().forEach(this::addRenderableWidget);
                continue;
            }
            var label = Component.literal(control.label);
            var button = control.tab
                    ? new NativeDialogTabButton(control.x, control.y, control.width, control.height, label,
                        ignored -> act(control.id))
                    : NativeDialogButton.builder(label, ignored -> act(control.id))
                        .bounds(control.x, control.y, control.width, control.height).build();
            button.active = control.enabled;
            addRenderableWidget(button);
            if (control.id == BufferDialog.SHAPE) shapeButton = button;
            if (control.id == BufferDialog.TEXTURE) layoutButton = button;
        }
    }

    @Override protected void containerTick() {
        super.containerTick();
        if (!(menu.tile instanceof NativeHexTankEntity tank)) return;
        var first = FluidStack.EMPTY;
        boolean mixed = false;
        for (var cell : tank.members()) {
            var value = cell.visibleFluid();
            if (value.isEmpty()) continue;
            if (first.isEmpty()) first = value;
            else if (!FluidStack.isSameFluidSameComponents(first, value)) mixed = true;
        }
        fluidLabel = first.isEmpty() ? BufferDialog.EMPTY : mixed ? BufferDialog.MIXED : first.getHoverName().getString();
        if (!first.isEmpty()) fluidColor = 0xff000000 | IClientFluidTypeExtensions.of(first.getFluid()).getTintColor(first);
    }

    private void act(int id) {
        switch (id) {
            case BufferDialog.GENERAL, BufferDialog.REDSTONE -> {
                if (transmitter != null) transmitter.hide();
                if (!signalPage) picker.closeInventory();
                signalPage = id == BufferDialog.REDSTONE;
                rebuildWidgets();
            }
            case BufferDialog.SHAPE -> {
                block = !block;
                send();
                shapeButton.setMessage(Component.literal(BufferDialog.shapeLabel(block)));
            }
            case BufferDialog.TEXTURE -> {
                layout = layout == 1 ? 2 : 1;
                send();
                layoutButton.setMessage(Component.literal(BufferDialog.textureLabel(layout)));
            }
            case BufferDialog.DONE -> onClose();
            default -> throw new IllegalArgumentException("Unknown Buffer control");
        }
    }

    private void send() {
        PacketDistributor.sendToServer(new NativeBufferSettingsPayload(menu.containerId, menu.tile.getBlockPos(), casing, layout, block));
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (signalPage) return transmitter.mouseClicked(x, y, button) || super.mouseClicked(x, y, button);
        if (button == 1) {
            if (shapeButton.isMouseOver(x, y)) {
                act(BufferDialog.SHAPE);
                return true;
            }
            if (layoutButton != null && layoutButton.isMouseOver(x, y)) {
                act(BufferDialog.TEXTURE);
                return true;
            }
        }
        return picker.click(x, y, button) || super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return !signalPage && picker.drag(x, y) || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (!signalPage) picker.release();
        return super.mouseReleased(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return !signalPage && picker.wheel(x, y, vertical) || super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (signalPage) return transmitter.specialKey(key) || super.keyPressed(key, scan, modifiers);
        if (key == GLFW.GLFW_KEY_ESCAPE && picker.inventoryPicker() != null) {
            picker.closeInventory();
            return true;
        }
        return picker.keyPressed(key, scan, modifiers) || super.keyPressed(key, scan, modifiers);
    }

    @Override public void onClose() {
        if (transmitter != null) transmitter.hide();
        super.onClose();
    }

    @Override public void removed() {
        closing = true;
        super.removed();
        if (previousGuiScale >= 0) {
            int restore = previousGuiScale;
            previousGuiScale = -1;
            minecraft.options.guiScale().set(restore);
            minecraft.resizeDisplay();
        }
    }

    @Override public void renderBackground(GuiGraphics graphics, int x, int y, float partial) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        renderBg(graphics, partial, x, y);
    }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int x, int y) {
        NativeDialogVisuals.panel(graphics, font, Component.literal(BufferDialog.title(battery)),
                leftPos, topPos, imageWidth, imageHeight, DialogStyle.BUFFER);
        if (signalPage) {
            transmitter.renderLabels(graphics, font);
            return;
        }
        graphics.drawString(font, BufferDialog.CASING, leftPos + BufferDialog.CASING_X, topPos + BufferDialog.CASING_Y, 0x96a8ba, false);
        picker.render(graphics, x, y);
        int gx = leftPos + panel.settingsX, gy = topPos + BufferDialog.GAUGE_Y;
        int w = BufferDialog.GAUGE_WIDTH, h = panel.gaugeHeight;
        graphics.fill(gx - 2, gy - 2, gx + w + 2, gy + h + 2, 0xff98a8b8);
        graphics.fill(gx, gy, gx + w, gy + h, 0xff0c1219);
        int capacity = menu.capacity(), amount = menu.amount(), filled = BufferDialog.filled(h, amount, capacity);
        graphics.fill(gx, gy + h - filled, gx + w, gy + h, battery ? 0xff62d884 : fluidColor);
        int tx = leftPos + panel.statusX;
        graphics.drawWordWrap(font, Component.literal(BufferDialog.amount(amount, capacity, battery)),
                tx, topPos + BufferDialog.AMOUNT_Y, panel.statusWidth, 0xffffff);
        graphics.drawString(font, BufferDialog.percent(amount, capacity), tx, topPos + BufferDialog.PERCENT_Y, 0xcdd7e4, false);
        var name = battery ? BufferDialog.BATTERY_CONTENTS : amount == 0 ? BufferDialog.EMPTY : fluidLabel;
        graphics.drawWordWrap(font, Component.literal(name), tx, topPos + BufferDialog.CONTENTS_Y, panel.statusWidth, 0xcdd7e4);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {}
    @Override public boolean isPauseScreen() { return false; }
}
