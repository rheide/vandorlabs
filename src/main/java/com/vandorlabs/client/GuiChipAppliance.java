package com.vandorlabs.client;

import com.vandorlabs.container.ContainerChipAppliance;
import com.vandorlabs.network.MessageSynthesisRedstone;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.ApplianceDialog;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.DialogPage;
import com.vandorlabs.ui.InfuserDialog;
import java.io.IOException;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import org.lwjgl.input.Keyboard;

/** Standard machine inventory and receiving controls. */
public final class GuiChipAppliance extends GuiContainer {
    private final ContainerChipAppliance container;
    private boolean redstone;
    private int activation;
    private ChannelList channels;
    private GuiButton inventoryTab, redstoneTab, runButton, trigger;
    private GuiTextField receive;
    private DialogPage inventoryPage, redstonePage;

    public GuiChipAppliance(ContainerChipAppliance container) {
        super(container);
        this.container = container;
        xSize = ApplianceDialog.WIDTH;
        ySize = ApplianceDialog.HEIGHT;
        activation = container.tile.activation();
        channels = container.tile.getRedstoneChannels();
    }

    @Override public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        boolean scanner = container.tile.scanner();
        inventoryPage = ApplianceDialog.page(guiLeft, guiTop, scanner, false, activation, "");
        redstonePage = ApplianceDialog.page(guiLeft, guiTop, scanner, true, activation, ChannelFields.text(channels));
        inventoryTab = ForgeDialogWidgets.button(inventoryPage.control(ApplianceDialog.INVENTORY));
        redstoneTab = ForgeDialogWidgets.button(inventoryPage.control(ApplianceDialog.REDSTONE));
        runButton = ForgeDialogWidgets.button(inventoryPage.control(ApplianceDialog.RUN));
        trigger = ForgeDialogWidgets.button(redstonePage.control(ApplianceDialog.TRIGGER));
        receive = ForgeDialogWidgets.field(redstonePage.control(ApplianceDialog.RECEIVE), fontRenderer, ChannelList.MAX_TEXT_LENGTH);
        ChannelFields.configure(receive);
        buttonList.add(inventoryTab);
        buttonList.add(redstoneTab);
        buttonList.add(runButton);
        buttonList.add(trigger);
        updatePage();
    }

    private void updatePage() {
        // Forge dispatches through the live button list. Keep the widgets bound across page changes.
        inventoryTab.enabled = redstone;
        redstoneTab.enabled = !redstone;
        runButton.visible = !redstone;
        trigger.visible = redstone;
        receive.setVisible(redstone);
        if (!redstone) receive.setFocused(false);
        for (int index = 0; index < container.inventorySlots.size(); index++) {
            Slot slot = container.inventorySlots.get(index);
            slot.xPos = redstone ? -10000 : ApplianceDialog.slotX(container.tile.scanner(), index);
            slot.yPos = redstone ? -10000 : ApplianceDialog.slotY(container.tile.scanner(), index);
        }
    }

    private boolean saveRedstone() {
        if (!redstone || receive == null) return true;
        ChannelList parsed = ChannelFields.parse(receive);
        if (parsed == null) return false;
        channels = parsed;
        PacketHandler.INSTANCE.sendToServer(new MessageSynthesisRedstone(inventorySlots.windowId, container.tile.getPos(), activation, channels));
        return true;
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (button.id == ApplianceDialog.RUN) mc.playerController.sendEnchantPacket(inventorySlots.windowId, 0);
        else if (button.id == ApplianceDialog.TRIGGER) {
            activation = GuiOptionCycle.next(activation, 3);
            trigger.displayString = ApplianceDialog.trigger(activation);
            saveRedstone();
        } else if ((button.id == ApplianceDialog.INVENTORY || button.id == ApplianceDialog.REDSTONE) && saveRedstone()) {
            redstone = button.id == ApplianceDialog.REDSTONE;
            updatePage();
        }
    }

    @Override protected void mouseClicked(int x, int y, int button) throws IOException {
        if (redstone) {
            receive.mouseClicked(x, y, button);
            if (GuiOptionCycle.rightClick(mc, buttonList, x, y, button, this::actionPerformed, ApplianceDialog.TRIGGER)) return;
        }
        super.mouseClicked(x, y, button);
    }

    @Override protected void keyTyped(char character, int key) throws IOException {
        if (redstone && receive.textboxKeyTyped(character, key)) { saveRedstone(); return; }
        super.keyTyped(character, key);
    }

    @Override public void updateScreen() { super.updateScreen(); if (receive != null) receive.updateCursorCounter(); }
    @Override public void onGuiClosed() { saveRedstone(); Keyboard.enableRepeatEvents(false); super.onGuiClosed(); }
    @Override public void drawScreen(int x, int y, float partial) {
        drawDefaultBackground();
        super.drawScreen(x, y, partial);
        if (redstone) receive.drawTextBox();
        renderHoveredToolTip(x, y);
    }

    @Override protected void drawGuiContainerBackgroundLayer(float partial, int x, int y) {
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, ApplianceDialog.SHELL.body);
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ApplianceDialog.SHELL.headerHeight, ApplianceDialog.SHELL.header);
        if (redstone) return;
        for (Slot slot : inventorySlots.inventorySlots) {
            int sx = guiLeft + slot.xPos, sy = guiTop + slot.yPos;
            drawRect(sx - 1, sy - 1, sx + 17, sy + 17, InfuserDialog.FRAME);
            drawRect(sx, sy, sx + 16, sy + 16, InfuserDialog.SLOT);
        }
    }

    @Override protected void drawGuiContainerForegroundLayer(int x, int y) {
        fontRenderer.drawString(container.tile.scanner() ? "Scanner" : "Printer", ApplianceDialog.SHELL.titleX,
                ApplianceDialog.SHELL.titleY, InfuserDialog.TITLE_COLOR);
        DialogHeader.logo(0, 0, xSize, ApplianceDialog.SHELL.logoHeaderHeight);
        for (DialogControl control : (redstone ? redstonePage : inventoryPage).controls()) {
            if (control.kind == DialogControl.Kind.LABEL)
                fontRenderer.drawString(control.label, control.x - guiLeft, control.y - guiTop,
                        control.id == ApplianceDialog.FOOTER ? InfuserDialog.MUTED_COLOR : InfuserDialog.TEXT_COLOR);
        }
    }
}
