package com.vandorlabs.client;

import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.ui.ScreenNotebook;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.network.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.inventory.GuiContainer;
import java.util.*;

/** Same flat state tabs, picker and playback widgets in every programmable display dialog. */
final class DisplayActivationPane {
    private final GuiContainer host;private final TileEntityAnimatedScreenSelector tile;private final boolean input;
    private HousingTextureList picker;private ProgrammableDialogLayout layout;private int selected=-1;private boolean active;private int pickerState=-1,pickerMode=-1;
    DisplayActivationPane(GuiContainer host,TileEntityAnimatedScreenSelector tile,boolean input){this.host=host;this.tile=tile;this.input=input;}
    boolean active(){return active;}
    void init(ProgrammableDialogLayout layout,List<GuiButton> buttons,int page,int redstonePage){
        this.layout=layout;int mode=tile.activationMode();
        active=mode>0&&page==tile.activationSurfaceSlot();
        if(active&&(selected<0||mode==1&&selected!=0&&selected!=3))selected=mode==1?3:0;
        boolean paired=redstonePage==3, upperFirst=tile.activationSurfaceSlot()==1;
        net.minecraft.util.ResourceLocation registeredId=tile.getBlockType().getRegistryName();
        com.vandorlabs.screen.ScreenFamily family=registeredId==null?null:com.vandorlabs.screen.ScreenFamily.fromId(registeredId.getResourcePath());
        boolean primaryControls=family==null?(upperFirst||input):ScreenNotebook.primaryControls(family);
        int selectedTab=page==10?ScreenNotebook.FRAME:page==11?ScreenNotebook.ARM:
                page==redstonePage?ScreenNotebook.REDSTONE:page==redstonePage-1?ScreenNotebook.SIDES:90+page;
        for(DialogControl c:ScreenNotebook.tabs(layout.shared(),primaryControls,paired,upperFirst,
                tile instanceof com.vandorlabs.tiles.TileEntityDisplayArm,selectedTab,tile.activationSurfaceSlot(),mode,selected).controls()){
            int id=c.id>=ScreenNotebook.STATE?650+c.id-ScreenNotebook.STATE:c.id==ScreenNotebook.FRAME?197:
                    c.id==ScreenNotebook.ARM?199:c.id==ScreenNotebook.SIDES?90+redstonePage-1:
                    c.id==ScreenNotebook.REDSTONE?90+redstonePage:c.id;
            buttons.add(ForgeDialogWidgets.button(new DialogControl(id,c.kind,c.x,c.y,c.width,c.height,c.label,c.enabled)));
        }
        if(page==redstonePage){
            for(GuiButton b:buttons)if(b.id==0)b.visible=false;
            com.vandorlabs.ui.DialogPage receive=ScreenNotebook.receiver(layout.shared(),"",mode,tile.isRedstoneInverted());
            buttons.add(ForgeDialogWidgets.button(receive.control(640)));
            buttons.add(ForgeDialogWidgets.button(receive.control(641)));
        }
        if(!active)return;
        for(GuiButton b:buttons)if(!(b.id>=90&&b.id<=93||b.id==197||b.id==199||b.id>=650&&b.id<=653||b.id==20||b.id==30||b.id==3004))b.visible=false;
        picker=new HousingTextureList(layout.listX,layout.top+54,layout.listWidth,tile.activationTexture(selected),8,null,
            value->HousingTextureList.generalTexture(value)||(input?ScreenTextureList.artwork(value,true):HousingTextureList.displayTexture(value)))
            .visibleRows(layout.rows(true)).keepView(picker).custom(value->save(value,tile.activationPlayback(selected),tile.activationSpeed(selected)));
        if(pickerState!=selected||pickerMode!=mode)picker.revealSelected();
        pickerState=selected;pickerMode=mode;
        boolean sharedRows=tile.activation.texture(selected)<0&&tile.baseSurfaceTexture(tile.activationSurfaceSlot())==TileEntityAnimatedScreenSelector.REDSTONE_SURFACE;
        boolean sizeChoice=buttons.stream().anyMatch(b->b.id==30&&b.visible);
        for(DialogControl c:ScreenNotebook.stateControls(layout.shared(),tile.activationPlayback(selected),
                tile.activationSpeed(selected),sharedRows,tile.activation.texture(selected)>=0,input,sizeChoice).controls())
            if(c.kind!=DialogControl.Kind.LABEL)buttons.add(ForgeDialogWidgets.button(c));
    }
    boolean action(GuiButton button){
        if(button.id>=650&&button.id<=653){selected=button.id-650;return true;}
        if(button.id==641){tile.setRedstoneInverted(!tile.isRedstoneInverted());save(tile.activationMode(),0,tile.activation.texture(0),tile.activation.playback(0),tile.activation.speed(0));return true;}
        if(button.id==640){int mode=GuiOptionCycle.next(tile.activationMode(),3);save(mode,0,tile.activation.texture(0),tile.activation.playback(0),tile.activation.speed(0));if(mode==0)selected=-1;return true;}
        if(button.id==666){save(-1,tile.activationPlayback(selected),tile.activationSpeed(selected));return true;}
        if(button.id>=660&&button.id<=662){save(tile.activation.texture(selected),button.id-660,tile.activationSpeed(selected));return true;}
        if(button.id>=663&&button.id<=665){save(tile.activation.texture(selected),tile.activationPlayback(selected),button.id-663);return true;}
        return false;
    }
    private void save(int texture,int playback,int speed){save(tile.activationMode(),selected,texture,playback,speed);}
    private void save(int mode,int state,int texture,int playback,int speed){com.vandorlabs.tiles.DisplayEditGroups.apply(tile,mode,state,texture,playback,speed,tile.isRedstoneInverted(),target->true);PacketHandler.INSTANCE.sendToServer(new MessageDisplayActivation(tile.getPos(),mode,state,texture,playback,speed,tile.isRedstoneInverted()));}
    void click(int x,int y,int button){if(picker.click(x,y,button)&&picker.picked())save(picker.selected(),tile.activationPlayback(selected),tile.activationSpeed(selected));}
    boolean key(char character,int key){return active&&picker.searchKey(character,key);}
    void wheel(int x,int y,int delta){picker.wheel(x,y,delta);}
    void drag(int y){picker.drag(y);}
    void release(){if(picker!=null)picker.release();}
    void draw(int x,int y){if(!active)return;Gui.drawRect(layout.left+8,layout.top+51,layout.left+layout.width-8,layout.top+120,0xff101012);picker.draw(Minecraft.getMinecraft().fontRenderer,x,y);Minecraft.getMinecraft().fontRenderer.drawString("Displays",layout.controlsX,layout.top+54,0xdae8f0);Minecraft.getMinecraft().fontRenderer.drawString("Speed",layout.controlsX,layout.top+88,0xdae8f0);}
}
