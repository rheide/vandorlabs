package com.vandorlabs.neoforge.appliances;

import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeDialogWidgets;
import com.vandorlabs.neoforge.mixin.NativeSlotPositionAccess;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.ApplianceDialog;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.DialogPage;
import com.vandorlabs.ui.InfuserDialog;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NativeApplianceScreen extends AbstractContainerScreen<NativeApplianceMenu> {
    private boolean redstone;
    private int activation;
    private Button inventoryTab, redstoneTab, run, trigger;
    private EditBox receive;
    private String draft;
    private DialogPage inventoryPage, redstonePage;

    public NativeApplianceScreen(NativeApplianceMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = ApplianceDialog.WIDTH;
        imageHeight = ApplianceDialog.HEIGHT;
        activation = menu.tile.activation();
        draft = menu.tile.getRedstoneChannels().toString();
    }

    @Override protected void init() {
        super.init();
        inventoryPage = ApplianceDialog.page(leftPos, topPos, menu.tile.scanner(), false, activation, "");
        redstonePage = ApplianceDialog.page(leftPos, topPos, menu.tile.scanner(), true, activation, draft);
        inventoryTab = addRenderableWidget(NativeDialogWidgets.button(inventoryPage.control(ApplianceDialog.INVENTORY), button -> selectPage(false)));
        redstoneTab = addRenderableWidget(NativeDialogWidgets.button(inventoryPage.control(ApplianceDialog.REDSTONE), button -> selectPage(true)));
        run = addRenderableWidget(NativeDialogWidgets.button(inventoryPage.control(ApplianceDialog.RUN),
                button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0)));
        trigger = addRenderableWidget(NativeDialogWidgets.button(redstonePage.control(ApplianceDialog.TRIGGER), button -> cycle(1)));
        receive = addRenderableWidget(NativeDialogWidgets.field(redstonePage.control(ApplianceDialog.RECEIVE), font, ChannelList.MAX_TEXT_LENGTH));
        receive.setResponder(value -> {
            draft = value;
            saveSettings();
        });
        showPage();
    }

    private void selectPage(boolean selection) {
        if (saveSettings()) {
            redstone = selection;
            showPage();
        }
    }

    private void showPage() {
        inventoryTab.active = redstone;
        redstoneTab.active = !redstone;
        run.visible = !redstone;
        trigger.visible = redstone;
        receive.setVisible(redstone);
        if (!redstone) receive.setFocused(false);
        for (int index = 0; index < menu.slots.size(); index++) {
            var slot = (NativeSlotPositionAccess) (Object) menu.slots.get(index);
            slot.vandorlabs$slotX(redstone ? -10000 : ApplianceDialog.slotX(menu.tile.scanner(), index));
            slot.vandorlabs$slotY(redstone ? -10000 : ApplianceDialog.slotY(menu.tile.scanner(), index));
        }
    }

    private void cycle(int step) {
        activation = Math.floorMod(activation + step, 3);
        trigger.setMessage(Component.literal(ApplianceDialog.trigger(activation)));
        saveSettings();
    }

    private boolean saveSettings() {
        if (!redstone || receive == null) return true;
        var bank = ChannelList.parse(draft);
        receive.setTextColor(bank == null ? 0xff7777 : 0xe0e0e0);
        if (bank == null) return false;
        PacketDistributor.sendToServer(new NativeApplianceRedstonePayload(menu.containerId, menu.tile.getBlockPos(), activation, bank));
        return true;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (redstone && button == 1 && trigger.isMouseOver(x, y)) {
            cycle(-1);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public void onClose() { saveSettings(); super.onClose(); }
    @Override public void renderBackground(GuiGraphics graphics, int x, int y, float partial) {
        graphics.fillGradient(0, 0, width, height, 0xc0101010, 0xd0101010);
        renderBg(graphics, partial, x, y);
    }
    @Override protected void renderBg(GuiGraphics graphics, float partial, int x, int y) {
        NativeDialogVisuals.panel(graphics, font, title, leftPos, topPos, imageWidth, imageHeight, ApplianceDialog.SHELL);
        if (redstone) return;
        for (var slot : menu.slots) {
            int sx = leftPos + slot.x, sy = topPos + slot.y;
            graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, InfuserDialog.FRAME);
            graphics.fill(sx, sy, sx + 16, sy + 16, InfuserDialog.SLOT);
        }
    }
    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {
        for (var control : (redstone ? redstonePage : inventoryPage).controls()) {
            if (control.kind == DialogControl.Kind.LABEL)
                graphics.drawString(font, control.label, control.x - leftPos, control.y - topPos,
                        control.id == ApplianceDialog.FOOTER ? InfuserDialog.MUTED_COLOR : InfuserDialog.TEXT_COLOR, false);
        }
    }
    @Override public void render(GuiGraphics graphics, int x, int y, float partial) {
        super.render(graphics, x, y, partial);
        renderTooltip(graphics, x, y);
    }
    @Override public boolean isPauseScreen() { return false; }
}
