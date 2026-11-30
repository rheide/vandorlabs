package com.vandorlabs.neoforge.builders.client;

import com.vandorlabs.drives.MaxwellModels;
import com.vandorlabs.drives.MaxwellSoundSynth;
import com.vandorlabs.neoforge.builders.NativeDriveBindings;
import com.vandorlabs.neoforge.builders.NativeDriveMenu;
import com.vandorlabs.neoforge.builders.NativeDriveSettings;
import com.vandorlabs.neoforge.client.NativeDialogWidgets;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeIntegerSlider;
import com.vandorlabs.neoforge.client.NativeMaterialPicker;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.CoreDialog;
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
        if(menu.maxwell())buildMaxwell();
        else buildCore();
    }

    private void buildCore(){
        var design=menu.design();
        String[] surfaces=CoreDialog.surfaceLabels(!design.computer());
        layout=CoreDialog.page(panel,page,surfaces,design.engine(),settings.animated(),settings.speed(),
                settings.redstone(),settings.inverted(),settings.levels(),channels);
        for(var control:layout.controls()){
            switch(control.kind){
                case PICKER -> {
                    picker=new NativeMaterialPicker(page==0?settings.display():settings.keyboard(),
                            NativeDriveSettings::material,this::selectMaterial)
                            .specialMaterial(-2,CoreDialog.MODEL_ARTWORK,CoreDialog.DISPLAYS,"minecraft:block/gray_concrete")
                            .specialMaterial(-1,CoreDialog.BLACK,CoreDialog.DISPLAYS,"minecraft:block/black_concrete");
                    picker.layout(control.x,control.y,control.width,control.height/ProgrammableDialogLayout.ROW_HEIGHT,true);
                    addRenderableWidget(picker.searchField());
                }
                case FIELD -> {
                    channelField=addRenderableWidget(NativeDialogWidgets.field(control,font,ChannelList.MAX_TEXT_LENGTH));
                    channelField.setResponder(text->{channels=text;send();});
                }
                case TAB, BUTTON, ACTIVATION -> {
                    var button=addRenderableWidget(NativeDialogWidgets.button(control,ignored->coreAction(control.id,1)));
                    if(control.id==CoreDialog.ANIMATED||control.id==CoreDialog.SPEED||control.id==CoreDialog.ACTIVATION
                            ||control.id==CoreDialog.ENGINE_POLARITY||control.id==CoreDialog.BRIGHTNESS)
                        previous.put(button,direction->coreAction(control.id,direction));
                }
                default -> {}
            }
        }
    }

    private void coreAction(int id,int direction){
        if(id>=CoreDialog.FIRST_TAB){
            if(send()){
                page=id-CoreDialog.FIRST_TAB;
                rebuild();
            }
            return;
        }
        switch(id){
            case CoreDialog.DONE -> {if(send())onClose();}
            case CoreDialog.ANIMATED -> animation(!settings.animated(),settings.speed());
            case CoreDialog.SPEED -> animation(settings.animated(),cycle(settings.speed(),direction,3));
            case CoreDialog.ACTIVATION -> controls(!settings.redstone(),settings.inverted(),settings.levels(),settings.particles(),settings.threshold());
            case CoreDialog.ENGINE_POLARITY -> controls(settings.redstone(),!settings.inverted(),settings.levels(),settings.particles(),settings.threshold());
            case CoreDialog.BRIGHTNESS -> controls(settings.redstone(),settings.inverted(),!settings.levels(),settings.particles(),settings.threshold());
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
                    channelField=addRenderableWidget(NativeDialogWidgets.field(c,font,ChannelList.MAX_TEXT_LENGTH));
                    channelField.setResponder(text->{channels=text;send();});
                }
                case SLIDER -> {
                    var e=settings.engine();
                    int value=c.id==DriveDialog.TONE?e.tone():c.id==DriveDialog.RUMBLE?e.rumble():e.volume();
                    addRenderableWidget(NativeDialogWidgets.slider(c,0,15,value,c.label.substring(0,c.label.lastIndexOf(' ')+1),n->{
                        var current=settings.engine();
                        setEngine(new NativeDriveSettings.Engine(current.model(),current.sound(),c.id==DriveDialog.TONE?n:current.tone(),
                                c.id==DriveDialog.RUMBLE?n:current.rumble(),c.id==DriveDialog.VOLUME?n:current.volume()));
                    }));
                }
                default -> {
                    Button.OnPress onPress=ignored->maxwellAction(c.id,1);
                    var button=addRenderableWidget(NativeDialogWidgets.button(c,onPress));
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
        }
        for(var control:layout.controls())if(control.kind==com.vandorlabs.ui.DialogControl.Kind.LABEL)
            graphics.drawWordWrap(font,Component.literal(control.label),control.x,control.y,control.width,
                    control.id==CoreDialog.RECEIVE_LABEL?0xffffff:0xabcfe8);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {}

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (picker != null && picker.click(x, y, button)) return true;
        if (button == 1) {
            for (var entry : java.util.List.copyOf(previous.entrySet())) {
                if (entry.getKey().active && entry.getKey().isMouseOver(x, y)) {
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
