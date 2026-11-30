package com.vandorlabs.client;

import com.vandorlabs.container.ContainerCockpit;
import com.vandorlabs.tiles.TileEntityCockpit;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.CockpitDialogLayout;
import com.vandorlabs.ui.DialogControl;
import net.minecraft.client.gui.*;
import net.minecraft.nbt.NBTTagCompound;
import java.io.IOException;
import java.util.*;

/** One dialog with a separate page for the seat, every surface and every output. */
public final class GuiCockpit extends GuiMaterialPicker {
    private final ContainerCockpit cockpit;
    private final TileEntityCockpit tile;
    private final List<GuiTextField> fields=new ArrayList<>();
    private HousingTextureList textures;
    private ReceiverPane receiverPane;
    private int surfacePage=CockpitDialogLayout.ARTWORK;
    private boolean bottom;
    private RedstoneRowsPane rowsPane;
    @Override protected HousingTextureList materialPicker(){return textures;}
    private int page;
    private boolean redstonePage;
    private final java.util.List<DialogControl> captions=new ArrayList<>();
    private int category(){if(redstonePage)return 5;if(pilotPage())return 3;if(sidePage())return 4;int d=displayIndex();return d<tile.displays.size()?("touch".equals(tile.displays.get(d).role)?1:0):2;}
    private java.util.List<Integer> categoryPages(int category){java.util.List<Integer> values=new ArrayList<>();for(int i=0;i<pages();i++){int old=page;boolean red=redstonePage;page=i;redstonePage=false;if(category()==category&&(controlIndex()<0||!tile.controls.get(controlIndex()).id.contains("/")))values.add(i);page=old;redstonePage=red;}return values;}
    private boolean seating(){return tile.data().seat!=null;}
    private boolean pilotPage(){return seating()&&page==0;}
    private boolean sidePage(){return page==(seating()?1:0);}
    private int displayIndex(){return page-(seating()?1:0)-1;}
    private int controlIndex(){return displayIndex()-tile.displays.size();}
    private int pages(){return (seating()?1:0)+1+tile.displays.size()+tile.controls.size();}
    public GuiCockpit(ContainerCockpit container){super(container);cockpit=container;tile=container.tile;page=0;for(int category=0;category<5;category++){java.util.List<Integer> candidates=categoryPages(category);if(!candidates.isEmpty()){page=candidates.get(0);break;}}xSize=CockpitDialogLayout.WIDTH;ySize=CockpitDialogLayout.HEIGHT;}
    @Override public void initGui(){
        CockpitDialogLayout layout=new CockpitDialogLayout(width,height);xSize=layout.width;ySize=layout.height;super.initGui();buttonList.clear();fields.clear();captions.clear();textures=null;receiverPane=null;rowsPane=null;org.lwjgl.input.Keyboard.enableRepeatEvents(true);
        int selected=category();
        for(DialogControl option:layout.categories(selected,i->i==5||!categoryPages(i).isEmpty(),fontRenderer::getStringWidth).controls()) widget(option);
        java.util.List<Integer> children=categoryPages(selected);int[] ids=new int[children.size()];String[] captions=new String[ids.length];
        for(int i=0;i<children.size();i++){int child=children.get(i),display=child-(seating()?1:0)-1,control=display-tile.displays.size();String caption=display>=0&&display<tile.displays.size()?tile.displays.get(display).id:control>=0?tile.controls.get(control).id:"";ids[i]=child;captions[i]=caption.replace("screen_","").replace("touch_","").replace("throttle_","");}
        for(DialogControl option:layout.children(ids,captions,page).controls())widget(option);
        widget(layout.done());
        int d=displayIndex(),c=controlIndex(),x=guiLeft+12,y=guiTop+76,w=xSize-24;
        if(redstonePage){for(DialogControl option:layout.redstone().controls())widget(option);
        }else if(pilotPage()){
            String[] banks=new String[4];banks[0]=ChannelFields.text(tile.getRedstoneChannels());
            for(int i=0;i<3;i++)banks[i+1]=ChannelFields.text(tile.modeChannels(i));
            for(DialogControl option:layout.pilot(tile.isTaxiMode(),tile.getRedstoneMode(),banks).controls()){
                if(option.id==11)buttonList.add(new RedstoneActivationButton(option.id,option.x,option.y,option.width,tile.getRedstoneMode()));
                else if(option.kind==DialogControl.Kind.FIELD)text(option.id,option.x,option.y,option.width,option.label);
                else widget(option);
            }
        }else if(sidePage()){
            for(DialogControl option:layout.casing(tile.design().equals("cockpit"),tile.throttleCount(),
                    tile.design().equals("chair_siderests"),tile.getHeight()*2,true).controls()){
                if(option.kind==DialogControl.Kind.PICKER){
                    int count=Math.max(2,option.height/HousingTextureList.ROW_HEIGHT);
                    textures=new HousingTextureList(option.x,option.y,option.width,tile.sideTexture(),8).visibleRows(count);
                }else widget(option);
            }
        }else if(d<tile.displays.size()){
            TileEntityCockpit.Display screen=tile.displays.get(d);boolean touch="touch".equals(screen.role);
            for(DialogControl option:layout.surfaceTabs(surfacePage).controls())widget(option);
            if(!screen.split)bottom=false;
            if(surfacePage==CockpitDialogLayout.ROWS){
                net.minecraft.nbt.NBTTagList values=new net.minecraft.nbt.NBTTagList();
                for(int row=0;row<screen.count(bottom);row++)values.appendTag(tile.control(screen.id+"/"+((bottom?3:0)+row)).write());
                rowsPane=new RedstoneRowsPane(fontRenderer,screen.panelCapacity(),values,rows->applyRows(d,rows));
                rowsPane.layout(x,guiTop+98,w,ySize-124,buttonList);
            }else if(surfacePage==CockpitDialogLayout.RECEIVE){
                receiverPane=new ReceiverPane(fontRenderer,layout.receive(screen.activation()),screen.receiveChannels(),screen.activation());
                buttonList.add(receiverPane.button());
            }else if(CockpitDialogLayout.isArtworkPage(surfacePage)){
                boolean input=CockpitDialogLayout.inputArtwork(surfacePage,touch);
                for(DialogControl option:layout.artwork(!touch,screen.split,bottom,screen.animated,new String[]{"Slow","Normal","Fast"}[screen.speed]).controls()){
                    if(option.kind==DialogControl.Kind.PICKER){
                        int count=Math.max(2,option.height/HousingTextureList.ROW_HEIGHT);
                        textures=new HousingTextureList(option.x,option.y,option.width,screen.choice(bottom),count,null,
                                value->HousingTextureList.generalTexture(value)||ScreenTextureList.artwork(value,input)).visibleRows(count).custom(this::choose);
                        if(screen.split)textures.redstoneHalf(this::redstone).vehicleHalf(this::choose);
                        else textures.redstone(this::redstone).vehicle(this::choose);
                        if(surfacePage==CockpitDialogLayout.CONTROLS&&!ScreenTextureList.artwork(screen.choice(bottom),true))
                            textures.focusCategory(CockpitDialogLayout.CONTROL_ARTWORK_CATEGORY);
                    }else widget(option);
                }
            }
        }else{
            TileEntityCockpit.Control control=tile.controls.get(c);
            if(control.isThrottle()||control.isArmrest()){
                com.vandorlabs.ui.DialogPage output=control.isArmrest()
                    ?layout.armrest(control.label,ChannelFields.text(control.channels),control.kind,control.min,control.max,control.level,true)
                    :layout.throttle(control.label,ChannelFields.text(control.channels),control.min,control.max,
                        new String[]{"Off","Low","Medium","High"}[control.step()]+": "+control.level+"  (operate)",true);
                for(DialogControl option:output.controls()){
                    if(option.kind==DialogControl.Kind.FIELD)text(option.id,option.x,option.y,option.width,option.label);
                    else widget(option);
                }
            }else{
                text(0,x,y+12,w,control.label);text(1,x,y+52,w,ChannelFields.text(control.channels));
                buttonList.add(new CockpitButton(40,x,y+84,w,20,"Control: "+new String[]{"Toggle","Slider","Pulse (1 second)","Channel status"}[control.kind]));
                buttonList.add(new CockpitButton(41,x,y+106,w,20,"Output: "+control.level+"  (operate)"));
            }
        }
    }
    private void widget(DialogControl option){
        if(option.kind==DialogControl.Kind.LABEL){captions.add(option);return;}
        GuiButton button=option.tab?new DialogTabButton(option.id,option.x,option.y,option.width,option.height,
                fontRenderer.trimStringToWidth(option.label,option.width-5)):
                new CockpitButton(option.id,option.x,option.y,option.width,option.height,option.label);
        button.enabled=option.enabled;buttonList.add(button);
    }
    int inlineTransmitterSelector(){return 0;}
    private void text(int id,int x,int y,int width,String value){GuiTextField field=new GuiTextField(id,fontRenderer,x,y,width,18);field.setMaxStringLength(id==0?128:256);field.setText(value);fields.add(field);}
    private void packet(int op,NBTTagCompound values){com.vandorlabs.network.PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageCockpit(inventorySlots.windowId,op,values));}
    private void redstone(){choose(com.vandorlabs.tiles.TileEntityAnimatedScreenSelector.REDSTONE_SURFACE);surfacePage=CockpitDialogLayout.ROWS;initGui();}
    private void applyRows(int display,net.minecraft.nbt.NBTTagList rows){if(!tile.configureRows(display,rows,bottom))return;NBTTagCompound tag=new NBTTagCompound();tag.setBoolean("Bottom",bottom);tag.setInteger("RedstoneDisplay",display);tag.setTag("Rows",rows);packet(0,tag);}
    private void choose(int value){if(sidePage())tile.setSideTexture(value);else tile.displays.get(displayIndex()).setChoice(bottom,value);save();}
    private void save(){
        if(rowsPane!=null||redstonePage)return;
        int d=displayIndex(),c=controlIndex();NBTTagCompound tag;
        if(pilotPage()){if(fields.size()!=4)return;for(GuiTextField f:fields)if(ChannelList.parse(f.getText())==null){f.setTextColor(0xff7777);return;}tag=new NBTTagCompound();tag.setBoolean("Pilot",true);tag.setString("Channels",fields.get(0).getText());tag.setBoolean("Taxi",tile.isTaxiMode());tag.setInteger("Trigger",tile.getRedstoneMode());for(int i=0;i<3;i++)tag.setString("Mode"+i,fields.get(i+1).getText());
        }else if(sidePage()){
            tag=new NBTTagCompound();tag.setInteger("SideTexture",tile.sideTexture());if(tile.design().equals("cockpit"))tag.setInteger("ThrottleCount",tile.throttleCount());if(tile.design().equals("chair_siderests"))tag.setInteger("Height",tile.getHeight());
        }else if(d<tile.displays.size()){
            TileEntityCockpit.Display screen=tile.displays.get(d);if(receiverPane!=null){ChannelList channels=receiverPane.channels();if(channels==null)return;screen.receiver(channels,screen.activation());}
            tag=screen.write();tag.setInteger("Display",d);
        }else{
            if(ChannelList.parse(fields.get(1).getText())==null){fields.get(1).setTextColor(0xff7777);return;}
            TileEntityCockpit.Control control=tile.controls.get(c);tag=new NBTTagCompound();tag.setInteger("Control",c);tag.setString("Label",fields.get(0).getText());tag.setString("Channels",fields.get(1).getText());tag.setInteger("Kind",control.kind);if(control.isThrottle()||control.isArmrest()){tag.setInteger("Min",control.min);tag.setInteger("Max",control.max);}
        }
        for(GuiTextField f:fields)f.setTextColor(0xe0e0e0);packet(0,tag);
    }
    @Override protected void actionPerformed(GuiButton button){
        if(button.id>=400&&button.id<=400+CockpitDialogLayout.CONTROLS){save();surfacePage=button.id-400;initGui();return;}
        if(button.id>=200&&button.id<206){save();surfacePage=CockpitDialogLayout.ARTWORK;bottom=false;int category=button.id-200;redstonePage=category==5;if(!redstonePage){java.util.List<Integer> children=categoryPages(category);if(!children.isEmpty())page=children.get(0);}initGui();return;}
        if(button.id>=300&&button.id<400){save();surfacePage=CockpitDialogLayout.ARTWORK;bottom=false;redstonePage=false;page=button.id-300;initGui();return;}
        if(rowsPane!=null&&rowsPane.action(button))return;
        if(button.id==90)return;
        if(button.id==2){save();mc.player.closeScreen();return;}
        if(button.id==0 || button.id==1){save();page=Math.floorMod(page+(button.id==0?-1:1)*GuiOptionCycle.direction(),pages());initGui();return;}
        int d=displayIndex(),c=controlIndex();
        if(button.id==10)tile.setTaxiMode(!tile.isTaxiMode());
        else if(button.id==11)tile.configure(GuiOptionCycle.next(tile.getRedstoneMode(),3),tile.getHeight(),mc.world);
        else if(button.id==12)tile.setHeight(GuiOptionCycle.next(tile.getHeight(),4));
        else if(button.id==13)tile.setThrottleCount(GuiOptionCycle.next(tile.throttleCount(),1,2));
        else if(button.id>=20 && button.id<=22){NBTTagCompound tag=new NBTTagCompound();tag.setInteger("Mode",button.id-20);packet(2,tag);return;}
        else if(button.id==30)tile.displays.get(d).animated=!tile.displays.get(d).animated;
        else if(button.id==31)tile.displays.get(d).speed=GuiOptionCycle.next(tile.displays.get(d).speed,3);
        else if(button.id==32){TileEntityCockpit.Display display=tile.displays.get(d);ChannelList channels=receiverPane.channels();if(channels==null)return;display.receiver(channels,GuiOptionCycle.next(display.activation(),3));}
        else if(button.id==33)tile.displays.get(d).setChoice(bottom,-1);
        else if(button.id==35){tile.displays.get(d).split=!tile.displays.get(d).split;bottom=false;}
        else if(button.id==36){bottom=!bottom;initGui();return;}
        else if(button.id==34)tile.setSideTexture(-1);
        else if(button.id==40)tile.controls.get(c).kind=GuiOptionCycle.next(tile.controls.get(c).kind,tile.controls.get(c).id.contains("/")?4:3);
        else if(button.id==42){TileEntityCockpit.Control value=tile.controls.get(c);value.min=GuiOptionCycle.next(value.min,value.isArmrest()?0:1,value.max-2);}
        else if(button.id==43){TileEntityCockpit.Control value=tile.controls.get(c);value.max=GuiOptionCycle.next(value.max,value.min+2,15);}
        else if(button.id==41){NBTTagCompound tag=new NBTTagCompound();tag.setInteger("Control",c);tag.setDouble("Column",tile.controls.get(c).nextColumn());packet(1,tag);return;}
        save();initGui();
    }
    @Override protected void keyTyped(char ch,int key)throws IOException{
        if(textures!=null&&textures.searchKey(ch,key)||rowsPane!=null&&rowsPane.keyTyped(ch,key))return;
        boolean consumed=receiverPane!=null&&receiverPane.keyTyped(ch,key);
        for(GuiTextField field:fields)consumed|=field.textboxKeyTyped(ch,key);
        if(consumed)save();else super.keyTyped(ch,key);
    }
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,0,1,10,11,12,13,30,31,32,35,36,40,42,43,604,605,606))return;if(rowsPane!=null)rowsPane.mouseClicked(x,y,button);if(receiverPane!=null)receiverPane.mouseClicked(x,y,button);for(GuiTextField f:fields)if(f.getVisible())f.mouseClicked(x,y,button);HousingTextureList clickedTextures=textures;if(clickedTextures!=null && clickedTextures.click(x,y,button)){if(textures==clickedTextures && clickedTextures.picked())choose(clickedTextures.selected());return;}super.mouseClicked(x,y,button);}
    @Override public void updateScreen(){if(rowsPane!=null)rowsPane.update();if(receiverPane!=null)receiverPane.field().updateCursorCounter();for(GuiTextField f:fields)f.updateCursorCounter();}
    @Override public void onGuiClosed(){org.lwjgl.input.Keyboard.enableRepeatEvents(false);super.onGuiClosed();}
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff19232c);drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+28,0xff304858);DialogHeader.logo(guiLeft,guiTop,xSize,28);}
    @Override protected void drawGuiContainerForegroundLayer(int x,int y){}
    @Override public void drawScreen(int x,int y,float partial){drawDefaultBackground();super.drawScreen(x,y,partial);int d=displayIndex(),c=controlIndex();String title=tile.getBlockType().getLocalizedName();drawCenteredString(fontRenderer,fontRenderer.trimStringToWidth(title,xSize-128),guiLeft+xSize/2-10,guiTop+12,0xffffff);
        net.minecraft.client.renderer.GlStateManager.disableLighting();net.minecraft.client.renderer.GlStateManager.disableDepth();net.minecraft.client.renderer.GlStateManager.color(1,1,1,1);
        if(textures!=null)textures.draw(fontRenderer,x,y);for(GuiTextField f:fields)f.drawTextBox();if(receiverPane!=null)receiverPane.draw();if(rowsPane!=null)rowsPane.draw();
        for(DialogControl option:captions)fontRenderer.drawString(option.label,option.x,option.y,0xdae8f0);
        if(!redstonePage&&!pilotPage()&&!sidePage()&&d>=tile.displays.size()&&!tile.controls.get(c).isThrottle()&&!tile.controls.get(c).isArmrest()){
            fontRenderer.drawString("Label",guiLeft+12,guiTop+76,0xffffff);
            fontRenderer.drawString("Target channels (blank = shared defaults)",guiLeft+12,guiTop+116,0xffffff);
        }

    }
    /** A solid panel button has no vanilla 256-pixel atlas width limit. */
    private static final class CockpitButton extends GuiButton {
        CockpitButton(int id,int x,int y,int width,int height,String label){super(id,x,y,width,height,label);}
        @Override public void drawButton(net.minecraft.client.Minecraft mc,int mx,int my,float partial){
            if(!visible)return;hovered=mx>=x&&my>=y&&mx<x+width&&my<y+height;
            net.minecraft.client.renderer.GlStateManager.disableLighting();net.minecraft.client.renderer.GlStateManager.color(1,1,1,1);
            drawRect(x,y,x+width,y+height,CockpitDialogLayout.buttonOutline(enabled&&hovered));
            drawRect(x+1,y+1,x+width-1,y+height-1,CockpitDialogLayout.buttonBody(enabled&&hovered));
            drawCenteredString(mc.fontRenderer,mc.fontRenderer.trimStringToWidth(displayString,width-8),x+width/2,y+(height-8)/2,CockpitDialogLayout.buttonText(enabled));
        }
    }
    @Override public void handleMouseInput()throws IOException{super.handleMouseInput();if(rowsPane!=null)rowsPane.wheel(org.lwjgl.input.Mouse.getEventDWheel());}
    @Override public boolean doesGuiPauseGame(){return false;}
}
