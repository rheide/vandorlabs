package com.vandorlabs.neoforge.seating.client;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.neoforge.client.NativeActivationButton;
import com.vandorlabs.neoforge.client.NativeDialogButton;
import com.vandorlabs.neoforge.client.NativeDialogTabButton;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeIntegerSlider;
import com.vandorlabs.neoforge.client.NativeInlineTransmissionWidget;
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
import com.vandorlabs.neoforge.seating.NativeCockpitPilot;
import com.vandorlabs.neoforge.seating.NativeCockpitPilotPayload;
import com.vandorlabs.neoforge.seating.NativeCockpitSurfaceEdit;
import com.vandorlabs.neoforge.seating.NativeCockpitTouch;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.CockpitDialogLayout;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.DialogInput;
import com.vandorlabs.ui.DialogStyle;
import com.vandorlabs.ui.RedstoneRowsLayout;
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
    public static final int ADD_ROW = RedstoneRowsLayout.ADD, REMOVE_ROW = RedstoneRowsLayout.DELETE;
    public static final int ROW_KIND = RedstoneRowsLayout.TYPE;
    private static final int[] MONITORS = {2, 1, 3}, TOUCH_PANELS = {0, 4, 6, 5};
    private static final String[] MONITOR_LABELS = {"left", "center", "right"};
    private static final String[] TOUCH_LABELS = {"right_keyboard", "left_forward", "right_forward", "center_keyboard"};
    private static final String[] SPEED = {"Slow", "Normal", "Fast"};
    private static final String[] LEVELS = {"Off", "Low", "Medium", "High"};
    private static final DialogStyle.Shell SHELL = new DialogStyle.Shell(
        DialogStyle.PROGRAMMABLE.body, DialogStyle.PROGRAMMABLE.header, HEADER, 12, 12, HEADER);

    private record ArtworkPickerKey(int slot, int subpage, boolean split) {}

    private final NativeChairEntity owner;
    private final boolean cockpit;
    private final NativeCockpitSurfaceEdit[] surfaces;
    private final List<List<NativeScreenRowEdit.Row>> rows = new ArrayList<>();
    private final List<List<NativeScreenRowEdit.Row>> dormantRows = new ArrayList<>();
    private final String[] titles;
    private final ChannelList[] throttleChannels = new ChannelList[2];
    private final int[] low = new int[2], high = new int[2];
    private final int[] armrestKinds=new int[2];
    private final Map<Integer, Button> buttons = new LinkedHashMap<>();
    private final Map<ArtworkPickerKey, NativeMaterialPicker> pickers = new LinkedHashMap<>();
    private NativeCockpitOptions options;
    private NativeCockpitPilot pilot;
    private final List<EditBox> pilotFields = new ArrayList<>();
    private List<DialogControl> pilotLabels = List.of();
    private List<DialogControl> throttleLabels = List.of();
    private DialogControl receiveCaption;
    private List<DialogControl> redstoneLabels = List.of();
    private NativeInlineTransmissionWidget transmitter;
    private CockpitDialogLayout layout;
    private NativeMaterialPicker picker, casingPicker;
    private EditBox channels, label;
    private int category, slot, subpage = ARTWORK, row, side, throttleCount, splits, pilotHeight;
    private int editedSlot = -1, editedRow = -1, rowScroll;
    private RedstoneRowsLayout rowLayout;
    private static final boolean EDITABLE = true;

    public NativeCockpitScreen(NativeScreenMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        owner = menu.cockpitOwner();
        cockpit=menu.programmableCockpit();
        throttleCount = owner.throttleCount();
        pilotHeight=owner.pilotHeight();
        options = owner.cockpitOptions();
        pilot = owner.cockpitPilot();
        slot = menu.initialSlot();
        if(cockpit)for (int monitor : MONITORS) if (menu.cockpitTouch().splitsSurface(monitor)) splits |= 1 << (monitor - 1);
        category = menu.initialThrottle() >= 0 ? THROTTLE : menu.cockpitTouch().monitor(slot) ? DISPLAYS : TOUCH;
        side = Math.max(0, menu.initialThrottle());
        surfaces = new NativeCockpitSurfaceEdit[menu.controlSlots()];
        titles = new String[surfaces.length];
        for (int i = 0; i < surfaces.length; i++) {
            surfaces[i] = menu.cockpitTouch().settings(i);
            var saved = menu.controls(i);
            titles[i] = saved.title();
            var values = new ArrayList<NativeScreenRowEdit.Row>();
            for (var value : saved.rows()) values.add(editableRow(value));
            rows.add(values);
            dormantRows.add(menu.cockpitTouch().dormantRows(i).stream().map(NativeCockpitScreen::editableRow).toList());
        }
        for (int i = 0; i < 2; i++) {
            low[i] = owner.armrestMin(i + 3);
            high[i] = owner.armrestMax(i + 3);
            armrestKinds[i]=owner.armrestKind(i+3);
            throttleChannels[i] = owner.armrestChannels(i + 3);
        }
    }

    private static NativeScreenRowEdit.Row editableRow(NativeScreenControls.Row value) {
        return new NativeScreenRowEdit.Row(value.label(),value.channels(),value.slider(),value.pulse(),value.min(),value.max(),value.status());
    }

    @Override protected void init() {
        if(preserveDraft())publishRows();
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
        rowLayout = null;
        receiveCaption = null;
        transmitter = null;
        redstoneLabels = List.of();
        channels = label = null;
        editedSlot = editedRow = -1;
        pilotFields.clear();
        pilotLabels = List.of();
        throttleLabels = List.of();
        for (var option : layout.categories(category, item -> cockpit||item!=DISPLAYS, font::width).controls()) widget(option);
        switch (category) {
            case DISPLAYS -> buildSurfaces(MONITORS, MONITOR_LABELS, center);
            case TOUCH -> buildSurfaces(cockpit?TOUCH_PANELS:new int[]{0},cockpit?TOUCH_LABELS:new String[]{"right_single"},center);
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
        for (var option : layout.children(slots, labels, NativeCockpitTouch.baseSurface(slot)).controls()) widget(option);
        for (var option : layout.surfaceTabs(subpage).controls()) widget(option);
        if (isArtworkPage(subpage)) buildArtwork(center);
        else if (subpage == ROWS) buildRows(x);
        else buildReceive();
    }

    private void buildArtwork(boolean center) {
        var current = surfaces[slot];
        boolean split = NativeCockpitTouch.monitorSplit(splits, slot);
        boolean monitor = menu.cockpitTouch().monitor(slot);
        boolean input = inputArtwork(subpage, !monitor);
        // A monitor's top slot serves both a full face and a split face, with different labels.
        var pickerKey = new ArtworkPickerKey(slot, subpage, split);
        picker = pickers.computeIfAbsent(pickerKey, ignored -> {
            var materials = new NativeMaterialPicker(current.artwork(),
            choice -> NativeScreenPickerPolicy.selectable(choice, input), this::artwork)
            .specialMaterial(NativeCockpitSurfaceEdit.ORIGINAL, "Original artwork", "Screens", "vandorlabs:models/cockpits/blank")
            .specialMaterial(NativeCockpitSurfaceEdit.BLACK, "Black", "Screens", "minecraft:block/black_concrete")
            .specialMaterial(NativeCockpitSurfaceEdit.REDSTONE, "Redstone controls", "Screens", "minecraft:block/redstone_block");
            com.vandorlabs.ui.ScreenEditorDialog.vehicleChoices(split,(instrument,label)->
                materials.textChoice(NativeCockpitSurfaceEdit.choice(instrument),label,
                    com.vandorlabs.ui.ScreenEditorDialog.INSTRUMENT_FOLDER,11,0xFFD8D8D8));
            return materials;
        });
        boolean controls = subpage == CONTROLS;
        boolean firstControls = controls && picker.searchField() == null;
        int displayed = current.artwork()==NativeCockpitSurfaceEdit.ORIGINAL?menu.cockpitTouch().originalArtwork(slot):current.artwork();
        displayed = displayed < 0 ? current.artwork() : displayed;
        picker.select(displayed, false);
        for (var option : layout.artwork(monitor, split,
                slot >= NativeCockpitTouch.AUTHORED_SURFACES, current.playback() == 2, SPEED[current.speed()]).controls()) {
            if (option.kind == DialogControl.Kind.PICKER) layoutPicker(option, center && !controls);
            else widget(option);
        }
        if (firstControls && !isControlArtwork(displayed))
            picker.focusCategory(CONTROL_ARTWORK_CATEGORY);
    }

    private static boolean isControlArtwork(int choice) {
        return choice >= 0 && (NativeScreenPickerPolicy.nativeId(choice, true) != null
            || ModernFinishCatalog.option(choice).category().startsWith("Controls/"));
    }

    private void buildReceive() {
        var page = layout.receive(surfaces[slot].activation());
        receiveCaption = page.control(100);
        var field = page.control(40);
        channels = field(field.x, field.y, field.width, channelText(surfaces[slot].channels()), ChannelList.MAX_TEXT_LENGTH);
        widget(page.control(32));
    }

    private void buildRows(int x) {
        var values = editableRows();
        row = values.isEmpty() ? -1 : Math.clamp(row, 0, values.size()-1);
        var control = row < 0 ? null : values.get(row);
        rowLayout = new RedstoneRowsLayout(x,layout.top+98,layout.width-24,layout.height-124);
        rowScroll = Math.clamp(rowScroll,0,Math.max(0,values.size()-rowLayout.visibleRows(0)));
        for (var option : rowLayout.controls(values.size(),row,rowCapacity(),control==null?0:kind(control),
                control==null?0:control.min(),control==null?0:control.max()).controls()) {
            if (option.kind == DialogControl.Kind.BUTTON) {
                if (row >= 0 || option.id < RedstoneRowsLayout.TYPE) widget(option);
            } else if (control != null) {
                editedSlot = slot;
                editedRow = row;
                if (option.id == RedstoneRowsLayout.LABEL)
                    label=field(option.x,option.y,option.width,control.label(),control.slider()
                        ? NativeScreenControls.SLIDER_LABEL : NativeScreenControls.MAX_LABEL);
                else channels=field(option.x,option.y,option.width,channelText(control.channels()),ChannelList.MAX_TEXT_LENGTH);
            }
        }
    }

    private void buildThrottle() {
        String[] sides=cockpit?(throttleCount==1?new String[]{"center"}:new String[]{"left","right"})
            :new String[]{"slider_left","slider_right"};
        for (var option : layout.children(throttleCount == 1 ? new int[]{0} : new int[]{0,1},sides,side).controls())widget(option);
        int step = owner.throttleStep(side), level = owner.armrestLevel(side + 3);
        var labels = new ArrayList<DialogControl>();
        String label=side==0?options.leftLabel():options.rightLabel(),channels=channelText(throttleChannels[side]);
        var page=cockpit?layout.throttle(label,channels,low[side],high[side],LEVELS[step]+": "+level+" (operate)",EDITABLE)
            :layout.armrest(label,channels,armrestKinds[side],low[side],high[side],level,true);
        for (var option : page.controls()) {
            if (option.kind == DialogControl.Kind.FIELD) {
                if (option.id == 0) this.label = field(option.x, option.y, option.width, option.label, 64);
                else this.channels = field(option.x, option.y, option.width, option.label, ChannelList.MAX_TEXT_LENGTH);
            } else if(option.kind==DialogControl.Kind.LABEL) labels.add(option);
            else widget(option);
        }
        throttleLabels=List.copyOf(labels);
    }

    private void buildPilot() {
        String[] banks = pilot.banks().stream().map(NativeCockpitScreen::channelText).toArray(String[]::new);
        var page = layout.pilot(pilot.taxi(),pilot.activation(),banks);
        var labels = new ArrayList<DialogControl>();
        for (var option : page.controls()) {
            if (option.kind==DialogControl.Kind.FIELD) pilotFields.add(field(option.x,option.y,option.width,option.label,ChannelList.MAX_TEXT_LENGTH));
            else if (option.kind==DialogControl.Kind.LABEL) labels.add(option);
            else widget(option);
        }
        pilotLabels = List.copyOf(labels);
    }

    private void buildCasing(boolean center) {
        if (casingPicker == null) casingPicker = new NativeMaterialPicker(options.casing(), NativeCockpitOptions::validCasing,
            this::casing).sampling(false);
        picker = casingPicker;
        picker.select(options.casing()<0?NativeCockpitOptions.defaultCasingPreview():options.casing(), false);
        for (var option : layout.casing(cockpit, throttleCount, !cockpit, pilotHeight*2, EDITABLE).controls())
            if (option.kind == DialogControl.Kind.PICKER) layoutPicker(option, center);
            else widget(option);
    }

    private void buildRedstone() {
        var page = layout.redstone();
        var anchor = page.control(90);
        redstoneLabels=page.controls().stream().filter(option->option.kind==DialogControl.Kind.LABEL).toList();
        transmitter = new NativeInlineTransmissionWidget(font,anchor.x,anchor.y,anchor.width,
            options.defaults(),options.range(),options.local(),
            (bank,range,local)->publishOptions(options.transmission(bank,range,local)));
        for(var control:transmitter.controls())addRenderableWidget(control);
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
        if (choice == NativeCockpitSurfaceEdit.REDSTONE) subpage = ROWS;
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

    private int rowCapacity() {
        return cockpit&&NativeCockpitTouch.monitorSplit(splits,slot)?3:menu.cockpitTouch().rowCapacity(slot);
    }

    private List<NativeScreenRowEdit.Row> editableRows() {
        var rowsForSlot = rows.get(slot);
        return rowsForSlot.subList(0, Math.min(rowCapacity(), rowsForSlot.size()));
    }

    private void publishRows() {
        var old=surfaces[slot];
        surfaces[slot]=new NativeCockpitSurfaceEdit(NativeCockpitSurfaceEdit.REDSTONE,old.playback(),old.speed(),old.activation(),old.channels());
        PacketDistributor.sendToServer(new ScreenSettingsPayload(menu.hostPos(), menu.containerId,
            ScreenSettingsPayload.ROWS, slot, new NativeScreenRowEdit(titles[slot], editableRows())));
    }

    private boolean preserveDraft() {
        if (channels == null || editedSlot < 0 || editedRow < 0) return false;
        var values = rows.get(editedSlot);
        var old = values.get(editedRow);
        var bank = ChannelList.parse(channels.getValue());
        if (bank == null || !NativeScreenControls.validLabel(label.getValue())) return false;
        var next=new NativeScreenRowEdit.Row(label.getValue(),bank,old.slider(),old.pulse(),old.min(),old.max(),old.status());
        if(next.equals(old))return false;
        values.set(editedRow,next);
        return true;
    }

    private boolean flush() {
        if (transmitter != null) return transmitter.flush();
        if (category==PILOT && pilotFields.size()==4) {
            var banks=new ArrayList<ChannelList>(4);
            for (var field : pilotFields) {
                var parsed=ChannelList.parse(field.getValue());
                field.setTextColor(parsed==null?0xff7777:0xe0e0e0);
                if(parsed==null)return false;
                banks.add(parsed);
            }
            sendPilot(new NativeCockpitPilot(pilot.taxi(),pilot.activation(),banks));
        }
        if (channels == null) return true;
        var bank = ChannelList.parse(channels.getValue());
        channels.setTextColor(bank == null ? 0xff7777 : 0xe0e0e0);
        if (bank == null) return false;
        if (category == THROTTLE) {
            throttleChannels[side] = bank;
            publishOptions(options.label(side, label.getValue()));
            publishArmrest();
        } else if (subpage == RECEIVE) {
            var old = surfaces[slot];
            surface(new NativeCockpitSurfaceEdit(old.artwork(), old.playback(), old.speed(), old.activation(), bank));
        } else if (subpage == ROWS) {
            var selected=rows.get(editedSlot).get(editedRow);
            int limit=selected.slider()?com.vandorlabs.screen.ScreenControlLayout.SLIDER_LABEL_WIDTH
                :RedstoneRowsLayout.LABEL_WIDTH;
            if (!NativeScreenControls.validLabel(label.getValue()) || font.width(label.getValue())>limit) {
                label.setTextColor(0xff7777);
                return false;
            }
            if(preserveDraft())publishRows();
        }
        return true;
    }

    private void sendPilot(NativeCockpitPilot next) {
        if (next.equals(pilot)) return;
        pilot = next;
        PacketDistributor.sendToServer(new NativeCockpitPilotPayload(menu.hostPos(),menu.containerId,next));
    }

    private void publishArmrest(){
        PacketDistributor.sendToServer(new NativeChairArmrestPayload(menu.hostPos(),menu.containerId,
            side+3,low[side],high[side],throttleChannels[side],cockpit?-1:armrestKinds[side]));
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
            row = rowScroll = 0;
        } else if (id >= CHILD && id < CHILD + (category == THROTTLE ? throttleCount : surfaces.length)) {
            if (category == THROTTLE) side = id - CHILD;
            else slot = id - CHILD;
            row = rowScroll = 0;
            subpage = ARTWORK;
        } else if (id >= SURFACE && id <= SURFACE + CONTROLS) {
            subpage = id - SURFACE;
            row = rowScroll = 0;
        } else {
            var old = surfaces[slot];
            var values = editableRows();
            switch (id) {
                case 10 -> sendPilot(new NativeCockpitPilot(!pilot.taxi(),pilot.activation(),pilot.banks()));
                case 11 -> sendPilot(new NativeCockpitPilot(pilot.taxi(),DialogInput.cycle(pilot.activation(),3,direction),pilot.banks()));
                case 12 -> {
                    pilotHeight=DialogInput.cycle(pilotHeight,4,direction);
                    clickMenu(NativeChairEntity.CHAIR_HEIGHT+pilotHeight);
                }
                case 20,21,22 -> clickMenu(NativeChairEntity.COCKPIT_PARK + id-20);
                case 30 -> surface(new NativeCockpitSurfaceEdit(old.artwork(), old.playback() == 2 ? 1 : 2,
                    old.speed(), old.activation(), old.channels()));
                case 31 -> surface(new NativeCockpitSurfaceEdit(old.artwork(), old.playback(),
                    DialogInput.cycle(old.speed(), 3, direction), old.activation(), old.channels()));
                case 32 -> surface(new NativeCockpitSurfaceEdit(old.artwork(), old.playback(), old.speed(),
                    DialogInput.cycle(old.activation(), 3, direction), old.channels()));
                case 33 -> artwork(NativeCockpitSurfaceEdit.BLACK);
                case 34 -> casing(-1);
                case 35 -> {
                    int monitor=NativeCockpitTouch.baseSurface(slot);
                    splits ^= 1 << (monitor - 1);
                    var upper=rows.get(monitor);
                    if(NativeCockpitTouch.monitorSplit(splits,monitor)){
                        var hidden=upper.subList(Math.min(upper.size(),3),upper.size());
                        dormantRows.set(monitor,List.copyOf(hidden));
                        hidden.clear();
                    }else{
                        upper.addAll(dormantRows.get(monitor));
                        dormantRows.set(monitor,List.of());
                    }
                    slot = monitor;
                    row = rowScroll = 0;
                    clickMenu(NativeChairEntity.COCKPIT_SPLIT + monitor);
                }
                case 36 -> {
                    int monitor=NativeCockpitTouch.baseSurface(slot);
                    slot = slot == monitor ? NativeCockpitTouch.bottomSurface(monitor) : monitor;
                    row = rowScroll = 0;
                }
                case 40 -> armrestKinds[side]=DialogInput.cycle(armrestKinds[side],3,direction);
                case 41 -> clickMenu(NativeChairEntity.COCKPIT_OPERATE + side + (direction < 0 ? 2 : 0));
                case 42 -> low[side] = DialogInput.cycle(low[side], high[side] - 1, direction);
                case 43 -> high[side] = low[side] + 2 + DialogInput.cycle(high[side] - low[side] - 2, 14 - low[side], direction);
                case THROTTLE_COUNT -> {
                    throttleCount = 3 - throttleCount;
                    side = Math.min(side, throttleCount - 1);
                    clickMenu(NativeChairEntity.COCKPIT_THROTTLES + throttleCount - 1);
                }
                case ADD_ROW -> {
                    if (values.size() >= rowCapacity()) return;
                    row = values.size();
                    values.add(new NativeScreenRowEdit.Row("Item "+(row+1), ChannelList.EMPTY, false, false, 5, 15));
                    rowScroll = Math.max(0,row-rowLayout.visibleRows(0)+1);
                    publishRows();
                }
                case REMOVE_ROW -> {
                    if (values.isEmpty()) return;
                    values.remove(row);
                    publishRows();
                }
                case RedstoneRowsLayout.UP, RedstoneRowsLayout.DOWN -> {
                    int next = row + (id == RedstoneRowsLayout.UP ? -1 : 1);
                    if (next < 0 || next >= values.size()) return;
                    java.util.Collections.swap(values,row,next);
                    row = next;
                    rowScroll = Math.min(row,Math.max(rowScroll,row-rowLayout.visibleRows(0)+1));
                    publishRows();
                }
                case ROW_KIND, RedstoneRowsLayout.LOW, RedstoneRowsLayout.HIGH -> rowChoice(values, id, direction);
                default -> { return; }
            }
        }
        if(category==THROTTLE&&(id==40||id==42||id==43))publishArmrest();
        rebuild(id >= CATEGORY && id <= SURFACE + CONTROLS);
    }

    private void rowChoice(List<NativeScreenRowEdit.Row> values, int id, int direction) {
        var old = values.get(row);
        int kind = id == ROW_KIND ? DialogInput.cycle(kind(old), 4, direction) : kind(old);
        int min = id == RedstoneRowsLayout.LOW ? 1 + DialogInput.cycle(old.min() - 1, old.max() - 2, direction) : old.min();
        int max = id == RedstoneRowsLayout.HIGH ? min + 2 + DialogInput.cycle(old.max() - min - 2, 14 - min, direction) : old.max();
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
            : id==32||id==11 ? new NativeActivationButton(x,y,width,height,title,ignored->action(id,1))
            : id>=RedstoneRowsLayout.BASE&&id<=RedstoneRowsLayout.HIGH
                ? NativeDialogButton.builder(title,ignored->action(id,1)).bounds(x,y,width,height).build()
            : new NativeDialogButton(x, y, width, height, title, ignored -> action(id, 1)) {
                @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
                    boolean hover = active && isHovered();
                    graphics.fill(x,y,x+width,y+height,buttonOutline(hover));
                    graphics.fill(x+1,y+1,x+width-1,y+height-1,buttonBody(hover));
                    graphics.drawCenteredString(font,getMessage(),x+width/2,y+(height-8)/2,buttonText(active));
                }
            };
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
    public NativeInlineTransmissionWidget transmitter() { return transmitter; }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) {
        g.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        renderBg(g, partial, x, y);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        NativeDialogVisuals.frame(g, layout.left, layout.top, layout.width, layout.height, SHELL);
        g.drawCenteredString(font, title, layout.left + layout.width / 2 - 10, layout.top + 12, 0xffffffff);
        if (picker != null) picker.render(g, mouseX, mouseY);
        if (category == THROTTLE) {
            for(var position:throttleLabels)label(g,position.label,position.x,position.y);
        } else if (category == PILOT) {
            for (var position : pilotLabels) label(g, position.label, position.x, position.y);
        } else if (category == REDSTONE) {
            for (var position : redstoneLabels) label(g,position.label,position.x,position.y);
            if (transmitter != null) transmitter.renderLabels(g,font,DEFAULT_CHANNELS_LABEL);
        } else if (receiveCaption != null) {
            label(g, receiveCaption.label, receiveCaption.x, receiveCaption.y);
        } else if (rowLayout != null) renderRows(g);
    }

    private void renderRows(GuiGraphics graphics) {
        var values=editableRows();
        for (int index=rowScroll;index<Math.min(values.size(),rowScroll+rowLayout.visibleRows(0));index++) {
            int y=rowLayout.y+(index-rowScroll)*RedstoneRowsLayout.ROW_HEIGHT;
            graphics.fill(rowLayout.x,y,rowLayout.right-8,y+18,
                index==row?RedstoneRowsLayout.LIST_SELECTED:RedstoneRowsLayout.LIST_IDLE);
            label(graphics,font.plainSubstrByWidth(values.get(index).label(),rowLayout.right-rowLayout.x-16),rowLayout.x+4,y+5);
        }
        if (editedRow >= 0) {
            label(graphics,"Label",rowLayout.right,label.getY()+5);
            label(graphics,values.get(editedRow).status()?"Listen":"Targets",rowLayout.right,channels.getY()+5);
        }
    }

    private void label(GuiGraphics g, String text, int x, int y) { g.drawString(font, text, x, y, 0xffdae8f0, false); }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) { }
    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (transmitter != null && transmitter.mouseClicked(x,y,button)) return true;
        if (rowLayout != null && button == 0 && x >= rowLayout.x && x < rowLayout.right-8 && y >= rowLayout.y
                && y < rowLayout.y+rowLayout.visibleRows(0)*RedstoneRowsLayout.ROW_HEIGHT) {
            int next=rowScroll+(int)(y-rowLayout.y)/RedstoneRowsLayout.ROW_HEIGHT;
            if (next < editableRows().size() && flush()) { row=next; rebuild(false); }
            return true;
        }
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
        if (rowLayout!=null && x>=rowLayout.x && x<rowLayout.right && y>=rowLayout.y && y<rowLayout.y+rowLayout.height) {
            rowScroll=Math.clamp(rowScroll+(vertical<0?1:-1),0,Math.max(0,editableRows().size()-rowLayout.visibleRows(0)));
            return true;
        }
        return picker != null && picker.wheel(x, y, vertical) || super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (transmitter != null && transmitter.specialKey(key)) return true;
        if (picker != null && picker.keyPressed(key, scan, modifiers)) return true;
        if (key == 257 || key == 335) {
            action(DONE, 1);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
