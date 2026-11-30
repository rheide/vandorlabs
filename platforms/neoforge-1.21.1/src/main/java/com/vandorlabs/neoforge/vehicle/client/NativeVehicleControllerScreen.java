package com.vandorlabs.neoforge.vehicle.client;

import com.vandorlabs.neoforge.client.NativeDialogVisuals;
import com.vandorlabs.neoforge.client.NativeDialogWidgets;
import com.vandorlabs.neoforge.vehicle.NativeVehicleBindings;
import com.vandorlabs.neoforge.vehicle.NativeVehicleMenu;
import com.vandorlabs.physics.FlightEnvelope;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.VehicleControllerDialog;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import static com.vandorlabs.ui.VehicleControllerDialog.*;

@EventBusSubscriber(modid="vandorlabs",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class NativeVehicleControllerScreen extends AbstractContainerScreen<NativeVehicleMenu> {
    private Button action,scan,flightTab,writeDesign;
    private int page;
    private EditBox name;
    private String draftName;
    private Button securityControl, emergency;

    public NativeVehicleControllerScreen(NativeVehicleMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        draftName=menu.designName;
    }
    public Button actionButton(){return action;}
    public Button scanButton(){return scan;}
    public Button flightTab(){return flightTab;}
    public Button writeDesignButton(){return writeDesign;}
    public EditBox designName(){return name;}

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(NativeVehicleBindings.MENU,NativeVehicleControllerScreen::new);
    }

    @Override protected void init() {
        imageWidth=VehicleControllerDialog.width(width);
        imageHeight=VehicleControllerDialog.height(height);
        super.init();
        controls();
    }

    private void controls() {
        clearWidgets();
        action=scan=emergency=securityControl=writeDesign=null;
        name=null;
        boolean installed=menu.controller!=null;
        int tabs=installed?3:2;
        addTab(VEHICLE,0,tabs);
        if(installed) addTab(SECURITY,1,tabs);
        flightTab=addTab(FLIGHT,tabs-1,tabs);
        boolean hasEmergency=page==VEHICLE&&menu.offersEmergencyPark();
        button(done(leftPos,topPos,imageWidth,imageHeight,hasEmergency),ignored->onClose());
        if(hasEmergency) emergency=button(safePark(leftPos,topPos,imageWidth,imageHeight,true),
                ignored->send(NativeVehicleMenu.EMERGENCY_PARK));
        if(page==SECURITY) {
            securityControl=button(security(leftPos,topPos,imageWidth,menu.securityEnabled(),menu.mayChangeSecurity()),
                    ignored->send(menu.securityEnabled()?NativeVehicleMenu.SECURITY_OFF:NativeVehicleMenu.SECURITY_ON));
        }
        if(page!=VEHICLE) return;
        if(installed) {
            name=addRenderableWidget(NativeDialogWidgets.field(name(leftPos,topPos,imageWidth,draftName),font,NAME_MAX_LENGTH));
            name.setResponder(value->draftName=value);
            writeDesign=button(write(leftPos,topPos,imageWidth,canWrite()),
                    ignored->PacketDistributor.sendToServer(new NativeVehicleBindings.WriteDesign(menu.containerId,draftName)));
            scan=button(scan(leftPos,topPos,imageWidth,imageHeight),ignored->send(NativeVehicleMenu.SCAN));
        }
        action=button(convert(leftPos,topPos,imageWidth,imageHeight,installed),ignored->send(NativeVehicleMenu.CONVERT));
    }

    private Button addTab(int target,int index,int count) {
        return button(tab(leftPos,topPos,imageWidth,target,index,count,page),ignored->{
            page=target;
            controls();
        });
    }

    private boolean canWrite(){return menu.mayChangeSecurity()&&menu.blocks()>0;}

    @Override protected void containerTick(){
        super.containerTick();
        if(page==VEHICLE&&(emergency!=null)!=menu.offersEmergencyPark())controls();
        if(writeDesign!=null) writeDesign.active=canWrite();
        if(securityControl!=null){
            securityControl.active=menu.mayChangeSecurity();
            securityControl.setMessage(Component.literal(securityLabel(menu.securityEnabled())));
        }
    }
    @Override public boolean mouseClicked(double x,double y,int mouse){
        if(mouse==1&&securityControl!=null&&securityControl.active&&securityControl.isMouseOver(x,y)){
            securityControl.onPress();return true;
        }
        return super.mouseClicked(x,y,mouse);
    }
    private Button button(DialogControl control,Button.OnPress press) {
        return addRenderableWidget(NativeDialogWidgets.button(control,press));
    }

    private void send(int action) {
        if(minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
    }

    @Override protected void renderBg(GuiGraphics graphics,float partial,int mouseX,int mouseY) {
        NativeDialogVisuals.panel(graphics,font,Component.literal(TITLE),leftPos,topPos,imageWidth,imageHeight,SHELL);
    }

    @Override protected void renderLabels(GuiGraphics graphics,int mouseX,int mouseY) {
        int content=contentWidth(imageWidth);
        if(page==SECURITY) {
            text(graphics,SECURITY_LABEL_Y,"Require an accepted Access Card to assemble.");
            graphics.drawWordWrap(font,Component.literal("Configure the accepted card on the attached Access Card Mount. Leave the accepted card inserted to allow Taxi conversion. Removing it blocks new conversions. Park remains available."),
                    TEXT_X,SECURITY_HELP_Y,content,0xffaabbcc);
            return;
        }
        int count=menu.blocks();
        var data=menu.flightReadout();
        if(page==VEHICLE) {
            if(name!=null) {
                text(graphics,NAME_LABEL_Y,NAME_LABEL);
                String chipHelp=count<=0?"Scan the parked craft before writing vehicle data.":CHIP_HELP;
                graphics.drawWordWrap(font,Component.literal(chipHelp),TEXT_X+content/2,CHIP_HELP_Y,content/2,0xffaabbcc);
            }
            text(graphics,MODE_Y,"Mode: "+modeLabel(menu.craft==null?0:menu.craft.mode()+1));
            if(count>0) text(graphics,COUNT_Y,(menu.craft==null?"Scanned blocks: ":"Carried blocks: ")+count);
            if(data!=null) text(graphics,WEIGHT_Y,FlightEnvelope.weightEquation(data.mass(),data.effectiveMass()));
            else if(count<0) text(graphics,STATUS_Y,"Scan failed. See the message in chat.");
            return;
        }
        if(data==null) {
            text(graphics,FLIGHT_Y,count<0?"Scan failed. See the message in chat.":"Scan the connected craft to read its weight.");
            return;
        }
        if(data.drives()==0) {
            text(graphics,FLIGHT_Y,"Theoretical Max Takeoff Weight: 0 units");
            text(graphics,FLIGHT_Y+16,"Install a Maxwell Drive to fly.");
            text(graphics,FLIGHT_Y+32,FlightEnvelope.weightEquation(data.mass(),data.effectiveMass()));
            return;
        }
        text(graphics,FLIGHT_Y,"Maxwell Drives: "+data.drives()+"     Fuel: "+data.fuel()+" / "+data.capacity()+" mB");
        text(graphics,FLIGHT_Y+16,FlightEnvelope.weightEquation(data.mass(),data.effectiveMass()));
        text(graphics,FLIGHT_Y+30,"Theoretical Max Takeoff Weight: "+(long)Math.floor(data.ratedTakeoffMass()));
        text(graphics,FLIGHT_Y+44,"Current takeoff limit: "+(long)Math.floor(data.takeoffMass()));
        boolean supported=FlightEnvelope.canFly(data.effectiveMass(),data.thrust());
        double ceiling=minecraft.level.dimension()==Level.OVERWORLD?data.ceiling():Math.min(data.ceiling(),minecraft.level.getMaxBuildHeight()-1);
        text(graphics,FLIGHT_Y+58,"Projected max altitude: "+(supported?"Y "+Math.round(ceiling):"Unavailable"));
        if(!supported&&data.thrust()>0)verse(graphics,"The runway waits still","Laden wings cannot take flight","Let the cargo go");
        else if(supported&&ceiling<FlightEnvelope.MAX_ALTITUDE && minecraft.level.dimension()==Level.OVERWORLD)
            verse(graphics,"The thin heavens wait","Thrust fades as the air grows thin","Clouds keep their distance");
    }

    private void text(GuiGraphics graphics,int y,String message){
        graphics.drawString(font,message,TEXT_X,y,0xffdae8f0,false);
    }

    private void verse(GuiGraphics graphics,String a,String b,String c){
        graphics.drawString(font,a,TEXT_X,FLIGHT_Y+89,0xff9fbcd2,false);
        graphics.drawString(font,b,TEXT_X,FLIGHT_Y+99,0xff9fbcd2,false);
        graphics.drawString(font,c,TEXT_X,FLIGHT_Y+109,0xff9fbcd2,false);
    }
}
