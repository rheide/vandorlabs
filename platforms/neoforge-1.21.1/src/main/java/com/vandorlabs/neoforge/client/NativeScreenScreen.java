package com.vandorlabs.neoforge.client;
import com.vandorlabs.neoforge.screen.*;
import com.vandorlabs.display.AlignifierMotion;
import com.vandorlabs.display.DisplayArmSettings;
import net.minecraft.core.Direction;
import com.vandorlabs.neoforge.seating.NativeCockpitSurfaceEdit;
import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.persistence.FrameSettings;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.screen.ScreenFamily;
import com.vandorlabs.ui.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
/** Dedicated standalone editor. All publication goes through bounded, current-menu commands. */
public final class NativeScreenScreen extends AbstractContainerScreen<NativeScreenMenu> {
 private static final int ARM_PAGE=11,ARM_TAB=95;
 private DialogPage armPage;
 private final Set<Integer> invalidArmFields=new HashSet<>();
 private DialogPage playbackPage;
 private boolean displayBottom;
 private void bind(DialogControl c){
  int actionId=playbackPage!=null&&page==0&&c.id==3004?3006:c.id;
  Button button=NativeDialogWidgets.button(c,ignored->action(actionId,1));buttons.put(actionId,button);addRenderableWidget(button);
 }
 private NativeDisplayArmData arm;
 private Direction armFacing;
 private final Consumer<ScreenSettingsPayload> send;private final ScreenFamily family;private final NativeScreenCatalog catalog=NativeScreenCatalog.INSTANCE;private final Map<Integer,Button> buttons=new LinkedHashMap<>();
 private final Map<Integer,NativeMaterialPicker> pickers=new HashMap<>();private ProgrammableDialogLayout panel;private NativeMaterialPicker picker;private NativeInlineTransmissionWidget transmission;private EditBox channels,titleField,rowLabel,rowChannels;
 private RedstoneRowsLayout rowLayout;
 private int rowSelectionSlot=-1,rowListOffset;
 private boolean rowHeader;
 private int page,slot,selectedRow,rowOffset;private String screen,input,secondary,channelDraft;private boolean enabled,inverted,framed,small;private int playback,speed,housing,layout,activationMode,activationState,activationTexture,activationPlayback,activationSpeed;private FrameSettings frames;private final int[] surfaces=new int[2];private final boolean[] rowsEnabled;private final List<List<NativeScreenRowEdit.Row>> rows;private final String[] titles;private NativeCockpitSurfaceEdit[] cockpitSettings;
 private static boolean clientThread(){return net.minecraft.client.Minecraft.getInstance().isSameThread();}
 public NativeScreenScreen(NativeScreenMenu menu,Inventory inventory,Component title){this(menu,inventory,title,payload->PacketDistributor.sendToServer(payload));}
 public NativeScreenScreen(NativeScreenMenu menu,Inventory inventory,Component title,Consumer<ScreenSettingsPayload> sender){super(menu,inventory,title);send=Objects.requireNonNull(sender);NativeScreenRenderGroups.bind();NativeScreenChipGroups.bindClientThread(NativeScreenScreen::clientThread);family=menu.cockpit()?ScreenFamily.HALF_CONSOLE:menu.tile.family();
  rowsEnabled=new boolean[menu.controlSlots()];titles=new String[menu.controlSlots()];rows=new ArrayList<>(menu.controlSlots());
  if(menu.cockpit()){
   cockpitSettings=new NativeCockpitSurfaceEdit[menu.controlSlots()];
   for(int at=0;at<cockpitSettings.length;at++)cockpitSettings[at]=menu.cockpitTouch().settings(at);
   slot=menu.initialSlot();page=5;readRows();return;
  }
  if(menu.tile.displayArm()){arm=menu.tile.arm();armFacing=menu.tile.displayFacing();}
  var settings=menu.tile.screenSettings();var scalar=settings.scalar();screen=catalog.canonicalScreen(scalar.selectedScreen);input=catalog.canonicalInput(scalar.inputPanel);secondary=catalog.canonicalInput(scalar.secondaryInputPanel);enabled=scalar.redstoneEnabled;inverted=settings.inverted();framed=scalar.framed;small=scalar.smallInput;playback=scalar.displayMode;speed=scalar.animationSpeedIndex;housing=settings.housing().mainTexture;layout=settings.surfaceLayout();channelDraft=settings.channels().isEmpty()?"":settings.channels().toString();if(family.displayArtwork){var option=screenOption();if(option!=null)framed=option.hasPair()?catalog.canonicalScreen(screen).equals(option.framed()):catalog.legacyFramed(screen);}frames=menu.tile.visual().frames().editor(false,true,com.vandorlabs.neoforge.shape.NativeWallDialog.defaultScreen());surfaces[0]=settings.primarySurface();surfaces[1]=settings.secondarySurface();readRows();var activation=settings.activation().data();activationMode=Math.max(0,activation.mode);activationState=activationMode==1?3:0;activationTexture=activation.texture(activationState);activationPlayback=activation.playback(activationState);activationSpeed=activation.speed(activationState);}
 private void readRows(){
  for(int side=0;side<menu.controlSlots();side++){
   var controls=menu.controls(side);rowsEnabled[side]=controls.enabled();titles[side]=controls.title();
   var list=new ArrayList<NativeScreenRowEdit.Row>();
   for(var row:controls.rows())list.add(new NativeScreenRowEdit.Row(row.label(),row.channels(),row.slider(),row.pulse(),row.min(),row.max(),row.status()));
   rows.add(list);
  }
 }
 public ProgrammableDialogLayout panel(){return panel;}public Button button(int id){return buttons.get(id);}public EditBox channelField(){return channels;}public NativeMaterialPicker activePicker(){return picker;}public NativeInlineTransmissionWidget transmission(){return transmission;}public int page(){return page;}
 public EditBox rowLabel(){return rowLabel;}
 public EditBox rowChannels(){return rowChannels;}
 private void emit(int op,Object edit){send.accept(new ScreenSettingsPayload(menu.hostPos(),menu.containerId,op,op==ScreenSettingsPayload.ROWS||op==ScreenSettingsPayload.COCKPIT?slot:Math.min(slot,1),edit));}
 private ChannelList parsedChannels(){var parsed=ChannelList.parse(channelDraft);if(channels!=null)channels.setTextColor(parsed==null?0xFF7777:0xE0E0E0);return parsed;}
 public boolean applyDisplay(){var parsed=parsedChannels();if(parsed==null)return false;emit(ScreenSettingsPayload.DISPLAY,new NativeScreenDisplayEdit(screen,enabled,inverted,playback,framed,speed,input,family==ScreenFamily.HALF_CONSOLE?secondary:input,small,housing,parsed));return true;}
 private void option(int id,int x,int y,int width,String text,boolean active){Button button=(id>=90&&id<=ARM_TAB)?new com.vandorlabs.neoforge.client.NativeDialogTabButton(x,y,width,20,Component.literal(text),ignored->action(id,1)):com.vandorlabs.neoforge.client.NativeDialogButton.builder(Component.literal(text),ignored->action(id,1)).bounds(x,y,width,20).build();button.active=active;buttons.put(id,button);addRenderableWidget(button);}
 private EditBox field(int x,int y,int width,String text,int max){var value=new EditBox(font,x,y,width,18,Component.empty());value.setMaxLength(max);value.setValue(text);addRenderableWidget(value);return value;}
 @Override protected void init(){saveDrafts();super.init();panel=new ProgrammableDialogLayout(width,height);imageWidth=panel.width;imageHeight=panel.height;leftPos=panel.left;topPos=panel.top;rebuild(true);}
 private void saveDrafts(){
  if(channels!=null)channelDraft=channels.getValue();
  if(rowLayout!=null)storeRowDraft();
 }
 private boolean storeRowDraft(){
  if(titleField!=null){
   String title=titleField.getValue();
   boolean valid=NativeScreenControls.validTitle(title)&&font.width(title)<=112;
   titleField.setTextColor(valid?0xE0E0E0:0xFF7777);
   if(!valid)return false;
   titles[slot]=title;
  }
  if(rowLabel==null)return true;
  var old=rows.get(slot).get(selectedRow);
  String label=rowLabel.getValue();
  int labelWidth=old.slider()?com.vandorlabs.screen.ScreenControlLayout.SLIDER_LABEL_WIDTH:RedstoneRowsLayout.LABEL_WIDTH;
  boolean validLabel=NativeScreenControls.validLabel(label)&&(label.equals(old.label())||font.width(label)<=labelWidth);
  var bank=ChannelList.parse(rowChannels.getValue());
  rowLabel.setTextColor(validLabel?0xE0E0E0:0xFF7777);
  rowChannels.setTextColor(bank!=null?0xE0E0E0:0xFF7777);
  if(!validLabel||bank==null)return false;
  rows.get(slot).set(selectedRow,new NativeScreenRowEdit.Row(label,bank,old.slider(),old.pulse(),old.min(),old.max(),old.status()));
  return true;
 }
 private void rebuild(boolean center){armPage=null;invalidArmFields.clear();playbackPage=null;if(picker!=null)picker.closeInventory();if(transmission!=null)transmission.hide();clearWidgets();buttons.clear();picker=null;channels=titleField=rowLabel=rowChannels=null;rowLayout=null;transmission=null;
  if(menu.cockpit()){buildCockpit(center);return;}
  if(menu.rowsOnly()){
   page=5;
   {
    int half=(panel.width-28)/2;
    option(592,panel.left+12,panel.top+30,half,"Screen",slot!=0);
    option(593,panel.left+16+half,panel.top+30,half,"Touch panel",slot!=1);
   }
   buildRows();
   bind(ScreenEditorDialog.done(panel));
   return;
  }
  int selected=page==ARM_PAGE?ScreenNotebook.ARM:90+page;
  boolean upperFirst=family==ScreenFamily.HALF_CONSOLE;
  boolean primaryControls=upperFirst||family==ScreenFamily.HALF_INPUT;
  for(var tab:ScreenNotebook.tabs(panel,primaryControls,family.secondary,upperFirst,arm!=null,selected,
      family.activationSlot(),activationMode,activationState).controls())bind(tab);
  if(page==family.activationSlot()&&activationMode>0){buildActivationState(center);bind(ScreenEditorDialog.done(panel));return;}
  if(page==ARM_PAGE)buildArm();else if(page==10)buildInstruments();else if(page==5)buildRows();else if(page==4)buildRedstone();else if(page==3)buildFrames(center);else if(page==6||page==7)buildSurfacePicker(center);else buildArtwork(center);
  bind(ScreenEditorDialog.done(panel));
 }
 private void buildCockpit(boolean center){
  int x=panel.left+12,y=panel.top+30,w=panel.width-24;
  var current=cockpitSettings[slot];
  int tabsWidth=w/3;
  option(594,x,y,w,menu.cockpitTouch().label(slot),menu.controlSlots()>1);
  option(595,x,y+22,tabsWidth-2,"Displays",page!=8);
  option(596,x+tabsWidth,y+22,tabsWidth-2,"Controls",page!=5);
  option(597,x+2*tabsWidth,y+22,w-2*tabsWidth,"Redstone",page!=9);
  if(page==5){
   buildRows();
  }else if(page==8){
   boolean monitor=menu.cockpitTouch().monitor(slot);
   picker=new NativeMaterialPicker(current.artwork(),id->NativeScreenPickerPolicy.selectable(id,!monitor),
       choice->cockpitEdit(choice,current.playback(),current.speed(),current.activation(),current.channels()))
       .specialMaterial(NativeCockpitSurfaceEdit.ORIGINAL,"Original artwork","Screens","vandorlabs:models/cockpits/blank")
       .specialMaterial(NativeCockpitSurfaceEdit.BLACK,"Black","Screens","minecraft:block/black_concrete")
       .specialMaterial(NativeCockpitSurfaceEdit.REDSTONE,"Redstone controls","Screens","minecraft:block/redstone_block");
   picker.layout(panel.listX,y+46,panel.listWidth,Math.max(1,panel.rows(true)-1),center);
   addRenderableWidget(picker.searchField());
   option(1600,panel.controlsX,y+46,154,"Playback "+new String[]{"Off","Static","Animated"}[current.playback()],true);
   option(1601,panel.controlsX,y+68,154,"Speed "+new String[]{"Slow","Normal","Fast"}[current.speed()],true);
  }else{
   channelDraft=current.channels().toString();
   channels=field(x+104,y+47,w-104,channelDraft,ChannelList.MAX_TEXT_LENGTH);
   channels.setResponder(value->{channelDraft=value;parsedChannels();});
   option(1602,x,y+70,w,"Activation "+new String[]{"Always","Redstone On","Redstone Off"}[current.activation()],true);
  }
  option(20,panel.left+panel.width-92,panel.doneY,84,"Done",true);
 }

