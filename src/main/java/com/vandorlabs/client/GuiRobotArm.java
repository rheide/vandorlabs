package com.vandorlabs.client;

import com.vandorlabs.display.RobotArmPose;
import com.vandorlabs.robot.RobotArmContainer;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.network.MessageRobotArmAngle;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.RobotArmDialog;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraftforge.fml.client.config.GuiSlider;
import java.io.IOException;

public final class GuiRobotArm extends GuiContainer {
    private final RobotArmContainer controls;
    private GuiButton joints,style;
    private GuiSlider length;
    private final GuiSlider[] sliders=new GuiSlider[RobotArmDialog.AXES];
    private final int[] values=new int[RobotArmDialog.AXES],serverValues=new int[RobotArmDialog.AXES];
    private int elbows,quarters,appearance,lastJoints,lastLength,lastStyle;

    public GuiRobotArm(RobotArmContainer controls){
        super(controls);this.controls=controls;
        elbows=lastJoints=controls.tile.joints();quarters=lastLength=controls.tile.length();appearance=lastStyle=controls.tile.style();
    }
    @Override public void initGui(){
        ProgrammableDialogLayout layout=new ProgrammableDialogLayout(width,height,394,205);
        xSize=layout.width;ySize=layout.height;super.initGui();buttonList.clear();
        for(DialogControl c:RobotArmDialog.page(layout.shared(),elbows,quarters,appearance).controls()){
            GuiButton button;
            if(c.id==RobotArmDialog.LENGTH){
                length=ForgeDialogWidgets.slider(c,RobotArmPose.MIN_LENGTH,RobotArmPose.MAX_LENGTH,quarters,"",n->{
                    if(quarters!=n){quarters=n;send(RobotArmContainer.SET_LENGTH+n);}
                    if(length!=null)length.displayString=RobotArmDialog.length(n);
                });
                button=length;
            }else if(c.id>=RobotArmDialog.FIRST_ANGLE){
                int axis=c.id-RobotArmDialog.FIRST_ANGLE;
                values[axis]=serverValues[axis]=RobotArmDialog.validAxis(axis,controls.tile.joints())?controls.tile.angle(axis):0;
                sliders[axis]=ForgeDialogWidgets.slider(c,-180,180,values[axis],"",n->{
                    if(values[axis]!=n){
                        values[axis]=n;
                        PacketHandler.INSTANCE.sendToServer(new MessageRobotArmAngle(inventorySlots.windowId,axis,n));
                    }
                    if(sliders[axis]!=null)sliders[axis].displayString=RobotArmDialog.angle(axis,n);
                });
                button=sliders[axis];
            }else button=ForgeDialogWidgets.button(c);
            if(c.id==RobotArmDialog.JOINTS)joints=button;
            if(c.id==RobotArmDialog.STYLE)style=button;
            buttonList.add(button);
        }
        labels();
    }
    private void labels(){
        joints.displayString=RobotArmDialog.joints(elbows);
        style.displayString=RobotArmDialog.style(appearance);
        length.displayString=RobotArmDialog.length(quarters);
        for(int axis=0;axis<sliders.length;axis++){
            sliders[axis].visible=RobotArmDialog.validAxis(axis,elbows);
            sliders[axis].displayString=RobotArmDialog.angle(axis,values[axis]);
        }
    }
    private void send(int action){mc.playerController.sendEnchantPacket(inventorySlots.windowId,action);}
    @Override public void updateScreen(){
        super.updateScreen();
        if(lastJoints!=controls.tile.joints())elbows=lastJoints=controls.tile.joints();
        if(lastStyle!=controls.tile.style())appearance=lastStyle=controls.tile.style();
        if(lastLength!=controls.tile.length()&&!length.dragging){
            quarters=lastLength=controls.tile.length();length.setValue(quarters);
        }
        for(int axis=0;axis<sliders.length;axis++){
            if(!RobotArmDialog.validAxis(axis,controls.tile.joints())||sliders[axis].dragging)continue;
            int latest=controls.tile.angle(axis);
            if(serverValues[axis]!=latest){
                values[axis]=serverValues[axis]=latest;
                sliders[axis].setValue(latest);
            }
        }
        labels();
    }
    @Override protected void actionPerformed(GuiButton button){
        if(button.id==RobotArmDialog.JOINTS){
            elbows=GuiOptionCycle.next(elbows,RobotArmPose.MIN_JOINTS,RobotArmPose.MAX_JOINTS);
            send(RobotArmContainer.SET_JOINTS+elbows);
        }else if(button.id==RobotArmDialog.STYLE){
            appearance=GuiOptionCycle.next(appearance,3);
            send(RobotArmContainer.SET_STYLE+appearance);
        }else if(button.id==RobotArmDialog.DONE)mc.player.closeScreen();
        labels();
    }
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{
        if(!GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,RobotArmDialog.JOINTS,RobotArmDialog.STYLE))
            super.mouseClicked(x,y,button);
    }
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff19232c);
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+26,0xff304858);
        DialogHeader.logo(guiLeft,guiTop,xSize,26);
        fontRenderer.drawString("Robot Arm",guiLeft+12,guiTop+9,0xffffff);
    }
    @Override public void drawScreen(int x,int y,float partial){drawDefaultBackground();super.drawScreen(x,y,partial);}
}
