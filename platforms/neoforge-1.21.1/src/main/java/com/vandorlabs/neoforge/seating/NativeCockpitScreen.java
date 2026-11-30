package com.vandorlabs.neoforge.seating.client;

import com.vandorlabs.neoforge.client.NativeDialogButton;
import com.vandorlabs.neoforge.client.NativeDialogTabButton;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeIntegerSlider;
import com.vandorlabs.neoforge.client.NativeMaterialPicker;
import com.vandorlabs.neoforge.screen.NativeScreenControls;
import com.vandorlabs.neoforge.screen.NativeScreenMenu;
import com.vandorlabs.neoforge.screen.NativeScreenPickerPolicy;
import com.vandorlabs.neoforge.screen.NativeScreenRowEdit;
import com.vandorlabs.neoforge.screen.ScreenSettingsPayload;
import com.vandorlabs.neoforge.seating.NativeChairArmrestPayload;
import com.vandorlabs.neoforge.seating.NativeChairEntity;
import com.vandorlabs.neoforge.seating.NativeCockpitOptions;
import com.vandorlabs.neoforge.seating.NativeCockpitOptionsPayload;
import com.vandorlabs.neoforge.seating.NativeCockpitSurfaceEdit;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.TransmissionSettings;
import com.vandorlabs.ui.CockpitDialogLayout;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.DialogInput;
import com.vandorlabs.ui.DialogStyle;
import com.vandorlabs.ui.RedstoneActivation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.vandorlabs.ui.CockpitDialogLayout.*;

/** Dedicated cockpit artwork, input and mechanism editor. All pages keep the same authenticated menu. */
public final class NativeCockpitScreen extends AbstractContainerScreen<NativeScreenMenu> {
    public static final int CATEGORY = 200, CHILD = 300, SURFACE = 400, DONE = 2;
    public static final int THROTTLE_COUNT = 13;
    public static final int ADD_ROW = 590, REMOVE_ROW = 591, SELECT_ROW = 592, ROW_KIND = 700;
    private static final int[] MONITORS = {2, 1, 3}, TOUCH_PANELS = {0, 4, 6, 5};
    private static final String[] MONITOR_LABELS = {"left", "center", "right"};
    private static final String[] TOUCH_LABELS = {"right_keyboard", "left_forward", "right_forward", "center_keyboard"};
    private static final String[] SPEED = {"Slow", "Normal", "Fast"};
    private static final String[] KINDS = {"Toggle", "Slider", "Pulse (1 second)", "Channel status"};
    private static final String[] LEVELS = {"Off", "Low", "Medium", "High"};
    private static final DialogStyle.Shell SHELL = new DialogStyle.Shell(
        DialogStyle.PROGRAMMABLE.body, DialogStyle.PROGRAMMABLE.header, HEADER, 12, 12, HEADER);

    private final NativeChairEntity owner;
    private final NativeCockpitSurfaceEdit[] surfaces;
    private final List<List<NativeScreenRowEdit.Row>> rows = new ArrayList<>();
    private final String[] titles;
    private final ChannelList[] throttleChannels = new ChannelList[2];
    private final int[] low = new int[2], high = new int[2];
    private final Map<Integer, Button> buttons = new LinkedHashMap<>();
    private final Map<Integer, NativeMaterialPicker> pickers = new LinkedHashMap<>();
    private NativeCockpitOptions options;
    private CockpitDialogLayout layout;
    private NativeMaterialPicker picker;
    private EditBox channels, label;
    private int category, slot, subpage = ARTWORK, row, side, throttleCount;
    private int editedSlot = -1, editedRow = -1;
    private static final boolean EDITABLE = true;

    public NativeCockpitScreen(NativeScreenMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        owner = menu.cockpitOwner();
        throttleCount = owner.throttleCount();
        options = owner.cockpitOptions();
        slot = menu.initialSlot();
        category = menu.initialThrottle() >= 0 ? THROTTLE : menu.cockpitTouch().monitor(slot) ? DISPLAYS : TOUCH;
        side = Math.max(0, menu.initialThrottle());
        surfaces = new NativeCockpitSurfaceEdit[menu.controlSlots()];
        titles = new String[surfaces.length];
        for (int i = 0; i < surfaces.length; i++) {
            surfaces[i] = menu.cockpitTouch().settings(i);
            var saved = menu.controls(i);
            titles[i] = saved.title();
            var values = new ArrayList<NativeScreenRowEdit.Row>();
            for (var value : saved.rows()) values.add(new NativeScreenRowEdit.Row(value.label(), value.channels(),
                value.slider(), value.pulse(), value.min(), value.max(), value.status()));
            rows.add(values);
        }
        for (int i = 0; i < 2; i++) {
            low[i] = owner.armrestMin(i + 3);
            high[i] = owner.armrestMax(i + 3);
            throttleChannels[i] = owner.armrestChannels(i + 3);
        }
    }