 private void cockpitEdit(int choice,int playback,int speed,int activation,ChannelList channels){
  var next=new NativeCockpitSurfaceEdit(choice,playback,speed,activation,channels);
  cockpitSettings[slot]=next;
  emit(ScreenSettingsPayload.COCKPIT,next);
  rebuild(false);
 }

 private boolean applyCockpitPage(){
  if(page==5)return applyRows();
  if(page!=9)return true;
  var bank=parsedChannels();
  if(bank==null)return false;
  var old=cockpitSettings[slot];
  var next=new NativeCockpitSurfaceEdit(old.artwork(),old.playback(),old.speed(),old.activation(),bank);
  cockpitSettings[slot]=next;
  emit(ScreenSettingsPayload.COCKPIT,next);
  return true;
 }

 private boolean cockpitAction(int id,int direction){
  var current=cockpitSettings[slot];
  switch(id){
   case 20->{if(applyCockpitPage())onClose();}
   case 594->{
    if(!applyCockpitPage())return true;
    slot=DialogInput.cycle(slot,menu.controlSlots(),direction);rowOffset=0;rebuild(true);
   }
   case 595,596,597->{
    if(!applyCockpitPage())return true;
    page=id==595?8:id==596?5:9;rowOffset=0;rebuild(true);
   }
   case 1600->cockpitEdit(current.artwork(),DialogInput.cycle(current.playback(),3,direction),current.speed(),current.activation(),current.channels());
   case 1601->cockpitEdit(current.artwork(),current.playback(),DialogInput.cycle(current.speed(),3,direction),current.activation(),current.channels());
   case 1602->{
    var bank=parsedChannels();
    if(bank!=null)cockpitEdit(current.artwork(),current.playback(),current.speed(),DialogInput.cycle(current.activation(),3,direction),bank);
   }
   default->{return false;}
  }
  return true;
 }
 private NativeScreenCatalog.Option screenOption(){String current=catalog.canonicalScreen(screen);for(var option:catalog.options())if(current.equals(option.bare())||current.equals(option.framed()))return option;return null;}
 public void chooseArtwork(int choice){boolean inputSide=!(family.displayArtwork&&slot==0);String nativeId=NativeScreenPickerPolicy.nativeId(choice,inputSide);if(nativeId==null){chooseStaticSurface(choice);return;}rowsEnabled[slot]=false;surfaces[slot]=-1;emit(ScreenSettingsPayload.SURFACE,new NativeScreenSurfaceEdit(slot,-1));if(inputSide){if(slot==1&&arm==null)secondary=nativeId;else input=nativeId;}else{screen=nativeId;framed=catalog.framedChoice(choice);}applyDisplay();rebuild(false);}
 private void chooseStaticSurface(int choice){surfaces[slot]=choice;rowsEnabled[slot]=false;emit(ScreenSettingsPayload.SURFACE,new NativeScreenSurfaceEdit(slot,choice));rebuild(false);}
 private NativeMaterialPicker artworkPicker(){
  if(page==2)return new NativeMaterialPicker(housing,NativeScreenPickerPolicy::housing,id->{housing=id;applyDisplay();});
  boolean inputSide=!(family.displayArtwork&&slot==0);
  int selected=surfaces[slot]>=0?surfaces[slot]:inputSide?catalog.inputArtwork(slot==1&&arm==null?secondary:input):catalog.screenArtwork(screen);
  var result=new NativeMaterialPicker(selected,id->NativeScreenPickerPolicy.selectable(id,inputSide),id->{
   if(id==-111){action(111,1);action(112,1);}
   else if(id<0)action(-id,1);
   else chooseArtwork(id);
  }).inventoryChosen(this::chooseStaticSurface);
  result.specialMaterial(-110,"Original artwork","Screens","vandorlabs:blocks/core_flat");
  result.specialMaterial(-111,"Redstone controls","Screens","minecraft:block/redstone_block");
  if(NativeScreenChipInteractions.available(menu.tile,slot)){
   result.specialMaterial(-114,"Chip","Screens","vandorlabs:blocks/core_flat");
   result.specialMaterial(-115,"Navigation","Screens","vandorlabs:blocks/core_flat");
  }
  if(com.vandorlabs.neoforge.vehicle.NativeVehicleStatus.supports(menu.tile.getBlockState()))
   result.specialMaterial(-118,"Vehicle Status…","Vehicle Status","vandorlabs:blocks/core_flat");
  return result;
 }
 private void buildActivationState(boolean center){
  slot=family.activationSlot();
  int chosen=activationTexture>=0?activationTexture:surfaces[slot];
  picker=new NativeMaterialPicker(chosen,ModernFinishCatalog::validChoice,value->{
   activationTexture=value;publishActivation();rebuild(false);
  });
  picker.layout(panel.listX,panel.top+54,panel.listWidth,panel.rows(true),center);
  addRenderableWidget(picker.searchField());
  boolean input=family==ScreenFamily.HALF_CONSOLE||family==ScreenFamily.HALF_INPUT||family==ScreenFamily.HALF_DIAGONAL;
  playbackPage=ScreenNotebook.stateControls(panel,activationPlayback<0?playback:activationPlayback,
   activationSpeed<0?speed:activationSpeed,activationTexture<0&&rowsEnabled[slot],activationTexture>=0,input,family.keyboard);
  for(var c:playbackPage.controls())if(c.kind!=DialogControl.Kind.LABEL)bind(c);
  if(family.keyboard||arm!=null)option(104,panel.controlsX,panel.top+172,154,"Size: "+((arm!=null?arm.small():small)?"Small":"Full"),true);
 }
 private void selectActivationState(int state){
  activationState=state;var data=menu.tile.screenSettings().activation().data();
  activationTexture=data.texture(state);activationPlayback=data.playback(state);activationSpeed=data.speed(state);
  page=family.activationSlot();rebuild(true);
 }
 private void publishActivation(){
  emit(ScreenSettingsPayload.ACTIVATION,new NativeScreenActivationEdit(activationMode,activationState,
   activationTexture,activationPlayback,activationSpeed,inverted));
 }
 private void buildArtwork(boolean center){
  slot=page==1?1:0;
  if(page==0&&frames.split){
   for(var tab:ScreenEditorDialog.splitTabs(panel,displayBottom).controls())bind(tab);
   int selected=displayBottom?frames.splitBottom:frames.splitTop;
   var control=ScreenEditorDialog.splitPicker(panel);
   picker=splitPicker(selected,displayBottom);
   picker.select(selected,false);
   picker.layout(control.x,control.y,control.width,control.height/ProgrammableDialogLayout.ROW_HEIGHT,center);
  }else{
   picker=pickers.computeIfAbsent(page*100,key->artworkPicker());
   picker.layout(panel.listX,panel.top+54,panel.listWidth,panel.rows(true),center);
  }
  addRenderableWidget(picker.searchField());
  if(page==2){
   option(32,panel.controlsX,panel.top+142,154,"Texture: "+com.vandorlabs.render.TextureLayoutMode.label(layout),true);
   return;
  }
  playbackPage=ScreenEditorDialog.playback(panel,playback,speed,ScreenEditorDialog::fallback);
  for(var c:playbackPage.controls())if(c.kind!=DialogControl.Kind.LABEL)bind(c);
  if(page==0){
   for(var c:ScreenEditorDialog.displayFrame(panel,frames.displayFit,frames.split).controls())bind(c);
   if(family.keyboard||arm!=null)option(104,panel.controlsX,panel.top+172,154,"Size: "+((arm!=null?arm.small():small)?"Small":"Full"),true);
  }
 }
 private void buildArm(){
  var pose=arm.pose();
  var mount=menu.tile.getBlockState().getValue(com.vandorlabs.neoforge.screen.NativeDisplayArmBlock.MOUNT);
  armPage=DisplayArmDialog.page(panel,pose,armFacing.getName(),mount.getName());
  for(var c:armPage.controls()){
   if(c.kind!=DialogControl.Kind.BUTTON)continue;
   int actionId=1700+c.id-DisplayArmDialog.SIZE;
   var button=NativeDialogWidgets.button(c,ignored->action(actionId,1));
   buttons.put(actionId,button);addRenderableWidget(button);
  }
  int[] values={pose.right,pose.height,pose.forward,pose.yaw,pose.pitch,pose.roll};
  for(int axis=0;axis<values.length;axis++){
   final int index=axis,limit=DisplayArmDialog.limit(axis);
   var c=armPage.control(DisplayArmDialog.SLIDER+axis);
   var field=addRenderableWidget(NativeDialogWidgets.field(armPage.control(DisplayArmDialog.VALUE+axis),font,4));
   field.setFilter(text->text.matches("-?[0-9]*"));
   var slider=addRenderableWidget(new NativeIntegerSlider(c.x,c.y,c.width,c.height,-limit,limit,values[axis],
    value->Component.literal(DisplayArmDialog.label(index,value)),value->field.setValue(Integer.toString(value))).sourceForge());
   field.setResponder(text->{
    try{
     int value=Integer.parseInt(text);
     if(value<-limit||value>limit)throw new IllegalArgumentException("Arm slider bound");
     invalidArmFields.remove(index);field.setTextColor(0xE0E0E0);slider.displayValue(value);setArmValue(index,value);
    }catch(IllegalArgumentException invalid){invalidArmFields.add(index);field.setTextColor(0xFF7777);}
   });
  }
 }
 private boolean armAction(int id,int direction){
  var pose=arm.pose();
  switch(id){
   case ARM_TAB->{page=ARM_PAGE;rebuild(false);return true;}
   case 104->{submitArm(pose,!arm.small());}
   case 1700->{submitArm(new DisplayArmSettings(!pose.half,pose.input,pose.right,pose.height,pose.forward,pose.yaw,pose.pitch,pose.roll),arm.small());}
   case 1701->{submitArm(new DisplayArmSettings(pose.half,!pose.input,pose.right,pose.height,pose.forward,pose.yaw,pose.pitch,pose.roll),arm.small());}
   case 1702->{armFacing=direction>0?armFacing.getClockWise():armFacing.getCounterClockWise();submitArm(pose,arm.small());}
   case 1703->{var defaults=DisplayArmSettings.DEFAULT;submitArm(new DisplayArmSettings(pose.half,pose.input,defaults.right,defaults.height,defaults.forward,defaults.yaw,defaults.pitch,defaults.roll),arm.small());}
   default->{return false;}
  }
  rebuild(false);return true;
 }
 private void setArmValue(int index,int value){
  var current=arm.pose();
  var pose=new DisplayArmSettings(current.half,current.input,index==0?value:current.right,index==1?value:current.height,
   index==2?value:current.forward,index==3?value:current.yaw,index==4?value:current.pitch,index==5?value:current.roll);
  if(!pose.equals(current))submitArm(pose,arm.small());
 }
 private void submitArm(DisplayArmSettings pose,boolean small){
  arm=new NativeDisplayArmData(pose,small);
  PacketDistributor.sendToServer(new NativeDisplayArmEdit(menu.hostPos(),menu.containerId,armFacing,arm));
 }
 private NativeMaterialPicker splitPicker(int selected,boolean bottom){
  return pickers.computeIfAbsent(bottom?311:310,key->{
   var materials=new NativeMaterialPicker(selected,NativeScreenPickerPolicy::split,choice->chooseSplit(bottom,choice)).sampling(false);
   if(NativeScreenSplitRows.supports(family,arm!=null&&arm.pose().half)){
    materials.textAction(FrameSettings.SPLIT_REDSTONE,ScreenEditorDialog.SPLIT_REDSTONE_LABEL,0xFFABCFE8);
    for(var instrument:com.vandorlabs.screen.VehicleInstrument.values())
     materials.textChoice(instrument.choice,ScreenEditorDialog.halfInstrument(instrument),ScreenEditorDialog.INSTRUMENT_FOLDER,11,0xFFD8D8D8);
   }
   return materials;
  });
 }
 private void buildFrames(boolean center){
  var section=ScreenEditorDialog.frame(panel,frames);
  var control=section.control(ScreenEditorDialog.FRAME_PICKER);
  boolean split=frames.split;
  picker=pickers.computeIfAbsent(split?320:300,key->new NativeMaterialPicker(frames.front,id->{
   var entry=ModernFinishCatalog.option(id);
   return catalog.validFrame(id)&&(split||entry.frame()==null||entry.frame().aspect()<=1.01);
  },choice->{saveFrame(ScreenEditorDialog.front(frames,choice));rebuild(false);}).sampling(false));
  picker.select(frames.front,false);
  picker.layout(control.x,control.y,control.width,control.height/ProgrammableDialogLayout.ROW_HEIGHT,center);
  addRenderableWidget(picker.searchField());
  for(var option:section.controls())if(option.kind!=DialogControl.Kind.PICKER)bind(option);
 }
 private void saveFrame(FrameSettings next){
  frames=next;
  emit(ScreenSettingsPayload.FRAME,new NativeScreenFrameEdit(next));
 }
 private void chooseSplit(boolean bottom,int choice){
  saveFrame(ScreenEditorDialog.split(frames,bottom,choice));
  if(choice==FrameSettings.SPLIT_REDSTONE){
   slot=bottom?NativeScreenSplitRows.BOTTOM:NativeScreenSplitRows.TOP;
   rowOffset=0;page=5;rebuild(false);
  }
 }
 private boolean frameAction(int id){
  if(ScreenEditorDialog.frameAction(id)){
   saveFrame(ScreenEditorDialog.toggleFrame(frames,id,catalog.defaultFrame()));
   rebuild(false);
   return true;
  }
  if(id==ScreenEditorDialog.SPLIT_TOP||id==ScreenEditorDialog.SPLIT_BOTTOM){
   displayBottom=id==ScreenEditorDialog.SPLIT_BOTTOM;
   rebuild(true);
   return true;
  }
  return false;
 }
 private void buildInstruments(){
  int count=0;
  int selected=surfaces[slot];
  for(var instrument:com.vandorlabs.screen.VehicleInstrument.values()){
   int width=(panel.width-30)/2;
   option(3600-instrument.choice,panel.left+12+(count%2)*(width+4),panel.top+57+(count/2)*23,width,instrument.label,selected!=instrument.choice);
   count++;
  }
 }
 private void buildSurfacePicker(boolean center){int value=page==6?activationTexture:surfaces[slot];picker=pickers.computeIfAbsent(page,key->new NativeMaterialPicker(value,ModernFinishCatalog::validChoice,id->{if(page==6){activationTexture=id;emit(ScreenSettingsPayload.ACTIVATION,new NativeScreenActivationEdit(activationMode,activationState,id,activationPlayback,activationSpeed,inverted));}else{surfaces[slot]=id;rowsEnabled[slot]=false;emit(ScreenSettingsPayload.SURFACE,new NativeScreenSurfaceEdit(slot,id));}}).originalArtwork("block/door_inner"));picker.select(value,false);picker.layout(panel.listX,panel.top+54,panel.listWidth,panel.rows(true),center);addRenderableWidget(picker.searchField());option(581,panel.controlsX,panel.top+54,154,"Back",true);}
 private DialogControl receiveLabel;
 private void buildRedstone(){
  var receive=ScreenNotebook.receiver(panel,channelDraft,activationMode,inverted);
  receiveLabel=receive.control(100);
  channels=addRenderableWidget(NativeDialogWidgets.field(receive.control(40),font,ChannelList.MAX_TEXT_LENGTH));
  channels.setResponder(value->{channelDraft=value;parsedChannels();});
  for(int id:new int[]{640,641}){
   int actionId=id==640?0:653;
   var button=NativeDialogWidgets.button(receive.control(id),ignored->action(actionId,1));
   buttons.put(actionId,button);addRenderableWidget(button);
  }
  if(rowsEnabled[0]||rowsEnabled.length>1&&rowsEnabled[1]){
   var anchor=receive.control(198);var settings=menu.tile.transmission();
   transmission=new NativeInlineTransmissionWidget(font,anchor.x,anchor.y,anchor.width,settings.channels(),settings.range(),settings.local(),
    (list,range,local)->emit(ScreenSettingsPayload.TRANSMISSION,new NativeScreenTransmissionEdit(list,range,local)));
   addRenderableWidget(transmission.rangeControl());addRenderableWidget(transmission.localControl());
  }
 }
 private void buildRows(){
  var values=rows.get(slot);
  if(rowSelectionSlot!=slot){
   rowSelectionSlot=slot;
   selectedRow=0;
   rowOffset=0;
  }
  selectedRow=values.isEmpty()?-1:Math.clamp(selectedRow,0,values.size()-1);
  var row=selectedRow<0?null:values.get(selectedRow);
  rowHeader=!menu.rowsOnly()&&!NativeScreenSplitRows.half(slot)&&!family.half(slot);
  rowListOffset=RedstoneRowsLayout.listOffset(rowHeader);
  rowLayout=menu.cockpit()?new RedstoneRowsLayout(panel.left+12,panel.top+78,panel.width-24,panel.height-128)
                          :RedstoneRowsLayout.standalone(panel.left,panel.top,panel.width,panel.height);
  rowOffset=Math.clamp(rowOffset,0,Math.max(0,values.size()-rowLayout.visibleRows(rowListOffset)));
  if(rowHeader){
   var header=rowLayout.header(titles[slot]);
   titleField=addRenderableWidget(NativeDialogWidgets.field(header,font,NativeScreenControls.MAX_TITLE));
  }
  bind(rowLayout.artwork(panel.top+panel.height,menu.rowsOnly()));
  for(var option:rowLayout.controls(values.size(),selectedRow,menu.rowCapacity(slot),rowKind(row),
       row==null?0:row.min(),row==null?0:row.max()).controls()){
   if(option.kind==DialogControl.Kind.BUTTON){
    if(row!=null||option.id<RedstoneRowsLayout.TYPE)bind(option);
   }else if(row!=null){
    boolean label=option.id==RedstoneRowsLayout.LABEL;
    String value=label?row.label():row.channels().isEmpty()?"":row.channels().toString();
    var control=new DialogControl(option.id,option.kind,option.x,option.y,option.width,option.height,value,option.enabled);
    EditBox editor=addRenderableWidget(NativeDialogWidgets.field(control,font,
         label?(row.slider()?NativeScreenControls.SLIDER_LABEL:NativeScreenControls.MAX_LABEL):ChannelList.MAX_TEXT_LENGTH));
    if(label)rowLabel=editor;
    else rowChannels=editor;
   }
  }
 }

