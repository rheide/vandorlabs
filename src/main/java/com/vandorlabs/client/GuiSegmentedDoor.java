package com.vandorlabs.client;

import com.vandorlabs.segmented.*;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.tiles.*;
import com.vandorlabs.network.PacketHandler;
import net.minecraft.client.gui.*;
import java.io.IOException;

/** Shared material lists, activation selector and fixed-size mechanism tabs. */
public final class GuiSegmentedDoor extends GuiMaterialPicker {
    private final SegmentedDoorTile tile;
    private com.vandorlabs.ui.DialogPage resolved;
    private int page=2,ticks,texture,cellTexture;private boolean thisSegment=true;private HousingTextureList textures,glassTextures;private boolean local,opens;
    private GuiTextField channels,tread;private String draft,error="",last="";private SegmentedDoorSettings settings,lastSettings;private ProgrammableDialogLayout layout;
    public GuiSegmentedDoor(SegmentedDoorContainer container){super(container);tile=container.tile;texture=tile.texture;cellTexture=tile.effectiveTexture();ticks=tile.ticksPerSection;local=tile.localRedstone;opens=tile.signalOpens;settings=tile.settings;draft=tile.getRedstoneChannels().toString();xSize=460;ySize=332;}
    @Override protected HousingTextureList materialPicker(){return page==2?textures:page==3?glassTextures:null;}
    @Override public void initGui(){
        if(channels!=null)draft=channels.getText();layout=new ProgrammableDialogLayout(width,height);xSize=layout.width;ySize=layout.height;super.initGui();org.lwjgl.input.Keyboard.enableRepeatEvents(true);buttonList.clear();if(page==0)page=2;if(page==3&&!glassAvailable())page=2;
        com.vandorlabs.persistence.SegmentedDoorData data=new com.vandorlabs.persistence.SegmentedDoorData(settings.direction,settings.straight,
                settings.layout,settings.activation,settings.window,settings.shape,settings.join,settings.glass,settings.position,settings.treadPixels);
        resolved=com.vandorlabs.ui.SegmentedDoorDialog.page(layout.shared(),page,data,gateSelected(),glassAvailable(),local,ticks,draft,ChannelList.parse(draft)!=null);
        channels=null;tread=null;
        for(com.vandorlabs.ui.DialogControl c:resolved.controls()){
            switch(c.kind){
                case FIELD:
                    if(c.id==com.vandorlabs.ui.SegmentedDoorDialog.TREAD){
                        tread=ForgeDialogWidgets.field(c,fontRenderer,2);tread.setValidator(value->value.matches("[0-9]{0,2}"));
                    }else channels=ForgeDialogWidgets.field(c,fontRenderer,ChannelList.MAX_TEXT_LENGTH);
                    break;
                case PICKER:
                    if(page==2){
                        java.util.List<HousingTextureList.Option> options=new java.util.ArrayList<>();
                        options.add(new HousingTextureList.Option(-1,"Dark Segmented Panel",SegmentedArtworkPolicy.CATEGORY,"vandorlabs:blocks/segmented/segmented_panel"));
                        for(int index=0;index<ScreenHousingTextures.IDS.length;index++){
                            if("segmented_door_panel".equals(ScreenHousingTextures.IDS[index]))continue;
                            int choice=ScreenHousingTextures.choiceAt(index);
                            if(SegmentedDoorTile.validTexture(choice))options.add(new HousingTextureList.Option(choice,
                                    HousingTextureList.name(choice),ScreenHousingTextures.menuCategory(choice),ScreenHousingTextures.fullTexture(choice)));
                        }
                        int selected=selectedArtwork();
                        // A remote door can reference a file absent from this client's startup catalog.
                        if(selected>=FilesystemTextures.ID_BASE&&ScreenHousingTextures.localIndex(selected)==0){
                            options.add(new HousingTextureList.Option(selected,"Missing texture",SegmentedArtworkPolicy.CATEGORY,"minecraft:missingno"));
                        }
                        textures=new HousingTextureList(c.x,c.y,c.width,selected,8,options)
                                .visibleRows(c.height/22).keepView(textures).custom(this::selectedTexture);
                    }else glassTextures=HousingTextureList.forGlassMaterials(0,c.x,c.y,c.width,settings.glass.shade,settings.glass.material)
                            .visibleRows(c.height/22).keepView(glassTextures).custom(this::glass);
                    break;
                case LABEL:break;
                default:
                    GuiButton button=ForgeDialogWidgets.button(c);
                    buttonList.add(button);
            }
        }
    }
    private int selectedArtwork(){return thisSegment?cellTexture:texture;}
    private boolean gateSelected(){return SegmentedArtwork.gate(cellTexture)>=0;}
    private boolean glassAvailable(){if(gateSelected())return false;int choice=selectedArtwork();String category=choice<0?"":ScreenHousingTextures.category(choice);return SegmentedArtwork.translucent(choice)||settings.window||"Frame".equals(category)||"Frames".equals(category);}
    private void selectedTexture(int choice){if(!artwork(choice,false))return;if(glassAvailable()&&!settings.window&&!SegmentedArtwork.translucent(selectedArtwork()))settings=new SegmentedDoorSettings(settings.direction,settings.straight,settings.layout,settings.activation,true,2,false,settings.glass,settings.position,settings.treadPixels);apply();initGui();}
    private boolean artwork(int choice,boolean inherit){ChannelList selected=ChannelList.parse(channels==null?draft:channels.getText());if(selected==null){error="Invalid channels";return false;}SegmentedDoorMessage message=new SegmentedDoorMessage(inventorySlots.windowId,0,ticks,local,opens,selected);if(thisSegment||inherit){message.cellTexture(choice,inherit);cellTexture=inherit?texture:choice;}else{message.texture(choice);texture=cellTexture=choice;}PacketHandler.INSTANCE.sendToServer(message);return true;}
    private void update(int direction,boolean straight,int mode,int activation,boolean window,int shape,boolean join,DoorGlassAppearance glass){settings=new SegmentedDoorSettings(direction,straight,mode,activation,window,shape,join,glass,settings.position,settings.treadPixels);apply();initGui();}
    private void apply(){try{ChannelList selected=ChannelList.parse(channels==null?draft:channels.getText());if(selected==null)throw new IllegalArgumentException("Invalid channels");String key=ticks+":"+local+":"+opens+":"+texture+":"+selected;if(!key.equals(last)||!settings.equals(lastSettings)){PacketHandler.INSTANCE.sendToServer(new SegmentedDoorMessage(inventorySlots.windowId,0,ticks,local,opens,selected).partSettings(texture,settings));last=key;lastSettings=settings;}error="";}catch(IllegalArgumentException invalid){error=invalid.getMessage();}}
    private void glass(int choice){int shade=settings.glass.shade,material=choice;if(choice>=HousingTextureList.CANOPY_GLASS_BASE&&choice<HousingTextureList.CANOPY_GLASS_BASE+GlassTextures.IDS.length){shade=choice-HousingTextureList.CANOPY_GLASS_BASE;material=-1;}update(settings.direction,settings.straight,settings.layout,settings.activation,settings.window,settings.shape,settings.join,new DoorGlassAppearance(material,shade,settings.glass.tint,settings.glass.layout));}
    @Override protected void actionPerformed(GuiButton b){
        if(gateSelected()&&b.id>=8&&b.id<=11)return;
        if(b.id>=90){page=b.id-90;if(page==3&&!settings.window&&glassAvailable()&&!SegmentedArtwork.translucent(selectedArtwork())){settings=new SegmentedDoorSettings(settings.direction,settings.straight,settings.layout,settings.activation,true,2,false,settings.glass,settings.position,settings.treadPixels);apply();}initGui();return;}
        if(b.id==17||b.id==18){settings=settings.tread(com.vandorlabs.ramp.ControllerPlatform.stepTreadPixels(settings.treadPixels,(b.id==18)^(GuiOptionCycle.direction()<0)));apply();initGui();return;}
        if(b.id==0){apply();if(error.isEmpty())mc.player.closeScreen();return;}
        if(b.id==1){local=!local;apply();initGui();return;}if(b.id==5){int speed=ticks<=5?2:ticks<=10?1:0;speed=GuiOptionCycle.next(speed,3);ticks=new int[]{20,10,5}[speed];apply();initGui();return;}
        if(b.id==14){settings=new SegmentedDoorSettings(settings.direction,settings.straight,settings.layout,settings.activation,settings.window,settings.shape,settings.join,settings.glass,GuiOptionCycle.next(settings.position,3),settings.treadPixels);apply();initGui();return;}
        int direction=settings.direction,mode=settings.layout,activation=settings.activation,shape=settings.shape;boolean straight=settings.straight,window=settings.window,join=settings.join;DoorGlassAppearance g=settings.glass;
        if(b.id==2)activation=GuiOptionCycle.next(Math.max(0,activation),3);if(b.id==6)direction=GuiOptionCycle.next(direction,4);if(b.id==7)straight=!straight;if(b.id==8)mode=GuiOptionCycle.next(mode,3);if(b.id==9)window=!window;if(b.id==10)shape=GuiOptionCycle.next(shape,4);if(b.id==11)join=!join;if(b.id==12)g=new DoorGlassAppearance(g.material,g.shade,GuiOptionCycle.next(g.tint,4),g.layout);if(b.id==13)g=new DoorGlassAppearance(g.material,g.shade,g.tint,GuiOptionCycle.next(g.layout,3));update(direction,straight,mode,activation,window,shape,join,g);
    }
    @Override protected void drawGuiContainerBackgroundLayer(float p,int x,int y){drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xee18212c);drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+26,0xff304858);DialogHeader.logo(guiLeft,guiTop,xSize,26);}
    @Override protected void drawGuiContainerForegroundLayer(int x,int y){fontRenderer.drawString("Segmented Door",12,10,0xffffff);for(com.vandorlabs.ui.DialogControl c:resolved.controls())if(c.kind==com.vandorlabs.ui.DialogControl.Kind.LABEL){
        if(c.height==9)fontRenderer.drawString(c.label,c.x-guiLeft,c.y-guiTop,0xcbd6e2);
        else fontRenderer.drawSplitString(c.label,c.x-guiLeft,c.y-guiTop,c.width,0x9fb1c5);
    }if(!error.isEmpty())fontRenderer.drawString(fontRenderer.trimStringToWidth(error,xSize-24),12,ySize-90,0xff7777);}
    @Override public void drawScreen(int x,int y,float partial){drawDefaultBackground();super.drawScreen(x,y,partial);DialogOverlay.prepare();if(page==1)channels.drawTextBox();if(page==2&&tread!=null)tread.drawTextBox();HousingTextureList picker=materialPicker();if(picker!=null)picker.draw(fontRenderer,x,y);renderHoveredToolTip(x,y);}
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,1,2,5,6,7,8,9,10,11,12,13,14,17,18))return;HousingTextureList picker=materialPicker();if(picker!=null&&picker.click(x,y,button)){if(picker.picked()){if(page==2){selectedTexture(picker.selected());}else glass(picker.selected());}return;}if(button==0)for(GuiButton option:new java.util.ArrayList<>(buttonList))if(option.mousePressed(mc,x,y)){option.playPressSound(mc.getSoundHandler());actionPerformed(option);return;}super.mouseClicked(x,y,button);if(page==2&&tread!=null)tread.mouseClicked(x,y,button);if(page==1)channels.mouseClicked(x,y,button);}
    @Override protected void keyTyped(char typed,int key)throws IOException{if(page==2&&tread!=null&&tread.textboxKeyTyped(typed,key)){try{int value=Integer.parseInt(tread.getText());if(SegmentedTreads.valid(value)){settings=settings.tread(value);apply();}}catch(NumberFormatException incomplete){}return;}if(page==1&&channels.textboxKeyTyped(typed,key)){for(GuiButton b:buttonList)if(b.id==0)b.enabled=ChannelList.parse(channels.getText())!=null;apply();return;}if(key==1||key==mc.gameSettings.keyBindInventory.getKeyCode())apply();super.keyTyped(typed,key);}
    @Override public void updateScreen(){super.updateScreen();if(channels!=null)channels.updateCursorCounter();if(tread!=null)tread.updateCursorCounter();}
    @Override public void onGuiClosed(){org.lwjgl.input.Keyboard.enableRepeatEvents(false);super.onGuiClosed();}
}
