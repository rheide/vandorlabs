package com.vandorlabs.neoforge.client;

import com.vandorlabs.neoforge.*;
import com.vandorlabs.neoforge.glass.*;
import com.vandorlabs.neoforge.shape.*;
import com.vandorlabs.neoforge.door.NativeDoorAssets;
import com.vandorlabs.persistence.FrameSettings;
import com.vandorlabs.tiles.GlassTextures;
import com.vandorlabs.ui.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** Dedicated four-page Source glass editor with shared picker, frame draft and reverse-option behavior. */
public final class NativeGlassScreen extends AbstractContainerScreen<NativeGlassMenu> {
 private static final int SHADE_BASE=0x10000000;
 private final Consumer<GlassSettingsPayload> send;private final Consumer<GlassFramePayload> sendFrames;
 private final Map<Integer,NativeMaterialPicker> pickers=new HashMap<>();private final Map<Integer,Button> buttons=new LinkedHashMap<>();
 private com.vandorlabs.surface.TextureJoinSettings textureJoin;
 private GlassDialog.State state;private FrameSettings frames,draft;private PanelPlayback playback;private NativeMaterialPicker picker;private ProgrammableDialogLayout panel;
 private int vehicleDisplay;
 private boolean navigationPage;
 private final NativeGlassNavigationField navigation;
 public NativeGlassScreen(NativeGlassMenu menu,Inventory inventory,Component title){this(menu,inventory,title,PacketDistributor::sendToServer,PacketDistributor::sendToServer);}
 public NativeGlassScreen(NativeGlassMenu menu,Inventory inventory,Component title,Consumer<GlassSettingsPayload> send,Consumer<GlassFramePayload> sendFrames){super(menu,inventory,title);this.send=Objects.requireNonNull(send);this.sendFrames=Objects.requireNonNull(sendFrames);textureJoin=menu.tile.textureJoin();var old=menu.tile.settings();var g=old.glass();state=new GlassDialog.State(g.shade,g.tint,g.material,g.textureLayout(),g.join,g.framed,g.stretch);frames=old.frames();playback=old.playback();vehicleDisplay=old.vehicleDisplay();navigation=new NativeGlassNavigationField(menu.tile.getBlockPos(),menu.containerId,old.navigationChannels());}
 public ProgrammableDialogLayout panel(){return panel;}public NativeMaterialPicker activePicker(){return picker;}public GlassDialog.State state(){return state;}public FrameSettings frames(){return frames;}public PanelPlayback playback(){return playback;}public Button button(int id){return buttons.get(id);}
 @Override protected void init(){super.init();panel=new ProgrammableDialogLayout(width,height);imageWidth=panel.width;imageHeight=panel.height;leftPos=panel.left;topPos=panel.top;readCorner();rebuild(true);}
 static final int CORNER_SIZE=GlassDialog.CORNER_SIZE,CORNER_SLOPE=GlassDialog.CORNER_SLOPE;