    @Override protected void init() {
        preserveDraft();
        layout = new CockpitDialogLayout(width, height);
        imageWidth = layout.width;
        imageHeight = layout.height;
        super.init();
        rebuild(true);
    }

    private void rebuild(boolean center) {
        clearWidgets();
        buttons.clear();
        picker = null;
        channels = label = null;
        editedSlot = editedRow = -1;
        for (var option : layout.categories(category, ignored -> true, font::width).controls()) widget(option);
        switch (category) {
            case DISPLAYS -> buildSurfaces(MONITORS, MONITOR_LABELS, center);
            case TOUCH -> buildSurfaces(TOUCH_PANELS, TOUCH_LABELS, center);
            case THROTTLE -> buildThrottle();
            case PILOT -> buildPilot();
            case CASING -> buildCasing(center);
            case REDSTONE -> buildRedstone();
            default -> throw new IllegalStateException("Unknown cockpit tab");
        }
        widget(layout.done());
    }

    private void buildSurfaces(int[] slots, String[] labels, boolean center) {
        int x = layout.left + 12;
        for (var option : layout.children(slots, labels, slot).controls()) widget(option);
        for (var option : layout.surfaceTabs(subpage).controls()) widget(option);
        if (subpage == ARTWORK) buildArtwork(center);
        else if (subpage == CONTROLS) buildRows(x);
        else buildReceive(x);
    }

    private void buildArtwork(boolean center) {
        var current = surfaces[slot];
        picker = pickers.computeIfAbsent(slot, ignored -> new NativeMaterialPicker(current.artwork(),
            choice -> NativeScreenPickerPolicy.selectable(choice, !menu.cockpitTouch().monitor(slot)), this::artwork)
            .specialMaterial(NativeCockpitSurfaceEdit.ORIGINAL, "Original artwork", "Screens", "vandorlabs:models/cockpits/blank")
            .specialMaterial(NativeCockpitSurfaceEdit.BLACK, "Black", "Screens", "minecraft:block/black_concrete")
            .specialMaterial(NativeCockpitSurfaceEdit.REDSTONE, "Redstone controls", "Screens", "minecraft:block/redstone_block"));
        picker.select(current.artwork(), false);
        for (var option : layout.artwork(false, false, false, current.playback() == 2, SPEED[current.speed()]).controls())
            if (option.kind == DialogControl.Kind.PICKER) layoutPicker(option, center);
            else widget(option);
    }

    private void buildReceive(int x) {
        int w = Math.min(240, layout.width - 24), y = layout.top + 113;
        channels = field(x, y, w, channelText(surfaces[slot].channels()), ChannelList.MAX_TEXT_LENGTH);
        add(32, x, y + 23, w, 20, RedstoneActivation.label(surfaces[slot].activation()), true, false);
    }

    private void buildRows(int x) {
        var values = rows.get(slot);
        int w = layout.width - 24, y = layout.top + 98;
        row = Math.max(0, Math.min(row, values.size() - 1));
        int third = w / 3;
        add(SELECT_ROW, x, y, third - 2, 20, values.isEmpty() ? "No rows" : "Row " + (row + 1) + "/" + values.size(),
            values.size() > 1, false);
        add(ADD_ROW, x + third, y, third - 2, 20, "Add row", values.size() < menu.rowCapacity(slot), false);
        add(REMOVE_ROW, x + 2 * third, y, w - 2 * third, 20, "Remove row", !values.isEmpty(), false);
        if (values.isEmpty()) return;
        var control = values.get(row);
        editedSlot = slot;
        editedRow = row;
        int half = (w - 8) / 2;
        label = field(x, y + 32, half, control.label(), control.slider() ? NativeScreenControls.SLIDER_LABEL : NativeScreenControls.MAX_LABEL);
        channels = field(x + half + 8, y + 32, half, channelText(control.channels()), ChannelList.MAX_TEXT_LENGTH);
        add(ROW_KIND, x, y + 54, w, 20, KINDS[kind(control)], true, false);
        if (control.slider()) {
            add(800, x, y + 77, half, 20, "Low: " + control.min(), true, false);
            add(820, x + half + 8, y + 77, half, 20, "High: " + control.max(), true, false);
        }
    }

