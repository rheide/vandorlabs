package com.vandorlabs.neoforge.client;

import com.vandorlabs.canopy.CanopyGlazing;
import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.neoforge.canopy.*;
import com.vandorlabs.neoforge.door.NativeDoorAssets;
import com.vandorlabs.persistence.CanopySettingsData;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.tiles.GlassTextures;
import com.vandorlabs.ui.ProgrammableDialogLayout;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Dedicated live Canopy editor: Source pages, drag debounce and rejected-edit reconciliation. */
public final class NativeCanopyScreen extends AbstractContainerScreen<NativeCanopyMenu> {
    private static final int SHADE_BASE=-1000;
    private final Consumer<CanopySettingsPayload> send;
    private final NativeMaterialPicker mainPicker,sidePicker;
    private final Map<Integer,Button> buttons=new LinkedHashMap<>();
    private NativeCanopySettings draft;
    private CompoundTag sent;
    private ProgrammableDialogLayout panel;
    private EditBox channels;
    private int page,request,sliderDelay;
    private boolean ready,sliderDirty,dragging;
    private CanopySettingsPayload.Result pending;
    private String error="";
    public NativeCanopyScreen(NativeCanopyMenu menu,Inventory inventory,Component title){this(menu,inventory,title,PacketDistributor::sendToServer);}
    public NativeCanopyScreen(NativeCanopyMenu menu,Inventory inventory,Component title,Consumer<CanopySettingsPayload> send){
        super(menu,inventory,title);this.send=Objects.requireNonNull(send);draft=menu.tile.settings();sent=tag(draft);
        mainPicker=newPicker(false);
        sidePicker=panelTabs()?newPicker(true):null;
    }
    private NativeMaterialPicker newPicker(boolean side){
        var picker=new NativeMaterialPicker(selected(side),id->{var e=ModernFinishCatalog.option(id);return e.general()||e.displaySelectable();},this::choose).presentation(NativeDoorAssets::preview);
        if(panelTabs())for(var view:VehicleInstrument.values()){
            if(VehicleInstrument.flightFace(view.choice))picker.specialMaterial(view.choice,view.label,"Vehicle Status","vandorlabs:glass-palette/clear");
        }
        for(int i=0;i<GlassTextures.IDS.length;i++)picker.specialMaterial(SHADE_BASE-i,GlassTextures.LABELS[i],"Glass","vandorlabs:glass-palette/"+GlassTextures.IDS[i]);
        return picker;
    }
    public static void register(RegisterMenuScreensEvent event,MenuType<NativeCanopyMenu> type){event.<NativeCanopyMenu,NativeCanopyScreen>register(type,(menu,inventory,title)->new NativeCanopyScreen(menu,inventory,title));CanopySettingsPayload.bindResults(result->{if(Minecraft.getInstance().screen instanceof NativeCanopyScreen screen)screen.acknowledge(result);});}
    public NativeCanopySettings editingSettings(){return draft;}public ProgrammableDialogLayout panel(){return panel;}public NativeMaterialPicker activePicker(){return materials()?picker():null;}public EditBox channelField(){return channels;}public Button button(int id){return buttons.get(id);}public int page(){return page;}public String error(){return error;}
    private static CompoundTag tag(NativeCanopySettings settings){var tag=new CompoundTag();settings.write(tag);return tag;}
    private boolean side(){return page==2;}
    private boolean materials(){return page!=1;}
    private boolean panelTabs(){return CanopyGlazing.supportsDisplays(menu.tile.kind());}
    private NativeMaterialPicker picker(){return side()?sidePicker:mainPicker;}
    private int selected(boolean side){
        var data=draft.data();
        int choice=data.material(side);
        return choice==-1?SHADE_BASE-data.shade(side):choice;
    }
    private void separateSide(CompoundTag next){
        if(panelTabs())draft.data().sideFinish().write(new com.vandorlabs.neoforge.ModernHousingTags(next));
    }
    private boolean resizable(){return CanopySettingsData.supports(menu.tile.kind());}
    private boolean opening(){return menu.tile.kind().equals("canopy")||menu.tile.kind().equals("long_canopy");}
    @Override protected void init(){super.init();panel=new ProgrammableDialogLayout(width,height);imageWidth=panel.width;imageHeight=panel.height;leftPos=panel.left;topPos=panel.top;rebuild(true);}
    private com.vandorlabs.ui.DialogControl channelLabel;
    private void rebuild(boolean center){
        String text=channels==null?draft.data().channels.toString():channels.getValue();
        ready=false;clearWidgets();buttons.clear();channels=null;channelLabel=null;
        var data=draft.data();
        var resolved=com.vandorlabs.ui.CanopyDialog.page(panel,page,data,panelTabs(),resizable(),opening(),text);
        for(var c:resolved.controls()){
            switch(c.kind){
                case PICKER -> {
                    var picker=picker();picker.select(selected(side()),false);
                    picker.layout(c.x,c.y,c.width,c.height/ProgrammableDialogLayout.ROW_HEIGHT,center);
                    addRenderableWidget(picker.searchField());
                }
                case SLIDER -> {
                    boolean depth=c.id==0;
                    addRenderableWidget(new NativeIntegerSlider(c.x,c.y,c.width,c.height,depth?0:10,depth?80:100,depth?data.depth:data.scale,
                            n->Component.literal(depth?"Depth: "+n+" px":"Inner size: "+n+"%"),n->slider(depth?"CanopyDepth":"CanopyScale",n)).sourceForge());
                }
                case FIELD -> {
                    channels=addRenderableWidget(NativeDialogWidgets.field(c,font,ChannelList.MAX_TEXT_LENGTH));
                    channels.setResponder(value->{channels.setTextColor(ChannelList.parse(value)==null?0xff8888:0xffffff);apply();});
                }
                case LABEL -> channelLabel=c;
                default -> {
                    Button.OnPress press=b->action(c.id,1);
                    Button button=c.id==7?new NativeActivationButton(c.x,c.y,c.width,c.height,Component.literal(c.label),press):NativeDialogWidgets.button(c,press);
                    buttons.put(c.id,button);addRenderableWidget(button);
                }
            }
        }
        ready=true;
    }
    private void slider(String key,int value){var next=tag(draft);if(next.getInt(key)==value)return;next.putInt(key,value);draft=NativeCanopySettings.read(next);sliderDirty=true;}
    public boolean apply(){
        if(!ready)return false;
        if(channels!=null){var parsed=ChannelList.parse(channels.getValue());if(parsed==null)return false;var next=tag(draft);next.putIntArray("CanopyChannels",parsed.toArray());draft=NativeCanopySettings.read(next);}
        sliderDirty=false;var next=tag(draft);if(next.equals(sent))return true;sent=next;
        send.accept(new CanopySettingsPayload(new NativeCanopyEdit(menu.tile.getBlockPos(),menu.containerId,++request,draft)));return true;
    }
    public void choose(int choice){
        var next=tag(draft);
        separateSide(next);
        boolean shade=choice<=SHADE_BASE&&choice>SHADE_BASE-GlassTextures.IDS.length;
        if(!shade&&(!NativeCanopySettings.validMaterial(choice)||VehicleInstrument.flightFace(choice)&&!panelTabs()))
            throw new IllegalArgumentException("Invalid Canopy material");
        if(shade)next.putInt(side()?"CanopySideShade":"CanopyShade",SHADE_BASE-choice);
        next.putInt(side()?"CanopySideMaterial":"CanopyMaterial",shade?-1:choice);
        draft=NativeCanopySettings.read(next);picker().select(choice,false);apply();
    }
    private static int cycle(int value,int count,int direction){return Math.floorMod(value+(direction<0?-1:1),count);}
    public void action(int id,int direction){
        if(id==8){onClose();return;}if(id==90||id==91||id==93){apply();if(materials())picker().closeInventory();page=id==93?2:id-90;rebuild(true);return;}
        var d=draft.data();var next=tag(draft);
        switch(id){
            case 2->{separateSide(next);next.putInt(side()?"CanopySideTint":"CanopyTint",cycle(d.tint(side()),GlassTextures.TINT_COUNT,direction));}
            case 3->next.putInt("CanopyMotion",cycle(d.motion,2,direction));
            case 4->next.putInt("CanopyAngle",cycle(d.angle,menu.tile.kind().equals("long_canopy")?4:3,direction));
            case 5->next.putBoolean("CanopyOpenable",!d.openable);
            case 6->next.putInt("CanopyHinge",cycle(d.hinge,4,direction));
            case 7->{int mode=cycle(!d.redstone?0:d.activateOnPower?1:2,3,direction);next.putBoolean("CanopyRedstone",mode!=0);next.putBoolean("CanopyActivateOnPower",mode!=2);}
            case 11->next.putBoolean("CanopySlideForward",!d.slideForward);
            case 12->{separateSide(next);int layout=cycle(d.textureLayout(side()),3,direction);next.putInt(side()?"CanopySideTextureLayout":"CanopyTextureLayout",layout);if(!side())next.putBoolean("CanopyTileMaterial",layout==1);}
            default->{return;}
        }
        draft=NativeCanopySettings.read(next);apply();rebuild(false);
    }
    public void acknowledge(CanopySettingsPayload.Result result){var ack=result.authoritative();if(ack.window()!=menu.containerId||!ack.pos().equals(menu.tile.getBlockPos())||ack.request()!=request)return;pending=result;reconcile();}
    private void reconcile(){if(pending==null||dragging||minecraft.mouseHandler.isLeftPressed())return;var result=pending;pending=null;if(result.authoritative().request()!=request)return;if(result.applied()){error="";return;}draft=result.authoritative().settings();sent=tag(draft);error="Blocked: close first or clear the new surface.";rebuild(false);}
    public void advanceEditor(){if(sliderDirty&&--sliderDelay<=0){apply();sliderDelay=2;}reconcile();}
    @Override protected void containerTick(){super.containerTick();advanceEditor();}
    @Override public boolean mouseClicked(double x,double y,int button){if(button==0||button==1)for(var entry:buttons.entrySet()){var b=entry.getValue();int id=entry.getKey();if(b.active&&b.isMouseOver(x,y)&&(button==0||id==2||id==3||id==4||id==5||id==6||id==7||id==11||id==12)){action(id,button==1?-1:1);return true;}}if(materials()&&picker().click(x,y,button))return true;boolean handled=super.mouseClicked(x,y,button);if(button==0&&getFocused() instanceof NativeIntegerSlider)dragging=handled;return handled;}
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){return NativeIntegerSlider.dragFocused(getFocused(),x,y,button,dx,dy)||materials()&&picker().drag(x,y)||super.mouseDragged(x,y,button,dx,dy);}
    @Override public boolean mouseReleased(double x,double y,int button){NativeIntegerSlider.releaseFocused(getFocused(),x,y,button);if(materials())picker().release();if(button==0){dragging=false;if(sliderDirty)apply();reconcile();}return super.mouseReleased(x,y,button);}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){return materials()&&picker().wheel(x,y,vertical)||super.mouseScrolled(x,y,horizontal,vertical);}
    @Override public boolean keyPressed(int key,int scan,int modifiers){return materials()&&picker().keyPressed(key,scan,modifiers)||super.keyPressed(key,scan,modifiers);}
    @Override public void onClose(){apply();super.onClose();}
    @Override public void renderBackground(GuiGraphics graphics,int x,int y,float partial){graphics.fillGradient(0,0,width,height,0xC0101010,0xD0101010);renderBg(graphics,partial,x,y);}
    @Override protected void renderBg(GuiGraphics graphics,float partial,int x,int y){if(panel==null)return;com.vandorlabs.neoforge.client.NativeDialogVisuals.panel(graphics,font,title,panel.left,panel.top,panel.width,panel.height,com.vandorlabs.ui.DialogStyle.CANOPY);if(materials())picker().render(graphics,x,y);else if(channelLabel!=null)graphics.drawString(font,channelLabel.label,channelLabel.x,channelLabel.y,0xFFFFFF,false);if(!error.isEmpty()){if(panel.height<300)graphics.drawString(font,font.plainSubstrByWidth(error,panel.width-24),panel.left+12,panel.top+18,0xFFFFAA88,false);else graphics.drawWordWrap(font,Component.literal(error),panel.controlsX,panel.doneY-34,154,0xFFFFAA88);}}
    @Override protected void renderLabels(GuiGraphics graphics,int x,int y){}
    @Override public boolean isPauseScreen(){return false;}
}