 private int cornerSize=com.vandorlabs.render.CornerGlassGeometry.FULL,cornerMetadata;
 private boolean diagonalCorner(){return menu.tile.getBlockState().getBlock() instanceof com.vandorlabs.neoforge.glass.NativeCornerGlassBlock corner&&corner.sloped();}
 private void readCorner(){if(!diagonalCorner())return;var placed=menu.tile.getBlockState();cornerSize=placed.getValue(com.vandorlabs.neoforge.glass.NativeCornerGlassBlock.CORNER_SIZE);cornerMetadata=com.vandorlabs.neoforge.glass.NativeCornerGlassBlock.metadata(placed);}
 private void cornerAction(int id,int direction){
  if(id==CORNER_SIZE)cornerSize=com.vandorlabs.render.DiagonalCornerRules.nextSize(cornerSize,direction);
  else cornerMetadata=com.vandorlabs.render.DiagonalCornerRules.toggleSlope(cornerMetadata,cornerSize);
  PacketDistributor.sendToServer(new com.vandorlabs.neoforge.glass.CornerGlassGeometryPayload(menu.tile.getBlockPos(),menu.containerId,cornerSize,(cornerMetadata&4)!=0,(cornerMetadata&8)!=0));
  rebuild(false);
 }
 private void option(DialogControl c){Button button=NativeDialogWidgets.button(c,ignored->action(c.id,1));buttons.put(c.id,button);addRenderableWidget(button);}
 private void option(int id,int x,int y,int width,int height,String text,boolean enabled){Button b=(id>=GlassDialog.FIRST_PAGE&&id<GlassDialog.FIRST_PAGE+GlassDialog.PAGE_COUNT)?new com.vandorlabs.neoforge.client.NativeDialogTabButton(x,y,width,height,Component.literal(text),ignored->action(id,1)):com.vandorlabs.neoforge.client.NativeDialogButton.builder(Component.literal(text),ignored->action(id,1)).bounds(x,y,width,height).build();b.active=enabled;buttons.put(id,b);addRenderableWidget(b);}
 private int selected(){return state.page==0?vehicleDisplay!=0?vehicleDisplay:state.material<0?PortholeDialog.shadeChoice(state.shade):state.material:state.page==1?draft.front:state.page==2?draft.interior:draft.exterior;}
 private boolean showNavigation(){return NativeGlassDisplay.isFlat(menu.tile.getBlockState())&&vehicleDisplay==NativeGlassNavigation.CHOICE;}
 static void addInstruments(NativeMaterialPicker picker){
  NativeGlassNavigationField.addChoice(picker);
  for(var instrument:com.vandorlabs.screen.VehicleInstrument.values())if(NativeGlassDisplay.sanitize(instrument.choice)!=0)
   picker.specialMaterial(instrument.choice,instrument.label,"Vehicle Status","vandorlabs:glass-palette/"+GlassTextures.IDS[0]);
 }
 private NativeMaterialPicker createPicker(int page){
  if(page>0)return new NativeMaterialPicker(selected(),page==1?choice->NativeWallEntity.validFrame(choice)&&NativeWallDialog.surfaceOption(choice):NativeWallDialog::surfaceOption,this::choose).originalArtwork(page==1?"vandorlabs:frame-default/double_frame_metal":"vandorlabs:frame-default/metal_side").sampling(false);
  var result=new NativeMaterialPicker(selected(),choice->{var e=ModernFinishCatalog.option(choice);return e.general()||e.displaySelectable();},this::choose).presentation(NativeDoorAssets::preview).sampling(false);
  for(int shade=0;shade<GlassTextures.IDS.length;shade++)result.specialMaterial(PortholeDialog.shadeChoice(shade),GlassTextures.LABELS[shade],"Glass","vandorlabs:glass-palette/"+GlassTextures.IDS[shade]);if(NativeGlassDisplay.isFlat(menu.tile.getBlockState()))addInstruments(result);return result;
 }
 private void rebuild(boolean center){if(picker!=null)picker.closeInventory();clearWidgets();buttons.clear();
  if(showNavigation()){
   int active=navigationPage?GlassNavigationDialog.TAB:GlassDialog.FIRST_PAGE+state.page;
   for(var tab:GlassNavigationDialog.tabs(panel,GlassDialog.FIRST_PAGE,GlassDialog.FIRST_PAGE+1,active))option(tab);
   if(navigationPage){
    picker=null;
    addRenderableWidget(navigation.create(font,panel));
    option(GlassDialog.done(panel,Component.translatable("gui.done").getString()));
    return;
   }
  }else navigationPage=false;
  if(!showNavigation())for(var c:GlassDialog.tabs(panel,state))option(c);
  if(!state.framePage()){List<com.vandorlabs.ui.DialogControl> body=new ArrayList<>(GlassDialog.body(panel,state).stream().filter(c->c.visible).toList());
   if(diagonalCorner())body.addAll(GlassDialog.corner(panel,cornerSize,(cornerMetadata&4)!=0,(cornerMetadata&8)!=0));
   int lowest=panel.top+154;for(var c:NativeTextureJoinControls.add(body,textureJoin,panel)){option(c);if(!c.tab&&c.id!=GlassDialog.DONE)lowest=Math.max(lowest,c.y);}
   int playbackY=lowest+24;
   if(state.material>=0&&ModernFinishCatalog.option(state.material).playback()!=null){int width=(ProgrammableDialogLayout.CONTROLS_WIDTH+2)/3;String[] modes={"off","static","animated"},speeds={"slow","normal","fast"};for(int i=0;i<3;i++){option(700+i,panel.controlsX+i*width,playbackY,width-2,18,Component.translatable("gui.vandorlabs.selector."+modes[i]).getString(),playback.mode()!=i);option(710+i,panel.controlsX+i*width,playbackY+24,width-2,18,Component.translatable("gui.vandorlabs.selector."+speeds[i]).getString(),playback.speed()!=i);}}}
  else{option(3003,panel.controlsX,panel.top+54,154,20,"Texture: "+(draft.tile?"Tile":"Fit (Aspect)"),true);option(3008,panel.controlsX,panel.top+78,154,20,state.framed?"Framed":"Bare",true);}
  option(GlassDialog.done(panel,Component.translatable("gui.done").getString()));picker=pickers.computeIfAbsent(state.page,this::createPicker);picker.select(selected(),false);picker.layout(panel.listX,GlassDialog.listY(panel),GlassDialog.listWidth(panel),state.framePage()?Math.max(2,(panel.height-88)/ProgrammableDialogLayout.ROW_HEIGHT):GlassDialog.listRows(panel),center);addRenderableWidget(picker.searchField());

 }
 private void primary(){send.accept(new GlassSettingsPayload(menu.tile.getBlockPos(),menu.containerId,state.size,state.shade,state.tint,state.material,state.layout,state.join,state.framed,playback.mode(),playback.speed()));}
 private void frame(){frames=draft;sendFrames.accept(new GlassFramePayload(menu.tile.getBlockPos(),menu.containerId,frames));}
 private void display(int choice){vehicleDisplay=choice;PacketDistributor.sendToServer(new GlassVehicleDisplayPayload(menu.tile.getBlockPos(),menu.containerId,choice));}
 public void choose(int choice){if(!state.framePage()){if(NativeGlassDisplay.isFlat(menu.tile.getBlockState())&&NativeGlassDisplay.sanitize(choice)!=0){display(choice);rebuild(false);return;}int shade=PortholeDialog.choiceShade(choice);if(shade<0&&!ModernFinishCatalog.validChoice(choice))throw new IllegalArgumentException("Invalid Glass choice");if(vehicleDisplay!=0)display(0);state=state.choose(shade<0?choice:SHADE_BASE+shade,SHADE_BASE);primary();}else{if(choice!=-1&&!(state.page==1?NativeWallEntity.validFrame(choice):NativeWallDialog.surfaceOption(choice)))throw new IllegalArgumentException("Invalid Glass frame choice");draft=new FrameSettings(state.page==1?choice:draft.front,state.page==2?choice:draft.interior,state.page==3?choice:draft.exterior,draft.artworkVersion,draft.splitTop,draft.splitBottom,draft.tile,draft.displayFit,draft.split,draft.bare);frame();}rebuild(false);}
 public void action(int id,int direction){if(picker!=null)picker.closeInventory();if(id==GlassNavigationDialog.TAB){navigationPage=true;rebuild(false);return;}navigationPage=false;if(id==CORNER_SIZE||id==CORNER_SLOPE){cornerAction(id,direction);return;}if(GlassDialog.isPage(id)){if(id!=GlassDialog.FIRST_PAGE&&draft==null)draft=frames.editor(false,false,NativeWallDialog.defaultScreen());state=state.action(id,direction);rebuild(true);return;}
  if(id==240){textureJoin=textureJoin.cycleDirection(direction);state=new GlassDialog.State(state.shade,state.tint,state.material,state.layout,textureJoin.direction!=0,state.framed,state.stretch);PacketDistributor.sendToServer(new TextureJoinPayload(menu.tile.getBlockPos(),menu.containerId,textureJoin.direction,textureJoin.parity));rebuild(false);return;}if(id==GlassDialog.DONE){onClose();return;}if(id==3003){draft=new FrameSettings(draft.front,draft.interior,draft.exterior,draft.artworkVersion,draft.splitTop,draft.splitBottom,!draft.tile,draft.displayFit,draft.split,draft.bare);frame();}else if(id==3008){state=state.withFramed(!state.framed);primary();}else if(id>=700&&id<=702){playback=new PanelPlayback(id-700,playback.speed());primary();}else if(id>=710&&id<=712){playback=new PanelPlayback(playback.mode(),id-710);primary();}else{state=state.action(id,direction);primary();}rebuild(false);
 }
 @Override public boolean mouseClicked(double x,double y,int button){if(button==1)for(var e:buttons.entrySet())if((e.getKey()==240||e.getKey()==241||e.getKey()==3003||e.getKey()==3008||e.getKey()==GlassDialog.JOIN||e.getKey()==GlassDialog.TINT||e.getKey()==GlassDialog.TEXTURE_LAYOUT||e.getKey()==CORNER_SIZE||e.getKey()==CORNER_SLOPE)&&e.getValue().active&&e.getValue().isMouseOver(x,y)){action(e.getKey(),-1);return true;}return picker!=null&&picker.click(x,y,button)||super.mouseClicked(x,y,button);}
 @Override public boolean keyPressed(int key,int scan,int modifiers){return picker!=null&&picker.keyPressed(key,scan,modifiers)||super.keyPressed(key,scan,modifiers);}
 @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){return picker!=null&&picker.drag(x,y)||super.mouseDragged(x,y,button,dx,dy);}
 @Override public boolean mouseReleased(double x,double y,int button){if(picker!=null)picker.release();return super.mouseReleased(x,y,button);}
 @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){return picker!=null&&picker.wheel(x,y,vertical)||super.mouseScrolled(x,y,horizontal,vertical);}
 @Override public void renderBackground(GuiGraphics g,int x,int y,float partial){g.fillGradient(0,0,width,height,0xC0101010,0xD0101010);renderBg(g,partial,x,y);}
 @Override protected void renderBg(GuiGraphics g,float partial,int x,int y){com.vandorlabs.neoforge.client.NativeDialogVisuals.panel(g,font,Component.literal(GlassDialog.TITLE),panel.left,panel.top,panel.width,panel.height,com.vandorlabs.ui.DialogStyle.DARK);if(picker!=null)picker.render(g,x,y);if(navigationPage)navigation.label(g,font,panel);}
 @Override protected void renderLabels(GuiGraphics g,int x,int y){}@Override public boolean isPauseScreen(){return false;}
}
