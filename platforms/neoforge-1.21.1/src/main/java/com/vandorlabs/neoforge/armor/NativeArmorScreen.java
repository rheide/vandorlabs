package com.vandorlabs.neoforge.armor;

import com.vandorlabs.neoforge.client.NativeDialogWidgets;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeMaterialPicker;
import com.vandorlabs.ui.ArmorDialog;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

final class NativeArmorScreen extends AbstractContainerScreen<NativeArmorMenu> {
    private static final int CHOICE_BASE = 0x10000000;
    private static final int ROWS_BASE = -1000;
    private static final int SAMPLE_ROW = -199999;
    private NativeMaterialPicker picker;
    private ArmorDialog layout;
    private int sampledChoice = -1;
    private String sampledSprite;

    NativeArmorScreen(NativeArmorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        layout = new ArmorDialog(width, height);
        imageWidth = layout.width;
        imageHeight = layout.height;
        super.init();
        if (!(menu.editorStack().getItem() instanceof NativeArmorItem armor)) return;
        picker = new NativeMaterialPicker(-1, NativeArmorItem::listedMaterial, this::choose)
            .inventorySlots(stack -> NativeArmorInventorySources.choice(stack) >= 0, slot ->
                PacketDistributor.sendToServer(new NativeArmorBindings.InventorySample(menu.containerId, slot)));
        for (var design : NativeArmorCatalog.designs()) {
            if (design.slot() == armor.getEquipmentSlot()) {
                picker.specialMaterial(row(design.choice()), design.label(), "Armor",
                    design.icon().replace(":items/", ":item/"));
            }
        }
        int selection = NativeArmorItem.choice(menu.editorStack());
        sampledChoice = inventorySample();
        sampledSprite = NativeArmorItem.worldSample(menu.editorStack());
        if (sampledChoice >= 0 || sampledSprite != null) {
            var material = sampledSprite != null
                ? NativeArmorMaterials.sampleMaterial(sampledSprite) : NativeArmorMaterials.material(sampledChoice);
            if (material == null) {
                picker.specialMaterial(SAMPLE_ROW, "Missing sample", "Sampled", "minecraft:block/barrier");
            } else {
                picker.specialMaterial(SAMPLE_ROW, material.label(), "Sampled", material.texture(), material.u(), material.v());
            }
            picker.select(SAMPLE_ROW, false);
        } else {
            picker.select(NativeArmorItem.listedMaterial(selection) ? selection : row(NativeArmorItem.design(menu.editorStack()).choice()), false);
        }
        picker.layout(layout.picker.x, layout.picker.y, layout.picker.width, layout.rows, true);
        addRenderableWidget(picker.searchField());
        addRenderableWidget(NativeDialogWidgets.button(layout.done, button -> onClose()));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (menu.synchronizedStack && menu.editorStack().getItem() instanceof NativeArmorItem
            && (picker == null || sampledChoice != inventorySample()
                || !java.util.Objects.equals(sampledSprite, NativeArmorItem.worldSample(menu.editorStack())))) rebuildWidgets();
    }

    private int inventorySample() {
        return NativeArmorItem.hasInventorySample(menu.editorStack()) ? NativeArmorItem.choice(menu.editorStack()) : -1;
    }

    private static int row(int choice) { return ROWS_BASE - (choice - CHOICE_BASE); }

    private void choose(int row) {
        if (row == SAMPLE_ROW) return;
        PacketDistributor.sendToServer(new NativeArmorBindings.Edit(menu.containerId, row >= 0 ? row : CHOICE_BASE + ROWS_BASE - row));
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return picker != null && picker.click(x, y, button) || super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return picker != null && picker.drag(x, y) || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (picker != null) picker.release();
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return picker != null && picker.wheel(x, y, vertical) || super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        return picker != null && picker.keyPressed(key, scan, modifiers) || super.keyPressed(key, scan, modifiers);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        NativeDialogVisuals.panel(graphics, font, menu.editorStack().getHoverName(), leftPos, topPos, imageWidth, imageHeight, ArmorDialog.SHELL);
        graphics.drawString(font, layout.caption.label, layout.caption.x, layout.caption.y, 0xCCDDEE, false);
        if (picker != null) picker.render(graphics, mouseX, mouseY);
        graphics.renderItem(menu.editorStack(), layout.preview.x, layout.preview.y);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}
}
