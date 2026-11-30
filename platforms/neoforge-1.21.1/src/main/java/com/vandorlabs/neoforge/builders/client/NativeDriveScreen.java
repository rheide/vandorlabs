package com.vandorlabs.neoforge.builders.client;

import com.vandorlabs.drives.MaxwellModels;
import com.vandorlabs.drives.MaxwellSoundSynth;
import com.vandorlabs.neoforge.builders.NativeDriveBindings;
import com.vandorlabs.neoforge.builders.NativeDriveMenu;
import com.vandorlabs.neoforge.builders.NativeDriveSettings;
import com.vandorlabs.neoforge.client.NativeDialogButton;
import com.vandorlabs.neoforge.client.NativeDialogTabButton;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeIntegerSlider;
import com.vandorlabs.neoforge.client.NativeMaterialPicker;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DriveDialog;
import com.vandorlabs.ui.ProgrammableDialogLayout;
import com.vandorlabs.ui.RedstoneActivation;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NativeDriveScreen extends AbstractContainerScreen<NativeDriveMenu> {
    private static final String[] TABS = {"Displays", "Keyboard", "Engine", "Redstone"};
    private static final String[] EXHAUST = {"Off", "Light", "Medium", "Heavy"};
    private static final String[] SPEED = {"Slow", "Normal", "Fast"};
    private com.vandorlabs.ui.DialogPage layout;
    private ProgrammableDialogLayout panel;
    private int page;
    private NativeDriveSettings settings;
    private NativeMaterialPicker picker;
    private EditBox channelField;
    private String channels;
    private boolean preview;

    public NativeDriveScreen(NativeDriveMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 312;
        imageHeight = 238;
        settings = menu.settings();
        if (menu.maxwell()) page = 2;
        channels = menu.channels().toString();
    }

    @Override protected void init() {
        panel = new ProgrammableDialogLayout(width,height);
        imageWidth = panel.width;
        imageHeight = panel.height;
        super.init();
        rebuild();
    }

    private void rebuild() {
        clearWidgets();
        previous.clear();
        picker = null;
        channelField = null;
        var design=menu.design();
        if(menu.maxwell()){buildMaxwell();return;}
        int[] pages=design.engine()?new int[]{0,1,2,3}:design.computer()?new int[]{0,3}:new int[]{0,1,3};
        int tabWidth = (imageWidth - 22) / pages.length;
        for (int i = 0; i < pages.length; i++) {
            int next = pages[i];
            var tab = new NativeDialogTabButton(leftPos + 12 + i * tabWidth, topPos + 30, tabWidth - 2, 18,
                    Component.literal(TABS[next]), button -> {
                        if (send()) {
                            preview = false;
                            page = next;
                            rebuild();
                        }
                    });
            tab.active = next != page;
            addRenderableWidget(tab);
        }
        addRenderableWidget(new NativeDialogButton(panel.controlsX, panel.doneY, ProgrammableDialogLayout.CONTROLS_WIDTH, 20,
                Component.literal("Done"), ignored -> { if (send()) onClose(); }));
        if (page < 2) {
            picker = new NativeMaterialPicker(page == 0 ? settings.display() : settings.keyboard(),
                    NativeDriveSettings::material, this::selectMaterial)
                    .specialMaterial(-2, "Original artwork", "Screens", "vandorlabs:blocks/core_flat")
                    .specialMaterial(-1, "Black", "Screens", "minecraft:block/black_concrete");
            picker.layout(leftPos + 12, topPos + 57, imageWidth - 31, 4, true);
            addRenderableWidget(picker.searchField());
            option(180, settings.animated() ? "Animated" : "Static", direction -> animation(!settings.animated(), settings.speed()));
            option(201, "Speed " + SPEED[settings.speed()], direction -> animation(settings.animated(), cycle(settings.speed(), direction, 3)));
        } else if (page == 2 && menu.design().exhaust) {
            option(66, "Particles " + EXHAUST[settings.particles()], direction -> controls(settings.redstone(), settings.inverted(),
                    settings.levels(), cycle(settings.particles(), direction, 4), settings.threshold()));
        } else if (page == 3) {
            channelField = new EditBox(font, leftPos + 12, topPos + DriveDialog.CHANNEL_FIELD, imageWidth - 24, 18, Component.literal("Receive channels"));
            channelField.setMaxLength(ChannelList.MAX_TEXT_LENGTH);
            channelField.setValue(channels);
            channelField.setResponder(text -> { channels = text; send(); });
            addRenderableWidget(channelField);
            option(99, settings.redstone() ? "Activation Redstone" : "Activation Always", direction ->
                    controls(!settings.redstone(), settings.inverted(), settings.levels(), settings.particles(), settings.threshold()));
            if(!menu.design().engine())return;
            option(122, settings.inverted() ? "Engine Redstone Off" : "Engine Redstone On", direction ->
                    controls(settings.redstone(), !settings.inverted(), settings.levels(), settings.particles(), settings.threshold()));
            option(145, settings.levels() ? "Brightness Signal" : "Brightness On/Off", direction ->
                    controls(settings.redstone(), settings.inverted(), !settings.levels(), settings.particles(), settings.threshold()));
            if (menu.design().exhaust) option(168, "Particles at level " + settings.threshold(), direction ->
                    controls(settings.redstone(), settings.inverted(), settings.levels(), settings.particles(), cycle(settings.threshold(), direction, 16)));
        }
    }

    private com.vandorlabs.ui.DialogPage maxwellPage(){
        var e=settings.engine();
        return DriveDialog.page(panel,page==3,e.model(),e.sound(),e.tone(),e.rumble(),e.volume(),preview,
                RedstoneActivation.mode(settings.redstone(),settings.inverted()),settings.levels(),
                menu.fuel(),menu.capacity(),menu.throttle(),channels);
    }

    private void buildMaxwell(){
        layout=maxwellPage();
        for(var c:layout.controls()){
            switch(c.kind){
                case LABEL -> {}
                case FIELD -> {
                    channelField=addRenderableWidget(com.vandorlabs.neoforge.client.NativeDialogWidgets.field(c,font,ChannelList.MAX_TEXT_LENGTH));
                    channelField.setResponder(text->{channels=text;send();});
                }
                case SLIDER -> {
                    var e=settings.engine();
                    int value=c.id==DriveDialog.TONE?e.tone():c.id==DriveDialog.RUMBLE?e.rumble():e.volume();
                    addRenderableWidget(com.vandorlabs.neoforge.client.NativeDialogWidgets.slider(c,0,15,value,c.label.substring(0,c.label.lastIndexOf(' ')+1),n->{
                        var current=settings.engine();
                        setEngine(new NativeDriveSettings.Engine(current.model(),current.sound(),c.id==DriveDialog.TONE?n:current.tone(),
                                c.id==DriveDialog.RUMBLE?n:current.rumble(),c.id==DriveDialog.VOLUME?n:current.volume()));
                    }));
                }
                default -> {
                    Button.OnPress onPress=ignored->maxwellAction(c.id,1);
                    var button=addRenderableWidget(c.id==DriveDialog.ACTIVATION
                            ? new com.vandorlabs.neoforge.client.NativeActivationButton(c.x,c.y,c.width,c.height,Component.literal(c.label),onPress)
                            : com.vandorlabs.neoforge.client.NativeDialogWidgets.button(c,onPress));
                    if(c.id==DriveDialog.MODEL||c.id==DriveDialog.SOUND||c.id==DriveDialog.ACTIVATION||c.id==DriveDialog.SIGNAL)
                        previous.put(button,direction->maxwellAction(c.id,direction));
                }
            }
        }
    }

    private void maxwellAction(int id,int direction){
        var e=settings.engine();
        switch(id){
            case DriveDialog.ENGINE,DriveDialog.REDSTONE -> {if(send()){preview=false;page=id==DriveDialog.ENGINE?2:3;rebuild();}}
            case DriveDialog.DONE -> {if(send())onClose();}
            case DriveDialog.PURGE -> {if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,NativeDriveMenu.PURGE_TANK);}
            case DriveDialog.MODEL -> {setEngine(new NativeDriveSettings.Engine(cycle(e.model(),direction,MaxwellModels.COUNT),
                    e.sound(),e.tone(),e.rumble(),e.volume()));rebuild();}
            case DriveDialog.SOUND -> selectSound(direction);
            case DriveDialog.PREVIEW -> {preview=!preview;rebuild();}
            case DriveDialog.ACTIVATION -> {
                int next=cycle(RedstoneActivation.mode(settings.redstone(),settings.inverted()),direction,3);
                controls(next!=RedstoneActivation.MANUAL,next==RedstoneActivation.OFF,settings.levels(),settings.particles(),settings.threshold());
            }
            case DriveDialog.SIGNAL -> controls(settings.redstone(),settings.inverted(),!settings.levels(),settings.particles(),settings.threshold());
        }
    }
    private final java.util.Map<Button, IntConsumer> previous = new java.util.HashMap<>();

    NativeDriveSettings.Engine previewSettings() { return preview && page == 2 ? settings.engine() : null; }

    private void selectSound(int direction) {
        var engine = settings.engine();
        int sound = cycle(engine.sound(), direction, MaxwellSoundSynth.VARIANTS);
        if (sound == MaxwellSoundSynth.OFF) preview = false;
        setEngine(new NativeDriveSettings.Engine(engine.model(), sound, engine.tone(), engine.rumble(), engine.volume()));
        rebuild();
    }

    private void setEngine(NativeDriveSettings.Engine engine) {
        if (settings.engine().equals(engine)) return;
        settings = settings.withEngine(engine);
        send();
    }

    private void option(int y, String text, IntConsumer action) {
        optionAt(leftPos+12,topPos+y,imageWidth-24,text,action);
    }


    private void optionAt(int x, int y, int w, String text, IntConsumer action) {
        var button = addRenderableWidget(NativeDialogButton.builder(Component.literal(text), ignored -> action.accept(1))
                .bounds(x,y,w,DriveDialog.height(imageHeight)).build());
        previous.put(button, action);
    }

    private void selectMaterial(int choice) {
        settings = new NativeDriveSettings(settings.redstone(), settings.inverted(), settings.levels(), settings.particles(),
                settings.threshold(), page == 0 ? choice : settings.display(), page == 1 ? choice : settings.keyboard(),
                settings.animated(), settings.speed());
        send();
    }

    private void animation(boolean animated, int speed) {
        settings = new NativeDriveSettings(settings.redstone(), settings.inverted(), settings.levels(), settings.particles(),
                settings.threshold(), settings.display(), settings.keyboard(), animated, speed);
        updateOptions();
    }

    private void controls(boolean redstone, boolean inverted, boolean levels, int particles, int threshold) {
        settings = new NativeDriveSettings(redstone, inverted, levels, particles, threshold,
                settings.display(), settings.keyboard(), settings.animated(), settings.speed(), settings.engine());
        updateOptions();
    }

    private void updateOptions() {
        send();
        rebuild();
    }

    private boolean send() {
        var value = ChannelList.parse(channels);
        if (channelField != null) channelField.setTextColor(value == null ? 0xff7777 : 0xffffff);
        if (value == null) return false;
        PacketDistributor.sendToServer(new NativeDriveBindings.Edit(menu.containerId, menu.root(), settings, value));
        return true;
    }

    private static int cycle(int value, int direction, int size) { return Math.floorMod(value + direction, size); }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int x, int y) {
        NativeDialogVisuals.panel(graphics, font, title, leftPos, topPos, imageWidth, imageHeight, DriveDialog.SHELL);
        if (picker != null) picker.render(graphics, x, y);
        if(menu.maxwell()){
            for(var c:layout.controls())if(c.kind==com.vandorlabs.ui.DialogControl.Kind.LABEL){
                String text=c.id==DriveDialog.FUEL?"Fuel  "+menu.fuel()+" / "+menu.capacity()+" mB":c.id==DriveDialog.ACTIVITY?
                        DriveDialog.activity(menu.throttle()):c.label;
                graphics.drawWordWrap(font,Component.literal(text),c.x,c.y,c.width,c.id==DriveDialog.RECEIVE_LABEL?0xffffff:0xabcfe8);
            }
            return;
        } else if (page == 2) graphics.drawString(font, menu.design().exhaust ? "Redstone controls the lights and exhaust."
                : "Redstone controls the lights.", leftPos + 12, topPos + 96, 0xabcfe8, false);
        if (page == 3) graphics.drawString(font, "Receive channels", leftPos + 12, topPos + DriveDialog.CHANNEL_LABEL, 0xffffff, false);

    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {}

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (picker != null && picker.click(x, y, button)) return true;
        if (button == 1) {
            for (var entry : java.util.List.copyOf(previous.entrySet())) {
                if (entry.getKey().isMouseOver(x, y)) {
                    entry.getValue().accept(-1);
                    return true;
                }
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return picker != null && picker.drag(x, y) || NativeIntegerSlider.dragFocused(getFocused(), x, y, button, dx, dy)
                || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (picker != null) picker.release();
        NativeIntegerSlider.releaseFocused(getFocused(), x, y, button);
        return super.mouseReleased(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return picker != null && picker.wheel(x, y, vertical) || super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        return picker != null && picker.keyPressed(key, scan, modifiers) || super.keyPressed(key, scan, modifiers);
    }

    @Override public void onClose() { if (send()) super.onClose(); }
    @Override public boolean isPauseScreen() { return false; }
}