 private static int rowKind(NativeScreenRowEdit.Row row){
  return row==null?0:row.status()?3:row.slider()?1:row.pulse()?2:0;
 }

 private boolean applyRows(){return storeRowDraft()&&publishRows();}

 private boolean publishRows(){
  try{
   emit(ScreenSettingsPayload.ROWS,new NativeScreenRowEdit(titles[slot],rows.get(slot)));
   return true;
  }catch(IllegalArgumentException invalid){return false;}
 }

 private boolean rowAction(int id,int direction){
  if(id<RedstoneRowsLayout.ADD||id>RedstoneRowsLayout.HIGH)return false;
  var button=buttons.get(id);
  if(button==null||!button.active||direction<0&&id<RedstoneRowsLayout.TYPE||!storeRowDraft())return true;
  var values=rows.get(slot);
  switch(id){
   case RedstoneRowsLayout.ADD->{
    values.add(new NativeScreenRowEdit.Row(RedstoneRowsLayout.newLabel(values.size()),ChannelList.EMPTY,false,false,5,15));
    selectedRow=values.size()-1;
   }
   case RedstoneRowsLayout.DELETE->{
    values.remove(selectedRow);
    selectedRow=Math.min(selectedRow,values.size()-1);
   }
   case RedstoneRowsLayout.UP,RedstoneRowsLayout.DOWN->{
    int next=selectedRow+(id==RedstoneRowsLayout.UP?-1:1);
    Collections.swap(values,selectedRow,next);
    selectedRow=next;
   }
   case RedstoneRowsLayout.TYPE,RedstoneRowsLayout.LOW,RedstoneRowsLayout.HIGH->{
    var row=values.get(selectedRow);
    int kind=rowKind(row),min=row.min(),max=row.max();
    String label=row.label();
    if(id==RedstoneRowsLayout.TYPE){
     kind=DialogInput.cycle(kind,4,direction);
     if(kind==1)while(label.length()>NativeScreenControls.SLIDER_LABEL||font.width(label)>com.vandorlabs.screen.ScreenControlLayout.SLIDER_LABEL_WIDTH)
      label=label.substring(0,label.length()-1);
    }else if(id==RedstoneRowsLayout.LOW)min=1+DialogInput.cycle(min-1,max-2,direction);
    else max=min+2+DialogInput.cycle(max-min-2,14-min,direction);
    values.set(selectedRow,new NativeScreenRowEdit.Row(label,row.channels(),kind==1,kind==2,min,max,kind==3));
   }
  }
  if(selectedRow>=0)
   rowOffset=Math.clamp(rowOffset,Math.max(0,selectedRow-rowLayout.visibleRows(rowListOffset)+1),selectedRow);
  publishRows();
  rebuild(false);
  return true;
 }

