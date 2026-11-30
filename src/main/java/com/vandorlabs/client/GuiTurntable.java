package com.vandorlabs.client;

import com.vandorlabs.container.ContainerTurntable;
import com.vandorlabs.network.*;
import com.vandorlabs.tiles.TileEntityTurntableController;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.TurntableDialog;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.nbt.NBTTagCompound;
import java.io.IOException;

public final class GuiTurntable extends GuiContainer {
    private final TileEntityTurntableController tile;
    private final GuiTextField[] fields=new GuiTextField[4];
    private int scanMode,rotationMode,page;
    private boolean clockwise,observedClockwise;
    private net.minecraftforge.fml.client.config.GuiSlider heightSlider,angleSlider,rpmSlider,autoSnapSlider;
    private int scanHeight,requestedAngle=-1,pendingTicks;
    private boolean syncingAngle;
    private double speed,snapTolerance;
    private String error="";
    public GuiTurntable(ContainerTurntable container){super(container);tile=container.tile;scanMode=tile.scanMode;rotationMode=tile.rotationMode;clockwise=observedClockwise=tile.clockwise;scanHeight=tile.height;speed=tile.rpm;snapTolerance=tile.autoSnapTolerance;}
    @Override public void initGui(){
        xSize=TurntableDialog.width(width);ySize=TurntableDialog.height(height);super.initGui();
        org.lwjgl.input.Keyboard.enableRepeatEvents(true);buttonList.clear();
        int x=guiLeft,y=guiTop;
        DialogControl control=TurntableDialog.slider(x,y,xSize,TurntableDialog.HEIGHT,"Height: ",tile.captureId==null);
        heightSlider=ForgeDialogWidgets.slider(control,1,16,scanHeight,control.label,h->{if(h!=scanHeight){scanHeight=h;apply();}});
        buttonList.add(heightSlider);
        control=TurntableDialog.slider(x,y,xSize,TurntableDialog.RPM,"RPM: ",true);
        rpmSlider=ForgeDialogWidgets.slider(control,1,20,(int)Math.round(speed*2),control.label,steps->{
            double next=steps/2D;rpmSlider.displayString=TurntableDialog.rpm(steps);if(speed!=next){speed=next;apply();}
        });
        rpmSlider.displayString=TurntableDialog.rpm((int)Math.round(speed*2));
        buttonList.add(rpmSlider);
        field(0,tile.scanChannels.toString());field(1,tile.rotationChannels.toString());
        field(2,tile.directionChannels.toString());field(3,tile.restoreChannels.toString());
        buttonList.add(RedstoneActivationButton.from(ForgeDialogWidgets.button(TurntableDialog.mode(x,y,0,scanMode)),TurntableDialog.bankLabel(0),scanMode));
        buttonList.add(RedstoneActivationButton.from(ForgeDialogWidgets.button(TurntableDialog.mode(x,y,1,rotationMode)),TurntableDialog.bankLabel(1),rotationMode));
        buttonList.add(ForgeDialogWidgets.button(TurntableDialog.direction(x,y,clockwise,false)));
        control=TurntableDialog.slider(x,y,xSize,TurntableDialog.ANGLE,"Angle: ",tile.display()!=null&&!tile.running());
        angleSlider=new net.minecraftforge.fml.client.config.GuiSlider(control.id,control.x,control.y,control.width,control.height,control.label," degrees",0,360,tile.angle(1),false,true,slider->{
            if(syncingAngle)return;
            int heading=slider.getValueInt();slider.setValue(heading);if(heading==requestedAngle&&pendingTicks>0)return;
            requestedAngle=heading;pendingTicks=40;NBTTagCompound angle=new NBTTagCompound();angle.setDouble("Angle",heading);send(4,angle);
        });
        angleSlider.enabled=control.enabled;buttonList.add(angleSlider);
        control=TurntableDialog.slider(x,y,xSize,TurntableDialog.SNAP,"Auto-snap: ",true);
        autoSnapSlider=ForgeDialogWidgets.slider(control,0,50,(int)Math.round(snapTolerance*10),control.label,steps->{
            double next=steps/10D;autoSnapSlider.displayString=TurntableDialog.snap(steps);if(snapTolerance!=next){snapTolerance=next;apply();}
        });
        autoSnapSlider.displayString=TurntableDialog.snap((int)Math.round(snapTolerance*10));
        buttonList.add(autoSnapSlider);
        for(int id=TurntableDialog.SCAN;id<=TurntableDialog.DONE;id++)buttonList.add(ForgeDialogWidgets.button(TurntableDialog.action(x,y,xSize,ySize,id,true)));
        labels();
        buttonList.add(ForgeDialogWidgets.button(TurntableDialog.tab(x,y,TurntableDialog.MECHANISM,page)));
        buttonList.add(ForgeDialogWidgets.button(TurntableDialog.tab(x,y,TurntableDialog.REDSTONE,page)));
        for(GuiButton button:buttonList){
            if(button.id==2||button.id==3)button.visible=page==TurntableDialog.REDSTONE;
            else if(button.id==4||button.id>=10&&button.id<=13)button.visible=page==TurntableDialog.MECHANISM;
        }
    }
    private void field(int id,String fallback){
        String value=fields[id]==null?fallback:fields[id].getText();
        fields[id]=ForgeDialogWidgets.field(TurntableDialog.bank(guiLeft,guiTop,xSize,id,value),fontRenderer,ChannelList.MAX_TEXT_LENGTH);
    }
    private void labels(){for(GuiButton b:buttonList)switch(b.id){case 2:((RedstoneActivationButton)b).setMode(scanMode);break;case 3:((RedstoneActivationButton)b).setMode(rotationMode);break;case 4:b.displayString=TurntableDialog.directionLabel(clockwise);break;default:break;}}
    private NBTTagCompound values(){
        for(GuiTextField field:fields)if(field==null)return null;
        for(GuiTextField field:fields)if(ChannelList.parse(field.getText())==null){error=TurntableDialog.INVALID_CHANNELS;return null;}
        NBTTagCompound tag=new NBTTagCompound();tag.setInteger("Height",scanHeight);tag.setDouble("RPM",speed);tag.setDouble("AutoSnapTolerance",snapTolerance);tag.setInteger("Axis",0);tag.setBoolean("Reverse",false);tag.setBoolean("Clockwise",clockwise);tag.setInteger("ScanMode",scanMode);tag.setInteger("RotationMode",rotationMode);tag.setString("ScanChannels",fields[0].getText());tag.setString("RotationChannels",fields[1].getText());tag.setString("DirectionChannels",fields[2].getText());tag.setString("RestoreChannels",fields[3].getText());return tag;
    }
    private void send(int operation,NBTTagCompound values){PacketHandler.INSTANCE.sendToServer(new MessageTurntableSettings(inventorySlots.windowId,operation,values));}
    private void apply(){if(fields[3]==null)return;NBTTagCompound tag=values();if(tag!=null){error="";send(0,tag);}}
    @Override protected void actionPerformed(GuiButton button){if(button.id==90||button.id==91){apply();page=button.id-90;initGui();return;}switch(button.id){case 2:scanMode=GuiOptionCycle.next(scanMode,3);break;case 3:rotationMode=rotationMode==1?2:1;break;case 4:clockwise=!clockwise;break;case 7:NBTTagCompound tag=values();if(tag!=null){error="";send(3,tag);}return;case 8:send(2,new NBTTagCompound());return;case 9:mc.player.closeScreen();return;case 10:case 11:case 12:case 13:return;default:return;}apply();labels();}
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int mouseX,int mouseY){drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,TurntableDialog.SHELL.body);}
    private String statusText(){return !error.isEmpty()?error:!tile.lastError.isEmpty()?tile.lastError:tile.message;}
    @Override protected void drawGuiContainerForegroundLayer(int mouseX,int mouseY){
        fontRenderer.drawString(TurntableDialog.TITLE,TurntableDialog.SHELL.titleX,TurntableDialog.SHELL.titleY,0xffffff);DialogHeader.logo(0,0,xSize,TurntableDialog.SHELL.logoHeaderHeight);if(page==1)for(int i=2;i<4;i++)fontRenderer.drawString(TurntableDialog.bankLabel(i),12,TurntableDialog.bankLabelY(i),0xcdd7e4);
        int statusY=TurntableDialog.statusTop(page),statusBottom=TurntableDialog.statusBottom(page,ySize);drawRect(TurntableDialog.STATUS_X,statusY,xSize-TurntableDialog.STATUS_RIM,statusBottom,0xff101722);
        java.util.List<String> lines=fontRenderer.listFormattedStringToWidth("Status: "+statusText(),xSize-TurntableDialog.STATUS_TEXT_RIM);
        int count=Math.min(lines.size(),Math.max(1,(statusBottom-statusY)/fontRenderer.FONT_HEIGHT));
        for(int i=0;i<count;i++)fontRenderer.drawString(lines.get(i),TurntableDialog.STATUS_TEXT_X,statusY+i*fontRenderer.FONT_HEIGHT,error.isEmpty()&&tile.lastError.isEmpty()?0xcdd7e4:0xff8888);
    }
    @Override public void drawScreen(int x,int y,float partial){drawDefaultBackground();super.drawScreen(x,y,partial);DialogOverlay.prepare();if(page==1)for(GuiTextField field:fields)field.drawTextBox();renderHoveredToolTip(x,y);for(GuiButton b:buttonList)if(b.id==8&&x>=b.x&&x<b.x+b.width&&y>=b.y&&y<b.y+b.height)drawHoveringText(java.util.Collections.singletonList(TurntableDialog.restore(tile.angle(1))),x,y);if(x>=guiLeft+10&&x<guiLeft+xSize-10&&y>=guiTop+TurntableDialog.statusTop(page)&&y<guiTop+TurntableDialog.statusBottom(page,ySize))drawHoveringText(fontRenderer.listFormattedStringToWidth(statusText(),Math.min(320,width-30)),x,y);}
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,2,3,4))return;super.mouseClicked(x,y,button);if(page==1)for(GuiTextField field:fields)field.mouseClicked(x,y,button);}
    @Override protected void keyTyped(char c,int key)throws IOException{if(page==1)for(GuiTextField field:fields)if(field.textboxKeyTyped(c,key)){apply();return;}super.keyTyped(c,key);}
    @Override public void updateScreen(){super.updateScreen();if(tile.clockwise!=observedClockwise){clockwise=observedClockwise=tile.clockwise;}heightSlider.enabled=tile.captureId==null;angleSlider.enabled=tile.display()!=null&&!tile.running();
        if(pendingTicks>0){pendingTicks--;double difference=Math.abs(((tile.angle(1)-requestedAngle+540)%360)-180);if(difference<.6||tile.running()||!tile.lastError.isEmpty())pendingTicks=0;}
        if(!angleSlider.dragging&&pendingTicks==0){syncingAngle=true;try{angleSlider.setValue(tile.angle(1));angleSlider.updateSlider();}finally{syncingAngle=false;}}labels();for(GuiTextField field:fields)field.updateCursorCounter();}
    @Override public void onGuiClosed(){super.onGuiClosed();org.lwjgl.input.Keyboard.enableRepeatEvents(false);}
    @Override public boolean doesGuiPauseGame(){return false;}
}
