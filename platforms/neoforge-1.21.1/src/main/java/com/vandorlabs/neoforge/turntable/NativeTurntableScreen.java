package com.vandorlabs.neoforge.turntable;

import com.vandorlabs.neoforge.client.NativeActivationButton;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeDialogWidgets;
import com.vandorlabs.neoforge.client.NativeIntegerSlider;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.turntable.TurntableSettings;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.TurntableDialog;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.vandorlabs.ui.TurntableDialog.*;

public final class NativeTurntableScreen extends AbstractContainerScreen<NativeTurntableMenu> {
    private final EditBox[] channelFields = new EditBox[4];
    private String[] draft;
    private NativeIntegerSlider heightSlider, angleSlider, speedSlider, snapSlider;
    private Button scan, restore, turn, scanChoice, rotationChoice, directionChoice, save;
    private int page, heading, scanMode, rotationMode, snapSteps;
    private boolean clockwise, observedClockwise;

    public NativeTurntableScreen(NativeTurntableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override protected void init() {
        imageWidth = TurntableDialog.width(width);
        imageHeight = TurntableDialog.height(height);
        super.init();
        if (draft == null) {
            var settings = menu.signalSettings();
            draft = new String[]{settings.scanChannels.toString(), settings.rotationChannels.toString(),
                    settings.directionChannels.toString(), settings.restoreChannels.toString()};
            scanMode = settings.scanMode;
            rotationMode = settings.rotationMode;
            clockwise = observedClockwise = settings.clockwise;
            snapSteps = (int)Math.round(settings.snapTolerance * 10);
            heading = Math.floorMod((int)Math.round(menu.angle() / 90), 4);
        }
        addRenderableWidget(NativeDialogWidgets.button(tab(leftPos, topPos, MECHANISM, page), ignored -> show(MECHANISM)));
        addRenderableWidget(NativeDialogWidgets.button(tab(leftPos, topPos, REDSTONE, page), ignored -> show(REDSTONE)));
        heightSlider = angleSlider = speedSlider = snapSlider = null;
        turn = scanChoice = rotationChoice = directionChoice = save = null;
        if (page == MECHANISM) initMechanism();
        else initRedstone();
        scan = action(SCAN, ignored -> send(NativeTurntableMenu.SCAN));
        restore = action(RESTORE, ignored -> send(NativeTurntableMenu.RESTORE));
        action(DONE, ignored -> onClose());
        updateControls();
    }

    private void initMechanism() {
        heightSlider = slider(HEIGHT, TurntableSettings.MIN_HEIGHT, TurntableSettings.MAX_HEIGHT, menu.height(),
                h -> "Height: " + h, h -> send(NativeTurntableMenu.HEIGHT + h));
        speedSlider = slider(RPM, 1, 20, (int)Math.round(menu.rpm() * 2), TurntableDialog::rpm,
                steps -> send(NativeTurntableMenu.SPEED + steps));
        directionChoice = addRenderableWidget(NativeDialogWidgets.button(direction(leftPos, topPos, clockwise, true),
                ignored -> changeDirection()));
        angleSlider = slider(ANGLE, 0, 3, heading, quarter -> "Angle: " + quarter * 90 + " degrees", quarter -> heading = quarter);
        turn = addRenderableWidget(NativeDialogWidgets.button(turn(leftPos, topPos, false),
                ignored -> send(NativeTurntableMenu.TURN + heading)));
        snapSlider = slider(SNAP, 0, 50, snapSteps, TurntableDialog::snap, steps -> {
            snapSteps = steps;
            publish();
        });
    }

    private NativeIntegerSlider slider(int id, int min, int max, int value, java.util.function.IntFunction<String> label,
                                       java.util.function.IntConsumer change) {
        DialogControl control = TurntableDialog.slider(leftPos, topPos, imageWidth, id, label.apply(value), true);
        return addRenderableWidget(new NativeIntegerSlider(control.x, control.y, control.width, control.height,
                min, max, value, n -> Component.literal(label.apply(n)), change).sourceForge());
    }

    private void initRedstone() {
        scanChoice = modeChoice(0, scanMode);
        rotationChoice = modeChoice(1, rotationMode);
        for (int i = 0; i < channelFields.length; i++) {
            int index = i;
            EditBox input = NativeDialogWidgets.field(bank(leftPos, topPos, imageWidth, i, draft[i]),
                    font, ChannelList.MAX_TEXT_LENGTH);
            channelFields[i] = addRenderableWidget(input);
            input.setResponder(value -> {
                draft[index] = value;
                input.setTextColor(ChannelList.parse(value) == null ? 0xff7777 : 0xffffff);
                updateControls();
            });
        }
        save = addRenderableWidget(NativeDialogWidgets.button(save(leftPos, topPos, true), ignored -> {
            if (publish()) show(MECHANISM);
        }));
    }

    private Button modeChoice(int index, int value) {
        var c = mode(leftPos, topPos, index, value);
        return addRenderableWidget(new NativeActivationButton(c.x, c.y, c.width, c.height, Component.literal(c.label),
                ignored -> changeMode(index, 1)));
    }

    private Button action(int id, Button.OnPress press) {
        return addRenderableWidget(NativeDialogWidgets.button(TurntableDialog.action(leftPos, topPos, imageWidth,
                imageHeight, id, true), press));
    }

    private void show(int selected) {
        page = selected;
        rebuildWidgets();
    }

    private void changeMode(int index, int step) {
        if (index == 0) {
            scanMode = Math.floorMod(scanMode + step, 3);
            scanChoice.setMessage(Component.literal(modeLabel(index, scanMode)));
        } else {
            rotationMode = 1 + Math.floorMod(rotationMode - 1 + step, 2);
            rotationChoice.setMessage(Component.literal(modeLabel(index, rotationMode)));
        }
    }

    private void changeDirection() {
        clockwise = !clockwise;
        if (!publish()) clockwise = !clockwise;
        directionChoice.setMessage(Component.literal(directionLabel(clockwise)));
    }

    private boolean publish() {
        if (menu.busy()) return false;
        var banks = new ChannelList[draft.length];
        for (int i = 0; i < banks.length; i++) {
            banks[i] = ChannelList.parse(draft[i]);
            if (banks[i] == null) return false;
        }
        PacketDistributor.sendToServer(new NativeTurntableSignalsPayload(menu.containerId, scanMode, rotationMode,
                snapSteps, clockwise, banks[0], banks[1], banks[2], banks[3]));
        return true;
    }

    private void send(int operation) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, operation);
    }

    private void updateControls() {
        if (scan == null || restore == null) return;
        boolean idle = !menu.busy();
        scan.active = idle && !menu.captured();
        restore.active = idle && menu.captured() && !menu.moving();
        if (page == MECHANISM) {
            speedSlider.active = snapSlider.active = directionChoice.active = idle;
            heightSlider.active = scan.active;
            angleSlider.active = turn.active = idle && menu.captured();
        } else if (save != null) {
            for (String value : draft) idle &= ChannelList.parse(value) != null;
            save.active = idle;
        }
    }

    @Override protected void containerTick() {
        super.containerTick();
        boolean observed = menu.signalSettings().clockwise;
        if (observed != observedClockwise) {
            clockwise = observedClockwise = observed;
            if (directionChoice != null) directionChoice.setMessage(Component.literal(directionLabel(observed)));
        }
        updateControls();
    }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        NativeDialogVisuals.panel(graphics, font, Component.literal(TITLE), leftPos, topPos, imageWidth, imageHeight, SHELL);
        if (page == REDSTONE) for (int i = 2; i < 4; i++)
            graphics.drawString(font, bankLabel(i), leftPos + 12, topPos + bankLabelY(i), 0xcdd7e4, false);
        int top = topPos + statusTop(page), bottom = topPos + statusBottom(page, imageHeight);
        graphics.fill(leftPos + STATUS_X, top, leftPos + imageWidth - STATUS_RIM, bottom, 0xff101722);
        var lines = font.split(Component.literal("Status: " + menu.status()), imageWidth - STATUS_TEXT_RIM);
        for (int i = 0; i < lines.size() && top+i*font.lineHeight < bottom; i++)
            graphics.drawString(font, lines.get(i), leftPos + STATUS_TEXT_X, top+i*font.lineHeight, 0xcdd7e4, false);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 1 && page == REDSTONE) {
            if (scanChoice.isMouseOver(x, y)) {
                changeMode(0, -1);
                return true;
            }
            if (rotationChoice.isMouseOver(x, y)) {
                changeMode(1, -1);
                return true;
            }
        }
        if (button == 1 && page == MECHANISM && directionChoice.active && directionChoice.isMouseOver(x, y)) {
            changeDirection();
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

    @Override public boolean isPauseScreen() { return false; }
}
