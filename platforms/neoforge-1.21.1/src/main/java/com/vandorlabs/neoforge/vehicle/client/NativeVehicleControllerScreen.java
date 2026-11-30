package com.vandorlabs.neoforge.vehicle.client;

import com.vandorlabs.neoforge.client.NativeDialogButton;
import com.vandorlabs.neoforge.vehicle.NativeVehicleBindings;
import com.vandorlabs.neoforge.vehicle.NativeVehicleMenu;
import com.vandorlabs.physics.FlightEnvelope;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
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

@EventBusSubscriber(modid="vandorlabs",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class NativeVehicleControllerScreen extends AbstractContainerScreen<NativeVehicleMenu> {
    private final DecimalFormat format=new DecimalFormat("#,##0.0",DecimalFormatSymbols.getInstance(Locale.ROOT));
    private Button action,scan,flightTab,designTab,writeDesign;
    private boolean flight,securityPage,designPage;
    private EditBox name;
    private String draftName;
    private Button securityControl, emergency;

    public NativeVehicleControllerScreen(NativeVehicleMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=258; imageHeight=187;
        draftName=menu.designName;
        titleLabelX=12; titleLabelY=10;
    }
    public Button actionButton(){return action;}
    public Button scanButton(){return scan;}
    public Button flightTab(){return flightTab;}
    public Button designTab(){return designTab;}
    public Button writeDesignButton(){return writeDesign;}
    public EditBox designName(){return name;}

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(NativeVehicleBindings.MENU,NativeVehicleControllerScreen::new);
    }

    @Override protected void init() {super.init(); controls();}
    private void controls() {
        clearWidgets();
        action=scan=emergency=null;
        int tab=menu.controller==null?115:55;
        tab(12,tab,"Vehicle",b->{flight=securityPage=designPage=false;controls();}).active=flight||securityPage||designPage;
        flightTab=tab(16+tab,tab,"Flight",b->{flight=true;securityPage=designPage=false;controls();});
        securityControl=null;
        writeDesign=null;
        name=null;
        if(menu.controller!=null){
            tab(20+2*tab,tab,"Security",b->{flight=designPage=false;securityPage=true;controls();}).active=!securityPage;
            designTab=tab(24+3*tab,tab,"Design",b->{flight=securityPage=false;designPage=true;controls();});
            designTab.active=!designPage;
            if(securityPage)securityControl=button(12,83,234,"Security",b->send(menu.securityEnabled()?NativeVehicleMenu.SECURITY_OFF:NativeVehicleMenu.SECURITY_ON));
            if(designPage) {
                name=addRenderableWidget(new EditBox(font,leftPos+12,topPos+78,234,18,Component.literal("Vehicle name")));
                name.setMaxLength(40);
                name.setValue(draftName);
                name.setResponder(value->draftName=value);
                writeDesign=button(12,148,234,"Write Vehicle Chip",b->PacketDistributor.sendToServer(
                        new NativeVehicleBindings.WriteDesign(menu.containerId,draftName)));
                writeDesign.active=menu.mayChangeSecurity()&&menu.blocks()>0;
                return;
            }
        }
        flightTab.active=!flight;
        emergency=null;
        if(menu.craft!=null && !flight) {
            emergency=button(12,123,234,"Emergency Park",b->send(NativeVehicleMenu.EMERGENCY_PARK));
            emergency.visible=menu.offersEmergencyPark();
        }
        scan=null;
        if(menu.controller!=null) scan=button(12,155,85,"Scan craft",b->send(NativeVehicleMenu.SCAN));
        action=button(menu.controller==null?12:100,155,menu.controller==null?234:146,
                menu.controller!=null?"Assemble in Taxi Mode":"Park as blocks",b->send(NativeVehicleMenu.CONVERT));
    }
    private Button tab(int x,int width,String label,Button.OnPress press){
        return addRenderableWidget(new com.vandorlabs.neoforge.client.NativeDialogTabButton(leftPos+x,topPos+28,width,20,Component.literal(label),press));
    }
    @Override protected void containerTick(){
        super.containerTick();
        if(emergency!=null) emergency.visible=menu.offersEmergencyPark();
        if(writeDesign!=null) writeDesign.active=menu.mayChangeSecurity()&&menu.blocks()>0;
        if(securityControl!=null){
            securityControl.active=menu.mayChangeSecurity();
            securityControl.setMessage(Component.literal("Security: "+(menu.securityEnabled()?"ON":"OFF")));
        }
    }
    @Override public boolean mouseClicked(double x,double y,int mouse){
        if(mouse==1&&securityControl!=null&&securityControl.active&&securityControl.isMouseOver(x,y)){
            securityControl.onPress();return true;
        }
        return super.mouseClicked(x,y,mouse);
    }
    private Button button(int x,int y,int w,String label,Button.OnPress press) {
        return addRenderableWidget(NativeDialogButton.builder(Component.literal(label),press).bounds(leftPos+x,topPos+y,w,20).build());
    }
    private void send(int action) {
        if(minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
    }
    @Override protected void renderBg(GuiGraphics graphics,float partial,int mouseX,int mouseY) {
        graphics.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xff27343d);
        graphics.fill(leftPos+2,topPos+2,leftPos+imageWidth-2,topPos+imageHeight-2,0xff18232b);
    }
    @Override protected void renderLabels(GuiGraphics g,int mouseX,int mouseY) {
        g.drawString(font,title,titleLabelX,titleLabelY,0xffe7eff4,false);
        if(designPage){
            text(g,65,"Vehicle name");
            g.drawWordWrap(font,Component.literal("Attach a Data Chip Mount and insert a Vehicle Chip."),12,106,234,0xffc4dbe8);
            if(menu.blocks()<=0)text(g,130,"Scan the parked craft first.");
            return;
        }
        if(securityPage){text(g,57,"Require an accepted Access Card to assemble.");
            text(g,111,"Attach a configured Card Slot to the Controller.");
            return;
        }
        int count=menu.blocks();
        var data=menu.flightReadout();
        if(!flight) {
            text(g,56,menu.craft==null?"Mode: Park":"Mode: "+switch(menu.craft.mode()){case 1->"Hover";case 2->"Flight";default->"Taxi";});
            if(count>0)text(g,74,(menu.craft==null?"Scanned blocks: ":"Carried blocks: ")+count);
        }
        if(data==null) {
            text(g,94,count<0?"Scan failed. See the message in chat.":"Scan the connected craft to read its weight.");
            return;
        }
        String weight=FlightEnvelope.weightEquation(data.mass(),data.effectiveMass());
        if(!flight) {text(g,92,weight);return;}
        text(g,53,weight);
        text(g,67,"Maxwell Drives: "+data.drives()+"     Fuel: "+data.fuel()+" / "+data.capacity()+" mB");
        text(g,79,"Theoretical Max Takeoff Weight: "+(long)Math.floor(data.ratedTakeoffMass()));
        text(g,91,"Current takeoff limit: "+(long)Math.floor(data.takeoffMass()));
        boolean supported=FlightEnvelope.canFly(data.effectiveMass(),data.thrust());
        double ceiling=minecraft.level.dimension()==Level.OVERWORLD?data.ceiling():Math.min(data.ceiling(),minecraft.level.getMaxBuildHeight()-1);
        text(g,103,"Maximum altitude: "+(supported?"Y "+Math.round(ceiling):"unavailable"));
        if(!supported&&data.thrust()>0)verse(g,"The runway waits still","Laden wings cannot take flight","Let the cargo go");
        else if(supported&&ceiling<FlightEnvelope.MAX_ALTITUDE && minecraft.level.dimension()==Level.OVERWORLD)
            verse(g,"The thin heavens wait","Thrust fades as the air grows thin","Clouds keep their distance");
    }
    private void text(GuiGraphics g,int y,String message){g.drawString(font,message,12,y,0xffc4dbe8,false);}
    private void verse(GuiGraphics g,String a,String b,String c){
        g.drawString(font,a,12,112,0xff9fbcd2,false);g.drawString(font,b,12,124,0xff9fbcd2,false);g.drawString(font,c,12,136,0xff9fbcd2,false);
    }
}
