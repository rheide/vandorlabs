package com.vandorlabs.neoforge.navigation;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeDialogWidgets;
import com.vandorlabs.neoforge.client.NativeMaterialPicker;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.DialogInput;
import com.vandorlabs.ui.DialogPage;
import com.vandorlabs.ui.NavigationTableDialog;
import com.vandorlabs.ui.ProgrammableDialogLayout;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** One dedicated dialog for the Configurizer and ordinary table configuration. */
public final class NativeNavigationTableScreen extends AbstractContainerScreen<NativeNavigationTableMenu> {
    private NativeMaterialPicker picker;
    private EditBox channels;
    private DialogPage page;
    private String draft;
    private int choice;
    private boolean redstone;
    private NativeNavigationTableDisplay playback;
    private Button animatedButton,speedButton,activationButton;

    public NativeNavigationTableScreen(NativeNavigationTableMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);
        choice=menu.tile.texture();
        draft=menu.tile.rxChannels().toString();
        playback=menu.tile.playback();
    }

    NativeMaterialPicker materialPicker(){return picker;}

    @Override protected void init(){
        var panel=new ProgrammableDialogLayout(width,height);
        imageWidth=panel.width;
        imageHeight=panel.height;
        super.init();
        bind(panel);
    }

    private void bind(ProgrammableDialogLayout panel){
        clearWidgets();
        setFocused(null);
        picker=null;
        channels=null;
        animatedButton=speedButton=activationButton=null;
        page=NavigationTableDialog.page(panel,redstone,draft,playback.redstone(),playback.animated(),playback.speed());
        for(var control:page.controls()){
            switch(control.kind){
                case PICKER -> {
                    picker=new NativeMaterialPicker(choice,NativeNavigationTableScreen::artworkChoice,value->{choice=value;save();})
                            .specialMaterial(-5,"Navigation","Screens","vandorlabs:items/data_chip_navigation")
                            .specialMaterial(-2,"Original artwork","Screens","vandorlabs:blocks/core_flat")
                            .specialMaterial(-1,"Black","Screens","minecraft:block/black_concrete");
                    picker.layout(control.x,control.y,control.width,control.height/ProgrammableDialogLayout.ROW_HEIGHT,true);
                    addRenderableWidget(picker.searchField());
                }
                case FIELD -> {
                    channels=NativeDialogWidgets.field(control,font,ChannelList.MAX_TEXT_LENGTH);
                    channels.setResponder(value->{draft=value;save();});
                    if(ChannelList.parse(draft)==null)channels.setTextColor(0xff7777);
                    addRenderableWidget(channels);
                }
                case TAB -> addRenderableWidget(NativeDialogWidgets.button(control,b->{
                    redstone=control.id==NavigationTableDialog.REDSTONE;
                    bind(panel);
                }));
                case ACTIVATION -> activationButton=addRenderableWidget(NativeDialogWidgets.button(control,b->toggleActivation()));
                case BUTTON -> {
                    switch(control.id){
                        case NavigationTableDialog.ANIMATED -> animatedButton=addRenderableWidget(NativeDialogWidgets.button(control,b->toggleAnimated()));
                        case NavigationTableDialog.SPEED -> speedButton=addRenderableWidget(NativeDialogWidgets.button(control,b->cycleSpeed(1)));
                        case NavigationTableDialog.DONE -> addRenderableWidget(NativeDialogWidgets.button(control,b->onClose()));
                    }
                }
                default -> { }
            }
        }
    }

    private static boolean artworkChoice(int id){
        var entry=ModernFinishCatalog.option(id);
        return entry.general()||entry.displaySelectable()||entry.playback()!=null;
    }

    private void save(){
        var value=ChannelList.parse(draft);
        if(channels!=null)channels.setTextColor(value==null?0xff7777:0xffffff);
        if(value!=null)PacketDistributor.sendToServer(new NativeNavigationTableSettingsPayload(
                menu.tile.getBlockPos(),menu.containerId,choice,value,playback));
    }

    private void toggleAnimated(){
        playback=new NativeNavigationTableDisplay(!playback.animated(),playback.speed(),playback.redstone());
        animatedButton.setMessage(Component.literal(NavigationTableDialog.animationLabel(playback.animated())));
        save();
    }

    private void cycleSpeed(int direction){
        playback=new NativeNavigationTableDisplay(playback.animated(),DialogInput.cycle(playback.speed(),3,direction),playback.redstone());
        speedButton.setMessage(Component.literal(NavigationTableDialog.speedLabel(playback.speed())));
        save();
    }

    private void toggleActivation(){
        playback=new NativeNavigationTableDisplay(playback.animated(),playback.speed(),!playback.redstone());
        activationButton.setMessage(Component.literal(NavigationTableDialog.activationLabel(playback.redstone())));
        save();
    }

    @Override protected void renderBg(GuiGraphics graphics,float partial,int mouseX,int mouseY){
        NativeDialogVisuals.panel(graphics,font,title,leftPos,topPos,imageWidth,imageHeight,NavigationTableDialog.STYLE);
        if(picker!=null)picker.render(graphics,mouseX,mouseY);
        for(var control:page.controls())if(control.kind==DialogControl.Kind.LABEL)
            graphics.drawString(font,control.label,control.x,control.y,0xffffff,false);
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y){}
    @Override public void render(GuiGraphics g,int x,int y,float partial){super.render(g,x,y,partial);renderTooltip(g,x,y);}
    @Override public boolean mouseClicked(double x,double y,int b){
        if(b==1){
            if(animatedButton!=null&&animatedButton.isMouseOver(x,y)){toggleAnimated();return true;}
            if(speedButton!=null&&speedButton.isMouseOver(x,y)){cycleSpeed(-1);return true;}
            if(activationButton!=null&&activationButton.isMouseOver(x,y)){toggleActivation();return true;}
        }
        return picker!=null&&picker.click(x,y,b)||super.mouseClicked(x,y,b);
    }
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return picker!=null&&picker.drag(x,y)||super.mouseDragged(x,y,b,dx,dy);}
    @Override public boolean mouseReleased(double x,double y,int b){if(picker!=null)picker.release();return super.mouseReleased(x,y,b);}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){return picker!=null&&picker.wheel(x,y,vertical)||super.mouseScrolled(x,y,horizontal,vertical);}
    @Override public boolean keyPressed(int key,int scan,int modifiers){
        if(picker!=null&&picker.keyPressed(key,scan,modifiers))return true;
        if(channels!=null&&channels.canConsumeInput()&&key!=org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE){channels.keyPressed(key,scan,modifiers);return true;}
        return super.keyPressed(key,scan,modifiers);
    }
    @Override public void onClose(){save();super.onClose();}
    @Override public boolean isPauseScreen(){return false;}
}
