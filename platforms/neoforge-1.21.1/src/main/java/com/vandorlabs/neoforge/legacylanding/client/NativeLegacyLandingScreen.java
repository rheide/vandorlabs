package com.vandorlabs.neoforge.legacylanding.client;
import com.vandorlabs.neoforge.legacylanding.*;
import com.vandorlabs.neoforge.client.NativeActivationButton;
import com.vandorlabs.neoforge.client.NativeDialogWidgets;
import com.vandorlabs.neoforge.client.NativeIntegerSlider;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogInput;
import com.vandorlabs.ui.LandingGearDialog;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import static com.vandorlabs.ui.LandingGearDialog.*;
/** Source General/Redstone layout and previous-value cycling, with one bounded settings packet. */
public final class NativeLegacyLandingScreen extends AbstractContainerScreen<NativeLegacyLandingMenu> {
 private NativeLegacyLandingEntity seenRoot;
 private int page,mode,pixels,size;private EditBox channels;private String channelText;private boolean dirty;private final Map<Integer,Button> options=new HashMap<>();
 public NativeLegacyLandingScreen(NativeLegacyLandingMenu menu,Inventory inventory,Component title){super(menu,inventory,title);seenRoot=menu.root();var cfg=seenRoot==null?NativeLegacyLandingData.defaults():seenRoot.settings();mode=cfg.mode();pixels=cfg.pixels();size=cfg.size();channelText=cfg.channels().toString();}
 @Override protected void init() {
     imageWidth=WIDTH;imageHeight=LandingGearDialog.height(height);super.init();rebuild();
 }
 private void rebuild() {
     if(channels!=null)channelText=channels.getValue();
     channels=null;clearWidgets();options.clear();
     if(page==1) {
         channels=new EditBox(font,leftPos+X,topPos+CHANNEL_Y,FIELD_WIDTH,CHANNEL_HEIGHT,Component.literal(CHANNEL_LABEL));
         channels.setMaxLength(ChannelList.MAX_TEXT_LENGTH);channels.setValue(channelText);
         channels.setResponder(value->{channels.setTextColor(ChannelList.parse(value)==null?0xff8888:0xffffff);dirty=true;});
         addRenderableWidget(channels);
     }
     for(var control:LandingGearDialog.controls(leftPos,topPos,imageHeight,page,mode,size,pixels,nonWheeled())) {
         if(!control.visible)continue;
         if(control.id==LENGTH) {
             addRenderableWidget(new NativeIntegerSlider(control.x,control.y,control.width,control.height,0,MAX_STEPS,
                     pixels/STEP_PIXELS,value->Component.literal(lengthLabel(value*STEP_PIXELS)),value->{
                         pixels=value*STEP_PIXELS;dirty=true;
                     }).sourceForge());
             continue;
         }
         var button=control.id==ACTIVATION
                 ?new NativeActivationButton(control.x,control.y,control.width,control.height,Component.literal(control.label),
                         ignored->action(control.id,1))
                 :NativeDialogWidgets.button(control,ignored->action(control.id,1));
         options.put(control.id,addRenderableWidget(button));
     }
 }
 private boolean nonWheeled() { return seenRoot!=null&&seenRoot.kind().nonWheeled; }
 private boolean send(){var parsed=ChannelList.parse(channels==null?channelText:channels.getValue());if(parsed==null)return false;PacketDistributor.sendToServer(new NativeLegacyLandingPayload(menu.selected,menu.identity,menu.containerId,new NativeLegacyLandingData.Configuration(mode,parsed,pixels,size)));dirty=false;return true;}
 public void action(int id,int direction) {
     if(id==GENERAL||id==REDSTONE) {
         send();page=id-GENERAL;rebuild();return;
     }
     if(id==DONE) {
         if(send())onClose();
         return;
     }
     if(id==ACTIVATION)mode=DialogInput.cycle(mode,3,direction);
     if(id==SIZE)size=nonWheeled()?(size==0?4:0):DialogInput.cycle(size,wheelSizes(),direction);
     dirty=true;send();rebuild();
 }
 @Override protected void containerTick(){super.containerTick();var root=menu.root();if(root!=null&&root!=seenRoot&&!dirty){seenRoot=root;var cfg=root.settings();mode=cfg.mode();pixels=cfg.pixels();size=cfg.size();channelText=cfg.channels().toString();channels=null;rebuild();}}
 @Override public boolean mouseClicked(double x,double y,int button) {
     if(button==1) {
         var option=options.get(page==0?SIZE:ACTIVATION);
         if(option!=null&&option.isMouseOver(x,y)) {
             action(page==0?SIZE:ACTIVATION,-1);return true;
         }
     }
     return super.mouseClicked(x,y,button);
 }
 @Override public boolean keyPressed(int key,int scan,int modifiers) {
     if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER||key==org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
         action(DONE,1);return true;
     }
     return super.keyPressed(key,scan,modifiers);
 }
 @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){return NativeIntegerSlider.dragFocused(getFocused(),x,y,button,dx,dy)||super.mouseDragged(x,y,button,dx,dy);}
 @Override public boolean mouseReleased(double x,double y,int button){NativeIntegerSlider.releaseFocused(getFocused(),x,y,button);if(dirty)send();return super.mouseReleased(x,y,button);}
 @Override public void onClose(){if(dirty)send();super.onClose();}
 @Override protected void renderBg(GuiGraphics graphics,float partial,int x,int y) {
     com.vandorlabs.neoforge.client.NativeDialogVisuals.panel(graphics,font,title,leftPos,topPos,imageWidth,imageHeight,
             com.vandorlabs.ui.DialogStyle.LANDING);
     if(page==1) {
         graphics.drawString(font,CHANNEL_LABEL,leftPos+X,topPos+CHANNEL_LABEL_Y,0xdddddd,false);
         graphics.drawString(font,ACTIVATION_HINT,leftPos+X,topPos+ACTIVATION_HINT_Y,0xbbbbbb,false);
         graphics.drawString(font,MANUAL_HINT,leftPos+X,topPos+MANUAL_HINT_Y,0xbbbbbb,false);
     }
 }
 @Override public void renderBackground(GuiGraphics g,int x,int y,float partial){g.fillGradient(0,0,width,height,0xC0101010,0xD0101010);renderBg(g,partial,x,y);}
 @Override protected void renderLabels(GuiGraphics g,int x,int y){}@Override public boolean isPauseScreen(){return false;}
}