    private void buildThrottle() {
        for (var option : layout.children(throttleCount == 1 ? new int[]{0} : new int[]{0,1},
                throttleCount == 1 ? new String[]{"center"} : new String[]{"left","right"}, side).controls()) widget(option);
        int step = owner.throttleStep(side), level = owner.armrestLevel(side + 3);
        for (var option : layout.throttle(side == 0 ? options.leftLabel() : options.rightLabel(),
                channelText(throttleChannels[side]), low[side], high[side], LEVELS[step] + ": " + level + " (operate)", EDITABLE).controls()) {
            if (option.kind == DialogControl.Kind.FIELD) {
                if (option.id == 0) label = field(option.x, option.y, option.width, option.label, 64);
                else channels = field(option.x, option.y, option.width, option.label, ChannelList.MAX_TEXT_LENGTH);
            } else widget(option);
        }
    }

    private void buildPilot() {
        int x = layout.left + 12, w = layout.width - 24, y = layout.top + 74;
        add(50, x, y, w, 20, "Operate screen lift", EDITABLE, false);
        add(51, x, y + 24, w, 20, "Operate seat slide", EDITABLE, false);
    }

    private void buildCasing(boolean center) {
        picker = pickers.computeIfAbsent(100, ignored -> new NativeMaterialPicker(options.casing(), NativeCockpitOptions::validCasing,
            this::casing).sampling(false));
        picker.select(options.casing(), false);
        for (var option : layout.casing(true, throttleCount, false, 0, EDITABLE).controls())
            if (option.kind == DialogControl.Kind.PICKER) layoutPicker(option, center);
            else widget(option);
    }

    private void buildRedstone() {
        int range = 0;
        while (TransmissionSettings.RANGES[range] != options.range()) range++;
        var slider = new NativeIntegerSlider(layout.left + 12, layout.top + 68, Math.min(240, layout.width - 24),
            20, 0, TransmissionSettings.RANGES.length - 1, range,
            index -> Component.literal("Range: " + TransmissionSettings.RANGES[index] + " blocks"),
            index -> publishOptions(options.range(TransmissionSettings.RANGES[index])));
        slider.active = EDITABLE;
        addRenderableWidget(slider);
    }

    private void layoutPicker(DialogControl option, boolean center) {
        picker.layout(option.x, option.y, option.width, Math.max(2, (option.height + 7) / 22), center);
        addRenderableWidget(picker.searchField());
    }
    private void widget(DialogControl option) {
        add(option.id,option.x,option.y,option.width,option.height,option.label,option.enabled,option.tab);
    }

    private static int kind(NativeScreenRowEdit.Row row) {
        return row.status() ? 3 : row.pulse() ? 2 : row.slider() ? 1 : 0;
    }

    private void artwork(int choice) {
        var old = surfaces[slot];
        surface(new NativeCockpitSurfaceEdit(choice, old.playback(), old.speed(), old.activation(), old.channels()));
        if (choice == NativeCockpitSurfaceEdit.REDSTONE) subpage = CONTROLS;
        rebuild(false);
    }

    private void casing(int choice) {
        publishOptions(options.casing(choice));
    }

    private void publishOptions(NativeCockpitOptions next) {
        if (next.equals(options)) return;
        options = next;
        PacketDistributor.sendToServer(new NativeCockpitOptionsPayload(menu.hostPos(), menu.containerId, next));
    }

    private void surface(NativeCockpitSurfaceEdit value) {
        if (value.equals(surfaces[slot])) return;
        surfaces[slot] = value;
        PacketDistributor.sendToServer(new ScreenSettingsPayload(menu.hostPos(), menu.containerId,
            ScreenSettingsPayload.COCKPIT, slot, value));
    }

    private void publishRows() {
        PacketDistributor.sendToServer(new ScreenSettingsPayload(menu.hostPos(), menu.containerId,
            ScreenSettingsPayload.ROWS, slot, new NativeScreenRowEdit(titles[slot], rows.get(slot))));
    }

