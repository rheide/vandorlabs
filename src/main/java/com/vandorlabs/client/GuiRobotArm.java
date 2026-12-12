package com.vandorlabs.client;

import com.vandorlabs.display.RobotJoints;
import com.vandorlabs.robot.RobotArmContainer;
import com.vandorlabs.robot.RobotArmTile;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.network.MessageRobotArmAngle;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.RedstoneActivation;
import com.vandorlabs.ui.RobotArmDialog;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraftforge.fml.client.config.GuiSlider;
import java.io.IOException;
import static com.vandorlabs.robot.RobotArmContainer.*;
import static com.vandorlabs.ui.RobotArmDialog.*;

public final class GuiRobotArm extends GuiContainer {
    private static final int ARM=80,REDSTONE=81;
    private final RobotArmTile tile;
    private final int[] kinds=new int[4];
    private int elbows;
    private boolean redstone;
    private GuiTextField channels;
    private String channelText;

    public GuiRobotArm(RobotArmContainer controls){
        super(controls);tile=controls.tile;
    }
    @Override public void initGui(){
        ProgrammableDialogLayout layout=new ProgrammableDialogLayout(width,height,418,262);
        xSize=layout.width;ySize=layout.height;super.initGui();buttonList.clear();
        buttonList.add(layout.fullTab(ARM,0,2,"Mechanism"));
        buttonList.add(layout.fullTab(REDSTONE,1,2,"Redstone"));
        buttonList.get(0).enabled=redstone;
        buttonList.get(1).enabled=!redstone;
        if(redstone){
            int x=guiLeft+10,y=guiTop+52,w=(xSize-26)/2,right=x+w+6;
            int row=Math.min(24,(layout.doneY-y-14)/5);
            buttonList.add(new RedstoneActivationButton(ACTIVATION,x,y,xSize-20,tile.activation()));
            buttonList.add(new GuiButton(DEPLOYMENT,x,y+row,xSize-20,20,""));
            for(int i=0;i<2;i++){
                buttonList.add(new GuiButton(SAVE_START+i,i==0?x:right,y+row*2,w,20,""));
                buttonList.add(new GuiButton(RECALL_START+i,i==0?x:right,y+row*3,w,20,i==0?"Recall Start":"Recall End"));
            }
            channels=new GuiTextField(0,fontRenderer,x+2,y+row*4+13,xSize-24,16);
            channels.setMaxStringLength(ChannelList.MAX_TEXT_LENGTH);
            channelText=tile.channels().toString();channels.setText(channelText);
            buttonList.add(new GuiButton(DONE,x,layout.doneY,xSize-20,20,"Done"));
        }else{
            elbows=tile.joints();
            for(int i=0;i<4;i++)kinds[i]=tile.kind(i);
            for(DialogControl c:RobotArmDialog.page(layout.shared(),elbows,tile.length(),tile.style(),kinds).controls()){
                int axis=c.id-FIRST_ANGLE;
                if(c.id==LENGTH)buttonList.add(ForgeDialogWidgets.slider(c,4,16,tile.length(),"",n->send(SET_LENGTH+n)));
                else if(c.id>=FIRST_ANGLE&&c.id<FIRST_TYPE){
                    boolean stroke=axis>=AXES&&kinds[axis-AXES]==RobotJoints.ACTUATOR;
                    int limit=axis<AXES?180:90;
                    buttonList.add(ForgeDialogWidgets.slider(c,stroke?0:-limit,stroke?100:limit,tile.angle(axis),"",
                        n->PacketHandler.INSTANCE.sendToServer(new MessageRobotArmAngle(inventorySlots.windowId,axis,n))));
                }else buttonList.add(ForgeDialogWidgets.button(c));
            }
        }
        labels();
    }
    private void labels(){
        boolean manual=tile.activation()==0;
        for(GuiButton b:buttonList){
            if(b.id==ACTIVATION){
                ((RedstoneActivationButton)b).setMode(tile.activation());
                b.enabled=tile.saved(0)&&tile.saved(1);
            }else if(b.id==DEPLOYMENT)b.displayString=RedstoneActivation.deployment(tile.analog());
            else if(b.id==SAVE_START||b.id==SAVE_END){
                b.enabled=manual;
                b.displayString=(tile.saved(b.id-SAVE_START)?"Replace ":"Save ")+(b.id==SAVE_START?"Start":"End");
            }else if(b.id==RECALL_START||b.id==RECALL_END)b.enabled=manual&&tile.saved(b.id-RECALL_START);
            else if(b.id==STYLE)b.displayString=style(tile.style());
            else if(b.id==JOINTS||b.id>=FIRST_TYPE&&b.id<FIRST_TYPE+4)b.enabled=manual;
            else if(b instanceof GuiSlider){
                GuiSlider slider=(GuiSlider)b;
                slider.enabled=manual;
                int axis=b.id-FIRST_ANGLE;
                if(!slider.dragging)slider.setValue(b.id==LENGTH?tile.length():tile.angle(axis));
                int value=slider.getValueInt();
                if(b.id==LENGTH)b.displayString=length(value);
                else if(axis>=AXES)b.displayString=kinds[axis-AXES]==RobotJoints.ACTUATOR?"Stroke: "+value+"%":"Swing: "+value+"°";
                else if(axis>=2&&axis<6)b.displayString="Bend: "+value+"°";
                else b.displayString=angle(axis,value);
            }
        }
    }
    private void send(int action){mc.playerController.sendEnchantPacket(inventorySlots.windowId,action);}
    @Override public void updateScreen(){
        super.updateScreen();
        if(!redstone){
            if(elbows!=tile.joints()){initGui();return;}
            for(int i=0;i<elbows;i++)if(kinds[i]!=tile.kind(i)){initGui();return;}
        }else channels.updateCursorCounter();
        labels();
    }
    private boolean saveChannels(){
        if(!redstone||channelText.equals(channels.getText()))return true;
        ChannelList list=ChannelList.parse(channels.getText());
        if(list==null)return false;
        channelText=channels.getText();
        PacketHandler.INSTANCE.sendToServer(new MessageRobotArmAngle(inventorySlots.windowId,list));
        return true;
    }
    @Override protected void actionPerformed(GuiButton button){
        int id=button.id;
        if(!saveChannels())return;
        if(id==ARM||id==REDSTONE){redstone=id==REDSTONE;initGui();}
        else if(id==JOINTS)send(SET_JOINTS+GuiOptionCycle.next(elbows,1,4));
        else if(id==STYLE)send(SET_STYLE+GuiOptionCycle.next(tile.style(),3));
        else if(id>=FIRST_TYPE&&id<FIRST_TYPE+4){
            int i=id-FIRST_TYPE;
            send(TYPE+i*3+GuiOptionCycle.next(kinds[i],3));
        }else if(id==ACTIVATION)send(ACTIVATION+GuiOptionCycle.next(tile.activation(),3));
        else if(id==DEPLOYMENT||id>=SAVE_START&&id<=RECALL_END)send(id);
        else if(id==DONE)mc.player.closeScreen();
    }
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{
        if(redstone)channels.mouseClicked(x,y,button);
        if(!GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,JOINTS,STYLE,FIRST_TYPE,FIRST_TYPE+1,FIRST_TYPE+2,FIRST_TYPE+3,ACTIVATION,DEPLOYMENT))
            super.mouseClicked(x,y,button);
    }
    @Override protected void keyTyped(char c,int key)throws IOException{
        if(redstone&&channels.textboxKeyTyped(c,key))return;
        if(key==1)saveChannels();
        super.keyTyped(c,key);
    }
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff19232c);
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+26,0xff304858);
        DialogHeader.logo(guiLeft,guiTop,xSize,26);
        fontRenderer.drawString("Robot Arm",guiLeft+12,guiTop+9,0xffffff);
        if(redstone){
            boolean invalid=ChannelList.parse(channels.getText())==null;
            fontRenderer.drawString(invalid?"Invalid channel list":"Receive channels",guiLeft+12,channels.y-10,invalid?0xff8888:0xffffff);
            channels.drawTextBox();
            if(ySize>=232)fontRenderer.drawString("Save both poses in Manual to enable redstone.",guiLeft+12,channels.y+23,0xacc7d7);
        }
    }
    @Override public void drawScreen(int x,int y,float partial){drawDefaultBackground();super.drawScreen(x,y,partial);}
}
