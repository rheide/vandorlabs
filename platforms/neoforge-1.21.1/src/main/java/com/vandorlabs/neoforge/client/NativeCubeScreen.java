package com.vandorlabs.neoforge.client;

import com.vandorlabs.neoforge.*;
import com.vandorlabs.ui.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Native widgets around the current shared cube dialog contract. */
@EventBusSubscriber(modid="vandorlabs",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class NativeCubeScreen extends AbstractContainerScreen<ProgrammableMenu> {
    private ProgrammableBlockDialog.State state;
    private com.vandorlabs.surface.TextureJoinSettings textureJoin;
    private ProgrammableDialogLayout panel;
    private List<? extends DialogControl> controls=List.of();
    private SlabStairDialog.State shapeState;
    private PlainWallDialog.State wallState;
    private DiagonalWallDialog.State diagonal;
    private NativePortholePane porthole;
    private final boolean stair;
    private NativeIntegerSlider treadSlider;
    private NativeMaterialPicker picker;
    private final NativeMaterialPicker mainPicker;
    private NativeMaterialPicker exteriorPicker;
    /** Diagonal Corner Wall Size and Slope, as on Diagonal Corner Glass; -1 for other blocks. */
    static final int CORNER_SIZE=272,CORNER_SLOPE=273;
    private int cornerSize=-1,cornerMetadata;
    private static final class CornerRow extends com.vandorlabs.ui.DialogControl {CornerRow(int id,int x,int y,String label){super(id,x,y,154,20,label,false,true);}}
    public static final int CUSTOM_ROW=NativeMaterialPicker.CUSTOM_ROW;
    public NativeInventorySamplePicker inventoryPicker(){return picker.inventoryPicker();}
    public NativeMaterialPicker activePicker(){return picker;}
    @SubscribeEvent public static void register(RegisterMenuScreensEvent event){event.register(VandorLabsBootstrap.PROGRAMMABLE_MENU.get(),NativeCubeScreen::new);}
    public NativeCubeScreen(ProgrammableMenu menu,net.minecraft.world.entity.player.Inventory inventory,Component title){
        super(menu,inventory,menu.tile instanceof com.vandorlabs.neoforge.shape.ProgrammableShapeEntity?title:Component.literal("Programmable Block"));state=menu.tile.settings();textureJoin=menu.tile.textureJoin();
        stair=menu.tile.getBlockState().getBlock() instanceof com.vandorlabs.neoforge.shape.NativeProgrammableStairs;
        if(menu.tile instanceof com.vandorlabs.neoforge.shape.ProgrammableShapeEntity tile&&(stair||tile.getBlockState().getBlock() instanceof com.vandorlabs.neoforge.shape.NativeProgrammableSlab)){var appearance=tile.appearance();shapeState=new SlabStairDialog.State(state,appearance.sideTexture(),appearance.stairs().tread,appearance.stairs().roll);}
        if(menu.tile instanceof com.vandorlabs.neoforge.shape.NativeWallEntity wall){if(wall.isPorthole()||wall.isGlass())porthole=new NativePortholePane(menu,()->rebuild(false));else wallState=com.vandorlabs.neoforge.shape.NativeWallDialog.editor(wall.wallAppearance());}
        if(wallState!=null&&menu.tile.getBlockState().getBlock() instanceof com.vandorlabs.neoforge.shape.NativeDiagonalWallBlock){var blockState=menu.tile.getBlockState();diagonal=new DiagonalWallDialog.State(wallState,blockState.getValue(com.vandorlabs.neoforge.shape.NativeDiagonalWallBlock.FACING).get3DDataValue(),blockState.getValue(com.vandorlabs.neoforge.shape.NativeDiagonalWallBlock.INVERTED));}
        if(wallState!=null&&menu.tile instanceof com.vandorlabs.neoforge.shape.NativeWallEntity wall&&wall.getBlockState().getBlock() instanceof com.vandorlabs.neoforge.shape.NativeCornerWallBlock corner&&corner.sloped()){
            cornerSize=com.vandorlabs.neoforge.shape.NativeCornerWallBlock.size(wall.wallSettings());cornerMetadata=corner.metadata(wall.getBlockState());
        }
        picker=porthole!=null?porthole.picker():new NativeMaterialPicker(selectedTexture(),id->ModernFinishCatalog.option(id).general(),this::choose);mainPicker=picker;
    }
    public NativePortholePane portholePane(){return porthole;}
    public ProgrammableBlockDialog.State editingState(){return state;}
    public SlabStairDialog.State editingShapeState(){return shapeState;}
    public DiagonalWallDialog.State editingDiagonalState(){return diagonal;}
    public PlainWallDialog.State editingWallState(){return wallState;}
    private int selectedTexture(){return porthole!=null?porthole.selectedTexture():wallState!=null?wallState.selectedTexture():shapeState==null?state.selectedTexture():shapeState.selectedTexture();}
    public int scroll(){return picker.scroll();}
    public List<Integer> visibleRows(){return picker.rows();}
    public ProgrammableDialogLayout panel(){return panel;}
    @Override protected void init(){super.init();panel=new ProgrammableDialogLayout(width,height);rebuild(true);}
    private void rebuild(boolean center){
        if(porthole!=null)picker=porthole.picker();else if(wallState!=null&&wallState.exterior){if(exteriorPicker==null)exteriorPicker=new NativeMaterialPicker(selectedTexture(),com.vandorlabs.neoforge.shape.NativeWallDialog::surfaceOption,this::choose).originalArtwork("vandorlabs:frame-default/metal_side");picker=exteriorPicker;}else picker=mainPicker;
        clearWidgets();controls=porthole!=null?porthole.controls(panel):diagonal!=null?DiagonalWallDialog.controls(panel,diagonal,Component.translatable("gui.done").getString()):wallState!=null?PlainWallDialog.controls(panel,wallState,Component.translatable("gui.done").getString()):shapeState==null?ProgrammableBlockDialog.controls(panel,state,Component.translatable("gui.done").getString()):SlabStairDialog.controls(panel,shapeState,stair,Component.translatable("gui.done").getString());
        if(shapeState==null&&(wallState==null||!wallState.exterior)&&(porthole==null||porthole.textureJoinPage()))controls=NativeTextureJoinControls.add(controls,textureJoin,panel);
        if(cornerSize>=0&&!wallState.exterior){
            int below=panel.top+54;for(var control:controls)if(!control.tab&&control.id!=ProgrammableBlockDialog.DONE)below=Math.max(below,control.y+24);
            var rows=new java.util.ArrayList<com.vandorlabs.ui.DialogControl>(controls);
            rows.add(new CornerRow(CORNER_SIZE,panel.controlsX,below,com.vandorlabs.render.DiagonalCornerRules.sizeLabel(cornerSize)));
            rows.add(new CornerRow(CORNER_SLOPE,panel.controlsX,below+24,com.vandorlabs.render.DiagonalCornerRules.slopeLabel(cornerSize,(cornerMetadata&4)!=0,(cornerMetadata&8)!=0)));
            controls=java.util.List.copyOf(rows);
        }
        for(var control:controls){
            if(control.tab)continue;
            if(shapeState!=null&&control.id==SlabStairDialog.TREAD){treadSlider=new NativeIntegerSlider(control.x,control.y,control.width,control.height,0,3,SlabStairDialog.treadIndex(shapeState.tread),value->Component.literal(SlabStairDialog.treadLabel(shapeState.tread)),value->{shapeState=shapeState.chooseTread(value);state=shapeState.housing;send();treadSlider.setMessage(Component.literal(SlabStairDialog.treadLabel(shapeState.tread)));});addRenderableWidget(treadSlider);continue;}
            Button button=com.vandorlabs.neoforge.client.NativeDialogButton.builder(Component.literal(control.label),ignored->action(control.id,1)).bounds(control.x,control.y,control.width,control.height).build();button.active=control.enabled;addRenderableWidget(button);
        }
        picker.select(selectedTexture(),false);picker.layout(panel.listX,porthole!=null?panel.top+54:wallState!=null?PlainWallDialog.listY(panel):shapeState==null?ProgrammableBlockDialog.listY(panel,state):SlabStairDialog.listY(panel),porthole!=null?porthole.listWidth(panel):wallState!=null?PlainWallDialog.listWidth(panel,wallState):panel.listWidth,porthole!=null?porthole.listRows(panel):wallState!=null?PlainWallDialog.listRows(panel,wallState):shapeState==null?ProgrammableBlockDialog.listRows(panel,state):SlabStairDialog.listRows(panel),center);addRenderableWidget(picker.searchField());
        if(porthole!=null&&porthole.showNavigation())addRenderableWidget(porthole.navigation().create(font,panel));
    }
    private void send(){
        if(wallState!=null)PacketDistributor.sendToServer(new com.vandorlabs.neoforge.shape.WallAppearancePayload(menu.tile.getBlockPos(),menu.containerId,com.vandorlabs.neoforge.shape.NativeWallDialog.appearance(wallState),wallState.walls,wallState.frames));
        else if(shapeState==null)PacketDistributor.sendToServer(new FinishPayload(menu.tile.getBlockPos(),state.mainTexture,state.layout,state.facesEnabled,state.faces()));
        else PacketDistributor.sendToServer(new com.vandorlabs.neoforge.shape.ShapeAppearancePayload(menu.tile.getBlockPos(),menu.containerId,new com.vandorlabs.neoforge.shape.ProgrammableShapeEntity.Appearance(state,shapeState.sideTexture,new com.vandorlabs.persistence.StairState(shapeState.tread,shapeState.roll))));
    }
    public void action(int id,int direction){
        picker.closeInventory();if(id==240){textureJoin=textureJoin.cycleDirection(direction);if(porthole!=null)porthole.textureJoinChanged(textureJoin);PacketDistributor.sendToServer(new TextureJoinPayload(menu.tile.getBlockPos(),menu.containerId,textureJoin.direction,textureJoin.parity));rebuild(false);return;}if(id==ProgrammableBlockDialog.DONE){onClose();return;}
        if(id==CORNER_SIZE||id==CORNER_SLOPE){cornerAction(id,direction);return;}
        if(porthole!=null){porthole.action(id,direction);return;}
        if(diagonal!=null){diagonal=diagonal.action(id,direction);wallState=diagonal.wall;state=wallState.base.housing;if(DiagonalWallDialog.geometryOperation(id)){var walls=wallState.walls;PacketDistributor.sendToServer(new com.vandorlabs.neoforge.shape.DiagonalGeometryPayload(menu.tile.getBlockPos(),menu.containerId,walls.halfHeight?2:walls.fullWidth?1:0,walls.fill,walls.join,net.minecraft.core.Direction.from3DDataValue(diagonal.facing),diagonal.inverted));}else if(id==ProgrammableBlockDialog.TEXTURE_LAYOUT)send();rebuild(true);return;}
        if(wallState!=null){wallState=wallState.action(id,direction);state=wallState.base.housing;}else if(shapeState==null)state=state.action(id,direction);else{shapeState=shapeState.action(id,direction);state=shapeState.housing;}
        if(id==ProgrammableBlockDialog.TEXTURE_LAYOUT||id==ProgrammableBlockDialog.FACE_OVERRIDES||id==ProgrammableBlockDialog.INHERIT||shapeState!=null&&(id==SlabStairDialog.RESET_SIDES||id==SlabStairDialog.ORIENTATION))send();rebuild(true);
    }
    /** Size cycles; Slope flips the lean, or for wide corners the half. The bevel keeps its turn. */
    private void cornerAction(int id,int direction){
        if(id==CORNER_SIZE)cornerSize=com.vandorlabs.render.DiagonalCornerRules.nextSize(cornerSize,direction);
        else cornerMetadata=com.vandorlabs.render.DiagonalCornerRules.toggleSlope(cornerMetadata,cornerSize);
        PacketDistributor.sendToServer(new com.vandorlabs.neoforge.glass.CornerGlassGeometryPayload(menu.tile.getBlockPos(),menu.containerId,cornerSize,(cornerMetadata&4)!=0,(cornerMetadata&8)!=0));
        // Later appearance edits resend the wall settings, so they must carry the new size.
        var walls=wallState.walls;
        wallState=wallState.withWalls(new com.vandorlabs.persistence.WallSettings(cornerSize!=com.vandorlabs.render.CornerGlassGeometry.TALL,cornerSize==com.vandorlabs.render.CornerGlassGeometry.WIDE,walls.fill,walls.join,walls.joinPortholes,walls.portholeShape));
        rebuild(false);
    }
    public void choose(int choice){if(porthole!=null){porthole.choose(choice);return;}if(diagonal!=null){diagonal=diagonal.choose(choice);wallState=diagonal.wall;state=wallState.base.housing;send();rebuild(false);return;}if(wallState!=null){wallState=wallState.choose(choice);state=wallState.base.housing;}else if(shapeState==null)state=state.choose(choice);else{shapeState=shapeState.choose(choice);state=shapeState.housing;}send();rebuild(false);}
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==0||button==1)for(var control:controls)if(control.enabled&&(button==0||control.id==240||control.id==241||control.id==CORNER_SIZE||control.id==CORNER_SLOPE||porthole!=null&&porthole.reverseOption(control.id)||diagonal!=null&&DiagonalWallDialog.geometryOperation(control.id)||control.id==ProgrammableBlockDialog.FACE_OVERRIDES||control.id==ProgrammableBlockDialog.TEXTURE_LAYOUT||shapeState!=null&&control.id==SlabStairDialog.ORIENTATION)&&x>=control.x&&x<control.x+control.width&&y>=control.y&&y<control.y+control.height){if(shapeState!=null&&control.id==SlabStairDialog.TREAD)return button==0&&super.mouseClicked(x,y,button);action(control.id,button==1?-1:1);return true;}
        return picker.click(x,y,button)||super.mouseClicked(x,y,button);
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers){return picker.keyPressed(key,scan,modifiers)||super.keyPressed(key,scan,modifiers);}
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){return NativeIntegerSlider.dragFocused(getFocused(),x,y,button,dx,dy)||picker.drag(x,y)||super.mouseDragged(x,y,button,dx,dy);}
    @Override public boolean mouseReleased(double x,double y,int button){NativeIntegerSlider.releaseFocused(getFocused(),x,y,button);picker.release();return super.mouseReleased(x,y,button);}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){return picker.wheel(x,y,vertical)||super.mouseScrolled(x,y,horizontal,vertical);}
    @Override public void renderBackground(GuiGraphics graphics,int x,int y,float partial){graphics.fillGradient(0,0,width,height,0xC0101010,0xD0101010);renderBg(graphics,partial,x,y);}
    @Override protected void renderBg(GuiGraphics graphics,float partial,int mouseX,int mouseY){
        com.vandorlabs.neoforge.client.NativeDialogVisuals.panel(graphics,font,title,panel.left,panel.top,panel.width,panel.height,com.vandorlabs.ui.DialogStyle.DARK);
        if(selectedTexture()>=ModernFinishCatalog.ENTRIES.size()&&ModernFinishCatalog.renderChoice(selectedTexture())==0)graphics.drawString(font,"Saved artwork unavailable",panel.left+panel.width-font.width("Saved artwork unavailable")-12,panel.top+8,0xFFFFCF70,false);
        for(var control:controls)if(control.tab){com.vandorlabs.neoforge.client.NativeDialogVisuals.tab(graphics,font,control.label,control.x,control.y,control.width,control.height,control.enabled,mouseX,mouseY);}
        picker.render(graphics,mouseX,mouseY);
        if(porthole!=null&&porthole.showNavigation())porthole.navigation().label(graphics,font,panel);
    }
    @Override protected void renderLabels(GuiGraphics graphics,int mouseX,int mouseY){}
    @Override public boolean isPauseScreen(){return false;}
}
