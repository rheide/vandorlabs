package com.vandorlabs.neoforge.screen;
import com.vandorlabs.ui.RedstoneRowsLayout;
import com.vandorlabs.neoforge.client.NativeScreenScreen;
import com.vandorlabs.screen.ScreenFamily;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
/** Actual private title-only widgets for every Source role; no public world acceptance implied. */
@EventBusSubscriber(modid="vandorlabs",value=Dist.CLIENT)
public final class ScreenScreenChecks {
 private static final Map<ScreenFamily,NativeScreenBlock> BLOCKS=new EnumMap<>(ScreenFamily.class);private static BlockEntityType<NativeScreenEntity> TYPE;private static final List<ScreenSettingsPayload> EDITS=new ArrayList<>();private static NativeScreenScreen screen;private static int stage,ticks,checks,frames,initialPlayback,initialLayout;private static String capture;private static boolean captured;private static java.util.concurrent.CompletableFuture<Void> reload;
 private static boolean enabled(){return "true".equals(System.getenv("VANDOR_SCREEN_EDITOR_CHECK"));}
 @EventBusSubscriber(modid="vandorlabs",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)public static final class Registration {@SubscribeEvent public static void register(net.neoforged.neoforge.registries.RegisterEvent event){if(!enabled())return;event.register(Registries.BLOCK,h->{for(var family:ScreenFamily.values()){var block=NativeScreenBlock.create(family,BlockBehaviour.Properties.of(),()->TYPE);BLOCKS.put(family,block);h.register(ResourceLocation.fromNamespaceAndPath("vandorlabs","screen_editor_fixture_"+family.ordinal()),block);}});event.register(Registries.BLOCK_ENTITY_TYPE,h->{TYPE=BlockEntityType.Builder.<NativeScreenEntity>of((p,s)->new NativeScreenEntity(TYPE,p,s,((NativeScreenBlock)s.getBlock()).family(),NativeScreenCatalog.INSTANCE),BLOCKS.values().toArray(net.minecraft.world.level.block.Block[]::new)).build(null);h.register(ResourceLocation.fromNamespaceAndPath("vandorlabs","screen_editor_fixture"),TYPE);});}}
 private static void need(boolean value,String message){checks++;if(!value)throw new AssertionError("Screen editor stage="+stage+": "+message);}
 private static void open(Minecraft mc,ScreenFamily family){open(mc,family,null);}
 private static void open(Minecraft mc,ScreenFamily family,net.minecraft.nbt.CompoundTag saved){var tile=new NativeScreenEntity(TYPE,BlockPos.ZERO,BLOCKS.get(family).defaultBlockState(),family,NativeScreenCatalog.INSTANCE);if(saved!=null)tile.loadWithComponents(saved,RegistryAccess.EMPTY);initialPlayback=tile.screenSettings().scalar().displayMode;initialLayout=tile.screenSettings().surfaceLayout();screen=new NativeScreenScreen(new NativeScreenMenu(null,49,tile),new Inventory(null),Component.literal("Programmable "+family.name()),EDITS::add);screen.init(mc,mc.getWindow().getGuiScaledWidth(),mc.getWindow().getGuiScaledHeight());}
 private static void click(int id,int mouse){var b=screen.button(id);need(b!=null&&b.active,"button "+id);need(screen.mouseClicked(b.getX()+b.getWidth()/2D,b.getY()+10,mouse),"click "+id);}
 static void chooseAction(NativeScreenScreen editor,String label,int id){
  var picker=editor.activePicker();
  picker.searchField().setValue(label);
  int row=picker.rows().indexOf(id);
  need(row>=0&&row<picker.visible(),"reachable material action "+label);
  need(editor.mouseClicked(editor.panel().listX+30,picker.top()+row*22+8,0),"material action click "+label);
 }
 private static void widgets(Minecraft mc){var pair=NativeScreenCatalog.INSTANCE.options().get(0);for(boolean framed:new boolean[]{false,true}){var saved=new net.minecraft.nbt.CompoundTag();saved.putString(com.vandorlabs.persistence.SaveSchema.Screen.SELECTED,framed?pair.framed():pair.bare());saved.putBoolean(com.vandorlabs.persistence.SaveSchema.Screen.FRAMED,!framed);open(mc,ScreenFamily.SCREEN,saved);screen.applyDisplay();need(((NativeScreenDisplayEdit)EDITS.get(EDITS.size()-1).edit()).framed()==(pair.hasPair()?framed:NativeScreenCatalog.INSTANCE.legacyFramed(pair.bare())),"Source canonical artwork determines initial framed choice");}for(var family:ScreenFamily.values()){open(mc,family);need(screen.activePicker()!=null&&screen.button(91)!=null==family.secondary,"role tabs "+family);int count=EDITS.size();click(1+Math.floorMod(initialPlayback-1,3),0);need(((NativeScreenDisplayEdit)EDITS.get(count).edit()).playback()==Math.floorMod(initialPlayback-1,3),"reverse playback "+family);click(92,0);click(32,1);need(((NativeScreenLayoutEdit)EDITS.get(EDITS.size()-1).edit()).layout()==Math.floorMod(initialLayout-1,3),"reverse layout "+family);click(90,0);chooseAction(screen,"Redstone controls",-111);need(screen.page()==5,"rows page "+family);exerciseRows(mc,family);click(580,0);int nativeChoice=family.displayArtwork?NativeScreenCatalog.INSTANCE.screenArtwork(NativeScreenCatalog.INSTANCE.canonicalScreen("engineering_screen")):NativeScreenCatalog.INSTANCE.inputArtwork(NativeScreenCatalog.INSTANCE.defaultInput());var artwork=screen.activePicker();artwork.searchField().setValue(com.vandorlabs.neoforge.ModernFinishCatalog.option(nativeChoice).texture());int selectedIndex=artwork.rows().indexOf(nativeChoice);need(selectedIndex>=0&&selectedIndex<artwork.visible(),"Source native artwork in ordinary picker "+family);need(screen.mouseClicked(screen.panel().listX+30,artwork.top()+selectedIndex*22+8,0),"actual artwork row click "+family);need(EDITS.get(EDITS.size()-2).edit() instanceof NativeScreenSurfaceEdit reset&&reset.choice()==-1&&!screen.getMenu().controls(0).enabled(),"native artwork selection withdraws old Redstone surface "+family);click(93,0);click(com.vandorlabs.ui.ScreenEditorDialog.FRAME_TEXTURE,1);need(((NativeScreenFrameEdit)EDITS.get(EDITS.size()-1).edit()).frames().tile&&screen.button(com.vandorlabs.ui.ScreenEditorDialog.SPLIT_DISPLAY)==null,"frame tiling is independent of split "+family);click(90,0);if(family==ScreenFamily.HALF_INPUT||family==ScreenFamily.HALF_DIAGONAL){need(screen.button(com.vandorlabs.ui.ScreenEditorDialog.DISPLAY_TEXTURE)==null&&screen.button(com.vandorlabs.ui.ScreenEditorDialog.SPLIT_DISPLAY)==null,"compact artwork has no full-display controls "+family);need(screen.button(com.vandorlabs.ui.ScreenEditorDialog.COMPACT_INPUT_SIZE)!=null==(family==ScreenFamily.HALF_INPUT),"shared compact input size control "+family);}else{click(com.vandorlabs.ui.ScreenEditorDialog.DISPLAY_TEXTURE,1);need(((NativeScreenFrameEdit)EDITS.get(EDITS.size()-1).edit()).frames().displayFit,"display fit "+family);}click(94,0);screen.channelField().setValue("31,");int before=EDITS.size();need(!screen.applyDisplay()&&EDITS.size()==before,"invalid channel draft refused");click(0,1);need(screen.channelField().getValue().equals("31,"),"invalid draft survives activation transition");screen.channelField().setValue("31, 32");need(screen.applyDisplay(),"corrected channel draft");click(com.vandorlabs.ui.ScreenNotebook.STATE,0);need(screen.activePicker()!=null&&screen.button(666)!=null,"state tab exposes artwork and inheritance");click(94,0);need(screen.page()==4&&screen.transmission()==null,"unassigned row transmitter stays hidden");}
 open(mc,ScreenFamily.SCREEN);var picker=screen.activePicker();picker.searchField().setValue("a");picker.searchField().setFocused(true);need(screen.keyPressed(69,0,0),"query captures key");int before=picker.scroll();need(screen.mouseScrolled(screen.panel().listX+5,picker.top()+5,0,-1)&&picker.scroll()>before,"picker wheel");int bottom=picker.top()+picker.visible()*22-1;need(screen.mouseClicked(screen.panel().listX+screen.panel().listWidth+2,bottom,0),"scrollbar press");int end=picker.scroll();need(screen.mouseDragged(screen.panel().listX+screen.panel().listWidth+2,picker.top(),0,0,-100)&&picker.scroll()<end,"scrollbar drag");screen.mouseReleased(0,0,0);click(92,0);click(90,0);need(screen.activePicker().searchField().getValue().equals("a"),"tab retains picker query");}
 private static NativeScreenRowEdit rowEdit(){return (NativeScreenRowEdit)EDITS.get(EDITS.size()-1).edit();}
 private static void selectRow(ScreenFamily family,int index){
  var p=screen.panel();
  var layout=RedstoneRowsLayout.standalone(p.left,p.top,p.width,p.height);
  int offset=RedstoneRowsLayout.listOffset(!family.half(0));
  for(int i=0;i<8;i++)screen.mouseScrolled(layout.x+2,layout.listTop(offset)+2,0,1);
  need(screen.mouseClicked(layout.x+3,layout.rowTop(index,offset)+5,0),"actual row list selection");
 }
 private static void exerciseRows(Minecraft mc,ScreenFamily family){
  int capacity=family.standaloneControlRows(0);
  click(RedstoneRowsLayout.ADD,0);
  screen.rowLabel().setValue("Wide row name");
  screen.rowChannels().setValue("31, 32");
  for(int i=1;i<capacity;i++)click(RedstoneRowsLayout.ADD,0);
  need(!screen.button(RedstoneRowsLayout.ADD).active&&rowEdit().rows().size()==capacity,"standalone capacity "+family);
  selectRow(family,0);
  click(RedstoneRowsLayout.DOWN,0);
  need(rowEdit().rows().get(1).label().equals("Wide row name"),"selected row moves down");
  click(RedstoneRowsLayout.UP,0);
  need(rowEdit().rows().get(0).label().equals("Wide row name"),"selected row moves up without losing its draft");
  click(RedstoneRowsLayout.TYPE,1);
  need(rowEdit().rows().get(0).status(),"reverse Toggle selects Channel status");
  click(RedstoneRowsLayout.TYPE,1);
  need(rowEdit().rows().get(0).pulse(),"reverse Channel status selects Pulse");
  click(RedstoneRowsLayout.TYPE,1);
  var slider=rowEdit().rows().get(0);
  need(slider.slider()&&slider.label().length()<=11&&mc.font.width(slider.label())<=50,"slider type with label clamped to character and pixel limits");
  for(int wrap=0;wrap<5;wrap++)click(RedstoneRowsLayout.LOW,1);
  need(rowEdit().rows().get(0).min()==13,"Source low slider wraps within 1..High-2");
  click(RedstoneRowsLayout.HIGH,1);
  need(rowEdit().rows().get(0).max()==15,"Source high slider stays within Low+2..15");
  selectRow(family,1);
  click(RedstoneRowsLayout.DELETE,0);
  need(rowEdit().rows().size()==capacity-1&&rowEdit().rows().get(0).slider(),"Delete removes the selected row only");
 }
 private static void capture(String name){capture=name;captured=false;frames=0;}
 @SubscribeEvent public static void tick(ClientTickEvent.Post event){if(!enabled()||stage==9)return;var mc=Minecraft.getInstance();if(mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen intro){intro.onClose();return;}need(++ticks<2200,"title timeout");if(ticks<80||mc.getOverlay()!=null||!(mc.screen instanceof TitleScreen))return;need(mc.level==null&&mc.getSingleplayerServer()==null,"title-only boundary");if(stage==0){mc.getWindow().setWindowed(1280,720);mc.options.guiScale().set(2);mc.resizeDisplay();stage=1;}else if(stage==1){if(mc.getWindow().getGuiScaledWidth()<600)return;widgets(mc);capture("screen-editor-artwork.png");stage=2;}else if(stage==2&&captured){chooseAction(screen,"Redstone controls",-111);click(RedstoneRowsLayout.ADD,0);capture("screen-editor-rows.png");stage=3;}else if(stage==3&&captured){click(580,0);click(93,0);capture("screen-editor-frame.png");stage=4;}else if(stage==4&&captured){click(94,0);capture("screen-editor-redstone.png");stage=5;}else if(stage==5&&captured){screen.channelField().setValue("31,");screen.init(mc,400,260);if(screen.transmission()!=null)for(var widget:screen.transmission().controls())need(widget.getX()>=screen.panel().left&&widget.getX()+widget.getWidth()<=screen.panel().left+screen.panel().width&&widget.getY()+widget.getHeight()<screen.panel().doneY,"small-screen transmission bounds");for(int id:new int[]{0,653}){var widget=screen.button(id);need(widget.getY()+widget.getHeight()<screen.panel().doneY,"small-screen activation bounds");}need(screen.channelField().getValue().equals("31,"),"resize retains invalid channel draft");click(93,0);for(int id:new int[]{com.vandorlabs.ui.ScreenEditorDialog.FRAME_TEXTURE,com.vandorlabs.ui.ScreenEditorDialog.FRAME_FRONT}){var widget=screen.button(id);need(widget.getY()+widget.getHeight()<screen.panel().doneY,"small-screen frame bounds");}click(90,0);for(int id:new int[]{1,2,3,10,11,12,com.vandorlabs.ui.ScreenEditorDialog.DISPLAY_TEXTURE,com.vandorlabs.ui.ScreenEditorDialog.SPLIT_DISPLAY}){var widget=screen.button(id);need(widget.getY()+widget.getHeight()<screen.panel().doneY,"small-screen artwork bounds");}chooseAction(screen,"Redstone controls",-111);for(int i=1;i<8;i++)click(RedstoneRowsLayout.ADD,0);need(!screen.button(RedstoneRowsLayout.ADD).active&&screen.rowLabel()!=null,"small-screen rows keep one selected editor at capacity");screen.mouseScrolled(screen.panel().left+40,screen.panel().top+100,0,-3);click(580,0);click(94,0);reload=mc.reloadResourcePacks();stage=6;}else if(stage==6&&reload.isDone()){reload.join();need(screen.channelField().getValue().equals("31,"),"reload retains draft");capture("screen-editor-reloaded.png");stage=7;}else if(stage==7&&captured){need(EDITS.stream().filter(p->p.edit() instanceof NativeScreenDisplayEdit).allMatch(p->{var e=(NativeScreenDisplayEdit)p.edit();return NativeScreenCatalog.INSTANCE.validScreen(e.screen())&&NativeScreenCatalog.INSTANCE.validInput(e.input())&&NativeScreenCatalog.INSTANCE.validInput(e.secondary());}),"all selector commands canonicalize saved legacy artwork names");need(EDITS.stream().allMatch(p->p.window()==49&&p.pos().equals(BlockPos.ZERO)),"exact owner/window for every draft");System.out.println("[vandorlabs][screen-editor] title PASS checks="+checks+" commands="+EDITS.size()+" roles=7");stage=9;mc.stop();}}
 @SubscribeEvent public static void draw(ScreenEvent.Render.Post event){if(!enabled()||screen==null||!(event.getScreen() instanceof TitleScreen)||Minecraft.getInstance().getOverlay()!=null)return;var g=event.getGuiGraphics();g.flush();g.pose().pushPose();try{g.pose().translate(0,0,300);g.fill(0,0,Minecraft.getInstance().getWindow().getGuiScaledWidth(),Minecraft.getInstance().getWindow().getGuiScaledHeight(),0xFF101012);screen.render(g,0,0,0);g.flush();}finally{g.pose().popPose();}}
 @SubscribeEvent public static void frame(RenderFrameEvent.Post event){if(!enabled()||capture==null||++frames<6)return;String name=capture;capture=null;var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),ignored->captured=true);}
}