    private void preserveDraft() {
        if (channels == null || editedSlot < 0 || editedRow < 0) return;
        var values = rows.get(editedSlot);
        var old = values.get(editedRow);
        var bank = ChannelList.parse(channels.getValue());
        if (bank != null && NativeScreenControls.validLabel(label.getValue()))
            values.set(editedRow, new NativeScreenRowEdit.Row(label.getValue(), bank, old.slider(), old.pulse(),
                old.min(), old.max(), old.status()));
    }

    private boolean flush() {
        if (channels == null) return true;
        var bank = ChannelList.parse(channels.getValue());
        channels.setTextColor(bank == null ? 0xff7777 : 0xe0e0e0);
        if (bank == null) return false;
        if (category == THROTTLE) {
            throttleChannels[side] = bank;
            publishOptions(options.label(side, label.getValue()));
            PacketDistributor.sendToServer(new NativeChairArmrestPayload(menu.hostPos(), menu.containerId,
                side + 3, low[side], high[side], bank));
        } else if (subpage == RECEIVE) {
            var old = surfaces[slot];
            surface(new NativeCockpitSurfaceEdit(old.artwork(), old.playback(), old.speed(), old.activation(), bank));
        } else if (subpage == CONTROLS) {
            if (!NativeScreenControls.validLabel(label.getValue())) return false;
            preserveDraft();
            publishRows();
        }
        return true;
    }

    public void action(int id, int direction) {
        if (!flush()) return;
        if (id == DONE) {
            onClose();
            return;
        }
        if (id >= CATEGORY && id <= CATEGORY + REDSTONE) {
            category = id - CATEGORY;
            if (category == DISPLAYS || category == TOUCH) slot = (category == DISPLAYS ? MONITORS : TOUCH_PANELS)[0];
            subpage = ARTWORK;
            row = 0;
        } else if (id >= CHILD && id < CHILD + surfaces.length) {
            if (category == THROTTLE) side = id - CHILD;
            else slot = id - CHILD;
            row = 0;
            subpage = ARTWORK;
        } else if (id >= SURFACE && id <= SURFACE + CONTROLS) {
            subpage = id - SURFACE;
            row = 0;
        } else {
            var old = surfaces[slot];
            var values = rows.get(slot);
            switch (id) {
                case 30 -> surface(new NativeCockpitSurfaceEdit(old.artwork(), old.playback() == 2 ? 1 : 2,
                    old.speed(), old.activation(), old.channels()));
                case 31 -> surface(new NativeCockpitSurfaceEdit(old.artwork(), old.playback(),
                    DialogInput.cycle(old.speed(), 3, direction), old.activation(), old.channels()));
                case 32 -> surface(new NativeCockpitSurfaceEdit(old.artwork(), old.playback(), old.speed(),
                    DialogInput.cycle(old.activation(), 3, direction), old.channels()));
                case 33 -> artwork(NativeCockpitSurfaceEdit.BLACK);
                case 34 -> casing(-1);
                case 41 -> clickMenu(NativeChairEntity.COCKPIT_OPERATE + side + (direction < 0 ? 2 : 0));
                case 42 -> low[side] = DialogInput.cycle(low[side], high[side] - 1, direction);
                case 43 -> high[side] = low[side] + 2 + DialogInput.cycle(high[side] - low[side] - 2, 14 - low[side], direction);
                case 50 -> clickMenu(NativeChairEntity.COCKPIT_LIFT);
                case 51 -> clickMenu(NativeChairEntity.COCKPIT_SLIDE);
                case THROTTLE_COUNT -> {
                    throttleCount = 3 - throttleCount;
                    side = Math.min(side, throttleCount - 1);
                    clickMenu(NativeChairEntity.COCKPIT_THROTTLES + throttleCount - 1);
                }
                case ADD_ROW -> {
                    if (values.size() >= menu.rowCapacity(slot)) return;
                    row = values.size();
                    values.add(new NativeScreenRowEdit.Row("Control", ChannelList.EMPTY, false, false, 5, 15));
                    publishRows();
                }
                case REMOVE_ROW -> {
                    if (values.isEmpty()) return;
                    values.remove(row);
                    publishRows();
                }
                case SELECT_ROW -> row = DialogInput.cycle(row, values.size(), direction);
                case ROW_KIND, 800, 820 -> rowChoice(values, id, direction);
                default -> { return; }
            }
        }
        if (category == THROTTLE && (id == 42 || id == 43))
            PacketDistributor.sendToServer(new NativeChairArmrestPayload(menu.hostPos(), menu.containerId,
                side + 3, low[side], high[side], throttleChannels[side]));
        rebuild(id >= CATEGORY && id < SURFACE + 3);
    }

