package com.vandorlabs.neoforge.coupler.client;

import com.vandorlabs.neoforge.client.NativeActivationButton;
import com.vandorlabs.neoforge.client.NativeDialogWidgets;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.coupler.NativeCouplerBindings;
import com.vandorlabs.neoforge.coupler.NativeCouplerMenu;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.CouplerDialog;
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
public final class NativeCouplerScreen extends AbstractContainerScreen<NativeCouplerMenu> {
    private EditBox channels;
    private Button polarity, joint, latch;
    private boolean inverted, articulated;

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(NativeCouplerBindings.MENU, NativeCouplerScreen::new);
    }

    public NativeCouplerScreen(NativeCouplerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = CouplerDialog.WIDTH;
        imageHeight = CouplerDialog.HEIGHT;
        inverted = menu.owner.inverted();
        articulated = menu.owner.articulated();
    }

    @Override protected void init() {
        super.init();
        String value = channels == null ? menu.owner.getRedstoneChannels().toString() : channels.getValue();
        addRenderableWidget(NativeDialogWidgets.button(CouplerDialog.tab(leftPos, topPos), ignored -> {}));
        channels = addRenderableWidget(NativeDialogWidgets.field(CouplerDialog.channels(leftPos, topPos, value),
                font, ChannelList.MAX_TEXT_LENGTH));
        channels.setResponder(text -> send());
        var activation = CouplerDialog.polarity(leftPos, topPos, inverted);
        polarity = addRenderableWidget(new NativeActivationButton(activation.x, activation.y, activation.width,
                activation.height, Component.literal(activation.label), ignored -> changePolarity()));
        joint = addRenderableWidget(NativeDialogWidgets.button(CouplerDialog.joint(leftPos, topPos, articulated, true),
                ignored -> changeJoint()));
        latch = addRenderableWidget(NativeDialogWidgets.button(CouplerDialog.latch(leftPos, topPos, menu.owner.engaged()), ignored -> {
            if (send() && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
        }));
        addRenderableWidget(NativeDialogWidgets.button(CouplerDialog.done(leftPos, topPos), ignored -> onClose()));
    }

    private void changeJoint() {
        articulated = !articulated;
        if (!send()) articulated = !articulated;
        joint.setMessage(Component.literal(CouplerDialog.jointLabel(articulated)));
    }
    private void changePolarity() {
        inverted = !inverted;
        if (!send()) inverted = !inverted;
        polarity.setMessage(Component.literal(CouplerDialog.polarityLabel(inverted)));
    }
    private boolean send() {
        var bank = ChannelList.parse(channels.getValue());
        channels.setTextColor(bank == null ? 0xff7777 : 0xffffff);
        if (bank == null) return false;
        PacketDistributor.sendToServer(new NativeCouplerBindings.Edit(menu.owner.getBlockPos(), menu.containerId, bank, inverted, articulated));
        return true;
    }

    @Override protected void containerTick() {
        super.containerTick();
        latch.setMessage(Component.literal(CouplerDialog.latchLabel(menu.owner.engaged())));
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 1 && joint.isMouseOver(x, y)) {
            changeJoint();
            return true;
        }
        if (button == 1 && polarity.isMouseOver(x, y)) {
            changePolarity();
            return true;
        }
        return super.mouseClicked(x, y, button);
    }
    @Override public void onClose() { if (send()) super.onClose(); }
    @Override protected void renderBg(GuiGraphics graphics, float partial, int x, int y) {
        NativeDialogVisuals.panel(graphics, font, Component.literal(CouplerDialog.TITLE), leftPos, topPos, imageWidth, imageHeight, CouplerDialog.SHELL);
        graphics.drawString(font, CouplerDialog.CHANNEL_LABEL, leftPos + CouplerDialog.LABEL_X, topPos + CouplerDialog.LABEL_Y, 0xffffff, false);
        String state = menu.owner.paired() ? "Connected" : menu.owner.engaged() ? "Waiting for an opposing head" : "Released";
        graphics.drawString(font, state, leftPos + CouplerDialog.STATUS_X, topPos + CouplerDialog.STATUS_Y, 0xcdd7e4, false);
    }
    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {}
    @Override public boolean isPauseScreen() { return false; }
}
