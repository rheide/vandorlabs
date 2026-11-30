package com.vandorlabs.neoforge.client;

import com.vandorlabs.neoforge.glass.GlassNavigationChannelsPayload;
import com.vandorlabs.neoforge.glass.NativeGlassNavigation;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.ProgrammableDialogLayout;
import com.vandorlabs.ui.GlassNavigationDialog;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class NativeGlassNavigationField {
    private static final Component LABEL = Component.literal(GlassNavigationDialog.LABEL);
    private final BlockPos pos;
    private final int window;
    private String text;

    NativeGlassNavigationField(BlockPos pos, int window, ChannelList channels) {
        this.pos = pos;
        this.window = window;
        text = channels.toString();
    }

    static void addChoice(NativeMaterialPicker picker) {
        picker.specialMaterial(NativeGlassNavigation.CHOICE, "Navigation", "Screens", "vandorlabs:items/data_chip_navigation");
    }

    EditBox create(Font font, ProgrammableDialogLayout panel) {
        var field = NativeDialogWidgets.field(GlassNavigationDialog.field(panel), font, ChannelList.MAX_TEXT_LENGTH);
        field.setMessage(LABEL);
        field.setValue(text);
        field.setTextColor(ChannelList.parse(text) == null ? 0xff7777 : 0xffffff);
        field.setResponder(value -> {
            text = value;
            var channels = ChannelList.parse(value);
            field.setTextColor(channels == null ? 0xff7777 : 0xffffff);
            if (channels != null) PacketDistributor.sendToServer(new GlassNavigationChannelsPayload(pos, window, channels));
        });
        return field;
    }

    void label(GuiGraphics graphics, Font font, ProgrammableDialogLayout panel) {
        var field = GlassNavigationDialog.field(panel);
        graphics.drawString(font, LABEL, field.x, field.y - 12, 0xFFFFFF, false);
    }
}
