package com.vandorlabs.neoforge.waypoint;

import com.vandorlabs.neoforge.client.NativeDialogButton;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeIntegerSlider;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogStyle;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NativeWaypointScreen extends AbstractContainerScreen<NativeWaypointMenu> {
    private static final int TEXT = 0xdae8f0, INVALID = 0xff7777;
    private NativeWaypointSettings lastSaved;
    private boolean automatic, direct;
    private int stopMode, departureMode, hoverHeight;
    private Button automaticButton, directButton, stopButton, departureButton;
    private NativeIntegerSlider heightSlider;
    private EditBox delay, channels;

    public NativeWaypointScreen(NativeWaypointMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        lastSaved = menu.initial;
        automatic = lastSaved.automatic();
        direct = lastSaved.direct();
        stopMode = lastSaved.stop();
        departureMode = lastSaved.depart();
        hoverHeight = lastSaved.height();
        imageWidth = 242;
        imageHeight = 239;
    }

    @Override protected void init() {
        super.init();
        automaticButton = button(32, automaticLabel(), this::toggleAutomatic);
        directButton = button(56, directLabel(), this::toggleDirect);
        String delayText = delay == null ? Integer.toString(lastSaved.delay()) : delay.getValue();
        String channelText = channels == null ? lastSaved.channels().toString() : channels.getValue();
        delay = field(93, "Departure delay in ticks", 5, delayText);
        channels = field(130, "Transmit channels", ChannelList.MAX_TEXT_LENGTH, channelText);
        delay.setFilter(text -> text.chars().allMatch(c -> c >= '0' && c <= '9'));
        delay.setResponder(ignored -> save());
        channels.setResponder(ignored -> save());
        int half = (imageWidth - 28) / 2;
        stopButton = button(12, 155, half, stopLabel(), () -> changeStop(1));
        departureButton = button(16 + half, 155, half, departureLabel(), () -> changeDeparture(1));
        heightSlider = addRenderableWidget(new NativeIntegerSlider(leftPos + 12, topPos + 181,
                imageWidth - 24, 20, 0, NativeWaypointSettings.MAX_HEIGHT, hoverHeight,
                height -> Component.literal("Hover height " + height), height -> { hoverHeight = height; save(); }));
        updateHeight();
        button(207, "Done", this::onClose);
    }

    private Button button(int y, String label, Runnable action) {
        return button(12, y, imageWidth - 24, label, action);
    }

    private Button button(int x, int y, int width, String label, Runnable action) {
        return addRenderableWidget(NativeDialogButton.builder(Component.literal(label), ignored -> action.run())
                .bounds(leftPos + x, topPos + y, width, 20).build());
    }

    private EditBox field(int y, String label, int limit, String value) {
        var input = new EditBox(font, leftPos + 12, topPos + y, imageWidth - 24, 18, Component.literal(label));
        input.setMaxLength(limit);
        input.setValue(value);
        return addRenderableWidget(input);
    }

    private String automaticLabel() { return automatic ? "Automatic departure enabled" : "Automatic departure disabled"; }
    private String directLabel() { return direct ? "Departure uses timer" : "Departure requires redstone"; }

    private void toggleAutomatic() {
        automatic = !automatic;
        automaticButton.setMessage(Component.literal(automaticLabel()));
        save();
    }

    private void toggleDirect() {
        direct = !direct;
        directButton.setMessage(Component.literal(directLabel()));
        save();
    }

    private String stopLabel() { return "Stop in " + modeLabel(stopMode); }
    private String departureLabel() { return "Depart in " + modeLabel(departureMode); }
    private static String modeLabel(int mode) { return switch (mode) {
        case NativeWaypointSettings.BLOCK -> "Block";
        case NativeWaypointSettings.HOVER -> "Hover";
        default -> "Taxi";
    }; }

    private void changeStop(int direction) {
        stopMode = Math.floorMod(stopMode + direction, 3);
        stopButton.setMessage(Component.literal(stopLabel()));
        updateHeight();
        save();
    }

    private void changeDeparture(int direction) {
        departureMode = 1 + Math.floorMod(departureMode - 1 + direction, 2);
        departureButton.setMessage(Component.literal(departureLabel()));
        updateHeight();
        save();
    }

    private void updateHeight() {
        heightSlider.active = stopMode == NativeWaypointSettings.HOVER || departureMode == NativeWaypointSettings.HOVER;
    }

    private void save() {
        String ticks = delay.getValue();
        int duration = ticks.isEmpty() ? -1 : Integer.parseInt(ticks);
        var output = ChannelList.parse(channels.getValue());
        boolean validDelay = duration >= 0 && duration <= NativeWaypointSettings.MAX_DELAY;
        delay.setTextColor(validDelay ? TEXT : INVALID);
        channels.setTextColor(output == null ? INVALID : TEXT);
        if (!validDelay || output == null) return;
        var edited = new NativeWaypointSettings(automatic, direct, duration, output, stopMode, departureMode, hoverHeight);
        if (!edited.equals(lastSaved)) {
            PacketDistributor.sendToServer(new NativeWaypointBindings.Edit(menu.containerId, edited));
            lastSaved = edited;
        }
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 1 && automaticButton.isMouseOver(x, y)) {
            toggleAutomatic();
            return true;
        }
        if (button == 1 && directButton.isMouseOver(x, y)) {
            toggleDirect();
            return true;
        }
        if (button == 1 && stopButton.isMouseOver(x, y)) {
            changeStop(-1);
            return true;
        }
        if (button == 1 && departureButton.isMouseOver(x, y)) {
            changeDeparture(-1);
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

    @Override protected void renderBg(GuiGraphics graphics, float partial, int x, int y) {
        NativeDialogVisuals.panel(graphics, font, title, leftPos, topPos, imageWidth, imageHeight, DialogStyle.RACK);
        graphics.drawString(font, "Departure delay (20 ticks = 1 second)", leftPos + 12, topPos + 82, TEXT, false);
        graphics.drawString(font, "Transmit channels", leftPos + 12, topPos + 119, TEXT, false);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {}
    @Override public boolean isPauseScreen() { return false; }

    public Button stopModeControl() { return stopButton; }
    public Button departureModeControl() { return departureButton; }
    public NativeIntegerSlider heightControl() { return heightSlider; }
    public Button automaticControl() { return automaticButton; }
    public Button departureControl() { return directButton; }
    public EditBox delayField() { return delay; }
    public EditBox channelsField() { return channels; }
}
