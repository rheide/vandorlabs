package com.vandorlabs.neoforge.copier.client;

import com.vandorlabs.copier.core.CopySettings;
import com.vandorlabs.neoforge.client.NativeActivationButton;
import com.vandorlabs.neoforge.client.NativeDialogButton;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeIntegerSlider;
import com.vandorlabs.neoforge.copier.NativeCopyMenu;
import com.vandorlabs.neoforge.copier.NativeCopySettingsPayload;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.ChannelRange;
import com.vandorlabs.ui.CopyControllerDialog;
import com.vandorlabs.ui.DialogInput;
import com.vandorlabs.ui.DialogStyle;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.vandorlabs.ui.CopyControllerDialog.*;

public final class NativeCopyScreen extends AbstractContainerScreen<NativeCopyMenu> {
    private final Map<Integer, Button> buttons = new LinkedHashMap<>();
    private CopyControllerDialog.Layout panel;
    private int heightChoice, activation;
    private boolean chip;
    private EditBox incrementField, channelsField;
    private NativeIntegerSlider heightSlider;
    private String error = "";

    public NativeCopyScreen(NativeCopyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        var settings = menu.tile.settings();
        heightChoice = settings.height;
        activation = settings.activation;
        chip = settings.chip;
    }

    public Button control(int id) { return buttons.get(id); }
    public EditBox incrementField() { return incrementField; }
    public EditBox channelsField() { return channelsField; }
    public NativeIntegerSlider heightSlider() { return heightSlider; }

    @Override protected void init() {
        panel = new CopyControllerDialog.Layout(width, height);
        imageWidth = panel.width;
        imageHeight = panel.height;
        super.init();
        clearWidgets();
        buttons.clear();
        var settings = menu.tile.settings();
        String increment = incrementField == null ? Integer.toString(settings.increment) : incrementField.getValue();
        String channels = channelsField == null ? settings.channels.toString() : channelsField.getValue();
        incrementField = field(INCREMENT_LABEL, INCREMENT_Y, ChannelRange.INCREMENT_TEXT_LENGTH, increment);
        channelsField = field(CHANNEL_LABEL, CHANNEL_Y, ChannelList.MAX_TEXT_LENGTH, channels);

        for (var control : panel.controls(activation, heightChoice, chip, menu.tile.hasChipMount(), menu.tile.busy())) {
            if (control.id == HEIGHT) {
                heightSlider = addRenderableWidget(new NativeIntegerSlider(control.x, control.y, control.width, control.height,
                        MIN_HEIGHT, MAX_HEIGHT, heightChoice, value -> Component.literal(heightLabel(value)), value -> {
                            if (heightChoice != value) {
                                heightChoice = value;
                                send(0);
                            }
                        }).sourceForge());
                continue;
            }
            var label = Component.literal(control.label);
            var button = control.id == ACTIVATION
                    ? new NativeActivationButton(control.x, control.y, control.width, control.height, label, ignored -> action(control.id, 1))
                    : new NativeDialogButton(control.x, control.y, control.width, control.height, label, ignored -> action(control.id, 1));
            buttons.put(control.id, addRenderableWidget(button));
        }
        updateEnabled();
    }

    private EditBox field(String label, int y, int maxLength, String value) {
        var field = new EditBox(font, leftPos + FIELD_X, topPos + y, panel.fieldWidth, FIELD_HEIGHT, Component.literal(label));
        field.setMaxLength(maxLength);
        field.setValue(value);
        field.setResponder(ignored -> send(0));
        return addRenderableWidget(field);
    }

    private void send(int operation) {
        if (menu.tile.busy()) return;
        try {
            int increment = Integer.parseInt(incrementField.getValue());
            var bank = ChannelList.parse(channelsField.getValue());
            var choices = new CopySettings(heightChoice, increment, activation, bank, chip);
            error = "";
            PacketDistributor.sendToServer(new NativeCopySettingsPayload(menu.containerId, menu.tile.getBlockPos(), operation, choices));
        } catch (IllegalArgumentException invalid) {
            error = INCREMENT_ERROR;
        }
    }