 private boolean rowClicked(double x,double y,int mouse){
  if(rowLayout==null||mouse!=0||x<rowLayout.x||x>=rowLayout.listRight()||y<rowLayout.listTop(rowListOffset)
        ||y>=rowLayout.rowTop(rowLayout.visibleRows(rowListOffset),rowListOffset))return false;
  int selected=rowOffset+((int)y-rowLayout.listTop(rowListOffset))/RedstoneRowsLayout.ROW_HEIGHT;
  if(selected<rows.get(slot).size()&&selected!=selectedRow&&storeRowDraft()){
   selectedRow=selected;
   rebuild(false);
  }
  return true;
 }

 private void renderRows(GuiGraphics graphics){
  var values=rows.get(slot);
  if(titleField!=null)graphics.drawString(font,"Header",titleField.getX(),titleField.getY()-12,0xDAE8F0,false);
  for(int index=rowOffset;index<Math.min(values.size(),rowOffset+rowLayout.visibleRows(rowListOffset));index++){
   int y=rowLayout.rowTop(index-rowOffset,rowListOffset);
   graphics.fill(rowLayout.x,y,rowLayout.listRight(),y+18,index==selectedRow?RedstoneRowsLayout.LIST_SELECTED:RedstoneRowsLayout.LIST_IDLE);
   graphics.drawString(font,font.plainSubstrByWidth(values.get(index).label(),rowLayout.listTextWidth()),rowLayout.x+4,y+5,0xE0ECF5,false);
  }
  if(rowLabel!=null){
   graphics.drawString(font,"Label",rowLayout.right,rowLabel.getY()+5,0xDAE8F0,false);
   graphics.drawString(font,values.get(selectedRow).status()?"Listen":"Targets",rowLayout.right,rowChannels.getY()+5,0xDAE8F0,false);
  }
 }
 public void action(int id,int direction){
  if(rowLayout!=null&&rowAction(id,direction))return;
  saveDrafts();if(menu.cockpit()&&cockpitAction(id,direction))return;
  if(id>=ScreenNotebook.STATE&&id<ScreenNotebook.STATE+4){selectActivationState(id-ScreenNotebook.STATE);return;}
  if(id>=660&&id<=666&&page==family.activationSlot()&&activationMode>0){
   if(id<=662)activationPlayback=id-660;else if(id<=665)activationSpeed=id-663;else activationTexture=-1;
   publishActivation();rebuild(false);return;
  }
  if(page==5&&id>=90&&id<=ARM_TAB){
   if(!applyRows())return;
   if(NativeScreenSplitRows.half(slot))slot=0;
  }
  if(arm!=null&&armAction(id,direction))return;if(frameAction(id))return;if(id>3600&&id<3640){page=slot;chooseStaticSurface(3600-id);return;}if(id>=90&&id<=94){page=id-90;rebuild(true);return;}if(id==20){if(page==5?!applyRows():!applyDisplay())return;if(transmission!=null&&!transmission.flush())return;onClose();return;}switch(id){case 1,2,3 -> playback=id-1; case 10,11,12 -> speed=id-10;case 101->{var option=screenOption();framed=!framed;if(option!=null)screen=framed?option.framed():option.bare();}case 102->playback=DialogInput.cycle(playback,3,direction);case 103->speed=DialogInput.cycle(speed,3,direction);case 104->small=!small;case 32->{layout=DialogInput.cycle(layout,3,direction);emit(ScreenSettingsPayload.LAYOUT,new NativeScreenLayoutEdit(layout));rebuild(false);return;}case 110->{surfaces[slot]=-1;rowsEnabled[slot]=false;emit(ScreenSettingsPayload.SURFACE,new NativeScreenSurfaceEdit(slot,-1));rebuild(false);return;}case 111->{rowsEnabled[slot]=true;emit(ScreenSettingsPayload.SURFACE,new NativeScreenSurfaceEdit(slot,-2));rebuild(false);return;}case 118->{page=10;rebuild(false);return;}case 115->{if(!NativeScreenChipInteractions.available(menu.tile,slot))return;surfaces[slot]=-5;rowsEnabled[slot]=false;emit(ScreenSettingsPayload.SURFACE,new NativeScreenSurfaceEdit(slot,-5));rebuild(false);return;}case 114->{if(!NativeScreenChipInteractions.available(menu.tile,slot))return;surfaces[slot]=-4;rowsEnabled[slot]=false;emit(ScreenSettingsPayload.SURFACE,new NativeScreenSurfaceEdit(slot,-4));rebuild(false);return;}case 112->{rowOffset=0;page=5;rebuild(false);return;}case 113->{page=7;rebuild(false);return;}case 581->{page=page==6?4:slot==1?1:0;rebuild(false);return;}case 654->{page=6;rebuild(false);return;}case 592,593->{if(!applyRows())return;slot=id-592;rowOffset=0;rebuild(false);return;}case 580->{if(!applyRows()||menu.rowsOnly())return;if(NativeScreenSplitRows.half(slot)){page=0;slot=0;}else page=slot==1?1:0;rebuild(false);return;}case 0->activationMode=DialogInput.cycle(activationMode,3,direction);case 650->{activationState=activationMode==1?(activationState==0?3:0):DialogInput.cycle(activationState,4,direction);var data=menu.tile.screenSettings().activation().data();activationTexture=data.texture(activationState);activationPlayback=data.playback(activationState);activationSpeed=data.speed(activationState);}case 651->activationPlayback=DialogInput.cycle(activationPlayback+1,4,direction)-1;case 652->activationSpeed=DialogInput.cycle(activationSpeed+1,4,direction)-1;case 653->inverted=!inverted;default->{return;}}if(page==4){enabled=activationMode>0;emit(ScreenSettingsPayload.ACTIVATION,new NativeScreenActivationEdit(activationMode,activationState,activationTexture,activationPlayback,activationSpeed,inverted));}else applyDisplay();rebuild(false);}
 @Override public boolean mouseClicked(double x,double y,int button){if(transmission!=null&&transmission.mouseClicked(x,y,button))return true;if(rowClicked(x,y,button))return true;if(button==1)for(var entry:buttons.entrySet())if(entry.getValue().active&&entry.getValue().isMouseOver(x,y)){action(entry.getKey(),-1);return true;}return picker!=null&&picker.click(x,y,button)||super.mouseClicked(x,y,button);}
 @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){return NativeIntegerSlider.dragFocused(getFocused(),x,y,button,dx,dy)||picker!=null&&picker.drag(x,y)||super.mouseDragged(x,y,button,dx,dy);}
 @Override public boolean mouseReleased(double x,double y,int button){NativeIntegerSlider.releaseFocused(getFocused(),x,y,button);if(picker!=null)picker.release();return super.mouseReleased(x,y,button);}
 @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){if(rowLayout!=null&&vertical!=0){if(storeRowDraft()){rowOffset=Math.max(0,rowOffset+(vertical<0?1:-1));rebuild(false);}return true;}return picker!=null&&picker.wheel(x,y,vertical)||super.mouseScrolled(x,y,horizontal,vertical);}
 @Override public boolean keyPressed(int key,int scan,int modifiers){if(transmission!=null&&transmission.specialKey(key))return true;if(picker!=null&&picker.keyPressed(key,scan,modifiers))return true;if(key==257||key==335){action(20,1);return true;}return super.keyPressed(key,scan,modifiers);}
 @Override public void renderBackground(GuiGraphics g,int x,int y,float partial){g.fillGradient(0,0,width,height,0xC0101010,0xD0101010);renderBg(g,partial,x,y);}
 @Override protected void renderBg(GuiGraphics g,float partial,int x,int y){com.vandorlabs.neoforge.client.NativeDialogVisuals.panel(g,font,title,panel.left,panel.top,panel.width,panel.height,com.vandorlabs.ui.DialogStyle.PROGRAMMABLE);if(picker!=null)picker.render(g,x,y);
  if(rowLayout!=null)renderRows(g);
  if(armPage!=null)for(var control:armPage.controls()){
   if(control.kind!=DialogControl.Kind.LABEL)continue;
   boolean invalid=control.id==DisplayArmDialog.MOUNT&&!invalidArmFields.isEmpty();
   g.drawString(font,invalid?DisplayArmDialog.ranges():control.label,control.x,control.y,
    invalid?0xFF7777:control.id>=DisplayArmDialog.HINT?0xAFC1CD:0xDAE8F0,false);
  }if(playbackPage!=null)for(var c:playbackPage.controls())if(c.kind==DialogControl.Kind.LABEL)g.drawString(font,c.label,c.x,c.y,0xDAE8F0,false);if(page==9)g.drawString(font,"Receive channels",panel.left+12,panel.top+82,0xDAE8F0,false);if(page==4&&receiveLabel!=null)g.drawString(font,receiveLabel.label,receiveLabel.x,receiveLabel.y,0xDAE8F0,false);}
 @Override protected void renderLabels(GuiGraphics g,int x,int y){}@Override public boolean isPauseScreen(){return false;}
}