    private void rowChoice(List<NativeScreenRowEdit.Row> values, int id, int direction) {
        var old = values.get(row);
        int kind = id == ROW_KIND ? DialogInput.cycle(kind(old), 4, direction) : kind(old);
        int min = id == 800 ? 1 + DialogInput.cycle(old.min() - 1, old.max() - 2, direction) : old.min();
        int max = id == 820 ? min + 2 + DialogInput.cycle(old.max() - min - 2, 14 - min, direction) : old.max();
        String text = old.label();
        if (kind == 1) text = font.plainSubstrByWidth(text.substring(0, Math.min(text.length(), NativeScreenControls.SLIDER_LABEL)),
            com.vandorlabs.screen.ScreenControlLayout.SLIDER_LABEL_WIDTH);
        values.set(row, new NativeScreenRowEdit.Row(text, old.channels(), kind == 1, kind == 2, min, max, kind == 3));
        publishRows();
    }

    private void clickMenu(int id) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private void add(int id, int x, int y, int width, int height, String text, boolean active, boolean tab) {
        var title = Component.literal(font.plainSubstrByWidth(text, width - 5));
        Button button = tab ? new NativeDialogTabButton(x, y, width, height, title, ignored -> action(id, 1))
            : NativeDialogButton.builder(title, ignored -> action(id, 1)).bounds(x, y, width, height).build();
        button.active = active;
        buttons.put(id, button);
        addRenderableWidget(button);
    }

    private EditBox field(int x, int y, int w, String value, int limit) {
        var field = new EditBox(font, x, y, w, 18, Component.empty());
        field.setMaxLength(limit);
        field.setValue(value);
        if (category == THROTTLE) field.setEditable(EDITABLE);
        return addRenderableWidget(field);
    }

    private static String channelText(ChannelList value) { return value.isEmpty() ? "" : value.toString(); }

    public Button button(int id) { return buttons.get(id); }
    public NativeMaterialPicker activePicker() { return picker; }
    public CockpitDialogLayout layout() { return layout; }
    public EditBox labelField() { return label; }
    public EditBox channelField() { return channels; }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) {
        g.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        renderBg(g, partial, x, y);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        NativeDialogVisuals.frame(g, layout.left, layout.top, layout.width, layout.height, SHELL);
        g.drawCenteredString(font, title, layout.left + layout.width / 2 - 10, layout.top + 12, 0xffffffff);
        if (picker != null) picker.render(g, mouseX, mouseY);
        if (category == THROTTLE) {
            label(g, "Label", label.getX(), label.getY() - 11);
            label(g, "Target channels", channels.getX(), channels.getY() - 11);
        } else if (category == REDSTONE) {
            label(g, "Range for all cockpit controls", layout.left + 12, layout.top + 54);
        } else if (category <= TOUCH && subpage == RECEIVE) {
            label(g, "Receive channels", channels.getX(), channels.getY() - 11);
        } else if (category <= TOUCH && subpage == CONTROLS && editedRow >= 0) {
            label(g, "Label", label.getX(), label.getY() - 10);
            label(g, "Target channels", channels.getX(), channels.getY() - 10);
        }
    }

    private void label(GuiGraphics g, String text, int x, int y) { g.drawString(font, text, x, y, 0xffdae8f0, false); }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) { }
    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 1) for (var entry : buttons.entrySet()) {
            if (entry.getValue().active && entry.getValue().isMouseOver(x, y)) {
                action(entry.getKey(), -1);
                return true;
            }
        }
        return picker != null && picker.click(x, y, button) || super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return NativeIntegerSlider.dragFocused(getFocused(), x, y, button, dx, dy)
            || picker != null && picker.drag(x, y) || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        NativeIntegerSlider.releaseFocused(getFocused(), x, y, button);
        if (picker != null) picker.release();
        return super.mouseReleased(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return picker != null && picker.wheel(x, y, vertical) || super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (picker != null && picker.keyPressed(key, scan, modifiers)) return true;
        if (key == 257 || key == 335) {
            action(DONE, 1);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