    public void action(int id, int direction) {
        if (id != DONE && menu.tile.busy()) return;
        switch (id) {
            case ACTIVATION -> {
                activation = DialogInput.cycle(activation, 3, direction);
                send(0);
                updateEnabled();
            }
            case SOURCE -> {
                chip = !chip;
                send(0);
                updateEnabled();
            }
            case COPY, CHECK -> send(id);
            case DONE -> onClose();
            default -> throw new IllegalArgumentException("Unknown Copy Controller control");
        }
    }

    private void updateEnabled() {
        boolean editable = !menu.tile.busy();
        for (var entry : buttons.entrySet()) entry.getValue().active = entry.getKey() == DONE || editable;
        heightSlider.active = editable;
        incrementField.setEditable(editable);
        channelsField.setEditable(editable);
        buttons.get(ACTIVATION).setMessage(Component.literal(activationLabel(activation)));
        var source = buttons.get(SOURCE);
        boolean mount = menu.tile.hasChipMount();
        source.setMessage(Component.literal(sourceLabel(chip, mount)));
        source.visible = chip || mount;
    }

    @Override protected void containerTick() {
        super.containerTick();
        updateEnabled();
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 1 && buttons.get(ACTIVATION).isMouseOver(x, y)) {
            action(ACTIVATION, -1);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return NativeIntegerSlider.dragFocused(getFocused(), x, y, button, dx, dy) || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        NativeIntegerSlider.releaseFocused(getFocused(), x, y, button);
        return super.mouseReleased(x, y, button);
    }

    private String currentStatus() {
        if (!error.isEmpty()) return error;
        return menu.tile.error().isEmpty() ? menu.tile.status() : menu.tile.error();
    }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        NativeDialogVisuals.panel(graphics, font, Component.literal(TITLE), leftPos, topPos, imageWidth, imageHeight, DialogStyle.COPY);
        if (!buttons.get(SOURCE).visible) graphics.drawWordWrap(font, Component.literal(MOUNT_HINT), leftPos + FIELD_X,
                topPos + mountHintY(), panel.fieldWidth, 0xcdd7e4);
        graphics.drawString(font, INCREMENT_LABEL, leftPos + FIELD_X, topPos + INCREMENT_LABEL_Y, 0xcdd7e4, false);
        graphics.drawString(font, CHANNEL_LABEL, leftPos + FIELD_X, topPos + CHANNEL_LABEL_Y, 0xcdd7e4, false);
        graphics.fill(leftPos + STATUS_X, topPos + STATUS_Y, leftPos + imageWidth - STATUS_X,
                topPos + STATUS_Y + STATUS_HEIGHT, 0xff101722);
        var lines = font.split(Component.literal(status(currentStatus())), imageWidth - STATUS_TEXT_X * 2);
        int color = error.isEmpty() && menu.tile.error().isEmpty() ? 0xcdd7e4 : 0xff8888;
        for (int i = 0; i < Math.min(STATUS_LINES, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), leftPos + STATUS_TEXT_X, topPos + STATUS_TEXT_Y + i * STATUS_LINE_HEIGHT, color, false);
        }
    }

    @Override public void render(GuiGraphics graphics, int x, int y, float partial) {
        super.render(graphics, x, y, partial);
        if (x < leftPos + STATUS_X || x >= leftPos + imageWidth - STATUS_X
                || y < topPos + STATUS_Y || y >= topPos + STATUS_Y + STATUS_HEIGHT) return;
        var lines = font.split(Component.literal(currentStatus()), Math.min(340, width - 30));
        if (lines.size() > STATUS_LINES) graphics.renderTooltip(font, lines, x, y);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {}
    @Override public boolean isPauseScreen() { return false; }
}
